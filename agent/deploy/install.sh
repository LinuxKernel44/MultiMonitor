#!/usr/bin/env bash
# Usage: sudo ./install.sh <agent-binary> <wireguard-ip> [token]
# Installs the agent as a systemd service bound to <wireguard-ip>:7788.
set -euo pipefail
BIN=${1:?binary path}; IP=${2:?wireguard ip}; TOKEN=${3:-$(head -c 32 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 40)}
install -m 755 "$BIN" /usr/local/bin/multimonitor-agent
install -d -m 700 /etc/multimonitor
printf '{"listen":"%s:7788","token":"%s"}\n' "$IP" "$TOKEN" > /etc/multimonitor/agent.json
chmod 600 /etc/multimonitor/agent.json
install -m 644 "$(dirname "$0")/multimonitor-agent.service" /etc/systemd/system/multimonitor-agent.service
systemctl daemon-reload
systemctl enable --now multimonitor-agent
echo "TOKEN=$TOKEN"
