package main

import (
	"fmt"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

var user = syscall.NewLazyDLL("user32.dll")
var gdi = syscall.NewLazyDLL("gdi32.dll")
var kernel = syscall.NewLazyDLL("kernel32.dll")

func u(name string) *syscall.LazyProc { return user.NewProc(name) }
func g(name string) *syscall.LazyProc { return gdi.NewProc(name) }

type rect struct{ L, T, R, B int32 }
type point struct{ X, Y int32 }
type msg struct {
	HWnd           uintptr
	Message        uint32
	WParam, LParam uintptr
	Time           uint32
	Pt             point
	Private        uint32
}
type wndclass struct {
	Size, Style                        uint32
	Proc                               uintptr
	ClsExtra, WndExtra                 int32
	Instance, Icon, Cursor, Background uintptr
	Menu, Class                        *uint16
	IconSmall                          uintptr
}
type paint struct {
	DC                 uintptr
	Erase              int32
	Rc                 rect
	Restore, IncUpdate int32
	Reserved           [32]byte
}
type action struct {
	r     rect
	fn    func()
	label string
}

var hwnd uintptr
var dataDir string
var settings = Settings{Alpha: true, Auto: true}
var catalog Catalog
var apps []App
var page = "Catalogue"
var busy = false
var status = "Prêt"
var scroll, focus, scrollLimit int
var actions []action
var selecting *App
var mode string
var selectRelease *Release
var mu sync.Mutex
var pending []func()
var bg = rgb(15, 21, 32)
var panel = rgb(22, 32, 46)
var sidebar = rgb(19, 27, 40)
var border = rgb(40, 56, 70)
var mint = rgb(113, 229, 199)
var white = rgb(233, 241, 247)
var muted = rgb(153, 172, 189)
var dark = rgb(13, 30, 31)
var orange = rgb(255, 194, 120)
var fonts = map[int]uintptr{}

func rgb(r, g, b uintptr) uintptr { return r | g<<8 | b<<16 }
func refresh()                    { u("InvalidateRect").Call(hwnd, 0, 0) }
func post(f func()) {
	mu.Lock()
	pending = append(pending, f)
	mu.Unlock()
	u("PostMessageW").Call(hwnd, 0x8001, 0, 0)
}
func drain() {
	mu.Lock()
	p := pending
	pending = nil
	mu.Unlock()
	for _, f := range p {
		f()
	}
	refresh()
}
func rc(x, y, w, h int) rect { return rect{int32(x), int32(y), int32(x + w), int32(y + h)} }
func fill(dc uintptr, r rect, c uintptr) {
	b, _, _ := g("CreateSolidBrush").Call(c)
	u("FillRect").Call(dc, uintptr(unsafe.Pointer(&r)), b)
	g("DeleteObject").Call(b)
}
func font(size int, bold bool) uintptr {
	k := size
	if bold {
		k = -k
	}
	if f, ok := fonts[k]; ok {
		return f
	}
	weight := uintptr(400)
	if bold {
		weight = 600
	}
	f, _, _ := g("CreateFontW").Call(uintptr(int64(-size)), 0, 0, 0, weight, 0, 0, 0, 1, 0, 0, 5, 0, ptr(utf("Segoe UI")))
	fonts[k] = f
	return f
}
func label(dc uintptr, x, y, w, h int, s string, size int, c uintptr, bold bool, center bool) {
	r := rc(x, y, w, h)
	old, _, _ := g("SelectObject").Call(dc, font(size, bold))
	g("SetTextColor").Call(dc, c)
	g("SetBkMode").Call(dc, 1)
	flag := uintptr(0x20 | 0x4 | 0x8000 | 0x800)
	if center {
		flag |= 1
	}
	u("DrawTextW").Call(dc, ptr(utf(s)), ^uintptr(0), uintptr(unsafe.Pointer(&r)), flag)
	g("SelectObject").Call(dc, old)
}
func button(dc uintptr, x, y, w, h int, s string, primary bool, fn func()) {
	r := rc(x, y, w, h)
	c, tc := border, white
	if primary {
		c, tc = mint, dark
	}
	fill(dc, r, c)
	if len(actions) == focus {
		fill(dc, rc(x, y, w, 2), white)
		fill(dc, rc(x, y+h-2, w, 2), white)
	}
	label(dc, x+8, y, w-16, h, s, 15, tc, true, true)
	actions = append(actions, action{r, fn, s})
}
func message(s string) { u("MessageBoxW").Call(hwnd, ptr(utf(s)), ptr(utf("Waxy Manager")), 0x40) }
func ask(s string) bool {
	r, _, _ := u("MessageBoxW").Call(hwnd, ptr(utf(s)), ptr(utf("Waxy Manager")), 0x24|0x100)
	return r == 6
}
func goPage(s string) {
	page = s
	selecting = nil
	selectRelease = nil
	scroll = 0
	focus = -1
	refresh()
}
func save() {
	if e := saveJSON(filepath.Join(dataDir, "settings.json"), settings); e != nil {
		status = "Réglages non enregistrés : " + e.Error()
	}
}
func rebuild() { apps = merge(catalog, installedApps(settings)); refresh() }
func syncCatalog() {
	if busy {
		return
	}
	busy = true
	status = "Synchronisation avec GitHub…"
	refresh()
	alpha := settings.Alpha
	go func() {
		c, e := discover(alpha, runtime.GOARCH)
		post(func() {
			busy = false
			if e != nil {
				status = "Échec GitHub : " + e.Error()
				return
			}
			if len(c.Errors) > 0 {
				status = "Synchronisation partielle : " + strings.Join(c.Errors, " ; ")
				return
			}
			catalog = c
			_ = saveJSON(filepath.Join(dataDir, "catalog.json"), catalog)
			rebuild()
			status = fmt.Sprintf("Synchronisé à %s • %d applications Windows", time.Now().Format("15:04"), len(c.Apps))
			maybeNotify()
		})
	}()
}
func maybeNotify() {
	if len(catalog.Self) == 0 {
		return
	}
	r := catalog.Self[0]
	if compare(r.Tag, version) > 0 && settings.Ignore != r.Tag {
		if ask("Waxy Manager " + baseVersion(r.Tag) + " est disponible.\n\nVoulez-vous choisir et installer cette mise à jour ?") {
			choose(App{Name: "Waxy Manager", Repo: managerRepo, Releases: catalog.Self, Installed: &Installed{Version: version}}, "Mise à jour")
		} else {
			if ask("Ignorer cette version lors des prochains lancements ?\nNon = proposer plus tard.") {
				settings.Ignore = r.Tag
				save()
			}
		}
	}
}
func choose(a App, m string) {
	selecting = &a
	mode = m
	selectRelease = nil
	scroll = 0
	focus = -1
	refresh()
}
func startTransfer(a App, r Release, asset Asset) {
	if busy {
		return
	}
	if mode == "Downgrade" && !ask("Installer une ancienne version peut nécessiter la désinstallation manuelle du logiciel et entraîner une perte de données.\n\nContinuer le téléchargement ?") {
		return
	}
	busy = true
	status = "Téléchargement de " + asset.Name
	refresh()
	go func() {
		last := -1
		d, e := download(a.Repo, r.Tag, filepath.Join(dataDir, "Downloads"), asset, func(p int) {
			if p != last {
				last = p
				post(func() { status = fmt.Sprintf("Téléchargement %s • %d %%", a.Name, p) })
			}
		})
		post(func() {
			busy = false
			if e != nil {
				status = "Téléchargement échoué : " + e.Error()
				message(status)
				return
			}
			found := false
			for i, x := range settings.Downloads {
				if x.Path == d.Path {
					settings.Downloads[i] = d
					found = true
				}
			}
			if !found {
				settings.Downloads = append(settings.Downloads, d)
			}
			save()
			status = "Téléchargement terminé"
			if a.Repo == managerRepo {
				if ask("Mise à jour de Waxy Manager vers " + d.Version + " ?\nLe fichier actuel sera sauvegardé et le manager redémarrera.") {
					if e := performSelfUpdate(d); e != nil {
						message(e.Error())
					} else {
						u("DestroyWindow").Call(hwnd)
					}
				}
				return
			}
			offerInstall(d)
		})
	}()
}
func registerPortable(d Download) {
	current, e := hashFile(d.Path)
	if e != nil || !strings.EqualFold(current, d.Hash) || checkMagic(d.Path) != nil {
		message("Fichier local absent ou modifié.")
		return
	}
	if !ask("Enregistrer ce logiciel EXE comme application portable ?\nNe sélectionne cette option que si le fichier est le logiciel lui-même, pas un programme d'installation.") {
		return
	}
	item := Installed{Name: d.App, Repo: d.App, Version: d.Version, Exe: d.Path, Folder: filepath.Dir(d.Path), Portable: true}
	list := []Installed{}
	for _, p := range settings.Portable {
		if norm(p.Name) != norm(d.App) {
			list = append(list, p)
		}
	}
	settings.Portable = append(list, item)
	save()
	rebuild()
	status = "Logiciel portable enregistré : " + d.App
}
func offerInstall(d Download) {
	current, e := hashFile(d.Path)
	if e != nil || !strings.EqualFold(current, d.Hash) || checkMagic(d.Path) != nil {
		message("Fichier local absent ou modifié. Téléchargez-le à nouveau.")
		return
	}
	verification := "SHA-256 GitHub vérifié."
	if !d.Verified {
		verification = "Attention : GitHub ne fournit pas de SHA-256 pour ce fichier. Son origine HTTPS a été vérifiée mais pas son empreinte officielle."
	}
	if strings.EqualFold(filepath.Ext(d.Path), ".zip") {
		if !ask(verification + "\n\nExtraire cette archive portable dans le dossier du manager ?") {
			return
		}
		root, e := os.MkdirTemp(filepath.Join(dataDir), "portable-"+norm(d.App)+"-")
		if e != nil {
			message(e.Error())
			return
		}
		exes, e := extractZip(d.Path, root)
		if e != nil {
			message(e.Error())
			return
		}
		exact := ""
		for _, p := range exes {
			if norm(strings.TrimSuffix(filepath.Base(p), filepath.Ext(p))) == norm(d.App) {
				exact = p
				break
			}
		}
		if exact == "" && len(exes) == 1 {
			exact = exes[0]
		}
		if exact != "" && ask("Enregistrer "+filepath.Base(exact)+" comme logiciel portable dans Waxy Manager ?") {
			item := Installed{Name: d.App, Repo: d.App, Version: d.Version, Exe: exact, Folder: filepath.Dir(exact), Portable: true}
			list := []Installed{}
			for _, p := range settings.Portable {
				if norm(p.Name) != norm(d.App) {
					list = append(list, p)
				}
			}
			settings.Portable = append(list, item)
			save()
			rebuild()
		}
		_ = openTarget(root)
		return
	}
	if !ask(verification + "\n\nOuvrir " + filepath.Base(d.Path) + " ? Windows pourra demander une confirmation ou des droits administrateur.") {
		return
	}
	if e := openTarget(d.Path); e != nil {
		message(e.Error())
	}
	status = "Après installation, cliquez sur Détecter les logiciels."
}
func render(dc uintptr, w, h int) {
	actions = nil
	scrollLimit = 0
	fill(dc, rc(0, 0, w, h), bg)
	fill(dc, rc(0, 0, 225, h), sidebar)
	fill(dc, rc(22, 24, 44, 44), mint)
	label(dc, 22, 24, 44, 44, "W", 30, dark, true, true)
	label(dc, 77, 21, 144, 26, "Waxy Manager", 19, white, true, false)
	label(dc, 77, 48, 140, 21, "WINDOWS", 12, muted, true, false)
	yy := 111
	for _, p := range []string{"Catalogue", "Installés", "Téléchargements", "Réglages"} {
		v := p
		button(dc, 18, yy, 189, 44, p, page == p, func() { goPage(v) })
		yy += 53
	}
	label(dc, 22, h-85, 185, 24, "GitHub : "+owner, 13, muted, false, false)
	label(dc, 22, h-58, 185, 22, "v"+version, 13, mint, true, false)
	x := 250
	cw := w - x - 25
	if cw < 360 {
		return
	}
	label(dc, x, 15, cw, 43, page, 29, white, true, false)
	if selecting != nil {
		renderSelect(dc, x, 75, cw, h-120)
		return
	}
	button(dc, w-205, 23, 180, 34, "Actualiser GitHub", false, syncCatalog)
	label(dc, x, 57, cw, 28, status, 14, muted, false, false)
	bottom := h - 48
	if page == "Réglages" {
		fill(dc, rc(x, 99, cw, 170), panel)
		label(dc, x+20, 112, cw-40, 32, "Source officielle", 20, white, true, false)
		label(dc, x+20, 145, cw-40, 26, "github.com/"+owner+" • compte fixe", 15, muted, false, false)
		button(dc, x+20, 190, 245, 40, "Vérifier au lancement : "+onOff(settings.Auto), settings.Auto, func() { settings.Auto = !settings.Auto; save(); refresh() })
		button(dc, x+280, 190, 245, 40, "Alpha et bêta : "+onOff(settings.Alpha), settings.Alpha, func() { settings.Alpha = !settings.Alpha; save(); syncCatalog() })
		fill(dc, rc(x, 285, cw, 155), panel)
		label(dc, x+20, 300, cw-40, 28, "Waxy Manager "+version, 20, white, true, false)
		info := "Aucune version plus récente connue"
		if len(catalog.Self) > 0 && compare(catalog.Self[0].Tag, version) > 0 {
			info = "Mise à jour disponible : " + baseVersion(catalog.Self[0].Tag)
		}
		label(dc, x+20, 335, cw-40, 25, info, 15, mint, false, false)
		button(dc, x+20, 378, 220, 40, "Mise à jour du manager", true, func() {
			choose(App{Name: "Waxy Manager", Repo: managerRepo, Releases: catalog.Self, Installed: &Installed{Version: version}}, "Mise à jour")
		})
		button(dc, x+255, 378, 170, 40, "Anciennes versions", false, func() {
			choose(App{Name: "Waxy Manager", Repo: managerRepo, Releases: catalog.Self, Installed: &Installed{Version: version}}, "Downgrade")
		})
		button(dc, x, 460, 236, 40, "Ouvrir les fichiers locaux", false, func() { _ = openTarget(dataDir) })
		return
	}
	if page == "Téléchargements" {
		visible := []Download{}
		for _, d := range settings.Downloads {
			if d.App != managerRepo {
				visible = append(visible, d)
			}
		}
		y := 100
		for j := scroll; j < len(visible) && y+78 < bottom; j++ {
			d := visible[j]
			fill(dc, rc(x, y, cw, 78), panel)
			label(dc, x+14, y+8, cw-280, 27, d.App+" • "+d.Version, 18, white, true, false)
			label(dc, x+14, y+38, cw-280, 23, filepath.Base(d.Path), 13, muted, false, false)
			if d.App == managerRepo {
				button(dc, x+cw-132, y+18, 117, 40, "Installer", true, func() {
					if ask("Remplacer Waxy Manager par cette version ?") {
						if e := performSelfUpdate(d); e != nil {
							message(e.Error())
						} else {
							u("DestroyWindow").Call(hwnd)
						}
					}
				})
			} else {
				button(dc, x+cw-132, y+18, 117, 40, "Ouvrir", false, func() { offerInstall(d) })
				if strings.EqualFold(filepath.Ext(d.Path), ".exe") {
					button(dc, x+cw-260, y+18, 117, 40, "Portable", false, func() { registerPortable(d) })
				}
			}
			y += 90
		}
		if len(visible) == 0 {
			label(dc, x+10, 115, cw-20, 55, "Aucun téléchargement pour le moment.", 18, muted, false, false)
		}
		drawPager(dc, x, bottom, cw, len(visible))
		return
	}
	shown := []App{}
	for _, a := range apps {
		if page != "Installés" || a.Installed != nil {
			shown = append(shown, a)
		}
	}
	button(dc, x, 99, 195, 34, "Détecter les logiciels", false, func() { rebuild(); status = "Détection des logiciels terminée"; refresh() })
	label(dc, x+210, 99, cw-220, 34, fmt.Sprintf("%d application(s) • %d dépôt(s) Android masqué(s)", len(shown), catalog.Android), 14, muted, false, false)
	y := 150
	for i := scroll; i < len(shown) && y+134 < bottom; i++ {
		a := shown[i]
		fill(dc, rc(x, y, cw, 132), panel)
		fill(dc, rc(x+15, y+15, 46, 46), border)
		label(dc, x+15, y+15, 46, 46, "W", 27, mint, true, true)
		label(dc, x+75, y+10, cw-90, 29, a.Name, 21, white, true, false)
		latest := "Pas de release Windows"
		if len(a.Releases) > 0 {
			latest = "Disponible : " + baseVersion(a.Releases[0].Tag)
		}
		installed := "Non installé"
		col := muted
		if a.Installed != nil {
			installed = "Installé : " + a.Installed.Version
			col = mint
		}
		label(dc, x+75, y+39, cw-90, 25, installed+"   |   "+latest, 15, col, false, false)
		xx := x + 15
		bw := min(155, (cw-60)/4)
		if a.Installed != nil {
			button(dc, xx, y+77, bw, 40, "Ouvrir", true, func() {
				if a.Installed.Exe != "" {
					if e := openTarget(a.Installed.Exe); e != nil {
						message(e.Error())
					}
				} else if a.Installed.Folder != "" {
					_ = openTarget(a.Installed.Folder)
				} else {
					message("Logiciel détecté mais chemin de lancement non fourni par Windows.")
				}
			})
			xx += bw + 10
			if len(a.Releases) > 0 && (a.Installed.Version == "" || compare(a.Releases[0].Tag, a.Installed.Version) > 0) {
				button(dc, xx, y+77, bw, 40, "Mettre à jour", true, func() { choose(a, "Mise à jour") })
				xx += bw + 10
			}
			if len(a.Releases) > 0 {
				button(dc, xx, y+77, bw, 40, "Downgrade", false, func() { choose(a, "Downgrade") })
				xx += bw + 10
			}
		} else if len(a.Releases) > 0 {
			button(dc, xx, y+77, bw, 40, "Télécharger", true, func() { choose(a, "Télécharger") })
			xx += bw + 10
		}
		if a.Repo != "" {
			button(dc, xx, y+77, bw, 40, "GitHub", false, func() { _ = openURL("https://github.com/" + owner + "/" + a.Repo) })
		}
		y += 147
	}
	if len(shown) == 0 {
		fill(dc, rc(x, 155, cw, 155), panel)
		label(dc, x+22, 172, cw-44, 38, "Aucun logiciel Windows disponible", 22, white, true, false)
		label(dc, x+22, 220, cw-44, 26, "Publie une Release Windows dans un dépôt Waxy sur GitHub.", 15, muted, false, false)
		label(dc, x+22, 251, cw-44, 26, "Les APK Android restent dans Waxy Manager pour Android.", 15, muted, false, false)
	}
	drawPager(dc, x, bottom, cw, len(shown))
}
func onOff(v bool) string {
	if v {
		return "ON"
	}
	return "OFF"
}
func drawPager(dc uintptr, x, y, w, n int) {
	scrollLimit = max(0, n-1)
	if scroll > 0 {
		button(dc, x, y, 100, 32, "Précédent", false, func() { scroll = max(0, scroll-1); refresh() })
	}
	if scroll+1 < n {
		button(dc, x+w-100, y, 100, 32, "Suivant", false, func() { scroll++; refresh() })
	}
}
func renderSelect(dc uintptr, x, y, w, h int) {
	a := *selecting
	button(dc, x, y, 110, 34, "Retour", false, func() { selecting = nil; selectRelease = nil; scroll = 0; refresh() })
	label(dc, x+125, y, w-125, 35, a.Name+" — "+mode, 20, white, true, false)
	y += 53
	if selectRelease != nil {
		scrollLimit = max(0, len(selectRelease.Assets)-1)
		for i := scroll; i < len(selectRelease.Assets) && y+49 < h+75; i++ {
			asset := selectRelease.Assets[i]
			r := *selectRelease
			button(dc, x, y, w, 44, asset.Name+fmt.Sprintf("  •  %.1f Mo", float64(asset.Size)/1048576), true, func() { startTransfer(a, r, asset) })
			y += 53
		}
		return
	}
	list := []Release{}
	for _, r := range a.Releases {
		if a.Installed != nil && a.Installed.Version != "" {
			cmp := compare(r.Tag, a.Installed.Version)
			if mode == "Downgrade" && cmp >= 0 {
				continue
			}
			if mode == "Mise à jour" && cmp <= 0 {
				continue
			}
		}
		list = append(list, r)
	}
	for i := scroll; i < len(list) && y+49 < h+75; i++ {
		r := list[i]
		kind := "Stable"
		if r.Prerelease {
			kind = "Alpha / bêta"
		}
		button(dc, x, y, w-10, 44, baseVersion(r.Tag)+"   •   "+kind+"   •   "+fmt.Sprint(len(r.Assets))+" fichier(s)", i == 0, func() { selectRelease = &r; scroll = 0; refresh() })
		y += 53
	}
	if len(list) == 0 {
		label(dc, x, y, w, 44, "Aucune version compatible disponible.", 18, muted, false, false)
	}
	drawPager(dc, x, h+40, w, len(list))
}
func wndProc(h uintptr, m uint32, wp, lp uintptr) uintptr {
	switch m {
	case 0x8001:
		drain()
		return 0
	case 0x000F:
		var ps paint
		dc, _, _ := u("BeginPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
		var r rect
		u("GetClientRect").Call(h, uintptr(unsafe.Pointer(&r)))
		mem, _, _ := g("CreateCompatibleDC").Call(dc)
		bmp, _, _ := g("CreateCompatibleBitmap").Call(dc, uintptr(r.R), uintptr(r.B))
		old, _, _ := g("SelectObject").Call(mem, bmp)
		render(mem, int(r.R), int(r.B))
		g("BitBlt").Call(dc, 0, 0, uintptr(r.R), uintptr(r.B), mem, 0, 0, 0x00CC0020)
		g("SelectObject").Call(mem, old)
		g("DeleteObject").Call(bmp)
		g("DeleteDC").Call(mem)
		u("EndPaint").Call(h, uintptr(unsafe.Pointer(&ps)))
		return 0
	case 0x0024:
		// MINMAXINFO: ptReserved, ptMaxSize, ptMaxPosition, ptMinTrackSize, ptMaxTrackSize
		mm := (*[10]int32)(unsafe.Pointer(lp))
		mm[6] = 880
		mm[7] = 590
		return 0
	case 0x0005:
		refresh()
		return 0
	case 0x0202:
		x, y := int32(int16(lp&0xffff)), int32(int16(lp>>16))
		for i, a := range actions {
			if x >= a.r.L && x < a.r.R && y >= a.r.T && y < a.r.B {
				focus = i
				a.fn()
				refresh()
				break
			}
		}
		return 0
	case 0x020A:
		d := int16(wp >> 16)
		if d < 0 {
			scroll = min(scrollLimit, scroll+1)
		} else {
			scroll = max(0, scroll-1)
		}
		refresh()
		return 0
	case 0x0100:
		if wp == 9 && len(actions) > 0 {
			focus = (focus + 1) % len(actions)
			refresh()
			return 0
		}
		if (wp == 13 || wp == 32) && focus >= 0 && focus < len(actions) {
			actions[focus].fn()
			refresh()
			return 0
		}
		if wp == 27 {
			goPage(page)
			return 0
		}
	case 0x0002:
		u("PostQuitMessage").Call(0)
		return 0
	}
	r, _, _ := u("DefWindowProcW").Call(h, uintptr(m), wp, lp)
	return r
}
func main() {
	runtime.LockOSThread()
	if applyUpdate() {
		return
	}
	root := os.Getenv("LOCALAPPDATA")
	if root == "" {
		root, _ = os.UserConfigDir()
	}
	dataDir = filepath.Join(root, "WaxyManager")
	_ = os.MkdirAll(dataDir, 0700)
	_ = loadJSON(filepath.Join(dataDir, "settings.json"), &settings)
	_ = loadJSON(filepath.Join(dataDir, "catalog.json"), &catalog)
	instance, _, _ := kernel.NewProc("GetModuleHandleW").Call(0)
	cursor, _, _ := u("LoadCursorW").Call(0, 32512)
	icon, _, _ := u("LoadIconW").Call(instance, 1)
	if icon == 0 {
		icon, _, _ = u("LoadIconW").Call(0, 32512)
	}
	cl := utf("WaxyManagerWindow")
	wc := wndclass{Style: 3, Proc: syscall.NewCallback(wndProc), Instance: instance, Cursor: cursor, Icon: icon, IconSmall: icon, Class: cl}
	wc.Size = uint32(unsafe.Sizeof(wc))
	u("RegisterClassExW").Call(uintptr(unsafe.Pointer(&wc)))
	hwnd, _, _ = u("CreateWindowExW").Call(0, ptr(cl), ptr(utf("Waxy Manager • Windows")), 0x00CF0000, 0x80000000, 0x80000000, 1120, 760, 0, 0, instance, 0)
	if hwnd == 0 {
		return
	}
	focus = -1
	u("ShowWindow").Call(hwnd, 5)
	rebuild()
	if settings.Auto {
		if time.Since(catalog.At) > 10*time.Minute {
			syncCatalog()
		} else {
			maybeNotify()
		}
	}
	var m msg
	for {
		r, _, _ := u("GetMessageW").Call(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if int32(r) <= 0 {
			break
		}
		u("TranslateMessage").Call(uintptr(unsafe.Pointer(&m)))
		u("DispatchMessageW").Call(uintptr(unsafe.Pointer(&m)))
	}
}
