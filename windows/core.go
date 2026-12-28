package main

import (
	"archive/zip"
	"bytes"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"net/url"
	"os"
	"path/filepath"
	"regexp"
	"sort"
	"strconv"
	"strings"
	"time"
)

const owner = "Howaitorufu"
const version = "0.1.0-alpha"
const managerRepo = "WaxyManager"
const apiBase = "https://api.github.com"

type Asset struct {
	Name               string
	BrowserDownloadURL string `json:"browser_download_url"`
	Digest             string
	Size               int64
}
type Release struct {
	Tag               string `json:"tag_name"`
	Name              string
	Prerelease, Draft bool
	Published         string `json:"published_at"`
	Assets            []Asset
	HTMLURL           string `json:"html_url"`
}
type Repo struct {
	Name, Description string
	Archived, Private bool
}
type App struct {
	Name, Description, Repo string
	Releases                []Release
	Installed               *Installed
}
type Installed struct {
	Name, Version, Exe, Folder, Repo string
	Portable                         bool
}
type Settings struct {
	Alpha, Auto bool
	Ignore      string
	Portable    []Installed
	Downloads   []Download
}
type Download struct {
	App, Version, Path, Hash string
	Verified                 bool
}
type Catalog struct {
	Apps    []App
	Self    []Release
	Android int
	Errors  []string
	At      time.Time
}

var httpClient = &http.Client{Timeout: 70 * time.Second, CheckRedirect: func(req *http.Request, prev []*http.Request) error {
	if len(prev) > 8 {
		return errors.New("trop de redirections")
	}
	if req.URL.Scheme != "https" {
		return errors.New("redirection non HTTPS")
	}
	return nil
}}
var apiClient = &http.Client{Timeout: 25 * time.Second, CheckRedirect: func(req *http.Request, prev []*http.Request) error {
	if len(prev) > 3 || req.URL.Scheme != "https" || req.URL.Host != "api.github.com" {
		return errors.New("redirection API invalide")
	}
	return nil
}}
var repoName = regexp.MustCompile(`^[A-Za-z0-9_.-]+$`)

func getJSON(endpoint string, v any) error {
	req, e := http.NewRequest("GET", apiBase+endpoint, nil)
	if e != nil {
		return e
	}
	req.Header.Set("Accept", "application/vnd.github+json")
	req.Header.Set("User-Agent", "WaxyManagerWindows/"+version)
	r, e := apiClient.Do(req)
	if e != nil {
		return e
	}
	defer r.Body.Close()
	if r.StatusCode != 200 {
		return fmt.Errorf("GitHub HTTP %d (quota public ou réseau)", r.StatusCode)
	}
	return json.NewDecoder(io.LimitReader(r.Body, 25<<20)).Decode(v)
}
func norm(s string) string {
	return strings.Map(func(r rune) rune {
		if r >= 'a' && r <= 'z' || r >= '0' && r <= '9' {
			return r
		}
		return -1
	}, strings.ToLower(s))
}
func baseVersion(t string) string {
	t = strings.ToLower(strings.TrimSpace(t))
	t = strings.TrimPrefix(t, "windows-")
	return strings.TrimPrefix(t, "v")
}

var sem = regexp.MustCompile(`^([0-9]+)(?:\.([0-9]+))?(?:\.([0-9]+))?(?:\.([0-9]+))?(?:-([0-9A-Za-z.-]+))?(?:\+.*)?$`)

