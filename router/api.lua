#!/usr/bin/lua
-- netdash API (run by httpd.lua with CGI-style env). Every call needs the access key in the
-- nd_key cookie. Ops: state, day, ins, wifi, wifi_save, wifi_del, pcap, rename, block, unblock, capture,
-- adblock, adblock_update, adblock_allow.
local jsonc = require "luci.jsonc"
local BASE = os.getenv("ND_BASE") or "/usr/share/lookout"
local DATA = os.getenv("ND_DATA") or "/etc/lookout/data"
local RUN = os.getenv("ND_RUN") or "/tmp/lookout"

local function readf(p) local f = io.open(p, "r"); if not f then return nil end; local d = f:read("*a"); f:close(); return d end
local function writef(p, d) local t = p .. ".tmp"; local f = io.open(t, "w"); if not f then return false end; f:write(d); f:close(); os.rename(t, p); return true end
local function sh(c) local f = io.popen(c .. " 2>/dev/null"); if not f then return "" end; local d = f:read("*a") or ""; f:close(); return d end
local function loadjson(p) local ok, v = pcall(jsonc.parse, readf(p) or ""); return (ok and type(v) == "table") and v or {} end
local function ap_ifaces()
  local list, cur = {}, nil
  for line in sh("iw dev"):gmatch("[^\n]+") do
    local ifn = line:match("^%s*Interface%s+(%S+)")
    if ifn then cur = ifn
    elseif cur and line:match("^%s*type%s+AP") then list[#list + 1] = cur; cur = nil end
  end
  if #list == 0 then return { "phy0-ap0", "phy1-ap0", "wlan0", "wlan1" } end
  return list
end
local function lan_info()
  local dev, ip, mask = os.getenv("ND_LAN_IF"), os.getenv("ND_LAN_IP"), 24
  local ok, st = pcall(jsonc.parse, sh("ubus call network.interface.lan status"))
  if ok and type(st) == "table" then
    if not dev or dev == "" then dev = st.l3_device or st.device end
    local a = type(st["ipv4-address"]) == "table" and st["ipv4-address"][1]
    if type(a) == "table" then
      if not ip or ip == "" then ip = a.address end
      mask = tonumber(a.mask) or 24
    end
  end
  if not dev or dev == "" then dev = sh("uci -q get network.lan.device"):gsub("%s+", "") end
  if not ip or ip == "" then ip = sh("uci -q get network.lan.ipaddr"):gsub("%s+", "") end
  return { dev = (dev ~= "" and dev) or "br-lan", ip = (ip ~= "" and ip) or "192.168.2.1", mask = mask }
end
local function ip4_num(s)
  local a, b, c, d = tostring(s or ""):match("^(%d+)%.(%d+)%.(%d+)%.(%d+)$")
  a, b, c, d = tonumber(a), tonumber(b), tonumber(c), tonumber(d)
  if not (a and b and c and d) or a > 255 or b > 255 or c > 255 or d > 255 then return nil end
  return ((a * 256 + b) * 256 + c) * 256 + d
end
local function in_lan(ip, lan_ip, mask)
  local v, n = ip4_num(ip), ip4_num(lan_ip)
  if not v or not n then return false end
  local m = tonumber(mask) or 24
  if m <= 0 then return true end
  if m >= 32 then return v == n end
  local div = 2 ^ (32 - m)
  return math.floor(v / div) == math.floor(n / div)
end
local function out(code, obj, ctype)
  io.write("Status: " .. code .. "\r\nContent-Type: " .. (ctype or "application/json") .. "\r\nCache-Control: no-store\r\n\r\n")
  io.write(type(obj) == "string" and obj or jsonc.stringify(obj))
end
local function q(name)
  local qs = os.getenv("QUERY_STRING") or ""
  local v = qs:match("[?&]?" .. name .. "=([^&]*)")
  return v and v:gsub("%%(%x%x)", function(h) return string.char(tonumber(h, 16)) end):gsub("+", " ")
end
local function validmac(m) return m and m:match("^%x%x:%x%x:%x%x:%x%x:%x%x:%x%x$") and m:lower() end

-- auth
local key = (readf(DATA .. "/key") or ""):gsub("%s", "")
local ck = (os.getenv("HTTP_COOKIE") or ""):match("nd_key=([^;%s]+)")
ck = ck and ck:gsub("%%(%x%x)", function(h) return string.char(tonumber(h, 16)) end)
if key == "" or ck ~= key then return out("401 Unauthorized", { error = "key" }) end

local op = q("op") or "state"
local method = os.getenv("REQUEST_METHOD") or "GET"
local body = {}
if method == "POST" then
  local n = tonumber(os.getenv("CONTENT_LENGTH") or "0") or 0
  if n > 0 and n < 4096 then local ok, v = pcall(jsonc.parse, io.read(n)); if ok and type(v) == "table" then body = v end end
end

if op == "state" then
  -- mark that someone is watching; the collector speeds up from 10 s to 2 s cycles and
  -- writes fresh state within about a second, so wait briefly instead of serving old data
  local fs = require "nixio.fs"
  local vf = io.open(RUN .. "/viewer", "w"); if vf then vf:close() end
  local st = fs.stat(RUN .. "/state.json")
  if st and os.time() - st.mtime > 4 then
    for _ = 1, 25 do require("nixio").nanosleep(0, 1e8); local n = fs.stat(RUN .. "/state.json"); if n and n.mtime ~= st.mtime then break end end
  end
  local s = readf(RUN .. "/state.json")
  if not s then return out("503 Service Unavailable", { error = "collector not running" }) end
  -- tell the page which device is looking at it, so it can mark "You"
  local you = (os.getenv("REMOTE_ADDR") or ""):match("^%d+%.%d+%.%d+%.%d+$")
  if you then s = s:gsub("^{", '{"you":"' .. you .. '",', 1) end
  return out("200 OK", s)
end

if op == "day" then
  local d = q("date") or ""
  if not d:match("^%d%d%d%d%-%d%d%-%d%d$") then return out("400 Bad Request", { error = "date" }) end
  local s = readf(DATA .. "/days/" .. d .. ".json")
  if not s then return out("404 Not Found", { error = "no data for that day" }) end
  return out("200 OK", s)
end

-- Insights rollups (see "insights" in collector.lua): the /tmp copy is the freshest
if op == "ins" then
  local s = readf(RUN .. "/ins.json") or readf(DATA .. "/ins.json")
  if not s then return out("404 Not Found", { error = "no insights yet" }) end
  -- the map page asks with map=1: the collector measures server locations only while it's open
  if q("map") == "1" then
    local f = io.open(RUN .. "/mapview", "w"); if f then f:close() end
    local pq = readf(RUN .. "/probe.json")
    if pq and pq:match("^{[%w\":,]*}$") then s = s:gsub("^{", '{"pq":' .. pq .. ',', 1) end
  end
  return out("200 OK", s)
end

-- Wi-Fi coverage (www/wifi.js). "wifi" returns the saved rooms plus the requesting device's
-- link as the router hears it (one reading; the page takes ten, a second apart, and keeps the
-- median). Only works on the home LAN, where the router can tell which device is asking.
if op == "wifi" or op == "wifi_save" or op == "wifi_del" then
  local wf = DATA .. "/wifi.json"
  local W = loadjson(wf); if type(W.rooms) ~= "table" then W.rooms = {} end
  local function clean(n) return tostring(n or ""):gsub("[%c<>\"]", ""):gsub("^%s+", ""):gsub("%s+$", ""):sub(1, 32) end
  local function find(n) for i, r in ipairs(W.rooms) do if r.n == n then return i end end end
  if op == "wifi_save" then
    if method ~= "POST" then return out("405 Method Not Allowed", { error = "POST" }) end
    local n, band = clean(body.room), tostring(body.band or "")
    local sig, link, rt = tonumber(body.sig), tonumber(body.link), tonumber(body.rt)
    if n == "" or (band ~= "5" and band ~= "2.4") or not sig or sig < -100 or sig > -10 then return out("400 Bad Request", { error = "reading" }) end
    local i = find(n)
    if not i then
      if #W.rooms >= 16 then return out("400 Bad Request", { error = "16 rooms at most" }) end
      W.rooms[#W.rooms + 1] = { n = n, r = {} }; i = #W.rooms
    end
    local r = W.rooms[i]; if type(r.r) ~= "table" then r.r = {} end
    if body.only then  -- adding a room without a reading yet
    else r.r[band] = { sig = math.floor(sig + .5), link = link and math.floor(link) or nil, rt = rt and math.floor(rt * 10 + .5) / 10 or nil,
                     dev = validmac(body.dev), t = os.time() } end
    writef(wf, jsonc.stringify(W))
    return out("200 OK", W)
  end
  if op == "wifi_del" then
    if method ~= "POST" then return out("405 Method Not Allowed", { error = "POST" }) end
    local i = find(clean(body.room)); if i then table.remove(W.rooms, i); writef(wf, jsonc.stringify(W)) end
    return out("200 OK", W)
  end
  local res = { rooms = W.rooms }
  local you = (os.getenv("REMOTE_ADDR") or ""):match("^%d+%.%d+%.%d+%.%d+$")
  if you then
    res.ip = you
    local arp = readf("/proc/net/arp") or ""
    local mac = arp:match("\n" .. you:gsub("%.", "%%.") .. "%s+%S+%s+%S+%s+(%x%x:%x%x:%x%x:%x%x:%x%x:%x%x)")
    mac = validmac(mac)
    if mac then
      res.mac = mac
      for _, ifn in ipairs(ap_ifaces()) do
        local o = sh("iw dev " .. ifn .. " station get " .. mac)
        local sig = tonumber(o:match("\n%s*signal:%s*(%-?%d+)") or "")
        if sig then
          local inf = sh("iw dev " .. ifn .. " info")
          local mhz = tonumber(inf:match("channel %d+ %((%d+) MHz") or "")
          res.sta = { sig = sig, avg = tonumber(o:match("signal avg:%s*(%-?%d+)") or ""), band = mhz and (mhz > 4000 and "5" or "2.4") or "2.4",
            ssid = inf:match("ssid ([^\n]+)"), link = tonumber(o:match("tx bitrate:%s*([%d%.]+)") or ""), rx = tonumber(o:match("rx bitrate:%s*([%d%.]+)") or ""),
            txp = tonumber(o:match("tx packets:%s*(%d+)") or ""), txr = tonumber(o:match("tx retries:%s*(%d+)") or ""),
            idle = tonumber(o:match("inactive time:%s*(%d+)") or "") }
          break
        end
      end
    end
  end
  return out("200 OK", res)
end

if op == "pcap" then
  local m = validmac(q("mac")); if not m then return out("400 Bad Request", { error = "mac" }) end
  local id = m:gsub(":", "")
  local d = readf(RUN .. "/cap-" .. id .. ".pcap")
  if not d then return out("404 Not Found", { error = "no capture" }) end
  io.write("Status: 200 OK\r\nContent-Type: application/vnd.tcpdump.pcap\r\nContent-Disposition: attachment; filename=\"" ..
           id .. ".pcap\"\r\n\r\n" .. d)
  return
end

if method ~= "POST" then return out("405 Method Not Allowed", { error = "POST required" }) end

-- AdGuard Home control: adguard_service {action}, adguard_settings {protection, filtering, safebrowsing, parental, safesearch, querylog, upstreams}
if op == "adguard_service" or op == "adguard_settings" then
  local cfg = sh("uci -q get adguardhome.config.config_file"):gsub("%s+", "")
  if cfg == "" then
    local fs = require "nixio.fs"
    cfg = fs.stat("/etc/adguardhome/adguardhome.yaml") and "/etc/adguardhome/adguardhome.yaml" or "/etc/adguardhome.yaml"
  end
  if op == "adguard_service" then
    local act = tostring(body.action or "")
    if act ~= "start" and act ~= "stop" and act ~= "restart" then
      return out("400 Bad Request", { error = "invalid action" })
    end
    if act == "start" then os.execute("/etc/init.d/adguardhome enable >/dev/null 2>&1")
    elseif act == "stop" then os.execute("/etc/init.d/adguardhome disable >/dev/null 2>&1") end
    os.execute("/etc/init.d/adguardhome " .. act .. " </dev/null >/dev/null 2>&1")
    writef(RUN .. "/reload", "1")
    local running = sh("pidof AdGuardHome") ~= ""
    return out("200 OK", { ok = true, action = act, running = running })
  end

  -- Stop AdGuard Home BEFORE reading/editing its YAML config so SIGTERM doesn't flush
  -- stale in-memory state back onto disk and overwrite our changes.
  local was_running = sh("pidof AdGuardHome") ~= ""
  if was_running then
    os.execute("/etc/init.d/adguardhome stop </dev/null >/dev/null 2>&1")
    for _ = 1, 14 do
      if sh("pidof AdGuardHome") == "" then break end
      require("nixio").nanosleep(0, 5e8)
    end
  end

  local raw = readf(cfg)
  if not raw then
    if was_running then os.execute("/etc/init.d/adguardhome start </dev/null >/dev/null 2>&1") end
    return out("404 Not Found", { error = "adguardhome.yaml not found at " .. cfg })
  end
  local lines = {}
  for l in (raw .. "\n"):gmatch("(.-)\n") do lines[#lines + 1] = l end
  if #lines > 0 and lines[#lines] == "" then table.remove(lines) end

  local function bstr(v) return v and "true" or "false" end
  local want_up
  if type(body.upstreams) == "table" then
    want_up = {}
    for _, u in ipairs(body.upstreams) do
      local s = tostring(u or ""):gsub("[%c]", ""):gsub("^%s+", ""):gsub("%s+$", "")
      if s ~= "" and #want_up < 8 then want_up[#want_up + 1] = s end
    end
  end

  -- Detect modern v0.107+ filtering section upfront so missing keys get placed in the right section
  local has_filt_sec, has_ql_sec = false, false
  for _, l in ipairs(lines) do
    local t = l:gsub("^%s+", ""):gsub("%s+$", "")
    local i = #(l:match("^(%s*)") or "")
    if i == 0 then
      local sname = t:match("^([%w_]+):")
      if sname == "filtering" then has_filt_sec = true
      elseif sname == "querylog" then has_ql_sec = true end
    end
  end

  local outl, sec, sub = {}, nil, nil
  local seen_prot_f, seen_filt_f, seen_prot_d, seen_sb, seen_par, seen_ss, seen_ss_old, seen_ql, seen_qlf, seen_up = false, false, false, false, false, false, false, false, false, false
  local skip_list_ind = nil

  local function flush_sec()
    if sec == "dns" then
      if sub == "safesearch" and body.safesearch ~= nil and not seen_ss then
        outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
      end
      if want_up and not seen_up then
        outl[#outl + 1] = "  upstream_dns:"
        for _, u in ipairs(want_up) do outl[#outl + 1] = "    - " .. u end
        seen_up = true
      end
      if not has_filt_sec then
        if body.safebrowsing ~= nil and not seen_sb then outl[#outl + 1] = "  safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true end
        if body.parental ~= nil and not seen_par then outl[#outl + 1] = "  parental_enabled: " .. bstr(body.parental == true); seen_par = true end
        if body.safesearch ~= nil and not seen_ss and not seen_ss_old then
          outl[#outl + 1] = "  safesearch:"; outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
        end
        if body.protection ~= nil and not seen_prot_d then
          outl[#outl + 1] = "  protection_enabled: " .. bstr(body.protection == true); seen_prot_d = true
        end
      end
    elseif sec == "filtering" then
      if sub == "safesearch" and body.safesearch ~= nil and not seen_ss then
        outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
      end
      if body.protection ~= nil and not seen_prot_f then outl[#outl + 1] = "  protection_enabled: " .. bstr(body.protection == true); seen_prot_f = true end
      if body.filtering ~= nil and not seen_filt_f then outl[#outl + 1] = "  filtering_enabled: " .. bstr(body.filtering == true); seen_filt_f = true end
      if body.safebrowsing ~= nil and not seen_sb then outl[#outl + 1] = "  safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true end
      if body.parental ~= nil and not seen_par then outl[#outl + 1] = "  parental_enabled: " .. bstr(body.parental == true); seen_par = true end
      if body.safesearch ~= nil and not seen_ss and not seen_ss_old then
        outl[#outl + 1] = "  safesearch:"; outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
      end
    elseif sec == "querylog" then
      if body.querylog ~= nil then
        if not seen_ql then outl[#outl + 1] = "  enabled: " .. bstr(body.querylog == true); seen_ql = true end
        if not seen_qlf then outl[#outl + 1] = "  file_enabled: " .. bstr(body.querylog == true); seen_qlf = true end
      end
    end
  end

  for _, l in ipairs(lines) do
    local trim = l:gsub("^%s+", ""):gsub("%s+$", "")
    local ind = #(l:match("^(%s*)") or "")
    local skip = false
    if skip_list_ind ~= nil then
      if trim ~= "" and not trim:match("^#") and (ind > skip_list_ind or trim:match("^%-%s+")) and ind >= skip_list_ind then
        if trim:match("^%-%s+") or ind > skip_list_ind then skip = true end
      end
      if not skip then skip_list_ind = nil end
    end
    if skip then
    elseif trim == "" or trim:match("^#") then
      outl[#outl + 1] = l
    elseif ind == 0 then
      flush_sec()
      sec = trim:match("^([%w_]+):"); sub = nil
      outl[#outl + 1] = l
    elseif sec == "dns" then
      if ind <= 2 then
        if sub == "safesearch" and body.safesearch ~= nil and not seen_ss then
          outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
        end
        sub = nil
      end
      local k = trim:match("^([%w_]+):")
      if trim == "safesearch:" then sub = "safesearch"; outl[#outl + 1] = l
      elseif sub == "safesearch" and k == "enabled" and body.safesearch ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "enabled: " .. bstr(body.safesearch == true); seen_ss = true
      elseif k == "upstream_dns" and want_up then
        outl[#outl + 1] = string.rep(" ", ind) .. "upstream_dns:"
        for _, u in ipairs(want_up) do outl[#outl + 1] = string.rep(" ", ind + 2) .. "- " .. u end
        seen_up = true; skip_list_ind = ind
      elseif k == "protection_enabled" and body.protection ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "protection_enabled: " .. bstr(body.protection == true); seen_prot_d = true
      elseif k == "safebrowsing_enabled" and body.safebrowsing ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true
      elseif k == "parental_enabled" and body.parental ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "parental_enabled: " .. bstr(body.parental == true); seen_par = true
      elseif k == "safe_search" and body.safesearch ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "safe_search: " .. bstr(body.safesearch == true); seen_ss_old = true
      else
        outl[#outl + 1] = l
      end
    elseif sec == "filtering" then
      if ind <= 2 then
        if sub == "safesearch" and body.safesearch ~= nil and not seen_ss then
          outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
        end
        sub = nil
      end
      local k = trim:match("^([%w_]+):")
      if trim == "safesearch:" then sub = "safesearch"; outl[#outl + 1] = l
      elseif sub == "safesearch" and k == "enabled" and body.safesearch ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "enabled: " .. bstr(body.safesearch == true); seen_ss = true
      elseif ind <= 2 and k == "protection_enabled" and body.protection ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "protection_enabled: " .. bstr(body.protection == true); seen_prot_f = true
      elseif ind <= 2 and k == "filtering_enabled" and body.filtering ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "filtering_enabled: " .. bstr(body.filtering == true); seen_filt_f = true
      elseif ind <= 2 and k == "safebrowsing_enabled" and body.safebrowsing ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true
      elseif ind <= 2 and k == "parental_enabled" and body.parental ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "parental_enabled: " .. bstr(body.parental == true); seen_par = true
      elseif ind <= 2 and k == "safe_search" and body.safesearch ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "safe_search: " .. bstr(body.safesearch == true); seen_ss_old = true
      else
        outl[#outl + 1] = l
      end
    elseif sec == "querylog" then
      local k = trim:match("^([%w_]+):")
      if ind <= 2 and k == "enabled" and body.querylog ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "enabled: " .. bstr(body.querylog == true); seen_ql = true
      elseif ind <= 2 and k == "file_enabled" and body.querylog ~= nil then
        outl[#outl + 1] = string.rep(" ", ind) .. "file_enabled: " .. bstr(body.querylog == true); seen_qlf = true
      else
        outl[#outl + 1] = l
      end
    else
      outl[#outl + 1] = l
    end
  end
  flush_sec()
  if not has_filt_sec and (body.filtering ~= nil or (body.protection ~= nil and not seen_prot_d)) then
    outl[#outl + 1] = "filtering:"
    if body.protection ~= nil then outl[#outl + 1] = "  protection_enabled: " .. bstr(body.protection == true) end
    if body.filtering ~= nil then outl[#outl + 1] = "  filtering_enabled: " .. bstr(body.filtering == true) end
    if body.safebrowsing ~= nil and not seen_sb then outl[#outl + 1] = "  safebrowsing_enabled: " .. bstr(body.safebrowsing == true) end
    if body.parental ~= nil and not seen_par then outl[#outl + 1] = "  parental_enabled: " .. bstr(body.parental == true) end
    if body.safesearch ~= nil and not seen_ss and not seen_ss_old then
      outl[#outl + 1] = "  safesearch:"; outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true)
    end
  end
  if not has_ql_sec and body.querylog ~= nil then
    outl[#outl + 1] = "querylog:"; outl[#outl + 1] = "  enabled: " .. bstr(body.querylog == true); outl[#outl + 1] = "  file_enabled: " .. bstr(body.querylog == true)
  end

  local bak = cfg .. ".lookout.bak"
  writef(bak, raw)
  writef(cfg, table.concat(outl, "\n") .. "\n")
  os.execute("id adguardhome >/dev/null 2>&1 && chown adguardhome:adguardhome " .. cfg .. " && chmod 600 " .. cfg)
  if was_running then
    os.execute("/etc/init.d/adguardhome start </dev/null >/dev/null 2>&1")
    local ok_ag = false
    for _ = 1, 16 do
      if sh("pidof AdGuardHome") ~= "" then ok_ag = true; break end
      require("nixio").nanosleep(0, 5e8)
    end
    if not ok_ag then
      writef(cfg, raw)
      os.execute("id adguardhome >/dev/null 2>&1 && chown adguardhome:adguardhome " .. cfg .. " && chmod 600 " .. cfg)
      os.execute("/etc/init.d/adguardhome start </dev/null >/dev/null 2>&1")
      return out("500 Internal Server Error", { error = "AdGuard Home failed to start; restored previous config" })
    end
  end
  os.remove(bak)
  writef(RUN .. "/reload", "1")
  for _ = 1, 20 do
    if not readf(RUN .. "/reload") then break end
    require("nixio").nanosleep(0, 1e8)
  end
  return out("200 OK", { ok = true })
end

-- ad blocker: adblock {on}, adblock_update {}, adblock_allow {domain, allow}
if op == "adblock" or op == "adblock_update" or op == "adblock_allow" then
  local function run(cmd) os.execute(BASE .. "/adblock.sh " .. cmd .. " </dev/null >/dev/null 2>&1 &") end
  if op == "adblock" then
    local on = body.on == true
    if on then writef(DATA .. "/adblock.on", "1") else os.remove(DATA .. "/adblock.on") end
    run(on and "on" or "off"); writef(RUN .. "/reload", "1")
    return out("200 OK", { ok = true, on = on })
  end
  if op == "adblock_update" then run("update"); return out("200 OK", { ok = true }) end
  local d = tostring(body.domain or ""):lower():gsub("^%s+", ""):gsub("%s+$", "")
  if #d > 253 or not d:match("^[a-z0-9][a-z0-9%.%-_]*$") then return out("400 Bad Request", { error = "domain" }) end
  local l = {}
  for x in (readf(DATA .. "/adblock.allow") or ""):gmatch("[^\n]+") do if x ~= d then l[#l + 1] = x end end
  if body.allow ~= false then l[#l + 1] = d end
  writef(DATA .. "/adblock.allow", #l > 0 and table.concat(l, "\n") .. "\n" or ""); run("apply")
  return out("200 OK", { ok = true, allowed = body.allow ~= false })
end
local mac = validmac(body.mac)
if not mac then return out("400 Bad Request", { error = "mac" }) end

local function touch() writef(RUN .. "/reload", "1") end

if op == "rename" then
  local names = loadjson(DATA .. "/names.json")
  local name = tostring(body.name or ""):gsub("[%c<>\"]", ""):sub(1, 40)
  if name == "" then names[mac] = nil else names[mac] = name end
  writef(DATA .. "/names.json", jsonc.stringify(names)); touch()
  return out("200 OK", { ok = true, name = name })
end

if op == "block" or op == "unblock" then
  local b = loadjson(DATA .. "/blocked.json")
  local has_nft = sh("command -v nft") ~= ""
  if has_nft then
    os.execute("nft add table inet lookout_block 2>/dev/null; nft add set inet lookout_block blocked_macs '{ type ether_addr; }' 2>/dev/null; nft list chain inet lookout_block forward >/dev/null 2>&1 || { nft add chain inet lookout_block forward '{ type filter hook forward priority -10; policy accept; }'; nft add rule inet lookout_block forward ether saddr @blocked_macs drop; }")
    if op == "block" then
      b[mac] = true
      os.execute("nft add element inet lookout_block blocked_macs '{ " .. mac .. " }' 2>/dev/null")
      for _, ifn in ipairs(ap_ifaces()) do os.execute("iw dev " .. ifn .. " station del " .. mac .. " 2>/dev/null") end
    else
      b[mac] = nil
      os.execute("nft delete element inet lookout_block blocked_macs '{ " .. mac .. " }' 2>/dev/null")
    end
  else
    local rule = "NETDASH_BLOCK -m mac --mac-source " .. mac .. " -j DROP"
    if op == "block" then
      b[mac] = true
      os.execute("iptables -C " .. rule .. " 2>/dev/null || iptables -A " .. rule)
      os.execute("ip6tables -C " .. rule .. " 2>/dev/null || ip6tables -A " .. rule)
      for _, ifn in ipairs(ap_ifaces()) do os.execute("iw dev " .. ifn .. " station del " .. mac .. " 2>/dev/null") end
    else
      b[mac] = nil
      os.execute("while iptables -D " .. rule .. " 2>/dev/null; do :; done; while ip6tables -D " .. rule .. " 2>/dev/null; do :; done")
    end
  end
  writef(DATA .. "/blocked.json", jsonc.stringify(b)); touch()
  return out("200 OK", { ok = true, blocked = b[mac] or false })
end

if op == "capture" then
  if sh("command -v tcpdump") == "" then return out("501 Not Implemented", { error = "tcpdump is not installed on the router" }) end
  local lan = lan_info()
  local ip = tostring(body.ip or "")
  if not in_lan(ip, lan.ip, lan.mask) then return out("400 Bad Request", { error = "ip" }) end
  local id = mac:gsub(":", "")
  local f = RUN .. "/cap-" .. id .. ".pcap"
  os.execute("rm -f " .. RUN .. "/cap-*.pcap; (tcpdump -i " .. lan.dev .. " -s 256 -c 30000 -U -w " .. f .. " host " .. ip ..
             " >/dev/null 2>&1 & P=$!; sleep 30; kill $P 2>/dev/null) </dev/null >/dev/null 2>&1 &")
  return out("200 OK", { ok = true, ready_in = 31, file = "cap-" .. id .. ".pcap" })
end

out("400 Bad Request", { error = "op" })
