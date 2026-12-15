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

bar() {
  _p=$1
  _msg=$2
  _w=24
  _f=$((_p * _w / 100))
  _e=$((_w - _f))
  _fill=""
  _empty=""
  _i=0
  while [ "$_i" -lt "$_f" ]; do _fill="${_fill}#"; _i=$((_i + 1)); done
  _i=0
  while [ "$_i" -lt "$_e" ]; do _empty="${_empty}-"; _i=$((_i + 1)); done
  printf '[%s%s] %3d%%  %s\n' "$_fill" "$_empty" "$_p" "$_msg"
}

url_ok() {
  _u=$1
  if command -v curl >/dev/null 2>&1; then
    curl -fsSLI --connect-timeout 8 "$_u" >/dev/null 2>&1 && return 0
  elif command -v uclient-fetch >/dev/null 2>&1; then
    uclient-fetch -q -T 8 --spider "$_u" >/dev/null 2>&1 && return 0
  elif command -v wget >/dev/null 2>&1; then
    wget -q -T 8 --spider "$_u" >/dev/null 2>&1 && return 0
  fi
  return 1
}

fetch() {
  _url=$1
  _out=$2
  if command -v curl >/dev/null 2>&1; then
    if [ -t 2 ]; then
      curl -fL -# --connect-timeout 20 -o "$_out" "$_url" && [ -s "$_out" ] && return 0
    else
      curl -fsSL --connect-timeout 20 -o "$_out" "$_url" && [ -s "$_out" ] && return 0
    fi
  fi
  if command -v uclient-fetch >/dev/null 2>&1; then
    if [ -t 2 ]; then
      uclient-fetch -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
    else
      uclient-fetch -q -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
    fi
  fi
  if command -v wget >/dev/null 2>&1; then
    if [ -t 2 ]; then
      wget -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
    else
      wget -q -T 30 -O "$_out" "$_url" && [ -s "$_out" ] && return 0
    fi
  fi
  return 1
}

cleanup() { rm -rf "$TMP"; }
trap cleanup EXIT

mkdir -p "$TMP" "$DEST"

REL_URL="https://github.com/${REPO}/releases/latest/download/lookout-jidu-ax6000.tgz"
SRC_URL="https://github.com/${REPO}/archive/refs/heads/${BRANCH}.tar.gz"

bar 5 "Downloading lookout for Jidu AX6000..."
if [ "$BRANCH" = "main" ] && url_ok "$REL_URL" && fetch "$REL_URL" "$TMP/pkg.tgz"; then
  bar 30 "Extracting package archive..."
  tar xzf "$TMP/pkg.tgz" -C "$DEST"
elif fetch "$SRC_URL" "$TMP/src.tgz"; then
  bar 30 "Extracting source archive..."
  tar xzf "$TMP/src.tgz" -C "$TMP"
  ROUTER_DIR=$(find "$TMP" -maxdepth 2 -type d -name router | head -n 1)
  [ -n "$ROUTER_DIR" ] || { echo "ERROR: router/ directory not found in archive" >&2; exit 1; }
  cp -a "$ROUTER_DIR"/. "$DEST"/
  [ -f "$ROUTER_DIR/../packaging/VERSION" ] && cp "$ROUTER_DIR/../packaging/VERSION" "$DEST/VERSION" || true
  rm -f "$DEST/schema.sql" "$DEST/turso.env.example"
else
  echo "ERROR: failed to download lookout from GitHub (need curl, uclient-fetch, or wget)" >&2
  exit 1
fi

bar 40 "Running OpenWrt installer..."
chmod 755 "$DEST/install.sh"
LOOKOUT_STAGE=1 exec "$DEST/install.sh"
