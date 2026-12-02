package main

import (
	"context"
	"encoding/json"
	"io"
	"net/http"
	"os"
	"os/exec"
	"time"

	"github.com/coder/websocket"
	"github.com/creack/pty"
)

// handleTerm upgrades to a WebSocket and bridges it to a root PTY shell.
// Binary frames carry raw terminal bytes in both directions; a text frame
// {"cols":N,"rows":N} resizes the terminal.
func handleTerm(w http.ResponseWriter, r *http.Request) {
	c, err := websocket.Accept(w, r, &websocket.AcceptOptions{InsecureSkipVerify: true}) // auth is the bearer token
	if err != nil {
		return
	}
	defer c.CloseNow()
	c.SetReadLimit(1 << 20)

	shell := os.Getenv("SHELL")
	if _, err := os.Stat(shell); shell == "" || err != nil {
		shell = "/bin/bash"
	}
	cmd := exec.Command(shell, "-l")
	home := "/root"
	if os.Geteuid() != 0 {
		home, _ = os.UserHomeDir()
	}
	cmd.Dir = home
	cmd.Env = append(os.Environ(), "TERM=xterm-256color", "HOME="+home, "LANG=C.UTF-8")
	ptmx, err := pty.StartWithSize(cmd, &pty.Winsize{Cols: 80, Rows: 24})
	if err != nil {
		_ = c.Close(websocket.StatusInternalError, "pty failed")
		return
	}
	ctx, cancel := context.WithCancel(r.Context())
	defer cancel()
	defer func() { _ = ptmx.Close(); _ = cmd.Process.Kill(); _ = cmd.Wait() }()

	go func() { // pty -> websocket
		buf := make([]byte, 32*1024)
		for {
			n, err := ptmx.Read(buf)
			if n > 0 {
				wctx, wc := context.WithTimeout(ctx, 10*time.Second)
				werr := c.Write(wctx, websocket.MessageBinary, buf[:n])
				wc()
				if werr != nil {
					cancel()
					return
				}
			}
			if err != nil {
				_ = c.Close(websocket.StatusNormalClosure, "shell exited")
				cancel()
				return
			}
		}
	}()

	for { // websocket -> pty
		typ, data, err := c.Read(ctx)
		if err != nil {
			return
		}
		if typ == websocket.MessageText {
			var sz struct{ Cols, Rows uint16 }
			if json.Unmarshal(data, &sz) == nil && sz.Cols > 0 && sz.Rows > 0 {
				_ = pty.Setsize(ptmx, &pty.Winsize{Cols: sz.Cols, Rows: sz.Rows})
			}
			continue
		}
		if _, err := io.WriteString(ptmx, string(data)); err != nil {
			return
		}
	}
}
