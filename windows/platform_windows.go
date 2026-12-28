package main

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
	"unsafe"
)

var adv = syscall.NewLazyDLL("advapi32.dll")
var regEnum = adv.NewProc("RegEnumKeyExW")
var shell = syscall.NewLazyDLL("shell32.dll")
var shellExec = shell.NewProc("ShellExecuteW")

func utf(s string) *uint16 {
	p, _ := syscall.UTF16PtrFromString(strings.ReplaceAll(s, "\x00", ""))
	return p
}
func ptr(p *uint16) uintptr { return uintptr(unsafe.Pointer(p)) }
func regString(k syscall.Handle, name string) string {
	var typ, n uint32
	if syscall.RegQueryValueEx(k, utf(name), nil, &typ, nil, &n) != nil || n == 0 || n > 65536 || (typ != 1 && typ != 2) {
		return ""
	}
	b := make([]uint16, n/2+1)
	if syscall.RegQueryValueEx(k, utf(name), nil, &typ, (*byte)(unsafe.Pointer(&b[0])), &n) != nil {
		return ""
	}
	s := syscall.UTF16ToString(b)
	if typ == 2 {
		for _, k := range []string{"ProgramFiles", "ProgramFiles(x86)", "LOCALAPPDATA", "APPDATA", "SystemRoot", "USERPROFILE"} {
			s = strings.ReplaceAll(s, "%"+k+"%", os.Getenv(k))
		}
	}
	return s
}
func exists(p string) bool { f, e := os.Stat(p); return e == nil && !f.IsDir() }
func displayExe(s string) string {
	s = strings.TrimSpace(s)
	if strings.HasPrefix(s, "\"") {
		if i := strings.Index(s[1:], "\""); i >= 0 {
			s = s[1 : i+1]
		}
	} else {
		if i := strings.Index(strings.ToLower(s), ".exe"); i >= 0 {
			s = s[:i+4]
		}
	}
	if filepath.IsAbs(s) && strings.EqualFold(filepath.Ext(s), ".exe") && exists(s) {
		return s
	}
	return ""
}
func installedApps(settings Settings) []Installed {
	var out []Installed
	seen := map[string]bool{}
	for _, p := range settings.Portable {
		if exists(p.Exe) {
			out = append(out, p)
			seen[norm(p.Name)] = true
		}
	}
	for _, h := range []syscall.Handle{syscall.HKEY_CURRENT_USER, syscall.HKEY_LOCAL_MACHINE} {
		for _, view := range []uint32{syscall.KEY_WOW64_64KEY, syscall.KEY_WOW64_32KEY} {
			var k syscall.Handle
			if syscall.RegOpenKeyEx(h, utf(`Software\Microsoft\Windows\CurrentVersion\Uninstall`), 0, syscall.KEY_READ|view, &k) != nil {
				continue
			}
			for i := uint32(0); ; i++ {
				b := make([]uint16, 16384)
				n := uint32(len(b))
				r, _, _ := regEnum.Call(uintptr(k), uintptr(i), uintptr(unsafe.Pointer(&b[0])), uintptr(unsafe.Pointer(&n)), 0, 0, 0, 0)
				if r != 0 {
					break
				}
				var item syscall.Handle
				if syscall.RegOpenKeyEx(k, &b[0], 0, syscall.KEY_READ|view, &item) != nil {
					continue
				}
				name := regString(item, "DisplayName")
				v := regString(item, "DisplayVersion")
				folder := strings.Trim(regString(item, "InstallLocation"), "\"")
				exe := displayExe(regString(item, "DisplayIcon"))
				syscall.RegCloseKey(item)
				if !strings.HasPrefix(strings.ToLower(strings.TrimSpace(name)), "waxy") || seen[norm(name)] {
					continue
				}
				if exe == "" && filepath.IsAbs(folder) {
					for _, candidate := range []string{name + ".exe", strings.ReplaceAll(name, " ", "") + ".exe"} {
						q := filepath.Join(folder, candidate)
						if exists(q) {
							exe = q
							break
						}
					}
				}
				out = append(out, Installed{Name: name, Version: v, Exe: exe, Folder: folder})
				seen[norm(name)] = true
			}
			syscall.RegCloseKey(k)
		}
	}
	return out
}
func openTarget(path string) error {
	r, _, _ := shellExec.Call(hwnd, ptr(utf("open")), ptr(utf(path)), 0, ptr(utf(filepath.Dir(path))), 1)
	if r <= 32 {
		return fmt.Errorf("Windows a refusé l'ouverture (%d)", r)
	}
	return nil
}
func openURL(s string) error {
	r, _, _ := shellExec.Call(hwnd, ptr(utf("open")), ptr(utf(s)), 0, 0, 1)
	if r <= 32 {
		return fmt.Errorf("Ouverture refusée (%d)", r)
	}
	return nil
}
func copyFile(src, dst string) error {
	b, e := os.ReadFile(src)
	if e != nil {
		return e
	}
	return os.WriteFile(dst, b, 0700)
}
func performSelfUpdate(d Download) error {
	if !d.Verified {
		return fmt.Errorf("mise à jour du manager refusée : SHA-256 GitHub obligatoire")
	}
	original, e := os.Executable()
	if e != nil {
		return e
	}
	if _, e = os.Stat(original); e != nil {
		return e
	}
	helper := filepath.Join(dataDir, "update-helper.exe")
	if e = copyFile(original, helper); e != nil {
		return e
	}
	c := exec.Command(helper, "--apply-update", original, d.Path, d.Hash)
	if e = c.Start(); e != nil {
		return e
	}
	return nil
}
func applyUpdate() bool {
	if len(os.Args) != 5 || os.Args[1] != "--apply-update" {
		return false
	}
	target, source, want := os.Args[2], os.Args[3], os.Args[4]
	h, e := hashFile(source)
	if e != nil || !strings.EqualFold(h, want) || checkMagic(source) != nil {
		return true
	}
	next := target + ".new"
	if copyFile(source, next) != nil {
		return true
	}
	defer os.Remove(next)
	backup := target + ".previous.exe"
	moved := false
	for i := 0; i < 60; i++ {
		if e = os.Rename(target, backup); e == nil {
			moved = true
			break
		}
		time.Sleep(500 * time.Millisecond)
	}
	if !moved {
		return true
	}
	if e = os.Rename(next, target); e != nil {
		_ = os.Rename(backup, target)
		return true
	}
	if e = exec.Command(target).Start(); e != nil {
		_ = os.Remove(target)
		_ = os.Rename(backup, target)
		_ = exec.Command(target).Start()
	}
	return true
}
