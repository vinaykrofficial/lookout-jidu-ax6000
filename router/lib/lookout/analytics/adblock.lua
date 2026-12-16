-- analytics/adblock: ad blocker status for the state document, from the ad block probe
-- (L.probes.adblock: ab_p:status() / update(), plan section 4), the day's top blocked
-- domains, and the daily list refresh around 4 AM.
-- Public: init(L); tick(t); st (the probe's status, replaced every tick);
--         ab (st with today's counts: { on, count (0 if unknown), updated, busy, msg, allow, today, top,
--             adguard = { can, why, download_bytes, installed_bytes, free_bytes, mem_bytes, mem_free_bytes, mem_need_bytes } | nil })
local sys = require "lookout.sys"
local Days = require "lookout.analytics.days"

local M = { ab = { on = false }, st = { on = false }, upstream = nil }
local L, P, ONESHOT
local up_at = -1e9
function M.init(L_)
  L, P = L_, L_.P
  ONESHOT = L.cfg.oneshot
  M.upstream, up_at = nil, -1e9
end
function M.reload() up_at = -1e9 end

local ab_try, wired, empty_n = 0, false, 0
local EMPTY_WAIT = { 300, 900, 3600 }
-- AdGuard Home in place of the built-in list (adguard_setup.lua): can this router take it, and how
-- big is it (the package feed's figures, asked every 6 hours; the checks themselves are cheap)
local offer, offer_at, sized_at = nil, -1e9, -1e9
local function is_abl_active(abl)
  return type(abl) == "table" and abl.installed and (abl.active or abl.engine_running or abl.paused or abl.busy)
end
local function is_ag_active(ag)
  return type(ag) == "table" and ag.installed and ag.running
end
function M.active_engine(L_, probe_st)
  local abl, ag = L_ and L_.adblock_lean, L_ and L_.adguard
  if is_ag_active(ag) and (tonumber(ag.dns_port) == 53 or not is_abl_active(abl)) then return "adguard" end
  if is_abl_active(abl) then return "adblock-lean-plus" end
  if type(abl) == "table" and abl.installed and not (type(ag) == "table" and ag.installed) then return "adblock-lean-plus" end
  if type(ag) == "table" and ag.installed and not (type(abl) == "table" and abl.installed) then return "adguard" end
  if type(abl) == "table" and abl.installed then return "adblock-lean-plus" end
  if type(ag) == "table" and ag.installed then return "adguard" end
  return (type(probe_st) == "table" and probe_st.engine) or "hosts"
end
local function adguard_offer(t, s)
  if ONESHOT or L.cfg.topology == "ap" then return nil end
  if s.engine == "adguard" or (L.adblock_lean and L.adblock_lean.installed) or (L.adguard and L.adguard.installed) then return nil end
  local AG = require "lookout.adguard_setup"
  if t - offer_at < 600 then
    -- free memory changes by the minute: read it every time (the other checks every 10 minutes).
    -- Refused below 120 MB free, offered again above 135, so it does not flip near the line
    if offer and (offer.can or offer.why == "memory") then
      local kb = tonumber(((sys.readf("/proc/meminfo") or ""):match("MemAvailable:%s*(%d+)")) or "")
      if kb then
        local ok = kb >= AG.FREE_KB + (offer.can and 0 or 15 * 1024)
        offer.mem_free_bytes, offer.can, offer.why = kb * 1024, ok, (not ok) and "memory" or nil
      end
    end
    return offer
  end
  local sizes = t - sized_at > 21600
  local ok, r = pcall(AG.offer, L.cfg, { probe_sizes = sizes })
  if sizes then sized_at = t end
  offer_at = t
  -- shown on OpenWrt with a package manager only: elsewhere it is never possible, nothing to say
  local shown = ok and r and (r.ok or ({ flash = 1, ram = 1, memory = 1, firewall = 1, dns_port = 1, port_3000 = 1 })[r.why or ""])
  offer = shown and { can = r.ok == true, why = r.why, download_bytes = r.download_bytes, installed_bytes = r.installed_bytes, free_bytes = r.free_bytes,
                     mem_bytes = r.mem_bytes, mem_free_bytes = r.mem_free_bytes, mem_need_bytes = r.mem_need_bytes } or nil
  return offer
end
local function adblock_tick(t)
  local abl = L.adblock_lean
  local ag = L.adguard
  local s = L.probes.adblock:status() or { on = false, allow = {} }
  local active_eng = M.active_engine(L, s)
  local abl_on = (active_eng == "adblock-lean-plus") and abl and abl.installed
  local ag_on = (active_eng == "adguard") and ag and ag.installed
  if type(abl) == "table" then abl.in_use = (active_eng == "adblock-lean-plus") end
  if type(ag) == "table" then ag.in_use = (active_eng == "adguard") end
  -- an install set up before the list was in dnsmasq's config: wire it once, when it is on (unless adblock-lean-plus or AdGuard owns filtering)
  if not wired and not ONESHOT and not abl_on and not ag_on and s.on and L.probes.adblock.wire then wired = true; pcall(L.probes.adblock.wire, L.probes.adblock) end
  local top = {}
  if abl_on and type(abl.top) == "table" and #abl.top > 0 then
    top = abl.top
  elseif ag_on and type(ag.top) == "table" and #ag.top > 0 then
    top = ag.top
  else
    for d, n in pairs(Days.DAY.blk or {}) do top[#top + 1] = { d, n } end
    table.sort(top, function(a, b) return a[2] > b[2] end); while #top > 10 do table.remove(top) end
  end
  local upd = abl_on and (abl.updated or s.updated) or s.updated
  M.st = s
  if not sys.replay and not ONESHOT and L.cfg.topology ~= "ap" and t - up_at >= 60 then
    up_at = t
    local ok, u = pcall(require("lookout.dns_provider").read, L.cfg)
    if ok then M.upstream = u end
  end
  local today_blk = abl_on and (abl.today or P.today.blocked or 0) or (ag_on and (ag.today or P.today.blocked or 0) or (P.today.blocked or 0))
  M.ab = { on = abl_on and abl.active or (ag_on and (ag.running and ag.protection) or s.on),
         count = abl_on and (abl.entries or 0) or (ag_on and (ag.filters_count or 0) or (s.count or 0)),
         updated = upd, busy = abl_on and abl.busy or s.busy, msg = s.msg,
         allow = abl_on and (abl.allow or {}) or s.allow,
         today = today_blk, top = top, adguard = adguard_offer(t, s),
         engine = active_eng }
  -- AdGuard Home keeps its lists in RAM on OpenWrt but their dates in its settings: after a
  -- reboot it has no rules yet looks fresh, and its own retry at boot (before the WAN is up)
  -- fails, then waits a day. Empty lists are asked for again after 5, 15, then every 60 minutes
  -- (a list that stays empty: its address is gone, or the line is down for long).
  local empty = s.engine == "adguard" and s.lists and #s.lists > 0 and s.count == 0
  if not empty then empty_n = 0 end
  local wait = empty and (EMPTY_WAIT[math.max(empty_n, 1)] or EMPTY_WAIT[#EMPTY_WAIT]) or 1800
  if not abl_on and M.ab.on and not M.ab.busy and s.managed ~= false and not ONESHOT and t - ab_try > wait and
     (empty or not upd or t - upd > 172800 or (t - upd > 72000 and sys.date("%H") == "04")) then
    ab_try = t; if empty then empty_n = empty_n + 1 end
    L.probes.adblock:update()
  end
end
M.tick = adblock_tick

return M
