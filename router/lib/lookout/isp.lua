-- isp: who the internet provider is, when the config and the profile name none (state wan.isp).
-- Public:
--   addrs(wan) -> the WAN's public addresses to look up, best first: the IPv4 address unless it is
--                 private or carrier-grade NAT, the global IPv6 address, then the delegated IPv6
--                 prefix (behind carrier-grade NAT with PPPoE the prefix is often the only one)
--   realm(login) -> the domain of a PPPoE login ("x@airtelbroadband.in" -> "airtelbroadband.in")
--   detect(wan, where, realm) -> name | nil, how ("geo", "range" or "login")
--     where: geo.where (ip -> cc, owner), nil when geo.bin is not there
--     realm: the PPPoE login's domain, nil when the WAN is not PPPoE
-- The geo.bin owner of the address comes first. Without geo.bin, a few providers are known by
-- their IPv6 range or their PPPoE login domain. No match: nil, and the dashboard says "your
-- internet provider".
local U = require "lookout.util"
local M = {}

-- providers known without geo.bin: their IPv6 blocks (first 32 bits, prefix length up to 32)
M.V6 = {
  { 0x2401, 0x4900, 32, "Airtel" },   -- AS45609
  { 0x2405, 0x0200, 29, "Jio" },      -- AS55836
}
-- and the domain of their PPPoE logins
M.REALMS = { ["airtelbroadband.in"] = "Airtel" }

function M.public4(ip)
  if type(ip) ~= "string" then return false end
  local a, b = ip:match("^(%d+)%.(%d+)%.%d+%.%d+$")
  a, b = tonumber(a), tonumber(b)
  if not (a and b) then return false end
  return not (a == 0 or a == 10 or a == 127 or (a == 172 and b >= 16 and b < 32) or (a == 192 and b == 168)
    or (a == 100 and b >= 64 and b < 128) or (a == 169 and b == 254) or a >= 224)
end

local function global6(ip) return type(ip) == "string" and ip:match("^[23]%x*:") ~= nil end

