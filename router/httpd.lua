#!/usr/bin/lua
-- lookout web handler for firmware without uhttpd. busybox tcpsvd runs one copy per
-- connection with the socket on stdin/stdout:  tcpsvd <lan ip> 8080 lua httpd.lua
-- Serves www/ as static files and /api/x, /api/setup/*, /api/remote/* through api.lua (in-process).
-- Some vendor firmware ships a patched mini_httpd (vendor routes, referer checks, forced
-- CSP), so lookout doesn't use it. A standalone helper: it talks to the socket with nixio
-- directly (the sys.lua rule covers lookoutd.lua, api.lua and lib/lookout/).
local nixio = require "nixio"
local fs = require "nixio.fs"
local BASE = os.getenv("LOOKOUT_BASE") or os.getenv("ND_BASE") or (debug.getinfo(1, "S").source:match("^@(.*)/httpd%.lua$")) or "."
local RUN = os.getenv("LOOKOUT_RUN") or os.getenv("ND_RUN") or "/tmp/lookout"
local WWW = BASE .. "/www"
package.path = BASE .. "/lib/?.lua;" .. package.path
local EDGE = require "lookout.edge"

local serve_ip
if arg and arg[1] == "--serve" then
  local targets, seen_t = {}, {}
  local default_port = 8080
  local function add_target(host, port_s)
    if not host or host == "" then return end
    local clean = host:gsub("^%[", ""):gsub("%]$", "")
    local p = tonumber(port_s) or default_port
    local v6 = clean:find(":", 1, true) ~= nil
    local key = (v6 and ("[" .. clean .. "]") or clean) .. ":" .. tostring(p)
    if not seen_t[key] then
      seen_t[key] = true
      targets[#targets + 1] = { key = key, host = clean, port = p, v6 = v6 }
    end
  end
  local function parse_spec(spec)
    for tok in tostring(spec or ""):gmatch("[^,%s]+") do
      local h6, p6 = tok:match("^%[([%x:]+)%]:(%d+)$")
      if h6 then default_port = tonumber(p6) or default_port; add_target(h6, p6)
      else
        local h4, p4 = tok:match("^([^:]+):(%d+)$")
        if h4 then default_port = tonumber(p4) or default_port; add_target(h4, p4)
        else add_target(tok, default_port) end
      end
    end
  end
  if #arg == 3 and arg[3] and arg[3]:match("^%d+$") then
    default_port = tonumber(arg[3]) or 8080
    add_target(arg[2], default_port)
  else
    for i = 2, #arg do parse_spec(arg[i]) end
  end
  if #targets == 0 then add_target("192.168.2.1", default_port) end

  local srvs, bound_keys, pending = {}, {}, {}
  local function bind_target(t)
    if bound_keys[t.key] then return true end
    local srv = nixio.socket(t.v6 and "inet6" or "inet", "stream")
    if not srv then return nil, "socket failed" end
    srv:setopt("socket", "reuseaddr", 1)
    if t.v6 then pcall(function() srv:setopt("ipv6", "v6only", 1) end) end
    local ok, _, msg = srv:bind(t.host, t.port)
    if not ok then srv:close(); return nil, msg end
    if not srv:listen(16) then srv:close(); return nil, "listen failed" end
    pcall(function() srv:setblocking(false) end)
    bound_keys[t.key] = true
    srvs[#srvs + 1] = srv
    return true
  end

  local first_err
  for _, t in ipairs(targets) do
    local ok, msg = bind_target(t)
    if not ok then
      pending[#pending + 1] = t
      if not first_err then first_err = t.key .. ": " .. tostring(msg) end
      io.stderr:write("httpd: bind " .. t.key .. " deferred: " .. tostring(msg) .. "\n")
    end
  end
  if #srvs == 0 then
    io.stderr:write("httpd: no listen sockets bound (" .. tostring(first_err) .. ")\n")
    os.exit(1)
  end

  local function tailscale_sync(force_fw)
    if not fs.stat("/sys/class/net/tailscale0") then return end
    local function try_ip(ip, v6)
      local clean = tostring(ip or ""):gsub("%%.*$", "")
      if clean == "" then return end
      if v6 and clean:match("^fe80:") then return end
      local key = (v6 and ("[" .. clean .. "]") or clean) .. ":" .. tostring(default_port)
      if not bound_keys[key] then
        local t = { key = key, host = clean, port = default_port, v6 = v6 }
        if bind_target(t) then
          io.stderr:write("httpd: bound tailscale endpoint " .. key .. "\n")
        end
      end
    end
    try_ip("127.0.0.1", false)
    local ok_if, addrs = pcall(function() return nixio.getifaddrs and nixio.getifaddrs() end)
    if ok_if and type(addrs) == "table" then
      for _, ifa in ipairs(addrs) do
        if ifa.name == "tailscale0" and ifa.addr then
          if ifa.family == "inet" then try_ip(ifa.addr, false)
          elseif ifa.family == "inet6" then try_ip(ifa.addr, true) end
        end
      end
    else
      local f = io.popen("ip -o addr show dev tailscale0 2>/dev/null")
      if f then
        for ln in f:lines() do
          local v4 = ln:match("inet%s+(%d+%.%d+%.%d+%.%d+)/")
          if v4 then try_ip(v4, false) end
          local v6 = ln:match("inet6%s+([%x:]+)/")
          if v6 then try_ip(v6, true) end
        end
        f:close()
      end
    end
    -- Ensure fw4/iptables allows inbound dashboard port from tailscale0 (subnet-routed LAN IP and 100.x Tailscale IP)
    if force_fw then
      local p = tostring(default_port)
      os.execute(
        'if ! uci -q get firewall.lookout_vpn.device 2>/dev/null | grep -qw tailscale0; then ' ..
        'if command -v nft >/dev/null 2>&1 && nft list chain inet fw4 input >/dev/null 2>&1; then ' ..
        'nft list chain inet fw4 input 2>/dev/null | grep -Fq "lookout-ts" || ' ..
        'nft insert rule inet fw4 input iifname "tailscale0" tcp dport ' .. p .. ' counter accept comment "lookout-ts" 2>/dev/null || true; ' ..
        'elif command -v iptables >/dev/null 2>&1; then ' ..
        'iptables -C INPUT -i tailscale0 -p tcp --dport ' .. p .. ' -j ACCEPT 2>/dev/null || ' ..
        'iptables -I INPUT -i tailscale0 -p tcp --dport ' .. p .. ' -j ACCEPT 2>/dev/null || true; ' ..
        'fi; fi'
      )
    end
  end

  os.execute("mkdir -p " .. RUN)
  local pf = io.open(RUN .. "/httpd.pid", "w")
  if pf then pf:write(tostring(nixio.getpid())); pf:close() end
  local children, nchild = {}, 0
  local function reap(flags)
    while true do
      local p = nixio.waitpid(-1, flags)
      if not p or p <= 0 then break end
      if children[p] then children[p] = nil; nchild = nchild - 1 end
      if flags ~= "nohang" then break end
    end
  end
  local last_check, last_fw = 0, os.time()
  tailscale_sync(true)
  local POLLIN = nixio.poll_flags("in")
  local is_child = false
  while true do
    reap("nohang")
    if nchild >= 16 then reap() end
    local now = os.time()
    if now - last_check >= 5 then
      last_check = now
      local still = {}
      for _, t in ipairs(pending) do
        if not bind_target(t) then still[#still + 1] = t end
      end
      pending = still
      local do_fw = (now - last_fw) >= 15
      if do_fw then last_fw = now end
      tailscale_sync(do_fw)
    end
    local pfds = {}
    for i = 1, #srvs do pfds[i] = { fd = srvs[i], events = POLLIN } end
    local ready = nixio.poll(pfds, #pending > 0 and 2000 or 5000)
    if ready and ready > 0 then
      for i = 1, #pfds do
        if pfds[i].revents and pfds[i].revents ~= 0 then
          local srv = srvs[i]
          while nchild < 16 do
            local cli, rip = srv:accept()
            if not cli then break end
            local pid = nixio.fork()
            if pid == 0 then
              for j = 1, #srvs do srvs[j]:close() end
              serve_ip = rip and rip:gsub("^::[fF][fF][fF][fF]:", "") or rip
              is_child = true
              pcall(function() cli:setblocking(true) end)
              nixio.dup(cli, nixio.stdin)
              nixio.dup(cli, nixio.stdout)
              if cli:fileno() > 2 then cli:close() end
              break
            elseif pid and pid > 0 then
              children[pid] = true; nchild = nchild + 1
            end
            cli:close()
          end
          if is_child then break end
        end
      end
    end
    if is_child then break end
  end
end

-- The request is read from the socket with limits, so a slow or endless client cannot hold this
-- process (root on vendor firmware) for long: HEAD_S for the request line and headers together,
-- MAX_LINE bytes per line, MAX_HEADERS lines, and BODY_S of silence while a body is read.
local HEAD_S = tonumber(os.getenv("LOOKOUT_HTTPD_HEAD_S") or "") or 10
local KEEP_S = tonumber(os.getenv("LOOKOUT_HTTPD_KEEP_S") or "") or 15
local BODY_S = 10
local MAX_LINE, MAX_HEADERS, MAX_REQS = 8192, 60, 64
local IN, buf = nixio.stdin, ""
local function clock() local s, us = nixio.gettimeofday(); return s + us / 1e6 end

-- more bytes within ms; nil and "late" when none came in that time, nil when the client is gone
local function fill(ms)
  if ms <= 0 then return nil, "late" end
  -- rounded up: a poll that ends a fraction of a millisecond before the deadline looked like a
  -- client that had left, and the answer was no 408 at all
  local r = nixio.poll({ { fd = IN, events = nixio.poll_flags("in") } }, math.ceil(ms))
  if r == false or r == 0 then return nil, "late" end
  if not r then return nil end
  local d = IN:read(4096)
  if not d or d == "" then return nil end
  buf = buf .. d
  return true
end

-- one line of the head without its line end; nil and 408 | 414 | 431 | "gone"
local function line(deadline, too_long)
  while true do
    local i = buf:find("\n", 1, true)
    if i then
      if i - 1 > MAX_LINE then return nil, too_long end
      local l = buf:sub(1, i - 1):gsub("\r$", ""); buf = buf:sub(i + 1)
      return l
    end
    if #buf > MAX_LINE then return nil, too_long end
    local left = (deadline - clock()) * 1000
    if left <= 0 then return nil, "408" end
    local ok, why = fill(left)
    if not ok then return nil, (why == "late" or clock() >= deadline) and "408" or "gone" end
  end
end

local function body_read(n)
  while #buf < n do if not fill(BODY_S * 1000) then break end end
  local d = buf:sub(1, n); buf = buf:sub(n + 1)
  return d
end

-- every answer carries edge.HEADERS (the API's answers already hold them: one copy each)
local function send(ver, keep, code, hdrs, body, cookies, head_only)
  local all = {}
  for k, v in pairs(EDGE.HEADERS) do all[k] = v end
  for k, v in pairs(hdrs) do all[k] = v end
  local nobody = code:match("^204") or code:match("^304")
  local h = { "HTTP/" .. ver .. " " .. code }
  if not nobody then h[#h + 1] = "Content-Length: " .. #body end
  if keep then
    h[#h + 1] = "Connection: keep-alive"
    h[#h + 1] = "Keep-Alive: timeout=" .. KEEP_S .. ", max=" .. MAX_REQS
  else
    h[#h + 1] = "Connection: close"
  end
  for k, v in pairs(all) do h[#h + 1] = k .. ": " .. v end
  for _, c in ipairs(cookies or {}) do h[#h + 1] = "Set-Cookie: " .. c end
  io.write(table.concat(h, "\r\n"), "\r\n\r\n", (nobody or head_only) and "" or body); io.flush()
end

-- client IPv4 address: this busybox tcpsvd sets no env, so find our socket's inode in /proc/net/tcp
local peer_cached, peer_checked = nil, false
local function peer()
  if peer_checked then return peer_cached end
  peer_checked = true
  local l = fs.readlink("/proc/self/fd/0") or ""; local ino = l:match("^socket:%[(%d+)%]"); if not ino then return nil end
  local f = io.open("/proc/net/tcp"); if not f then return nil end
  for ln in f:lines() do
    local rem, i = ln:match("^%s*%d+:%s+%x+:%x+%s+(%x+):%x+%s+%x+%s+%S+%s+%S+%s+%S+%s+%S+%s+%S+%s+(%d+)")
    if i == ino and rem then f:close()
      local a, b, c, d = rem:match("(%x%x)(%x%x)(%x%x)(%x%x)")  -- little-endian
      peer_cached = tonumber(d, 16) .. "." .. tonumber(c, 16) .. "." .. tonumber(b, 16) .. "." .. tonumber(a, 16)
      return peer_cached
    end
  end
  f:close()
end

local TYPES = { html = "text/html; charset=utf-8", js = "text/javascript; charset=utf-8", css = "text/css; charset=utf-8",
                svg = "image/svg+xml", png = "image/png", ico = "image/x-icon", json = "application/json", woff2 = "font/woff2" }
local GZ_EXT = { html = true, js = true, css = true, svg = true, json = true }
local WANTS_ADDR = { state = true, wifi = true, hello = true, feed = true }
local REFUSE = { ["408"] = "408 Request Timeout", ["414"] = "414 URI Too Long", ["431"] = "431 Request Header Fields Too Large" }

local api_handle, api_conf_mt
local function get_api()
  local st = fs.stat(BASE .. "/lookout.conf")
  local mt = st and st.mtime or 0
  if api_handle and api_conf_mt == mt then return true, api_handle end
  local ok, h = pcall(function() return assert(loadfile(BASE .. "/api.lua"))("module") end)
  if ok and type(h) == "function" then api_handle, api_conf_mt = h, mt; return true, h end
  return false
end

local function maybe_gzip(body, ext, hdr, out_hdrs)
  if not GZ_EXT[ext] or #body < EDGE.GZIP_MIN then return body end
  if not (hdr["accept-encoding"] or ""):lower():find("gzip", 1, true) then return body end
  local ok, sys = pcall(require, "lookout.sys")
  local gz = ok and sys.gzip and sys.gzip(body) or nil
  if gz then
    out_hdrs["Content-Encoding"] = "gzip"
    out_hdrs["Vary"] = "Accept-Encoding"
    return gz
  end
  return body
end

local reqn = 0
while reqn < MAX_REQS do
  reqn = reqn + 1
  if reqn > 1 then
    -- wait for next pipelined/keep-alive request; idle timeout closes cleanly without a 408
    if #buf == 0 then
      local ok = fill(KEEP_S * 1000)
      if not ok then break end
    end
  end
  local deadline = clock() + HEAD_S
  local first, why = line(deadline, "414")
  if not first then
    if reqn == 1 and REFUSE[why] then send("1.0", false, REFUSE[why], { ["Content-Type"] = "text/plain" }, "") end
    break
  end
  local method, target, ver = first:match("^(%u+) (%S+) HTTP/(%d%.%d)$")
  if not method then send("1.0", false, "400 Bad Request", { ["Content-Type"] = "text/plain" }, "bad request"); break end
  local hdr, n = {}, 0
  local bad_hdr
  while true do
    local l, w = line(deadline, "431")
    if not l then bad_hdr = w; break end
    if l == "" then break end
    n = n + 1; if n > MAX_HEADERS then bad_hdr = "431"; break end
    local k, v = l:match("^([^:]+):%s*(.-)$")
    if k then hdr[k:lower()] = v end
  end
  if bad_hdr then
    if REFUSE[bad_hdr] then send(ver, false, REFUSE[bad_hdr], { ["Content-Type"] = "text/plain" }, "") end
    break
  end
  local conn = (hdr.connection or ""):lower()
  local keep = ver == "1.1" and not conn:find("close", 1, true) and reqn < MAX_REQS
  local path, query = target:match("^([^?]*)%??(.*)$")

  -- API
  -- /api/x, the setup wizard's /api/setup/<name> and guided remote access's /api/remote/<name>:
  -- api.lua loaded as a module answers the request (lib/lookout/edge.lua builds it from the same
  -- variables uhttpd gives a CGI program: SCRIPT_NAME and PATH_INFO)
  local setup_call = path:match("^/api/setup(/[%w_]+)/?$")
  local rname = path:match("^/api/remote/([%w_]+)$")
  -- The caller's address is looked up (a walk of /proc/net/tcp) only for the ops that use it:
  -- the dashboard's own (state, wifi) and hello (answered only to a caller on the LAN). The op is
  -- the query's op= value exactly, as api.lua reads it: "op=hello&x=op=state" is hello.
  local api_op = (("&" .. query):match("&op=([^&]*)"))
  if path == "/api/x" or setup_call or rname then
    local clen = tonumber(hdr["content-length"] or "0") or 0
    if method == "POST" and (clen > EDGE.MAX_BODY or hdr["transfer-encoding"]) then keep = false end
    local env = { SCRIPT_NAME = setup_call and "/api/setup" or rname and "/api/remote" or "/api/x", PATH_INFO = setup_call or (rname and ("/" .. rname)) or nil,
                  REMOTE_ADDR = serve_ip or os.getenv("TCPREMOTEIP") or (path == "/api/x" and (WANTS_ADDR[api_op] or query == "")) and peer() or nil, QUERY_STRING = query, HTTP_COOKIE = hdr.cookie, REQUEST_METHOD = method, CONTENT_LENGTH = hdr["content-length"],
                  HTTP_X_LOOKOUT = hdr["x-lookout"], HTTP_AUTHORIZATION = hdr.authorization, HTTP_X_FORWARDED_PROTO = hdr["x-forwarded-proto"], CONTENT_TYPE = hdr["content-type"], HTTP_ORIGIN = hdr.origin,
                  HTTP_HOST = hdr.host, HTTP_ACCEPT_ENCODING = hdr["accept-encoding"], HTTP_IF_NONE_MATCH = hdr["if-none-match"] }
    local okl, handle = get_api()
    if not okl then send(ver, false, "500 Internal Server Error", { ["Content-Type"] = "application/json" }, '{"error":"server"}'); break end
    local req = EDGE.request(function(k) return env[k] end, body_read)
    local okc, res = pcall(handle, req)
    if not okc or type(res) ~= "table" then send(ver, false, "500 Internal Server Error", { ["Content-Type"] = "application/json" }, '{"error":"server"}'); break end
    local status, hs, cookies, rbody = EDGE.parts(res, req)
    send(ver, keep, status, hs, rbody, cookies, method == "HEAD")
  elseif method ~= "GET" and method ~= "HEAD" then
    send(ver, false, "405 Method Not Allowed", { Allow = "GET, HEAD" }, "")
    break
  else
    -- static files
    if path == "/" then path = "/index.html" end
    path = path:gsub("%%(%x%x)", function(h) return string.char(tonumber(h, 16)) end)
    if path:find("..", 1, true) or not path:match("^/[%w%-%._/]+$") then
      send(ver, keep, "404 Not Found", { ["Content-Type"] = "text/plain" }, "not found", nil, method == "HEAD")
    else
      local st = fs.stat(WWW .. path)
      -- a page address (/devices, /settings: router/www/app.js SLUG) is the dashboard, which reads the page
      -- from the address; like uhttpd's -E /index.html (packaging/values.conf), but only for names without a dot
      if (not st or st.type ~= "reg") and not path:find(".", 1, true) then path = "/index.html"; st = fs.stat(WWW .. path) end
      if not st or st.type ~= "reg" then
        send(ver, keep, "404 Not Found", { ["Content-Type"] = "text/plain" }, "not found", nil, method == "HEAD")
      else
        local ext = path:match("%.(%w+)$") or ""
        local lm = os.date("!%a, %d %b %Y %H:%M:%S GMT", st.mtime)
        local etag = '"' .. st.mtime .. '-' .. st.size .. '"'
        local h = { ["Content-Type"] = TYPES[ext] or "application/octet-stream", ["Last-Modified"] = lm, ["ETag"] = etag, ["Cache-Control"] = "no-cache" }
        -- Caches in between (Cloudflare's Browser Cache TTL) can override "no-cache" and keep old scripts for
        -- hours. So a page is never cached, and it asks for each script and stylesheet by a version
        -- (its file time): a changed file gets a new address, and a versioned address never changes.
        -- Every *.html, like packaging/stage.sh at build time; its content versions are replaced here.
        if path:match("%.html$") then
          local f = io.open(WWW .. path, "rb"); local rbody = f:read("*a"); f:close()
          rbody = rbody:gsub('(src="([%w%-_]+%.js)[^"]*")', function(all, file) local t = fs.stat(WWW .. "/" .. file); return t and ('src="' .. file .. "?v=" .. t.mtime .. '"') or all end)
          rbody = rbody:gsub('(href="([%w%-_]+%.css)[^"]*")', function(all, file) local t = fs.stat(WWW .. "/" .. file); return t and ('href="' .. file .. "?v=" .. t.mtime .. '"') or all end)
          h["Last-Modified"] = nil; h["ETag"] = nil; h["Cache-Control"] = "no-store"
          rbody = maybe_gzip(rbody, ext, hdr, h)
          send(ver, keep, "200 OK", h, rbody, nil, method == "HEAD")
        else
          if query == "v=" .. st.mtime then h["Cache-Control"] = "public, max-age=31536000, immutable" end
          local inm = hdr["if-none-match"]
          if hdr["if-modified-since"] == lm or (inm and inm:gsub("^%s*W/", ""):gsub("^%s*(.-)%s*$", "%1") == etag) then
            send(ver, keep, "304 Not Modified", h, "")
          else
            local f = io.open(WWW .. path, "rb"); local rbody = f:read("*a"); f:close()
            rbody = maybe_gzip(rbody, ext, hdr, h)
            send(ver, keep, "200 OK", h, rbody, nil, method == "HEAD")
          end
        end
      end
    end
  end
  if not keep then break end
end
