-- jidu_adguard: local AdGuard Home YAML, querylog.json (with RFC 1035 base64 Answer decoding),
-- top-blocked summary, and service/settings management when running AdGuardHome directly on the
-- router without managed lookout-adguard API credentials.
local sys = require "lookout.sys"
local json = sys.json
local AG = require "lookout.probes.adguard"

local M = {}

local function sh(c) return sys.run(c .. " 2>/dev/null") or "" end
local function uci_get(k) return (sh("uci -q get " .. k):gsub("%s+$", "")) end

-- Decode AdGuard Home's base64 RFC 1035 wire-format Answer / OrigAnswer to { { type="A"|"AAAA", value=ip }, ... }.
do
  local B64 = {}
  local ABC = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
  for i = 1, 64 do B64[ABC:byte(i)] = i - 1 end
  local function b64dec(s)
    local out, vals = {}, {}
    for i = 1, #s do
      local c = s:byte(i)
      if c == 61 then break end
      local v = B64[c]
      if v then
        vals[#vals + 1] = v
        if #vals == 4 then
          local n = vals[1] * 262144 + vals[2] * 4096 + vals[3] * 64 + vals[4]
          out[#out + 1] = string.char(math.floor(n / 65536) % 256, math.floor(n / 256) % 256, n % 256)
          vals = {}
        end
      end
    end
    if #vals == 2 then
      local n = vals[1] * 262144 + vals[2] * 4096
      out[#out + 1] = string.char(math.floor(n / 65536) % 256)
    elseif #vals == 3 then
      local n = vals[1] * 262144 + vals[2] * 4096 + vals[3] * 64
      out[#out + 1] = string.char(math.floor(n / 65536) % 256, math.floor(n / 256) % 256)
    end
    return table.concat(out)
  end

  local function skip_dns_name(buf, pos)
    local n = #buf
    for _ = 1, 64 do
      if pos > n then return n + 1 end
      local len = buf:byte(pos)
      if len == 0 then return pos + 1 end
      if len >= 192 then return pos + 2 end
      pos = pos + 1 + len
    end
    return n + 1
  end

  function M.decode_answers(raw_b64)
    if type(raw_b64) ~= "string" or #raw_b64 < 16 then return {} end
    local buf = b64dec(raw_b64)
    local n = #buf
    if n < 12 then return {} end
    local qd = buf:byte(5) * 256 + buf:byte(6)
    local an = buf:byte(7) * 256 + buf:byte(8)
    if an == 0 or an > 32 then return {} end
    local pos = 13
    for _ = 1, qd do
      pos = skip_dns_name(buf, pos) + 4
      if pos > n then return {} end
    end
    local out = {}
    for _ = 1, an do
      pos = skip_dns_name(buf, pos)
      if pos + 9 > n then break end
      local rtype = buf:byte(pos) * 256 + buf:byte(pos + 1)
      local rdlen = buf:byte(pos + 8) * 256 + buf:byte(pos + 9)
      pos = pos + 10
      if pos + rdlen - 1 > n then break end
      if rtype == 1 and rdlen == 4 then
        local a, b, c, d = buf:byte(pos, pos + 3)
        out[#out + 1] = { type = "A", value = string.format("%d.%d.%d.%d", a, b, c, d) }
      elseif rtype == 28 and rdlen == 16 then
        local parts = {}
        for k = 0, 14, 2 do
          parts[#parts + 1] = string.format("%02x%02x", buf:byte(pos + k), buf:byte(pos + k + 1))
        end
        out[#out + 1] = { type = "AAAA", value = table.concat(parts, ":") }
      end
      pos = pos + rdlen
    end
    return out
  end
end

function M.paths()
  local cfg = uci_get("adguardhome.config.config_file")
  if cfg == "" then
    cfg = sys.stat("/etc/adguardhome/adguardhome.yaml") and "/etc/adguardhome/adguardhome.yaml" or "/etc/adguardhome.yaml"
  end
  local wd = uci_get("adguardhome.config.work_dir")
  if wd == "" then
    if sys.stat("/var/lib/adguardhome/data") then wd = "/var/lib/adguardhome"
    elseif sys.stat("/etc/adguardhome/data") then wd = "/etc/adguardhome"
    elseif sys.stat("/tmp/adguardhome/data") then wd = "/tmp/adguardhome"
    else wd = "/var/lib/adguardhome" end
  end
  local qlog = wd .. "/data/querylog.json"
  if not sys.stat(qlog) then
    for _, alt in ipairs({ "/var/lib/adguardhome/data/querylog.json", "/etc/adguardhome/data/querylog.json", "/tmp/adguardhome/data/querylog.json" }) do
      if sys.stat(alt) then qlog = alt; break end
    end
  end
  return cfg, wd, qlog
end

function M.has_local_qlog()
  local _, _, qlog = M.paths()
  local st = qlog and sys.stat(qlog)
  if not st or st.size <= 0 then return false end
  return (sh("pidof AdGuardHome") ~= "") or (sys.stat("/etc/init.d/adguardhome") ~= nil)
end

local local_off = 0
local local_clients = {}
local last_qlog_stats = { day = "", total = 0, today = 0, cached = 0, fwd = 0, blocked_top = {}, clients = 0 }

local function qlog_entry_to_events(e, ts)
  if type(e) ~= "table" or not e.QH or not e.IP then return nil end
  local qt = e.QT
  if qt ~= "A" and qt ~= "AAAA" and qt ~= "HTTPS" then return nil end
  local dom = tostring(e.QH):lower():gsub("%.$", "")
  if dom == "" then return nil end
  local blk = type(e.Result) == "table" and e.Result.IsFiltered == true
  local cached = e.Cached == true
  local out = { { ts = ts, kind = "query", client = e.IP, name = dom, qtype = qt } }
  if blk then
    out[2] = { ts = ts, kind = "blocked", name = dom, value = "0.0.0.0", client = e.IP }
  else
    if not cached then out[#out + 1] = { ts = ts, kind = "forwarded" } end
    local ans = type(e.answer) == "table" and e.answer or M.decode_answers(e.Answer or e.OrigAnswer)
    local first = true
    for _, a in ipairs(ans) do
      if (a.type == "A" or a.type == "AAAA") and type(a.value) == "string" then
        out[#out + 1] = { ts = ts, kind = "answer", name = dom, value = a.value, cached = first and cached or nil }
        first = false
      end
    end
  end
  local_clients[e.IP] = true
  return out
end

function M.seed_qlog()
  local _, _, qlog = M.paths()
  local f = qlog and io.open(qlog, "r")
  if not f then return {}, {} end
  local sz = f:seek("end") or 0
  local evs = {}
  local today_s = os.date("%Y-%m-%d")
  local blk_cnt, tot_today, tot_blk, tot_cached, tot_fwd = {}, 0, 0, 0, 0
  if sz > 0 then
    local start = math.max(0, sz - 524288)
    f:seek("set", start)
    if start > 0 then f:read("*l") end
    local data = f:read("*a") or ""
    for line in data:gmatch("[^\n]+") do
      local ok, e = pcall(json.parse, line)
      if ok and type(e) == "table" then
        local t = AG.parse_time(e.T)
        local ts = t and math.floor(t) or sys.time()
        local rows = qlog_entry_to_events(e, ts)
        if type(e.T) == "string" and e.T:sub(1, 10) == today_s then
          tot_today = tot_today + 1
          if type(e.Result) == "table" and e.Result.IsFiltered == true then
            tot_blk = tot_blk + 1
            if e.QH then
              local d = tostring(e.QH):lower():gsub("%.$", "")
              blk_cnt[d] = (blk_cnt[d] or 0) + 1
            end
          elseif e.Cached == true then
            tot_cached = tot_cached + 1
          else
            tot_fwd = tot_fwd + 1
          end
        end
        if rows then
          local is_today = type(e.T) == "string" and e.T:sub(1, 10) == today_s
          for _, ev in ipairs(rows) do
            ev._today = is_today
            evs[#evs + 1] = ev
          end
        end
      end
    end
  end
  local_off = f:seek() or sz
  f:close()
  local top = {}
  for d, n in pairs(blk_cnt) do top[#top + 1] = { d, n } end
  table.sort(top, function(a, b) return a[2] > b[2] end)
  while #top > 10 do table.remove(top) end
  last_qlog_stats = { day = today_s, total = tot_today, today = tot_blk, cached = tot_cached, fwd = tot_fwd, blocked_top = top }
  return evs
end

function M.poll_qlog()
  local _, _, qlog = M.paths()
  local f = qlog and io.open(qlog, "r")
  if not f then return {} end
  local sz = f:seek("end") or 0
  if local_off > sz then local_off = 0 end
  if local_off == sz then f:close(); return {} end
  f:seek("set", local_off)
  local data = f:read("*a") or ""
  local_off = f:seek() or sz
  f:close()
  local evs = {}
  local today_s = os.date("%Y-%m-%d")
  if last_qlog_stats.day ~= today_s then
    last_qlog_stats = { day = today_s, total = 0, today = 0, cached = 0, fwd = 0, blocked_top = {} }
  end
  for line in data:gmatch("[^\n]+") do
    local ok, e = pcall(json.parse, line)
    if ok and type(e) == "table" then
      local t = AG.parse_time(e.T)
      local ts = t and math.floor(t) or sys.time()
      local rows = qlog_entry_to_events(e, ts)
      if rows then
        for _, ev in ipairs(rows) do evs[#evs + 1] = ev end
      end
    end
  end
  return evs
end

function M.local_clients() return local_clients end

function M.read_state(days_blk, P_today)
  local cfg, _, _ = M.paths()
  local raw = sys.readf(cfg)
  local inst = (sys.stat("/etc/init.d/adguardhome") ~= nil) or (sh("command -v AdGuardHome") ~= "") or (raw ~= nil)
  if not inst then return nil end
  local run = sh("pidof AdGuardHome") ~= ""
  local en_rc = sys.exec("/etc/init.d/adguardhome enabled >/dev/null 2>&1")
  local en = (en_rc == 0 or en_rc == true)
  local ag = {
    installed = true, running = run, enabled = en, web_port = 3000, dns_port = 53,
    protection = true, filtering = true, safebrowsing = false, parental = false, safesearch = false,
    querylog = true, cache_mb = 0, filters_count = 0, upstreams = {}, doh = false,
    today = (P_today and P_today.blocked) or 0, total = (P_today and P_today.dns) or 0,
    cached = (P_today and P_today.cached) or 0, fwd = (P_today and P_today.fwd) or 0, top = {},
  }
  local clients = {}
  if raw then
    local sec, sub, in_up, in_cl, cur_cl_name, in_cl_ids = nil, nil, false, false, nil, false
    local filt_prot, dns_prot, filt_sb, dns_sb, filt_par, dns_par, filt_ss, dns_ss
    local has_ql_enabled, ql_enabled, ql_file
    for line in raw:gmatch("[^\n]+") do
      local trim = line:gsub("^%s+", ""):gsub("%s+$", "")
      if trim ~= "" and not trim:match("^#") then
        local ind = #(line:match("^(%s*)") or "")
        if ind == 0 then
          sec, sub, in_up, in_cl, cur_cl_name, in_cl_ids = trim:match("^([%w_]+):"), nil, false, false, nil, false
        elseif sec == "http" then
          local addr = trim:match("^address:%s*(.+)$")
          if addr then local p = tonumber(addr:match(":(%d+)%s*$")); if p then ag.web_port = p end end
        elseif sec == "dns" then
          if ind <= 2 then sub, in_up = nil, false end
          if trim == "upstream_dns:" then in_up = true
          elseif trim == "safesearch:" then sub = "safesearch"; in_up = false
          elseif in_up and trim:match("^%-%s+") then
            local u = trim:match("^%-%s+[\"']?(.-)[\"']?$")
            if u and u ~= "" then
              ag.upstreams[#ag.upstreams + 1] = u
              if u:find("^https://") or u:find("^tls://") or u:find("^quic://") then ag.doh = true end
            end
          else
            in_up = false
            local k, v = trim:match("^([%w_]+):%s*(.-)%s*$")
            if k == "port" then ag.dns_port = tonumber(v) or ag.dns_port
            elseif k == "protection_enabled" then dns_prot = (v == "true")
            elseif k == "safebrowsing_enabled" then dns_sb = (v == "true")
            elseif k == "parental_enabled" then dns_par = (v == "true")
            elseif k == "safe_search" then dns_ss = (v == "true")
            elseif sub == "safesearch" and k == "enabled" then dns_ss = (v == "true")
            elseif k == "cache_size" then local b = tonumber(v); if b then ag.cache_mb = math.floor(b / 1048576 + 0.5) end end
          end
        elseif sec == "filtering" then
          if ind <= 2 then sub = nil end
          if trim == "safesearch:" then sub = "safesearch"
          else
            local k, v = trim:match("^([%w_]+):%s*(.-)%s*$")
            if sub == "safesearch" and k == "enabled" then filt_ss = (v == "true")
            elseif ind <= 2 then
              if k == "protection_enabled" then filt_prot = (v == "true")
              elseif k == "filtering_enabled" then ag.filtering = (v == "true")
              elseif k == "safebrowsing_enabled" then filt_sb = (v == "true")
              elseif k == "parental_enabled" then filt_par = (v == "true")
              elseif k == "safe_search" then filt_ss = (v == "true") end
            end
          end
        elseif sec == "querylog" then
          if ind <= 2 then
            local k, v = trim:match("^([%w_]+):%s*(.-)%s*$")
            if k == "enabled" then has_ql_enabled = true; ql_enabled = (v == "true")
            elseif k == "file_enabled" then ql_file = (v == "true") end
          end
        elseif sec == "filters" then
          if trim:match("^%-%s+enabled:%s*true") or trim:match("^enabled:%s*true") then
            ag.filters_count = ag.filters_count + 1
          end
        elseif sec == "clients" then
          if trim == "persistent:" then in_cl = true
          elseif in_cl then
            local nm = trim:match("^%-%s+name:%s*[\"']?(.-)[\"']?$") or trim:match("^name:%s*[\"']?(.-)[\"']?$")
            if nm then cur_cl_name = nm; in_cl_ids = false
            elseif trim == "ids:" then in_cl_ids = true
            elseif in_cl_ids and trim:match("^%-%s+") and cur_cl_name and cur_cl_name ~= "" then
              local id = trim:match("^%-%s+[\"']?(.-)[\"']?$")
              if id and id ~= "" then clients[id:lower()] = cur_cl_name end
            elseif ind <= 2 then in_cl = false end
          end
        end
      end
    end
    if filt_prot ~= nil then ag.protection = filt_prot elseif dns_prot ~= nil then ag.protection = dns_prot end
    if filt_sb ~= nil then ag.safebrowsing = filt_sb elseif dns_sb ~= nil then ag.safebrowsing = dns_sb end
    if filt_par ~= nil then ag.parental = filt_par elseif dns_par ~= nil then ag.parental = dns_par end
    if filt_ss ~= nil then ag.safesearch = filt_ss elseif dns_ss ~= nil then ag.safesearch = dns_ss end
    if has_ql_enabled then ag.querylog = ql_enabled elseif ql_file ~= nil then ag.querylog = ql_file end
  end
  local dport = uci_get("dhcp.@dnsmasq[0].port")
  local dserv = uci_get("dhcp.@dnsmasq[0].server")
  if ag.dns_port == 53 or dport == "0" then ag.mode = "Direct (:53)"
  elseif dserv:find("127%.0%.0%.1#" .. tostring(ag.dns_port), 1, true) then ag.mode = "dnsmasq -> :" .. tostring(ag.dns_port)
  else ag.mode = "Port :" .. tostring(ag.dns_port) end
  local top = {}
  if type(days_blk) == "table" and next(days_blk) ~= nil then
    for d, n in pairs(days_blk) do top[#top + 1] = { d, n } end
    table.sort(top, function(a, b) return a[2] > b[2] end)
    while #top > 10 do table.remove(top) end
  elseif type(last_qlog_stats.blocked_top) == "table" then
    for _, row in ipairs(last_qlog_stats.blocked_top) do top[#top + 1] = { row[1], row[2] } end
  end
  ag.top = top
  if ag.today == 0 and last_qlog_stats.today > 0 then ag.today = last_qlog_stats.today end
  if ag.total == 0 and last_qlog_stats.total > 0 then ag.total = last_qlog_stats.total end
  if ag.cached == 0 and last_qlog_stats.cached > 0 then ag.cached = last_qlog_stats.cached end
  if ag.fwd == 0 and last_qlog_stats.fwd > 0 then ag.fwd = last_qlog_stats.fwd end
  return ag, clients
end

function M.read_live()
  local Days = require "lookout.analytics.days"
  local Hist = require "lookout.analytics.history"
  return M.read_state(Days.DAY and Days.DAY.blk, Hist.P and Hist.P.today)
end

function M.service(action, run_dir)
  if action ~= "start" and action ~= "stop" and action ~= "restart" then return nil, "action" end
  sys.exec("/etc/init.d/adguardhome " .. action .. " </dev/null >/dev/null 2>&1")
  if run_dir then sys.writef(run_dir .. "/reload", "1") end
  return { ok = true, running = sh("pidof AdGuardHome") ~= "" }
end

local function bstr(v) return v and "true" or "false" end

function M.set_settings(body, run_dir)
  if type(body) ~= "table" then return nil, "bad_body" end
  local cfg = M.paths()
  local raw = sys.readf(cfg)
  if not raw then return nil, "adguard_config_missing" end

  local was_running = sh("pidof AdGuardHome") ~= ""
  if was_running then
    sys.exec("/etc/init.d/adguardhome stop </dev/null >/dev/null 2>&1")
    for _ = 1, 16 do
      if sh("pidof AdGuardHome") == "" then break end
      sys.sleep(0.25)
    end
  end

  local want_up
  if type(body.upstreams) == "table" and #body.upstreams > 0 then
    want_up = {}
    local seen_up_s = {}
    for line in raw:gmatch("[^\n]+") do
      local u = line:match("^%s*%-%s+[\"']?(.-)[\"']?$")
      if u and (u:match("^%[/") or u:match("^/")) then
        want_up[#want_up + 1] = u; seen_up_s[u] = true
      end
    end
    for _, u in ipairs(body.upstreams) do
      if type(u) == "string" then
        u = u:gsub("[%c]", ""):gsub("^%s+", ""):gsub("%s+$", "")
        if u ~= "" and not seen_up_s[u] then
          want_up[#want_up + 1] = u; seen_up_s[u] = true
        end
      end
    end
    if #want_up == 0 then want_up = nil end
  end

  local lines, outl = {}, {}
  for l in (raw .. "\n"):gmatch("([^\n]*)\n") do lines[#lines + 1] = l end
  if lines[#lines] == "" then table.remove(lines) end
  local has_filt_sec, has_ql_sec = false, false
  for _, l in ipairs(lines) do
    local tr = l:gsub("^%s+", "")
    if tr:match("^filtering:") then has_filt_sec = true
    elseif tr:match("^querylog:") then has_ql_sec = true end
  end
  local sec, sub, skip_list_ind = nil, nil, nil
  local seen_up, seen_prot_d, seen_prot_f, seen_filt_f, seen_sb, seen_par, seen_ss, seen_ss_old, seen_ql, seen_qlf =
    false, false, false, false, false, false, false, false, false, false

  local function flush_sec()
    if sec == "dns" then
      if want_up and not seen_up then
        outl[#outl + 1] = "  upstream_dns:"
        for _, u in ipairs(want_up) do outl[#outl + 1] = "    - " .. u end
      end
      if not has_filt_sec then
        if body.protection ~= nil and not seen_prot_d then outl[#outl + 1] = "  protection_enabled: " .. bstr(body.protection == true); seen_prot_d = true end
        if body.safebrowsing ~= nil and not seen_sb then outl[#outl + 1] = "  safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true end
        if body.parental ~= nil and not seen_par then outl[#outl + 1] = "  parental_enabled: " .. bstr(body.parental == true); seen_par = true end
        if body.safesearch ~= nil and not seen_ss and not seen_ss_old then
          outl[#outl + 1] = "  safesearch:"; outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
        end
      end
    elseif sec == "filtering" then
      if body.protection ~= nil and not seen_prot_f then outl[#outl + 1] = "  protection_enabled: " .. bstr(body.protection == true); seen_prot_f = true end
      if body.filtering ~= nil and not seen_filt_f then outl[#outl + 1] = "  filtering_enabled: " .. bstr(body.filtering == true); seen_filt_f = true end
      if body.safebrowsing ~= nil and not seen_sb then outl[#outl + 1] = "  safebrowsing_enabled: " .. bstr(body.safebrowsing == true); seen_sb = true end
      if body.parental ~= nil and not seen_par then outl[#outl + 1] = "  parental_enabled: " .. bstr(body.parental == true); seen_par = true end
      if body.safesearch ~= nil and not seen_ss and not seen_ss_old then
        outl[#outl + 1] = "  safesearch:"; outl[#outl + 1] = "    enabled: " .. bstr(body.safesearch == true); seen_ss = true
      end
    elseif sec == "querylog" then
      if body.querylog ~= nil and not seen_ql then outl[#outl + 1] = "  enabled: " .. bstr(body.querylog == true); seen_ql = true end
      if body.querylog ~= nil and not seen_qlf then outl[#outl + 1] = "  file_enabled: " .. bstr(body.querylog == true); seen_qlf = true end
    end
  end

  for _, l in ipairs(lines) do
    local ind = #(l:match("^(%s*)") or "")
    local trim = l:gsub("^%s+", ""):gsub("%s+$", "")
    local skip = false
    if skip_list_ind ~= nil then
      if trim == "" or trim:match("^#") then
        outl[#outl + 1] = l; skip = true
      elseif ind > skip_list_ind then
        skip = true
      else
        skip_list_ind = nil
      end
    end
    if skip then
      -- skipped old upstream_dns entries
    elseif ind == 0 and trim ~= "" and not trim:match("^#") and trim:match("^[%w_]+:") then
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
  sys.writef(bak, raw)
  sys.writef(cfg, table.concat(outl, "\n") .. "\n")
  sys.exec("id adguardhome >/dev/null 2>&1 && chown adguardhome:adguardhome '" .. cfg .. "' && chmod 600 '" .. cfg .. "'")
  if was_running then
    sys.exec("/etc/init.d/adguardhome start </dev/null >/dev/null 2>&1")
    local ok_ag = false
    for _ = 1, 16 do
      if sh("pidof AdGuardHome") ~= "" then ok_ag = true; break end
      sys.sleep(0.5)
    end
    if not ok_ag then
      sys.writef(cfg, raw)
      sys.exec("id adguardhome >/dev/null 2>&1 && chown adguardhome:adguardhome '" .. cfg .. "' && chmod 600 '" .. cfg .. "'")
      sys.exec("/etc/init.d/adguardhome start </dev/null >/dev/null 2>&1")
      return nil, "adguard_start_failed"
    end
  end
  os.remove(bak)
  if run_dir then
    sys.writef(run_dir .. "/reload", "1")
    for _ = 1, 20 do
      if not sys.readf(run_dir .. "/reload") then break end
      sys.sleep(0.1)
    end
  end
  return { ok = true }
end

return M
