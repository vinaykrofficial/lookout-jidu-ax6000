#!/bin/sh
# Push queued batches (/tmp/lookout/q/*.json, oldest first) to Turso over HTTPS.
# Prefers curl when available, falling back to openssl s_client. One run at a time.
B=${ND_BASE:-/usr/share/lookout}; D=${ND_DATA:-/etc/lookout/data}; R=${ND_RUN:-/tmp/lookout}
Q=$R/q; L=$R/send.lock
[ -f $D/turso.env ] || exit 0
. $D/turso.env
if [ -f $L ] && kill -0 "$(cat $L)" 2>/dev/null; then exit 0; fi
echo $$ > $L
H=${TURSO_URL#https://}
mkdir -p $Q/bad
for f in $(ls $Q/*.json 2>/dev/null); do
  if command -v curl >/dev/null 2>&1; then
    R_OUT=$(curl -sS -i --connect-timeout 15 -m 60 -X POST "https://$H/v2/pipeline" \
      -H "Authorization: Bearer $TURSO_TOKEN" \
      -H "Content-Type: application/json" \
      --data-binary "@$f" 2>/dev/null | head -c 65536)
  else
    N=$(wc -c < "$f")
    R_OUT=$( { printf 'POST /v2/pipeline HTTP/1.1\r\nHost: %s\r\nAuthorization: Bearer %s\r\nContent-Type: application/json\r\nContent-Length: %d\r\nConnection: close\r\n\r\n' "$H" "$TURSO_TOKEN" "$N"; cat "$f"; } |
         openssl s_client -quiet -connect "$H:443" -servername "$H" -CAfile /etc/ssl/certs/ca-certificates.crt -verify_return_error 2>/dev/null | head -c 65536)
  fi
  case "$R_OUT" in
    "HTTP/"*" 200"*)
      if echo "$R_OUT" | grep -q '"type":"error"'; then mv "$f" $Q/bad/; ls -t $Q/bad/* 2>/dev/null | tail -n +6 | xargs rm -f 2>/dev/null
        logger -t lookout "turso rejected a batch: $(echo "$R_OUT" | grep -o '"message":"[^"]*"' | head -1)"
      else rm -f "$f" $R/sent.err; date +%s > $R/sent.ok; fi ;;
    *) echo "$(date +%s) $(echo "$R_OUT" | head -1)" > $R/sent.err; break ;;
  esac
done
rm -f $L
