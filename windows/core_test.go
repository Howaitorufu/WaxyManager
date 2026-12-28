package main

import (
	"archive/zip"
	"os"
	"path/filepath"
	"testing"
)

func asset(n string) Asset {
	return Asset{Name: n, Size: 42, Digest: "sha256:abc", BrowserDownloadURL: "https://github.com/Howaitorufu/WaxyTV/releases/download/v1.0/" + n}
}
func TestVersions(t *testing.T) {
	for _, p := range [][2]string{{"v1.0", "v0.9.9"}, {"windows-v0.1.1-alpha", "windows-v0.1.0-alpha"}, {"1.2.0", "1.2.0-beta"}, {"1.0.0-beta.10", "1.0.0-beta.2"}, {"1.2.1", "1.2.0"}, {"1.10.0", "1.2.0"}} {
		if compare(p[0], p[1]) <= 0 {
			t.Errorf("%v", p)
		}
	}
	if compare("v1.0", "1.0.0") != 0 {
		t.Fatal("equality")
	}
}
func TestFormats(t *testing.T) {
	for _, n := range []string{"waxy.exe", "Waxy-win-x64.zip", "Waxy.msi", "Waxy.msix"} {
		if !compatible(asset(n), "amd64") {
			t.Error(n)
		}
	}
	for _, n := range []string{"Waxy.apk", "Waxy-linux.zip", "Waxy-arm64.exe", "Waxy-source.zip", "Waxy.zip", "Waxy-android.exe"} {
		if compatible(asset(n), "amd64") {
			t.Error(n)
		}
	}
}
func TestURL(t *testing.T) {
	a := asset("Waxy.exe")
	if !validAsset("WaxyTV", a) {
		t.Fatal("valid rejected")
	}
	a.BrowserDownloadURL = "https://evil.example/Howaitorufu/WaxyTV/releases/download/v1.0/Waxy.exe"
	if validAsset("WaxyTV", a) {
		t.Fatal("evil accepted")
	}
	a = asset("Waxy.exe")
	if validAsset("WaxyOther", a) {
		t.Fatal("wrong repo accepted")
	}
	a = asset("..\\evil.exe")
	if validAsset("WaxyTV", a) {
		t.Fatal("bad path accepted")
	}
}
func TestReleaseFilter(t *testing.T) {
	rr := []Release{{Tag: "v1.2", Assets: []Asset{asset("Waxy.apk")}}, {Tag: "v1.1", Prerelease: true, Assets: []Asset{asset("Waxy.exe")}}, {Tag: "v1.0", Assets: []Asset{asset("Waxy.exe"), asset("Waxy-latest.exe")}}}
	r := filterReleases("WaxyTV", rr, false, "amd64")
	if len(r) != 1 || len(r[0].Assets) != 1 || r[0].Tag != "v1.0" {
		t.Fatalf("%+v", r)
	}
	if len(filterReleases("WaxyTV", rr, true, "amd64")) != 2 {
		t.Fatal("alpha")
	}
}
func TestSelfFilter(t *testing.T) {
	a := asset("Waxy-Manager-Windows-v0.1.0-alpha-x64.exe")
	a.BrowserDownloadURL = "https://github.com/Howaitorufu/WaxyManager/releases/download/windows-v0.1.0-alpha/" + a.Name
	r := filterReleases(managerRepo, []Release{{Tag: "v0.1.1-alpha", Assets: []Asset{a}}, {Tag: "windows-v0.1.0-alpha", Assets: []Asset{a}}}, true, "amd64")
	if len(r) != 1 || r[0].Tag != "windows-v0.1.0-alpha" {
		t.Fatalf("%+v", r)
	}
}
func TestMerge(t *testing.T) {
	a := merge(Catalog{Apps: []App{{Name: "WaxyTV", Repo: "WaxyTV"}}}, []Installed{{Name: "Waxy TV", Version: "1.0"}, {Name: "Waxy Manager"}, {Name: "Waxy Notes"}})
	if len(a) != 2 || a[0].Installed == nil || a[0].Installed.Version != "1.0" {
		t.Fatalf("%+v", a)
	}
}
func TestHash(t *testing.T) {
	p := filepath.Join(t.TempDir(), "file.exe")
	os.WriteFile(p, []byte("MZhello!"), 0600)
	h, _ := hashFile(p)
	a := Asset{Size: 8, Digest: "sha256:" + h}
	_, ok, e := verify(p, a)
	if e != nil || !ok || checkMagic(p) != nil {
		t.Fatal(e)
	}
	a.Digest = "sha256:incorrect"
	if _, _, e = verify(p, a); e == nil {
		t.Fatal("wrong digest accepted")
	}
}
func TestZipEscape(t *testing.T) {
	p := filepath.Join(t.TempDir(), "f.zip")
	f, _ := os.Create(p)
	z := zip.NewWriter(f)
	w, _ := z.Create("../escape.exe")
	w.Write([]byte("MZ"))
	z.Close()
	f.Close()
	if _, e := extractZip(p, t.TempDir()); e == nil {
		t.Fatal("traversal accepted")
	}
}
func TestZipValid(t *testing.T) {
	p := filepath.Join(t.TempDir(), "f.zip")
	f, _ := os.Create(p)
	z := zip.NewWriter(f)
	w, _ := z.Create("Waxy/Waxy.exe")
	w.Write([]byte("MZ"))
	z.Close()
	f.Close()
	files, e := extractZip(p, t.TempDir())
	if e != nil || len(files) != 1 {
		t.Fatal(files, e)
	}
}
func TestSettings(t *testing.T) {
	p := filepath.Join(t.TempDir(), "settings.json")
	if e := saveJSON(p, Settings{Alpha: true}); e != nil {
		t.Fatal(e)
	}
	if e := saveJSON(p, Settings{Auto: true}); e != nil {
		t.Fatal(e)
	}
	var s Settings
	if e := loadJSON(p, &s); e != nil || !s.Auto || s.Alpha {
		t.Fatal(s, e)
	}
}

func TestLiveCatalog(t *testing.T) {
	if os.Getenv("WAXY_LIVE_TEST") != "1" {
		t.Skip("live GitHub optional")
	}
	c, e := discover(true, "amd64")
	if e != nil {
		t.Fatal(e)
	}
	if len(c.Errors) > 0 {
		t.Fatal(c.Errors)
	}
	t.Logf("Windows apps=%d Android-only repositories=%d Windows manager releases=%d", len(c.Apps), c.Android, len(c.Self))
}
