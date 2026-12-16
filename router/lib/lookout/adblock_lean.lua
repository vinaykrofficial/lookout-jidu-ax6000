-- adblock_lean: status, parameters, statistics, allowlist, and controls for d1-m4ss/adblock-lean-plus.
-- Runs cleanly alongside dnsmasq / abl-engine with zero impact when adblock-lean-plus is not installed.
local sys = require "lookout.sys"

local M = {}

local SERVICE = "/etc/init.d/adblock-lean"
local CFG_DIR = "/etc/adblock-lean"
local GLOBAL_CFG = CFG_DIR .. "/global.conf"
local RUN_DIR = "/var/run/adblock-lean"
local META_FILE = RUN_DIR .. "/blockset-metadata"
local PID_DIR = "/tmp/abl-pid"
local SUBS_FILE = CFG_DIR .. "/luci-subscriptions"
local LIST_STATUS = CFG_DIR .. "/list-status"
local LIST_FIGURES = CFG_DIR .. "/list-figures"
local ENGINE_BIN = "/usr/libexec/adblock-lean/abl-engine"
local ENGINE_SOCK = "/var/run/abl-engine/ctl.sock"
local ENGINE_INDEX_PTR = CFG_DIR .. "/native-index"
local ENGINE_PAUSE_FILE = "/var/run/abl-engine-idx/paused"
local DOH_SCRIPT = "/usr/lib/adblock-lean/abl-doh-block.sh"
local DOH_LOCK = "/tmp/abl-pid-doh.lock/pid"
local PKG_SCRIPT = "/usr/lib/adblock-lean/abl-pkg.sh"
local ENC_LOCK = "/tmp/abl-pid-encdns.lock/pid"
local STATS_SCRIPT = "/usr/lib/adblock-lean/abl-stats.sh"
local STATS_MODE_FILE = CFG_DIR .. "/stats"
local STATS_LOCK = "/tmp/abl-stats-switch.pid"
local LOG_FILE = "/var/log/abl_session.log"

local cache = { at = -1e9, slow_at = -1e9, doh = nil, enc = nil, summary = nil, stats_st = nil }

local function sh(cmd) return sys.run(cmd .. " 2>/dev/null") or "" end
local function read_line(p)
  local s = sys.readf(p)
  return s and s:match("^%s*(.-)%s*$") or nil
end
local function pid_alive(p)
  local pid = (read_line(p) or ""):match("^(%d+)")
  return pid ~= nil and sh("kill -0 " .. pid .. " >/dev/null 2>&1 && echo 1") == "1\n"
end
local function pid_running(p)
  local pid = (read_line(p) or ""):match("^(%d+)")
  if not pid then return false end
  return sys.stat("/proc/" .. pid) ~= nil
end

local function rss_kb_proc(name)
  local pids = sh("pidof " .. name)
  local tot = 0
  for pid in pids:gmatch("%d+") do
    local st = sys.readf("/proc/" .. pid .. "/status") or ""
    local kb = tonumber(st:match("VmRSS:%s*(%d+)") or "")
    if kb then tot = tot + kb end
  end
  return tot
end

local function find_blockset_cfg()
  local best_id, best_path
  for _, name in ipairs(sys.ls(CFG_DIR)) do
    local id = name:match("^blockset%-(%d+)%.conf$") or name:match("^blockset%-(.+)%.conf$")
    if id then
      local num_id = tonumber(id) or 999999
      if not best_id or num_id < (tonumber(best_id) or 999999) then
        best_id, best_path = id, CFG_DIR .. "/" .. name
      end
    end
  end
  return best_id, best_path
end

local function cfg_get(raw, key)
  if not raw then return nil end
  for line in raw:gmatch("[^\n]+") do
    local v = line:match("^%s*" .. key .. '="([^"]*)"')
    if v ~= nil then return v end
  end
  return nil
end

local function meta_get(raw, id, opt)
  if not raw or not id then return nil end
  local cur
  for line in raw:gmatch("[^\n]+") do
    local cid = line:match("^%s*config%s+%S+%s+'?([^'%s]+)'?")
    if cid then cur = cid
    elseif cur == id then
      local k, v = line:match("^%s*option%s+(%S+)%s+'?([^'\n]*)'?")
      if k == opt and v then return v:gsub("'%s*$", "") end
    end
  end
  return nil
end

