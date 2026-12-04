package main

import (
	"bytes"
	"context"
	"encoding/json"
	"net/http"
	"os"
	"os/exec"
	"regexp"
	"runtime"
	"sort"
	"strconv"
	"strings"
	"time"
)

var nameRe = regexp.MustCompile(`^[A-Za-z0-9_.@:\-]{1,128}$`)

func registerRoutes(mux *http.ServeMux, s *sampler) {
	mux.HandleFunc("GET /v1/term", handleTerm)
	mux.HandleFunc("GET /v1/info", func(w http.ResponseWriter, r *http.Request) {
		host, _ := os.Hostname()
		writeJSON(w, 200, map[string]any{
			"version": version, "hostname": host, "os": osPretty(), "kernel": run(5, "uname", "-r"),
			"arch": runtime.GOARCH, "cpuModel": cpuModel(), "cores": runtime.NumCPU(),
		})
	})
	mux.HandleFunc("GET /v1/metrics", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, 200, s.latest())
	})
	mux.HandleFunc("GET /v1/history", func(w http.ResponseWriter, r *http.Request) {
		since, _ := strconv.ParseInt(r.URL.Query().Get("since"), 10, 64)
		writeJSON(w, 200, s.since(since))
	})
	mux.HandleFunc("GET /v1/processes", func(w http.ResponseWriter, r *http.Request) {
		out := run(10, "ps", "-eo", "pid,user:20,pcpu,pmem,comm", "--sort=-pcpu", "--no-headers")
		type proc struct {
			PID  int     `json:"pid"`
			User string  `json:"user"`
			CPU  float64 `json:"cpu"`
			Mem  float64 `json:"mem"`
			Name string  `json:"name"`
		}
		ps := []proc{}
		for _, l := range strings.Split(out, "\n") {
			f := strings.Fields(l)
			if len(f) < 5 {
				continue
			}
			pid, _ := strconv.Atoi(f[0])
			c, _ := strconv.ParseFloat(f[2], 64)
			m, _ := strconv.ParseFloat(f[3], 64)
			ps = append(ps, proc{pid, f[1], c, m, strings.Join(f[4:], " ")})
			if len(ps) == 15 {
				break
			}
		}
		writeJSON(w, 200, ps)
	})

	// systemd services
	mux.HandleFunc("GET /v1/services", func(w http.ResponseWriter, r *http.Request) {
		out := run(15, "systemctl", "list-units", "--type=service", "--all", "--plain", "--no-legend", "--no-pager")
		type svc struct {
			Name   string `json:"name"`
			Active string `json:"active"`
			Sub    string `json:"sub"`
			Desc   string `json:"description"`
		}
		list := []svc{}
		for _, l := range strings.Split(out, "\n") {
			f := strings.Fields(l)
			if len(f) < 4 {
				continue
			}
			list = append(list, svc{strings.TrimSuffix(f[0], ".service"), f[2], f[3], strings.Join(f[4:], " ")})
		}
		sort.Slice(list, func(i, j int) bool {
			if (list[i].Active == "active") != (list[j].Active == "active") {
				return list[i].Active == "active"
			}
			return list[i].Name < list[j].Name
		})
		writeJSON(w, 200, list)
	})
	mux.HandleFunc("POST /v1/services/{name}/{action}", func(w http.ResponseWriter, r *http.Request) {
		name, action := r.PathValue("name"), r.PathValue("action")
		if !nameRe.MatchString(name) || !oneOf(action, "start", "stop", "restart") {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		out, err := runErr(60, "systemctl", action, name+".service")
		reply(w, out, err)
	})
	mux.HandleFunc("GET /v1/services/{name}/logs", func(w http.ResponseWriter, r *http.Request) {
		name := r.PathValue("name")
		if !nameRe.MatchString(name) {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		writeJSON(w, 200, map[string]string{"logs": run(15, "journalctl", "-u", name+".service", "-n", lines(r), "--no-pager", "-o", "short-iso")})
	})

	// docker
	mux.HandleFunc("GET /v1/docker", func(w http.ResponseWriter, r *http.Request) {
		if _, err := exec.LookPath("docker"); err != nil {
			writeJSON(w, 200, []any{})
			return
		}
		out := run(20, "docker", "ps", "-a", "--format", "{{json .}}")
		list := []map[string]any{}
		for _, l := range strings.Split(out, "\n") {
			if strings.TrimSpace(l) == "" {
				continue
			}
			var m map[string]any
			if json.Unmarshal([]byte(l), &m) == nil {
				list = append(list, map[string]any{"id": m["ID"], "name": m["Names"], "image": m["Image"], "state": m["State"], "status": m["Status"], "ports": m["Ports"]})
			}
		}
		writeJSON(w, 200, list)
	})
	mux.HandleFunc("POST /v1/docker/{id}/{action}", func(w http.ResponseWriter, r *http.Request) {
		id, action := r.PathValue("id"), r.PathValue("action")
		if !nameRe.MatchString(id) || !oneOf(action, "start", "stop", "restart") {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		out, err := runErr(120, "docker", action, id)
		reply(w, out, err)
	})
	mux.HandleFunc("GET /v1/docker/{id}/logs", func(w http.ResponseWriter, r *http.Request) {
		id := r.PathValue("id")
		if !nameRe.MatchString(id) {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		out, _ := runErr(20, "docker", "logs", "--tail", lines(r), "--timestamps", id)
		writeJSON(w, 200, map[string]string{"logs": out})
	})

	// arbitrary command (root). Used by the in-app console.
	mux.HandleFunc("POST /v1/exec", func(w http.ResponseWriter, r *http.Request) {
		var req struct {
			Cmd     string `json:"cmd"`
			Timeout int    `json:"timeout"`
		}
		if json.NewDecoder(http.MaxBytesReader(w, r.Body, 1<<20)).Decode(&req) != nil || req.Cmd == "" {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		if req.Timeout <= 0 || req.Timeout > 300 {
			req.Timeout = 30
		}
		ctx, cancel := context.WithTimeout(r.Context(), time.Duration(req.Timeout)*time.Second)
		defer cancel()
		cmd := exec.CommandContext(ctx, "/bin/bash", "-lc", req.Cmd)
		var so, se bytes.Buffer
		cmd.Stdout, cmd.Stderr = &limitW{&so}, &limitW{&se}
		err := cmd.Run()
		code := 0
		if err != nil {
			code = -1
			if ee, ok := err.(*exec.ExitError); ok {
				code = ee.ExitCode()
			}
		}
		writeJSON(w, 200, map[string]any{"stdout": so.String(), "stderr": se.String(), "exitCode": code, "timedOut": ctx.Err() == context.DeadlineExceeded})
	})

	// Only reboot is exposed. There is deliberately no power-off endpoint.
	mux.HandleFunc("POST /v1/power/{action}", func(w http.ResponseWriter, r *http.Request) {
		a := r.PathValue("action")
		if a != "reboot" {
			writeJSON(w, 400, map[string]string{"error": "bad request"})
			return
		}
		writeJSON(w, 200, map[string]string{"status": "scheduled"})
		go func() { time.Sleep(2 * time.Second); _ = exec.Command("systemctl", a).Run() }()
	})
}

type limitW struct{ b *bytes.Buffer }

func (l *limitW) Write(p []byte) (int, error) {
	if l.b.Len() < 1<<20 {
		l.b.Write(p)
	}
	return len(p), nil
}

func reply(w http.ResponseWriter, out string, err error) {
	if err != nil {
		writeJSON(w, 500, map[string]string{"error": strings.TrimSpace(out + " " + err.Error())})
		return
	}
	writeJSON(w, 200, map[string]string{"status": "ok"})
}

func lines(r *http.Request) string {
	n, _ := strconv.Atoi(r.URL.Query().Get("lines"))
	if n <= 0 || n > 2000 {
		n = 200
	}
	return strconv.Itoa(n)
}

func oneOf(s string, opts ...string) bool {
	for _, o := range opts {
		if s == o {
			return true
		}
	}
	return false
}

func run(timeout int, name string, args ...string) string {
	out, _ := runErr(timeout, name, args...)
	return strings.TrimSpace(out)
}

func runErr(timeout int, name string, args ...string) (string, error) {
	ctx, cancel := context.WithTimeout(context.Background(), time.Duration(timeout)*time.Second)
	defer cancel()
	b, err := exec.CommandContext(ctx, name, args...).CombinedOutput()
	return string(b), err
}

func osPretty() string {
	raw, _ := os.ReadFile("/etc/os-release")
	for _, l := range strings.Split(string(raw), "\n") {
		if strings.HasPrefix(l, "PRETTY_NAME=") {
			return strings.Trim(strings.TrimPrefix(l, "PRETTY_NAME="), `"`)
		}
	}
	return "Linux"
}

func cpuModel() string {
	raw, _ := os.ReadFile("/proc/cpuinfo")
	for _, l := range strings.Split(string(raw), "\n") {
		if strings.HasPrefix(l, "model name") {
			if i := strings.Index(l, ":"); i > 0 {
				return strings.TrimSpace(l[i+1:])
			}
		}
	}
	return ""
}
