# MultiMonitor

Monitor and control several servers from one app, entirely over a private WireGuard network.

- **Client app** (Kotlin Multiplatform + Compose): Android 8+, Linux (Arch, Debian, Ubuntu), Windows 10/11. macOS is planned.
- **Agent** (Go, single static binary): runs on each server as a systemd service, listens **only** on the server's WireGuard IP and requires a bearer token.
- **UI**: Liquid Glass rendering via [Kyant0/AndroidLiquidGlass](https://github.com/Kyant0/AndroidLiquidGlass) with a classic Material look available in Settings. Android below 13 automatically uses the classic look.

## Features

Live CPU, memory, disk, network, load, temperature and uptime with 24 h history held by the agent; top processes; systemd services (logs, start/stop/restart); Docker containers (logs, start/stop/restart); a full interactive root terminal (PTY over WebSocket, 256-color/truecolor, vim/htop/tmux, scrollback, extra-keys bar for touch screens); reboot (confirmed with a random 2-digit code; there is no power-off); in-app alerts and notifications while the app is running (CPU, RAM, disk thresholds and server down).

## Security model

The agent runs as root and can execute arbitrary commands. Protect it accordingly:

- It refuses to bind to a wildcard address; it must be given a WireGuard IP.
- Every request needs `Authorization: Bearer <token>` (constant-time comparison, 24+ chars).
- Open its port only on the WireGuard interface in your firewall (for example `ufw allow in on wg0 to any port 7788 proto tcp`).
- Traffic is plain HTTP inside the WireGuard tunnel, which provides encryption and peer authentication.

## Install the agent

```sh
cd agent && CGO_ENABLED=0 go build -trimpath -ldflags "-s -w" -o multimonitor-agent .
sudo ./deploy/install.sh ./multimonitor-agent <wireguard-ip>   # prints the generated token
```

## Configure the app

Settings → Add server: name, WireGuard IP, port (default 7788), token. Bring the WireGuard tunnel up with your system WireGuard client first. On first run the app also reads an optional `servers.json` (`[{"id","name","host","port","token"}]`) from its config directory (`~/.config/multimonitor/` on Linux, `Android/data/com.linuxkernel44.multimonitor/files/` on Android).

## Build

```sh
./gradlew :androidApp:assembleRelease      # needs keystore.properties (git-ignored) for signing
./gradlew :desktopApp:run                  # run on desktop
./gradlew :desktopApp:packageReleaseDeb    # .deb (Msi on Windows, Dmg on macOS)
WINJDK=/path/to/windows-jdk-21 packaging/windows/build-windows.sh   # Windows bundle from Linux (portable ZIP, plus setup .exe if makensis is installed)
```

Releases are built and signed locally and published on the GitHub Releases page; there is no CI.

## License

MIT