func compare(a, b string) int {
	a, b = baseVersion(a), baseVersion(b)
	x, y := sem.FindStringSubmatch(a), sem.FindStringSubmatch(b)
	if x == nil || y == nil {
		return strings.Compare(a, b)
	}
	for i := 1; i <= 4; i++ {
		u, _ := strconv.ParseUint(x[i], 10, 64)
		v, _ := strconv.ParseUint(y[i], 10, 64)
		if u < v {
			return -1
		}
		if u > v {
			return 1
		}
	}
	if x[5] == y[5] {
		return 0
	}
	if x[5] == "" {
		return 1
	}
	if y[5] == "" {
		return -1
	}
	p, q := strings.Split(x[5], "."), strings.Split(y[5], ".")
	for i := 0; i < len(p) && i < len(q); i++ {
		if p[i] == q[i] {
			continue
		}
		u, e := strconv.ParseUint(p[i], 10, 64)
		v, f := strconv.ParseUint(q[i], 10, 64)
		if e == nil && f == nil {
			if u < v {
				return -1
			}
			if u > v {
				return 1
			}
			continue
		}
		if e == nil {
			return -1
		}
		if f == nil {
			return 1
		}
		return strings.Compare(p[i], q[i])
	}
	return len(p) - len(q)
}
func validAsset(repo string, a Asset) bool {
	if a.Size <= 0 || a.Size > 8<<30 || !repoName.MatchString(repo) || filepath.Base(a.Name) != a.Name || strings.ContainsAny(a.Name, "/\\:") {
		return false
	}
	u, e := url.Parse(a.BrowserDownloadURL)
	if e != nil || u.Scheme != "https" || u.Host != "github.com" || u.User != nil {
		return false
	}
	return strings.HasPrefix(strings.ToLower(u.Path), "/"+strings.ToLower(owner+"/"+repo)+"/releases/download/") && strings.HasSuffix(u.Path, "/"+a.Name)
}
func compatible(a Asset, arch string) bool {
	n := strings.ToLower(a.Name)
	ext := filepath.Ext(n)
	if ext != ".exe" && ext != ".msi" && ext != ".msix" && ext != ".zip" {
		return false
	}
	for _, bad := range []string{"android", "linux", "darwin", "macos", "source", "symbols", "debug", "sha256"} {
		if strings.Contains(n, bad) {
			return false
		}
	}
	arm := strings.Contains(n, "arm64") || strings.Contains(n, "aarch64")
	x64 := strings.Contains(n, "x64") || strings.Contains(n, "amd64") || strings.Contains(n, "x86_64") || strings.Contains(n, "win64")
	if arm && arch != "arm64" {
		return false
	}
	if x64 && arch != "amd64" {
		return false
	}
	if ext == ".zip" && !strings.Contains(n, "win") && !strings.Contains(n, "portable") && !x64 && !arm {
		return false
	}
	return true
}
func filterReleases(repo string, rr []Release, alpha bool, arch string) []Release {
	out := []Release{}
	for _, r := range rr {
		if r.Draft || (!alpha && r.Prerelease) {
			continue
		}
		if repo == managerRepo && !strings.HasPrefix(strings.ToLower(r.Tag), "windows-") {
			continue
		}
		assets := []Asset{}
		seen := map[string]bool{}
		for _, a := range r.Assets {
			if !compatible(a, arch) || !validAsset(repo, a) {
				continue
			}
			if repo == managerRepo && (!strings.HasPrefix(strings.ToLower(a.Name), "waxy-manager-windows-") || !strings.HasSuffix(strings.ToLower(a.Name), ".exe")) {
				continue
			}
			k := a.Digest
			if k == "" {
				k = a.Name
			}
			if seen[k] {
				continue
			}
			seen[k] = true
			assets = append(assets, a)
		}
		if len(assets) > 0 {
			r.Assets = assets
			out = append(out, r)
		}
	}
	sort.SliceStable(out, func(i, j int) bool { return compare(out[i].Tag, out[j].Tag) > 0 })
	return out
}
func discover(alpha bool, arch string) (Catalog, error) {
	c := Catalog{At: time.Now()}
	var repos []Repo
	for page := 1; ; page++ {
		var rs []Repo
		if e := getJSON(fmt.Sprintf("/users/%s/repos?type=owner&per_page=100&page=%d", owner, page), &rs); e != nil {
			return c, e
		}
		repos = append(repos, rs...)
		if len(rs) < 100 {
			break
		}
	}
	for _, r := range repos {
		if r.Archived || r.Private || !strings.HasPrefix(strings.ToLower(r.Name), "waxy") || !repoName.MatchString(r.Name) {
			continue
		}
		var all []Release
		failed := false
		for page := 1; ; page++ {
			var rr []Release
			if e := getJSON(fmt.Sprintf("/repos/%s/%s/releases?per_page=100&page=%d", owner, r.Name, page), &rr); e != nil {
				c.Errors = append(c.Errors, r.Name+": "+e.Error())
				failed = true
				break
			}
			all = append(all, rr...)
			if len(rr) < 100 {
				break
			}
		}
		if failed {
			continue
		}
		if r.Name == managerRepo {
			c.Self = filterReleases(r.Name, all, true, arch)
			continue
		}
		rr := filterReleases(r.Name, all, alpha, arch)
		if len(rr) == 0 {
			for _, rel := range all {
				for _, a := range rel.Assets {
					if strings.HasSuffix(strings.ToLower(a.Name), ".apk") {
						c.Android++
						goto next
					}
				}
			}
			continue
		}
		c.Apps = append(c.Apps, App{Name: r.Name, Repo: r.Name, Description: r.Description, Releases: rr})
	next:
	}
	sort.Slice(c.Apps, func(i, j int) bool { return c.Apps[i].Name < c.Apps[j].Name })
	return c, nil
}
func merge(c Catalog, installed []Installed) []App {
	a := append([]App{}, c.Apps...)
	for _, i := range installed {
		if norm(i.Name) == norm(managerRepo) {
			continue
		}
		found := false
		for j := range a {
			if norm(i.Name) == norm(a[j].Name) || i.Repo != "" && strings.EqualFold(i.Repo, a[j].Repo) {
				z := i
				a[j].Installed = &z
				found = true
				break
			}
		}
		if !found {
			z := i
			a = append(a, App{Name: i.Name, Installed: &z, Repo: i.Repo})
		}
	}
	return a
}
func loadJSON(path string, v any) error {
	b, e := os.ReadFile(path)
	if e != nil {
		return e
	}
	return json.Unmarshal(b, v)
}
func saveJSON(path string, v any) error {
	b, e := json.MarshalIndent(v, "", "  ")
	if e != nil {
		return e
	}
	if e = os.MkdirAll(filepath.Dir(path), 0700); e != nil {
		return e
	}
	tmp := path + ".tmp"
	if e = os.WriteFile(tmp, b, 0600); e != nil {
		return e
	}
	return os.Rename(tmp, path)
}
func hashFile(path string) (string, error) {
	f, e := os.Open(path)
	if e != nil {
		return "", e
	}
	defer f.Close()
	h := sha256.New()
	_, e = io.Copy(h, f)
	return hex.EncodeToString(h.Sum(nil)), e
}
func verify(path string, a Asset) (string, bool, error) {
	info, e := os.Stat(path)
	if e != nil {
		return "", false, e
	}
	if info.Size() != a.Size {
		return "", false, errors.New("taille inattendue")
	}
	h, e := hashFile(path)
	if e != nil {
		return "", false, e
	}
	if a.Digest == "" {
		return h, false, nil
	}
	if !strings.EqualFold(a.Digest, "sha256:"+h) {
		return h, false, errors.New("SHA-256 incorrect")
	}
	return h, true, nil
}
func checkMagic(path string) error {
	f, e := os.Open(path)
	if e != nil {
		return e
	}
	defer f.Close()
	b := make([]byte, 8)
	if _, e = io.ReadFull(f, b); e != nil {
		return e
	}
	switch strings.ToLower(filepath.Ext(path)) {
	case ".exe":
		if string(b[:2]) != "MZ" {
			return errors.New("EXE invalide")
		}
	case ".zip", ".msix":
		if string(b[:2]) != "PK" {
			return errors.New("archive invalide")
		}
	case ".msi":
		if !bytes.Equal(b, []byte{0xd0, 0xcf, 0x11, 0xe0, 0xa1, 0xb1, 0x1a, 0xe1}) {
			return errors.New("MSI invalide")
		}
	default:
		return errors.New("format inconnu")
	}
	return nil
}
func download(repo, tag, root string, a Asset, progress func(int)) (Download, error) {
	d := Download{App: repo, Version: baseVersion(tag)}
	if !validAsset(repo, a) || !repoName.MatchString(tag) {
		return d, errors.New("asset GitHub non valide")
	}
	dir := filepath.Join(root, repo, tag)
	if e := os.MkdirAll(dir, 0700); e != nil {
		return d, e
	}
	p := filepath.Join(dir, a.Name)
	if h, ok, e := verify(p, a); e == nil && ok && checkMagic(p) == nil {
		d.Path = p
		d.Hash = h
		d.Verified = ok
		return d, nil
	}
	req, e := http.NewRequest("GET", a.BrowserDownloadURL, nil)
	if e != nil {
		return d, e
	}
	req.Header.Set("User-Agent", "WaxyManagerWindows/"+version)
	r, e := httpClient.Do(req)
	if e != nil {
		return d, e
	}
	defer r.Body.Close()
	if r.StatusCode != 200 {
		return d, fmt.Errorf("Téléchargement HTTP %d", r.StatusCode)
	}
	f, e := os.CreateTemp(dir, ".part-")
	if e != nil {
		return d, e
	}
	tmp := f.Name()
	defer os.Remove(tmp)
	buf := make([]byte, 128<<10)
	var total int64
	for {
		n, er := r.Body.Read(buf)
		if n > 0 {
			total += int64(n)
			if total > a.Size {
				f.Close()
				return d, errors.New("taille supérieure à GitHub")
			}
			if _, e = f.Write(buf[:n]); e != nil {
				f.Close()
				return d, e
			}
			progress(int(total * 100 / a.Size))
		}
		if er == io.EOF {
			break
		}
		if er != nil {
			f.Close()
			return d, er
		}
	}
	if e = f.Close(); e != nil {
		return d, e
	}
	h, ok, e := verify(tmp, a)
	if e != nil {
		return d, e
	}
	// rename to a temporary path with the expected extension for format checking
	checked := tmp + filepath.Ext(a.Name)
	if e = os.Rename(tmp, checked); e != nil {
		return d, e
	}
	defer os.Remove(checked)
	if e = checkMagic(checked); e != nil {
		return d, e
	}
	if e = os.Rename(checked, p); e != nil {
		return d, e
	}
	d.Path = p
	d.Hash = h
	d.Verified = ok
	return d, nil
}
func extractZip(path, root string) ([]string, error) {
	r, e := zip.OpenReader(path)
	if e != nil {
		return nil, e
	}
	defer r.Close()
	if len(r.File) > 20000 {
		return nil, errors.New("archive trop grande")
	}
	var total uint64
	var exes []string
	for _, f := range r.File {
		n := strings.ReplaceAll(f.Name, "\\", "/")
		parts := strings.Split(n, "/")
		for _, part := range parts {
			if part == ".." || strings.Contains(part, ":") {
				return nil, errors.New("chemin interdit")
			}
		}
		if strings.HasPrefix(n, "/") || f.Mode()&os.ModeSymlink != 0 {
			return nil, errors.New("chemin ou lien interdit")
		}
		if f.UncompressedSize64 > 8<<30-total {
			return nil, errors.New("archive trop grande")
		}
		total += f.UncompressedSize64
		p := filepath.Join(root, filepath.FromSlash(n))
		rel, er := filepath.Rel(root, p)
		if er != nil || rel == ".." || strings.HasPrefix(rel, ".."+string(os.PathSeparator)) {
			return nil, errors.New("chemin hors archive")
		}
		if f.FileInfo().IsDir() {
			if e = os.MkdirAll(p, 0700); e != nil {
				return nil, e
			}
			continue
		}
		if e = os.MkdirAll(filepath.Dir(p), 0700); e != nil {
			return nil, e
		}
		in, er := f.Open()
		if er != nil {
			return nil, er
		}
		out, er := os.OpenFile(p, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0600)
		if er != nil {
			in.Close()
			return nil, er
		}
		_, er = io.Copy(out, io.LimitReader(in, int64(f.UncompressedSize64)+1))
		in.Close()
		out.Close()
		if er != nil {
			return nil, er
		}
		if strings.EqualFold(filepath.Ext(p), ".exe") {
			exes = append(exes, p)
		}
	}
	return exes, nil
}
