// MultiMonitor agent: a tiny read/control API for a single server.
// It binds ONLY to the address given in its config (the WireGuard IP)
// and requires a bearer token on every request.
package main

import (
	"crypto/subtle"
	"encoding/json"
	"flag"
	"log"
	"net/http"
	"os"
	"strings"
)

const version = "0.1.0"

type config struct {
	Listen string `json:"listen"` // e.g. "10.0.0.8:7788"
	Token  string `json:"token"`
}

func main() {
	cfgPath := flag.String("config", "/etc/multimonitor/agent.json", "path to config file")
	showVersion := flag.Bool("version", false, "print version and exit")
	flag.Parse()
	if *showVersion {
		println(version)
		return
	}
	raw, err := os.ReadFile(*cfgPath)
	if err != nil {
		log.Fatalf("read config: %v", err)
	}
	var cfg config
	if err := json.Unmarshal(raw, &cfg); err != nil {
		log.Fatalf("parse config: %v", err)
	}
	if cfg.Token == "" || len(cfg.Token) < 24 {
		log.Fatal("config: token must be at least 24 characters")
	}
	if cfg.Listen == "" || strings.HasPrefix(cfg.Listen, "0.0.0.0") || strings.HasPrefix(cfg.Listen, ":") {
		log.Fatal("config: listen must be a specific address (the WireGuard IP), never a wildcard")
	}

	s := newSampler()
	go s.run()

	mux := http.NewServeMux()
	registerRoutes(mux, s)
	h := authMiddleware(cfg.Token, mux)

	srv := &http.Server{Addr: cfg.Listen, Handler: h}
	log.Printf("multimonitor-agent %s listening on %s", version, cfg.Listen)
	log.Fatal(srv.ListenAndServe())
}

func authMiddleware(token string, next http.Handler) http.Handler {
	want := []byte(token)
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		got := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
		if subtle.ConstantTimeCompare([]byte(got), want) != 1 {
			http.Error(w, `{"error":"unauthorized"}`, http.StatusUnauthorized)
			return
		}
		next.ServeHTTP(w, r)
	})
}

func writeJSON(w http.ResponseWriter, code int, v any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(code)
	_ = json.NewEncoder(w).Encode(v)
}
