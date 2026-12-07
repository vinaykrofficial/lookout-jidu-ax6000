#!/bin/sh
# One-line installer for lookout on Jidu AX6000 (Model 6411) / OpenWrt.
# Usage on the router:
#   curl -fsSL https://raw.githubusercontent.com/vinaykrofficial/lookout-jidu-ax6000/main/install.sh | sh
set -eu

REPO="vinaykrofficial/lookout-jidu-ax6000"
BRANCH="${LOOKOUT_BRANCH:-main}"
DEST="/usr/share/lookout"
TMP="/tmp/lookout-install.$$"

[ "$(id -u)" = 0 ] || { echo "ERROR: run as root on the router (ssh root@192.168.2.1)" >&2; exit 1; }

fetch() {
  _url=$1
  _out=$2
  if command -v curl >/dev/null 2>&1; then
    curl -fsSL --connect-timeout 20 -o "$_out" "$_url" && [ -s "$_out" ] && return 0
  fi
  if command -v uclient-fetch >/dev/null 2>&1; then
    uclient-fetch -q -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
  fi
  if command -v wget >/dev/null 2>&1; then
    wget -q -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
  fi
  return 1
}

cleanup() { rm -rf "$TMP"; }
trap cleanup EXIT

mkdir -p "$TMP" "$DEST"

REL_URL="https://github.com/${REPO}/releases/latest/download/lookout-jidu-ax6000.tgz"
SRC_URL="https://github.com/${REPO}/archive/refs/heads/${BRANCH}.tar.gz"

echo "lookout: downloading for Jidu AX6000..."
if fetch "$REL_URL" "$TMP/pkg.tgz" 2>/dev/null; then
  tar xzf "$TMP/pkg.tgz" -C "$DEST"
elif fetch "$SRC_URL" "$TMP/src.tgz"; then
  tar xzf "$TMP/src.tgz" -C "$TMP"
  ROUTER_DIR=$(find "$TMP" -maxdepth 2 -type d -name router | head -n 1)
  [ -n "$ROUTER_DIR" ] || { echo "ERROR: router/ directory not found in archive" >&2; exit 1; }
  cp -a "$ROUTER_DIR"/. "$DEST"/
  rm -f "$DEST/schema.sql" "$DEST/turso.env.example"
else
  echo "ERROR: failed to download lookout from GitHub (need curl, uclient-fetch, or wget)" >&2
  exit 1
fi

chmod 755 "$DEST/install.sh"
exec "$DEST/install.sh"