function M.addrs(wan)
  local out = {}
  if type(wan) ~= "table" then return out end
  if M.public4(wan.ip4) then out[#out + 1] = wan.ip4 end
  if global6(wan.ip6) then out[#out + 1] = U.full6(wan.ip6) end
  local p = type(wan.prefix6) == "string" and wan.prefix6:match("^([^/]+)")
  if global6(p) then out[#out + 1] = U.full6(p) end
  return out
end

function M.realm(login)
  local d = type(login) == "string" and login:match("@([%w%.%-]+)$")
  return d and d:lower() or nil
end

-- the provider whose IPv6 block holds a full-form address (as U.full6 writes it)
local function inrange(ip)
  local g1, g2 = tonumber(ip:sub(1, 4), 16), tonumber(ip:sub(6, 9), 16)
  if not (g1 and g2) or #ip ~= 39 then return nil end
  for _, r in ipairs(M.V6) do
    local keep = r[3] - 16                                  -- bits of the second group that must match
    local unit = 2 ^ (16 - keep)
    if g1 == r[1] and math.floor(g2 / unit) == math.floor(r[2] / unit) then return r[4] end
  end
  return nil
end

function M.detect(wan, where, realm)
  local list = M.addrs(wan)
  if where then
    for _, ip in ipairs(list) do
      local ok, _, owner = pcall(where, ip)
      if ok and type(owner) == "string" and owner ~= "" then return owner, "geo" end
    end
  end
  for _, ip in ipairs(list) do
    if ip:find(":", 1, true) then local n = inrange(ip); if n then return n, "range" end end
  end
  local n = realm and M.REALMS[realm]
  if n then return n, "login" end
  return nil
end

function M.norm(raw_isp, raw_org, raw_as)
  local cand = (raw_isp and raw_isp ~= "" and raw_isp) or (raw_org and raw_org ~= "" and raw_org) or (raw_as or "")
  cand = tostring(cand):gsub("^AS%d+%s+", ""):gsub("^%s+", ""):gsub("%s+$", "")
  if cand == "" then return nil, nil end
  local low = (tostring(raw_isp or "") .. " " .. tostring(raw_org or "") .. " " .. tostring(raw_as or "")):lower()
  if low:find("excitel", 1, true) then return "Excitel", "Excitel" end
  if low:find("reliance jio", 1, true) or low:find("jiofiber", 1, true) then return "JioFiber", "Jio" end
  if low:find("airtel", 1, true) or low:find("bharti", 1, true) then return "Airtel", "Airtel" end
  if low:find("atria convergence", 1, true) or low:match("%f[%a]act%f[%A]") then return "ACT Fibernet", "ACT" end
  if low:find("bsnl", 1, true) or low:find("bharat sanchar", 1, true) then return "BSNL", "BSNL" end
  if low:find("tata play", 1, true) or low:find("tata teleservices", 1, true) or low:find("tata communications", 1, true) then return "Tata Play Fiber", "Tata" end
  if low:find("hathway", 1, true) then return "Hathway", "Hathway" end
  if low:find("vodafone", 1, true) then return "Vi", "Vi" end
  if low:find("tikona", 1, true) then return "Tikona", "Tikona" end
  if low:find("you broadband", 1, true) then return "YOU Broadband", "YOU Broadband" end
  if low:find("alliance broadband", 1, true) then return "Alliance Broadband", "Alliance" end
  local short = cand:gsub("%s+Private Limited$", ""):gsub("%s+Pvt%.?%s*Ltd%.?$", ""):gsub("%s+Limited$", ""):gsub("%s+Ltd%.?$", ""):gsub("%s+Inc%.?$", ""):gsub("%s+LLC$", ""):gsub("%s+Corp%.?$", ""):gsub(",+$", ""):gsub("%s+$", "")
  if short == "" then short = cand end
  return short, short
end

local isp_cache, isp_try, fetcher = nil, 0, nil
local function fetch_json(url)
  if not fetcher then
    if (sys.run("command -v curl 2>/dev/null") or "") ~= "" then fetcher = "curl"
    elseif (sys.run("command -v uclient-fetch 2>/dev/null") or "") ~= "" then fetcher = "uclient-fetch"
    elseif (sys.run("command -v wget 2>/dev/null") or "") ~= "" then fetcher = "wget"
    else fetcher = "none" end
  end
  local cmd
  if fetcher == "curl" then cmd = "curl -fsSL --connect-timeout 3 --max-time 4 '" .. url .. "' 2>/dev/null"
  elseif fetcher == "uclient-fetch" then cmd = "uclient-fetch -qO- -T 4 '" .. url .. "' 2>/dev/null"
  elseif fetcher == "wget" then cmd = "wget -qO- -T 4 '" .. url .. "' 2>/dev/null"
  else return nil end
  local raw = sys.run(cmd)
  if not raw or raw == "" then return nil end
  local ok, d = pcall(sys.json.parse, raw)
  return ok and type(d) == "table" and d or nil
end

function M.fetch_auto(wan, run_dir, t)
  local wan_ip = wan and (wan.ip4 or wan.ip)
  if not isp_cache and run_dir then
    local cached = sys.loadjson(run_dir .. "/isp.json")
    if type(cached) == "table" and cached.name then isp_cache = cached end
  end
  local c = isp_cache
  local need = not c or (wan_ip and c.wan_ip and c.wan_ip ~= wan_ip) or ((t or 0) - (c.ts or 0) >= 21600)
  if need and (t - isp_try >= 50) then
    isp_try = t
    local ri, ro, ra, pub_ip, cc
    local d = fetch_json("https://ipleak.net/json/")
    if d and d.isp_name and d.isp_name ~= "" then
      ri, ra, pub_ip, cc = d.isp_name, d.as_number and ("AS" .. tostring(d.as_number)) or nil, d.ip, d.country_code
    else
      d = fetch_json("https://ifconfig.co/json")
      if d and d.asn_org and d.asn_org ~= "" then
        ro, ra, pub_ip, cc = d.asn_org, d.asn, d.ip, d.country_iso
      else
        d = fetch_json("http://ip-api.com/json/?fields=status,isp,org,as,countryCode,query")
        if d and d.status == "success" then
          ri, ro, ra, pub_ip, cc = d.isp, d.org, d.as, d.query, d.countryCode
        else
          d = fetch_json("https://ipwho.is/")
          if d and d.success then
            local cn = type(d.connection) == "table" and d.connection or {}
            ri, ro, pub_ip, cc = cn.isp, cn.org, d.ip, d.country_code
          end
        end
      end
    end
    local name, org = M.norm(ri, ro, ra)
    if name then
      isp_cache = { name = name, org = org, wan_ip = wan_ip, pub_ip = pub_ip, cc = cc, ts = math.floor(t) }
      if run_dir then sys.writef(run_dir .. "/isp.json", sys.json.stringify(isp_cache)) end
    end
  end
  if isp_cache then return isp_cache.name, isp_cache.org end
  return nil, nil
end

return M