local function find_active_blockset(id)
  if not id then return nil end
  local dirs = {}
  for _, d in ipairs(sys.ls("/tmp")) do
    if d:match("^dnsmasq.*%.d$") then dirs[#dirs + 1] = "/tmp/" .. d end
  end
  for _, dir in ipairs(dirs) do
    local cs = sys.readf(dir .. "/abl-conf-script." .. id)
    if cs then
      local p = cs:match('\\"(/[^\\"]+)\\"')
      if p and sys.exists(p) then return p end
    end
    for _, fn in ipairs(sys.ls(dir)) do
      if fn:match("^abl%-blockset%-" .. id) then return dir .. "/" .. fn end
    end
  end
  return nil
end

local function count_lines_list(p)
  local s = sys.readf(p) or ""
  local out = {}
  for line in s:gmatch("[^\n]+") do
    local trim = line:gsub("#.*$", ""):gsub("^%s+", ""):gsub("%s+$", "")
    if trim ~= "" then out[#out + 1] = trim end
  end
  return out
end

function M.installed()
  return sys.exists(SERVICE) or sys.exists(GLOBAL_CFG) or sys.exists(ENGINE_BIN)
end

function M.invalidate(run_dir)
  cache.slow_at = -1e9
  if run_dir then sys.writef(run_dir .. "/abl.dirty", "1") end
end

local function parse_kv(text)
  local t = {}
  for line in (text or ""):gmatch("[^\n]+") do
    local k, v = line:match("^([%w_]+)=(.*)$")
    if k then t[k] = v end
  end
  return t
end

local function read_stats_summary(mode, has_sock)
  if mode ~= "counts" and mode ~= "log" then return nil end
  local out = ""
  if has_sock and sys.exists(ENGINE_BIN) then
    out = sh(ENGINE_BIN .. " ctl " .. ENGINE_SOCK .. " summary")
  end
  if out == "" and sys.exists(STATS_SCRIPT) then
    out = sh("sh " .. STATS_SCRIPT .. " summary")
  end
  if out == "" then return nil end
  local total_24h, blocked_24h, cached_24h, fwd_24h = 0, 0, 0, 0
  local top_b, top_c, ups = {}, {}, {}
  local local_us = nil
  local up_ms_sum, up_used = 0, 0
  for line in out:gmatch("[^\n]+") do
    local kind = line:match("^(%S+)")
    if kind == "hour" then
      local ts, tot, blk, cac, fw = line:match("^hour%s+(%d+)%s+(%d+)%s+(%d+)%s+(%d+)%s+(%d+)")
      ts, tot, blk, cac, fw = tonumber(ts), tonumber(tot), tonumber(blk), tonumber(cac), tonumber(fw)
      if ts then
        total_24h = total_24h + tot
        blocked_24h = blocked_24h + blk
        cached_24h = cached_24h + cac
        fwd_24h = fwd_24h + fw
      end
    elseif kind == "top_blocked" then
      local n, dom = line:match("^top_blocked%s+(%d+)%s+(%S+)")
      if n and dom and #top_b < 10 then top_b[#top_b + 1] = { dom, tonumber(n) } end
    elseif kind == "top_client" then
      local n, addr, hn = line:match("^top_client%s+(%d+)%s+(%S+)%s+(%S+)")
      if n and addr and #top_c < 5 then
        local label = (hn and hn ~= "-") and hn or addr
        top_c[#top_c + 1] = { label, tonumber(n) }
      end
    elseif kind == "upstream" then
      local name, ms, sent, fail = line:match("^upstream%s+(%S+)%s+(%d+)%s+(%d+)%s+(%d+)")
      if name then
        local ms_n, sent_n, fail_n = tonumber(ms) or 0, tonumber(sent) or 0, tonumber(fail) or 0
        ups[#ups + 1] = { addr = name, ms = ms_n, sent = sent_n, failed = fail_n }
        if sent_n > 0 then up_ms_sum = up_ms_sum + ms_n; up_used = up_used + 1 end
      end
    elseif kind == "local_us" then
      local lu = line:match("^local_us%s+(%d+)")
      if lu then local_us = tonumber(lu) end
    end
  end
  local allowed_24h = math.max(0, total_24h - blocked_24h)
  return {
    total = total_24h,
    blocked = blocked_24h,
    allowed = allowed_24h,
    cached = cached_24h,
    fwd = fwd_24h,
    upstream_ms = up_used > 0 and math.floor(up_ms_sum / up_used + 0.5) or nil,
    top_blocked = top_b,
    top_clients = top_c,
    upstreams = ups,
    local_us = local_us,
  }
end

function M.read_live(run_dir)
  if not M.installed() then return nil end
  local now = sys.now()
  if run_dir and sys.exists(run_dir .. "/abl.dirty") then
    sys.remove(run_dir .. "/abl.dirty")
    cache.slow_at = -1e9
  end

  local svc_raw = sys.readf(SERVICE) or ""
  local ver = svc_raw:match('ABL_VERSION="*([^"\n]+)"*')
  local global_raw = sys.readf(GLOBAL_CFG) or ""
  local id, cfg_path = find_blockset_cfg()
  local set_raw = cfg_path and sys.readf(cfg_path) or ""

  local meta_raw = sys.readf(META_FILE)
  local active_file = find_active_blockset(id)

  -- Busy detection
  local busy_act = nil
  if pid_running(PID_DIR .. "/adblock-lean.pid") then
    local act = read_line(PID_DIR .. "/adblock-lean.action") or "working"
    busy_act = act:gsub("^dummy%s+", "")
  elseif pid_running(DOH_LOCK) then
    busy_act = "doh_block"
  elseif pid_running(ENC_LOCK) then
    busy_act = "encrypted_dns"
  elseif pid_running(STATS_LOCK) then
    busy_act = "stats"
  end

  -- Engine & stats status
  local native_bin = sys.exists(ENGINE_BIN)
  local engine_rss = native_bin and rss_kb_proc("abl-engine") or 0
  local dnsmasq_rss = rss_kb_proc("dnsmasq")
  local doh_rss = rss_kb_proc("https-dns-proxy")

  local has_sock = sys.stat(ENGINE_SOCK) ~= nil
  local engine_st = {}
  if native_bin and (has_sock or engine_rss > 0) then
    engine_st = parse_kv(sh(ENGINE_BIN .. " ctl " .. ENGINE_SOCK .. " status"))
  end

  local run_state
  if busy_act then
    run_state = "busy:" .. busy_act
  elseif engine_st.paused == "1" or sys.exists(ENGINE_PAUSE_FILE) then
    run_state = "paused"
  elseif active_file or (engine_rss > 0 and (tonumber(engine_st.keys) or 0) > 0) or engine_rss > 0 then
    run_state = "active"
  elseif id and meta_get(meta_raw, id, "PATH") and sys.exists(meta_get(meta_raw, id, "PATH")) then
    run_state = "paused"
  else
    run_state = "stopped"
  end

  -- Slow shell checks (doh-block, encrypted-dns): every 12s or after invalidation
  if now - cache.slow_at >= 12 then
    cache.slow_at = now
    if sys.exists(DOH_SCRIPT) then
      cache.doh = parse_kv(sh("sh " .. DOH_SCRIPT .. " status"))
    else
      cache.doh = nil
    end
    if sys.exists(PKG_SCRIPT) then
      cache.enc = parse_kv(sh("sh " .. PKG_SCRIPT .. " doh-status"))
    else
      cache.enc = nil
    end
  end

  local smode = engine_st.mode or (sys.readf(STATS_MODE_FILE) or ""):match("mode=(%S+)") or "off"
  -- Live summary over abl-engine ctl socket is fast (~1ms), update every live cycle
  local sum = read_stats_summary(smode, has_sock or engine_rss > 0) or cache.summary
  if sum then cache.summary = sum end
  local doh = cache.doh or {}
  local enc = cache.enc or {}

  -- Entries & size
  local entries = tonumber(engine_st.keys) or tonumber(meta_get(meta_raw, id, "CNT") or "") or 0
  local idx_path = read_line(ENGINE_INDEX_PTR)
  local idx_st = idx_path and sys.stat(idx_path) or (active_file and sys.stat(active_file))
  local blockset_kb = idx_st and math.floor((idx_st.size + 1023) / 1024) or 0
  local persist = false
  local pm = cfg_get(set_raw, "persist_blockset_mode") or "disable"
  if pm == "managed" or pm == "manual" then persist = true end
  if idx_path and not idx_path:match("^/tmp/") and not idx_path:match("^/var/") then persist = true end

  -- Lists & list-status
  local list_status_map = {}
  local run_at, run_ok = nil, nil
  local ls_raw = sys.readf(LIST_STATUS) or ""
  for line in ls_raw:gmatch("[^\n]+") do
    local rt, rgood = line:match("^run%s+(%d+)%s+(%d+)")
    if rt then run_at = tonumber(rt); run_ok = (rgood == "1")
    else
      local st, at, good, lines, why, name = line:match("^list%s+(%S+)%s+(%d+)%s+(%d+)%s+(%d+)%s+(%S+)%s+(.+)$")
      if name then
        name = name:gsub("%s+$", "")
        list_status_map[name] = { ok = (st == "ok"), at = tonumber(at), ok_at = tonumber(good), lines = tonumber(lines), reason = why }
      end
    end
  end

  local subs_raw = sys.readf(SUBS_FILE)
  local lists = {}
  local enabled_lists, failed_lists = 0, 0
  local seen_src = {}
  if subs_raw then
    for line in subs_raw:gmatch("[^\n]+") do
      local en, fmt, rest = line:match("^([01])%s+(%S+)%s+(.+)$")
      if en and rest then
        local src, title = rest:match("^(%S+)%s*(.-)$")
        if src and src ~= "" then
          seen_src[src] = true
          local lst = list_status_map[src]
          local is_en = (en == "1")
          if is_en then
            enabled_lists = enabled_lists + 1
            if lst and not lst.ok then failed_lists = failed_lists + 1 end
          end
          lists[#lists + 1] = {
            name = (title and title ~= "") and title or src,
            source = src,
            format = fmt,
            enabled = is_en,
            ok = lst and lst.ok or nil,
            reason = lst and lst.reason or nil,
            lines = lst and lst.lines or nil,
          }
        end
      end
    end
  end
  if #lists == 0 and set_raw ~= "" then
    for _, pair in ipairs({
      { "adguard_block_lists", "adguard" },
      { "raw_block_lists", "raw" },
      { "hosts_block_lists", "hosts" },
      { "raw_allow_lists", "raw_allow" },
    }) do
      local v = cfg_get(set_raw, pair[1]) or ""
      for src in v:gmatch("%S+") do
        if not seen_src[src] then
          seen_src[src] = true
          local lst = list_status_map[src]
          enabled_lists = enabled_lists + 1
          if lst and not lst.ok then failed_lists = failed_lists + 1 end
          lists[#lists + 1] = {
            name = src,
            source = src,
            format = pair[2],
            enabled = true,
            ok = lst and lst.ok or nil,
            reason = lst and lst.reason or nil,
            lines = lst and lst.lines or nil,
          }
        end
      end
    end
  end

  -- Local allowlist
  local allow_path = cfg_get(set_raw, "local_allowlist_path")
  if (not allow_path or allow_path == "") and id then allow_path = CFG_DIR .. "/local-allowlist-" .. id end
  local allow_list = allow_path and count_lines_list(allow_path) or {}
  local block_path = cfg_get(set_raw, "local_blocklist_path")
  if (not block_path or block_path == "") and id then block_path = CFG_DIR .. "/local-blocklist-" .. id end
  local local_block_count = block_path and #count_lines_list(block_path) or 0

  -- Last update timestamp
  local updated = run_at or (idx_st and idx_st.mtime) or nil
  local last_dur = nil
  local log_s = sys.readf(LOG_FILE)
  if log_s then
    local d = log_s:match("Processing time for blockset generation and import:%s*([^\n%.]+)")
    if d then last_dur = d:gsub("\27%[[0-9;]*m", "") end
  end

  return {
    installed = true,
    version = ver or "",
    blockset = id or "01",
    state = run_state,
    active = (run_state == "active"),
    paused = (run_state == "paused"),
    busy = (busy_act ~= nil),
    busy_action = busy_act,
    boot_enabled = sys.exists("/etc/rc.d/S99adblock-lean"),
    early_boot = sys.exists("/etc/init.d/adblock-lean-early"),
    engine = native_bin and "abl-engine" or "dnsmasq",
    engine_running = engine_rss > 0,
    entries = entries,
    allow_entries = #allow_list,
    local_block_entries = local_block_count,
    allow = allow_list,
    lists_count = enabled_lists,
    lists_failed = failed_lists,
    lists = lists,
    whitelist_mode = cfg_get(set_raw, "whitelist_mode") == "1",
    deduplication = cfg_get(set_raw, "deduplication") ~= "0",
    persist = persist,
    upd_schedule = cfg_get(global_raw, "upd_schedule") or "disable",
    updated = updated,
    last_duration = last_dur,
    run_ok = run_ok,
    doh_block = (doh.state == "on"),
    doh_block_available = sys.exists(DOH_SCRIPT),
    encrypted_dns = (enc.state == "on"),
    encrypted_dns_installed = (enc.installed == "1"),
    encrypted_dns_available = sys.exists(PKG_SCRIPT),
    stats_mode = smode,
    stats_stopped = (engine_st.stopped and engine_st.stopped ~= "") and engine_st.stopped or nil,
    stats_available = sys.exists(STATS_SCRIPT),
    today = sum and sum.blocked or nil,
    total = sum and sum.total or nil,
    allowed = sum and sum.allowed or nil,
    cached = sum and sum.cached or nil,
    fwd = sum and sum.fwd or nil,
    local_us = sum and sum.local_us or nil,
    upstream_ms = sum and sum.upstream_ms or nil,
    top = sum and sum.top_blocked or {},
    top_clients = sum and sum.top_clients or {},
    upstreams = sum and sum.upstreams or {},
    engine_rss_kb = engine_rss,
    dnsmasq_rss_kb = dnsmasq_rss,
    doh_rss_kb = doh_rss,
    blockset_kb = blockset_kb,
  }
end

function M.service(action, run_dir)
  if not M.installed() then return nil, "adblock_lean_not_installed" end
  local allowed = { start = true, stop = true, restart = true, pause = true, resume = true, enable = true, disable = true, update = true }
  if not allowed[action] then return nil, "action" end
  local cmd = action == "update" and "start" or action
  M.invalidate(run_dir)
  if cmd == "enable" or cmd == "disable" or cmd == "pause" or cmd == "resume" or cmd == "stop" then
    local ok = sys.exec(SERVICE .. " " .. cmd .. " </dev/null >/dev/null 2>&1")
    if not (ok == 0 or ok == true) then return nil, "adblock_lean_" .. action .. "_failed" end
  else
    sys.exec("(" .. SERVICE .. " " .. cmd .. " </dev/null >/dev/null 2>&1) &")
  end
  return { ok = true, action = action }
end

function M.allow_domain(domain, allow, run_dir)
  if not M.installed() then return nil, "adblock_lean_not_installed" end
  local d = tostring(domain or ""):lower():gsub("^%s+", ""):gsub("%s+$", ""):gsub("%.$", "")
  if #d > 253 or d == "" or not d:match("^%*?%.?[a-z0-9][a-z0-9%.%-_]*$") then return nil, "domain" end
  local id, cfg_path = find_blockset_cfg()
  local set_raw = cfg_path and sys.readf(cfg_path) or ""
  local allow_path = cfg_get(set_raw, "local_allowlist_path")
  if (not allow_path or allow_path == "") and id then allow_path = CFG_DIR .. "/local-allowlist-" .. id end
  if not allow_path then return nil, "no_blockset_config" end

  local raw = sys.readf(allow_path) or ""
  local out = {}
  local want = (allow ~= false)
  local found = false
  for line in raw:gmatch("[^\n]+") do
    local clean = line:gsub("#.*$", ""):gsub("^%s+", ""):gsub("%s+$", ""):lower()
    if clean == d then
      if want then
        out[#out + 1] = line
        found = true
      end
    else
      out[#out + 1] = line
    end
  end
  if want and not found then out[#out + 1] = d end
  local txt = #out > 0 and (table.concat(out, "\n") .. "\n") or ""
  if not sys.writef(allow_path, txt) then return nil, "storage_write" end
  M.invalidate(run_dir)
  -- Apply asynchronously so the blockset/index rebuilds cleanly
  sys.exec("(" .. SERVICE .. " start </dev/null >/dev/null 2>&1) &")
  return { ok = true, allowed = want }
end

function M.set_settings(a, run_dir)
  if not M.installed() then return nil, "adblock_lean_not_installed" end
  if a.doh_block ~= nil then
    if not sys.exists(DOH_SCRIPT) then return nil, "doh_block_not_installed" end
    local act = a.doh_block and "on" or "off"
    sys.exec("(sh " .. DOH_SCRIPT .. " " .. act .. " </dev/null >/tmp/abl-doh-block.log 2>&1) &")
  end
  if a.encrypted_dns ~= nil then
    if not sys.exists(PKG_SCRIPT) then return nil, "encrypted_dns_not_installed" end
    local act = a.encrypted_dns and "doh-on" or "doh-off"
    sys.exec("(sh " .. PKG_SCRIPT .. " " .. act .. " </dev/null >/tmp/abl-encdns.log 2>&1) &")
  end
  if a.stats_mode ~= nil then
    if not sys.exists(STATS_SCRIPT) then return nil, "stats_not_installed" end
    local m = a.stats_mode
    if m == "off" then
      sys.exec("(sh " .. STATS_SCRIPT .. " off </dev/null >/tmp/abl-stats-switch.log 2>&1) &")
    elseif m == "counts" or m == "log" then
      sys.exec("(sh " .. STATS_SCRIPT .. " on " .. m .. " </dev/null >/tmp/abl-stats-switch.log 2>&1) &")
    else
      return nil, "stats_mode"
    end
  end
  if a.allow_domain ~= nil then
    local r, why = M.allow_domain(a.allow_domain, a.allow ~= false, run_dir)
    if not r then return nil, why end
  end
  M.invalidate(run_dir)
  return { ok = true }
end

return M
