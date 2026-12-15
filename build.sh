#!/bin/sh
# Build dist/lookout-jidu-ax6000.tgz and dist/lookout-jidu_<version>_all.ipk for OpenWrt routers.
set -e
cd "$(dirname "$0")"
mkdir -p dist
find router -name '._*' -delete
for f in geo.bin geohints.txt probe.lua; do
  [ -s "router/$f" ] || echo "warning: router/$f is missing; the data map will stay empty (see README.md)" >&2
done
[ -f packaging/VERSION ] && cp packaging/VERSION router/VERSION || true
COPYFILE_DISABLE=1 tar czf dist/lookout-jidu-ax6000.tgz -C router --exclude schema.sql --exclude turso.env.example .
rm -f router/VERSION
ls -l dist/lookout-jidu-ax6000.tgz | awk '{print "dist/lookout-jidu-ax6000.tgz", $5, "bytes"}'
if command -v python3 >/dev/null 2>&1 && [ -f scripts/build-ipk.py ]; then
  python3 scripts/build-ipk.py "$@"
fi
