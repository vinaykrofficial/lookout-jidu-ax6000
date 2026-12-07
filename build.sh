#!/bin/sh
# Build dist/lookout-jidu-ax6000.tgz, the bundle that unpacks into /usr/share/lookout on the router.
set -e
cd "$(dirname "$0")"
mkdir -p dist
find router -name '._*' -delete
for f in geo.bin geohints.txt probe.lua; do
  [ -s "router/$f" ] || echo "warning: router/$f is missing; the data map will stay empty (see README.md)" >&2
done
COPYFILE_DISABLE=1 tar czf dist/lookout-jidu-ax6000.tgz -C router --exclude schema.sql --exclude turso.env.example .
ls -l dist/lookout-jidu-ax6000.tgz | awk '{print "dist/lookout-jidu-ax6000.tgz", $5, "bytes"}'
