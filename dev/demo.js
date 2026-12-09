/* Lookout-JIDU GitHub Pages interactive demo shim.
 * Intercepts fetch() calls to api/x?... and /lt/... with realistic synthetic router data,
 * without touching router runtime files. */
(() => {
  const T0 = Date.now() / 1000;
  let seed = 42;
  const rnd = () => {
    seed = (seed * 1664525 + 1013904223) >>> 0;
    return seed / 4294967296;
  };
  const rInt = (a, b) => Math.floor(a + rnd() * (b - a + 1));

  // Pre-seed demo auth cookie so the dashboard loads directly without an access-key prompt.
  try {
    if (!document.cookie.includes('nd_key=')) {
      document.cookie = 'nd_key=demo; path=/; max-age=86400; SameSite=Lax';
    }
  } catch {}

  const BASE_DEVS = [
    { mac: '96:bf:af:10:01:24', ip: '192.168.2.124', host: 'Galaxy-S23', band: 5, ssid: 'Lookout-5G', channel: 36, sig: -52, link_tx: 2401.9, link_rx: 1729.6, baseDown: 28e6 },
    { mac: 'c8:7f:54:10:02:17', ip: '192.168.2.217', host: 'Workstation-PC', wired: true, port: 'lan2', baseDown: 145e6 },
    { mac: '62:be:31:10:03:05', ip: '192.168.2.105', host: 'MacBook-Pro', band: 5, ssid: 'Lookout-5G', channel: 36, sig: -58, link_tx: 1200.9, link_rx: 960.4, baseDown: 18e6 },
    { mac: '38:9b:73:10:04:08', ip: '192.168.2.108', host: 'Living-room-TV', band: 5, ssid: 'Lookout-5G', channel: 36, sig: -47, link_tx: 585.0, link_rx: 433.3, baseDown: 24e6 },
    { mac: 'ce:fd:95:10:05:48', ip: '192.168.2.148', host: 'OnePlus-Nord', band: 5, ssid: 'Lookout-5G', channel: 36, sig: -61, link_tx: 866.7, link_rx: 650.0, baseDown: 4.2e6 },
    { mac: 'b0:4e:26:10:06:10', ip: '192.168.2.110', host: 'Archer_C1200', wired: true, port: 'lan4', baseDown: 9.5e6 },
    { mac: '70:4f:57:10:07:11', ip: '192.168.2.111', host: 'Studio-Laptop', wired: true, port: 'lan4', md: { via: 'Archer_C1200', mf: 'Dell' }, baseDown: 14e6 },
    { mac: 'd6:49:3c:10:08:12', ip: '192.168.2.112', host: 'Kitchen-iPad', band: 5, ssid: 'Lookout-5G', channel: 36, sig: -66, link_tx: 866.7, link_rx: 720.6, md: { m: 'iPad13,18', mf: 'Apple', s: ['companion'] }, baseDown: 1.8e6 },
    { mac: '3e:72:1f:10:09:15', ip: '192.168.2.115', host: 'Bedroom-Speaker', band: 2.4, ssid: 'Lookout-2.4G', channel: 6, sig: -73, link_tx: 144.4, link_rx: 72.2, md: { m: 'Nest Mini', mf: 'Google', s: ['cast'] }, baseDown: 6e5 },
    { mac: 'd8:d6:68:10:10:19', ip: '192.168.2.119', host: 'Smart-Plug', band: 2.4, ssid: 'Lookout-2.4G', channel: 6, sig: -59, link_tx: 58.5, link_rx: 21.7, baseDown: 1.2e4 },
  ];

  const DOMS = {
    '192.168.2.124': [['www.google.com', 142], ['api.whatsapp.net', 64], ['i.instagram.com', 52], ['graph.facebook.com', 38], ['play.googleapis.com', 29]],
    '192.168.2.217': [['api.github.com', 210], ['cache8-del1.steamcontent.com', 420], ['gateway.discord.gg', 65], ['github.com', 112], ['www.cloudflare.com', 40]],
    '192.168.2.105': [['api.anthropic.com', 190], ['github.com', 96], ['www.google.com', 74], ['gateway.icloud.com', 41], ['open.spotify.com', 28]],
    '192.168.2.108': [['www.youtube.com', 180], ['rr4---sn-ci5gup.googlevideo.com', 155], ['www.netflix.com', 45]],
    '192.168.2.148': [['i.instagram.com', 88], ['g.whatsapp.net', 54], ['www.youtube.com', 40], ['time.android.com', 12]],
    '192.168.2.111': [['github.com', 74], ['teams.microsoft.com', 48], ['www.google.com', 33]],
    '192.168.2.112': [['www.youtube.com', 52], ['gateway.icloud.com', 20], ['open.spotify.com', 18]],
    '192.168.2.115': [['clients3.google.com', 26], ['open.spotify.com', 19]],
    '192.168.2.119': [['a1.tuyain.com', 12]],
  };

  const APP_MAP = {
    steam: 'Steam', discord: 'Discord', microsoft: 'Microsoft', teams: 'Microsoft',
    anthropic: 'Claude', github: 'GitHub', google: 'Google', googleapis: 'Google',
    icloud: 'iCloud', youtube: 'YouTube', googlevideo: 'YouTube', netflix: 'Netflix',
    instagram: 'Instagram', facebook: 'Facebook', whatsapp: 'WhatsApp', spotify: 'Spotify',
    cloudflare: 'Cloudflare', tuya: 'Tuya',
  };

  const appOf = dom => {
    for (const [k, v] of Object.entries(APP_MAP)) {
      if (dom.includes(k)) return v;
    }
    return null;
  };

  const makeSeries = (n, step, peak) => {
    const d = [], u = [], w = [], c = [];
    const now = Date.now() / 1000;
    for (let i = 0; i < n; i++) {
      const h = (((now - (n - i) * step) / 3600) + 5.5) % 24;
      let b = 2.0 + rnd() * 4.5;
      if ((h >= 19 && h < 23.5) || (h >= 7 && h < 11)) {
        b += rnd() < 0.4 ? (24 + rnd() * peak) : (8 + rnd() * 28);
      }
      d.push(Number(b.toFixed(1)));
      u.push(Number((b * 0.14 + rnd() * 3).toFixed(1)));
      w.push(Number((b * 1.12).toFixed(1)));
      c.push(Math.round(720 + b * 4.2 + rnd() * 180));
    }
    return { d, u, w, c };
  };

  const HIST = {
    h1: makeSeries(60, 60, 185),
    d1: makeSeries(144, 600, 185),
    w1: makeSeries(168, 3600, 140),
    m1: makeSeries(120, 21600, 110),
  };
  const STEP_SEC = { h1: 60, d1: 600, w1: 3600, m1: 21600 };
  HIST.tot = {};
  for (const [k, h] of Object.entries(HIST)) {
    if (k === 'tot') continue;
    const sum = arr => arr.reduce((a, b) => a + b, 0);
    HIST.tot[k] = {
      rx: Math.round(sum(h.d) * 1e6 / 8 * STEP_SEC[k]),
      tx: Math.round(sum(h.u) * 1e6 / 8 * STEP_SEC[k]),
      w: Math.round(sum(h.w) * 1e6 / 8 * STEP_SEC[k]),
      span: k === 'm1' ? 14 * 86400 : h.d.length * STEP_SEC[k],
    };
  }

  const names = { '96:bf:af:10:01:24': 'Samsung Galaxy S23', 'c8:7f:54:10:02:17': 'RYZEN-PC', 'b0:4e:26:10:06:10': 'TP-Link Archer C1200' };
  const blocked = {};
  const caps = {};
  const feed = [];

  const AG = {
    installed: true,
    running: true,
    enabled: true,
    web_port: 3000,
    dns_port: 53,
    mode: 'Direct (:53)',
    protection: true,
    filtering: true,
    safebrowsing: true,
    parental: false,
    safesearch: false,
    querylog: true,
    cache_mb: 8,
    filters_count: 3,
    upstreams: ['https://dns.cloudflare.com/dns-query'],
  };

  const AB = { on: false, busy: false, allow: ['spclient.wg.spotify.com'] };
  const ABTOP = [
    ['graph.facebook.com', 64],
    ['mobile.events.data.microsoft.com', 38],
    ['googleads.g.doubleclick.net', 31],
    ['app-measurement.com', 24],
    ['analytics.tiktok.com', 18],
  ];

  const WIFI = {
    rooms: [
      { n: 'Living room', r: { 5: { sig: -42, link: 1201, rt: 1.8, dev: '96:bf:af:10:01:24', t: Math.floor(T0 - 7200) }, '2.4': { sig: -36, dev: '96:bf:af:10:01:24', t: Math.floor(T0 - 7200) } } },
      { n: 'Bedroom', r: { 5: { sig: -61, link: 866, rt: 3.4, dev: '96:bf:af:10:01:24', t: Math.floor(T0 - 3600) } } },
      { n: 'Study', r: { 5: { sig: -68, link: 480, rt: 6.2, dev: '96:bf:af:10:01:24', t: Math.floor(T0 - 1800) }, '2.4': { sig: -55, dev: '96:bf:af:10:01:24', t: Math.floor(T0 - 1800) } } },
      { n: 'Balcony', r: {} },
    ],
    txp: 1040,
    txr: 12,
  };

  const EVENTS = [
    [Math.floor(T0 - 7200), null, 'reboot', 'Router uptime healthy on OpenWrt SNAPSHOT.'],
    [Math.floor(T0 - 3600), '96:bf:af:10:01:24', 'join', 'Connected to Lookout-5G at -52 dBm on channel 36.'],
    [Math.floor(T0 - 1800), 'c8:7f:54:10:02:17', 'warn', 'Heavy download burst: 148 Mbps.'],
    [Math.floor(T0 - 900), '3e:72:1f:10:09:15', 'warn', 'Weak signal: -73 dBm on 2.4 GHz.'],
    [Math.floor(T0 - 420), 'ce:fd:95:10:05:48', 'join', 'Connected to Lookout-5G at -61 dBm on channel 36.'],
  ];

  const dateKey = d => {
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    return `${y}-${m}-${day}`;
  };

  const recentDays = n => {
    const out = [];
    const now = new Date();
    for (let i = n - 1; i >= 0; i--) {
      const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() - i);
      out.push(dateKey(d));
    }
    return out;
  };

  function buildState() {
    const now = Date.now() / 1000;
    const elapsed = Math.max(0, now - T0);
    let totDown = 0;
    let totUp = 0;
    const appTotals = {};

    const devices = BASE_DEVS.map(src => {
      const jitter = 0.78 + rnd() * 0.44;
      const isBlocked = !!blocked[src.mac];
      const down = isBlocked ? 0 : Math.round(src.baseDown * jitter);
      const up = isBlocked ? 0 : Math.round(down * (src.mac === '62:be:31:10:03:05' ? 0.4 : 0.11));
      totDown += down;
      totUp += up;

      const doms = DOMS[src.ip] || [];
      const appCounts = {};
      for (const [dm, cnt] of doms) {
        const a = appOf(dm);
        if (a) {
          appCounts[a] = (appCounts[a] || 0) + cnt;
          appTotals[a] = (appTotals[a] || 0) + cnt;
        }
      }
      const apps = Object.entries(appCounts).sort((a, b) => b[1] - a[1]);
      const ua = apps.slice(0, 4).map(([name], i) => [name, i < 2 ? rInt(1, 5) : 0, Math.floor(now - (i < 2 ? 0 : rInt(30, 300))), 0]);

      const spark = Array.from({ length: 30 }, () => Number(((src.baseDown / 1e6) * (0.7 + rnd() * 0.6)).toFixed(2)));
      const act = Array.from({ length: 24 }, (_, h) => Number((((src.baseDown / 1e6) * (h > 8 ? 0.45 : 0.1)) * (0.5 + rnd())).toFixed(2)));
      const sig = src.wired ? null : src.sig + rInt(-2, 2);
      const sigh = src.wired ? [] : Array.from({ length: 30 }, () => src.sig + rInt(-4, 4));

      return {
        mac: src.mac,
        ip: src.ip,
        host: src.host,
        name: names[src.mac] || null,
        band: src.wired ? 'wired' : src.band,
        wired: !!src.wired,
        port: src.port || null,
        channel: src.channel || null,
        ssid: src.ssid || null,
        sig,
        link_tx: src.link_tx || null,
        link_rx: src.link_rx || null,
        inactive: rInt(20, 2400),
        conn: Math.round(120 + src.baseDown / 1e5 + rInt(5, 60)),
        down,
        up,
        retry: src.wired ? 0 : (sig && sig < -70 ? 4 : 0),
        spark,
        act,
        sigh,
        first: Math.floor(T0 - 65000),
        blocked: isBlocked,
        blk: rInt(25, 320),
        doms,
        apps,
        flows: doms.slice(0, 4).map(([,], idx) => [`104.18.${rInt(10, 40)}.${idx + 20}`, idx % 2 === 0 ? 'tcp' : 'udp', 443, rInt(1024, 150000)]),
        using: {
          apps: ua,
          ips: doms.length * 3 + rInt(2, 12),
          sites: doms.slice(0, 2).map(([dm]) => [dm, rInt(1, 5)]),
          p2p: src.ip === '192.168.2.217' ? [6881, 42] : null,
          cast: src.ip === '192.168.2.108' ? { from: '62:be:31:10:03:05', kind: 'AirPlay' } : null,
          castto: src.ip === '62:be:31:10:03:05' ? { to: '38:9b:73:10:04:08', kind: 'AirPlay' } : null,
        },
        md: src.md || null,
      };
    });

    if (feed.length === 0 || rnd() < 0.75) {
      const sample = BASE_DEVS[rInt(0, BASE_DEVS.length - 2)];
      const dl = DOMS[sample.ip] || [['www.google.com', 10]];
      const dm = dl[rInt(0, dl.length - 1)][0];
      feed.push([Math.floor(now), sample.ip, dm, rnd() < 0.8 ? 'tcp' : 'udp', 443, rInt(1200, 3200000)]);
      if (feed.length > 60) feed.shift();
    }

    const dnsToday = 14820 + Math.floor(elapsed * 2.5);
    const agBlockedToday = AG.running && AG.protection ? 1842 + Math.floor(elapsed * 0.4) : 0;
    const cpuVal = Number((6.5 + rnd() * 5.5).toFixed(1));

    return {
      you: '192.168.2.124',
      v: '0.9.10-demo',
      ts: Math.floor(now),
      router: {
        model: 'JioRouter AX6000 (JIDU6J11 Series)',
        fw: 'OpenWrt SNAPSHOT (Demo)',
        soc: 'ARMv8 Processor rev 0',
        uptime: Math.floor(54961 + elapsed),
        cpu: cpuVal,
        mem_total: 442228,
        mem_avail: 148200 + rInt(-4000, 4000),
        load: '0.42',
        conntrack: 940 + rInt(-30, 80),
        conntrack_max: 27648,
        lan_ip: '192.168.2.1',
        lan_if: 'br-lan',
        port: 8080,
        cpu_hist: Array.from({ length: 60 }, () => Number((5 + rnd() * 8).toFixed(1))),
        mem_hist: Array.from({ length: 60 }, () => Number((64 + rnd() * 3).toFixed(1))),
        flash: { used: 137248, total: 24593744, free: 23181872 },
        ramdisk: { used: 62548, total: 221112, free: 158564 },
        ssh: { ok: true, port: 22, listening: true, iface: 'LAN', checked: Math.floor(now - 20), sw: 'OpenWrt SNAPSHOT' },
        nd: { data_kb: 5739, httpd_kb: 1220, tmp_kb: 315, collector_kb: 13196 },
      },
      wan: {
        ifname: 'pppoe-wan',
        ip: '203.0.113.42',
        peer: '203.0.113.1',
        isp: 'Excitel',
        isp_org: 'Excitel',
        down: totDown,
        up: totUp,
        today_rx: Math.round(14.8e9 + elapsed * (totDown / 8)),
        today_tx: Math.round(2.4e9 + elapsed * (totUp / 8)),
        spark: Array.from({ length: 60 }, () => Number(((totDown / 1e6) * (0.8 + rnd() * 0.4)).toFixed(1))),
        lat: {
          cf: Number((4.0 + rnd() * 1.1).toFixed(2)),
          g: Number((2.8 + rnd() * 0.9).toFixed(2)),
          isp: Number((2.5 + rnd() * 0.8).toFixed(2)),
        },
      },
      radios: [
        { band: 5, ifname: 'phy1-ap0', ssid: 'Lookout-5G', channel: 36, txpower: 30, width: 160 },
        { band: 2.4, ifname: 'phy0-ap0', ssid: 'Lookout-2.4G', channel: 6, txpower: 24, width: 40 },
      ],
      hist: HIST,
      devices,
      offline: [
        { mac: '78:ed:bc:10:99:17', last: Math.floor(now - 7200), name: 'Guest Phone', host: 'Pixel-8', ip: '192.168.2.196', blocked: !!blocked['78:ed:bc:10:99:17'] },
        { mac: '8e:26:73:10:99:1e', last: Math.floor(now - 24500), name: null, host: 'Kindle-Paperwhite', ip: '192.168.2.188', blocked: false },
      ],
      retry: { 5: [0, 0, 1, 0, 1, 2, 3], 2.4: [0, 0, 0, 1, 0, 1, 1] },
      dns: {
        today: dnsToday,
        cached: Math.floor(dnsToday * 0.62),
        fwd: Math.floor(dnsToday * 0.38),
        fail: 4,
        logging: true,
        adguard: AG.installed,
        apps: Object.entries(appTotals).sort((a, b) => b[1] - a[1]),
      },
      feed: [...feed],
      sync: { on: false },
      adblock: {
        on: AB.on,
        busy: false,
        count: AB.on ? 80608 - AB.allow.length : 0,
        updated: Math.floor(now - 10800),
        today: agBlockedToday,
        top: ABTOP.filter(([d]) => !AB.allow.includes(d)),
        allow: AB.allow,
        msg: null,
      },
      adguard: {
        ...AG,
        doh: AG.upstreams.some(u => u.startsWith('https://')),
        today: agBlockedToday,
        total: dnsToday,
        cached: Math.floor(dnsToday * 0.62),
        fwd: Math.floor(dnsToday * 0.38),
        top: ABTOP,
      },
      days: recentDays(7),
      events: EVENTS,
    };
  }

  let pqStart = 0;
  function buildInsights(withMap) {
    const days = {};
    const dates = recentDays(30);
    const now = new Date();
    const GEOAPP = {
      YouTube: [['IN', 'Jio', 0.55], ['IN', 'Google', 0.4], ['SG', 'Google', 0.05]],
      Steam: [['IN', 'Valve', 0.35], ['SG', 'Valve', 0.45], ['US', 'Akamai', 0.2]],
      GitHub: [['US', 'GitHub', 0.5], ['US', 'Fastly', 0.3], ['IN', 'Cloudflare', 0.2]],
      Claude: [['US', 'Google', 0.65], ['US', 'Cloudflare', 0.35]],
      Instagram: [['IN', 'Meta', 0.7], ['SG', 'Meta', 0.3]],
      WhatsApp: [['IN', 'Meta', 0.6], ['SG', 'Meta', 0.4]],
      Excitel: [['IN', 'Excitel', 1.0]],
    };

    dates.forEach((dt, idx) => {
      const isToday = idx === dates.length - 1;
      const lastH = isToday ? now.getHours() : 23;
      const p = Array(24).fill(0), pn = Array(24).fill(0), pl = Array(24).fill(0), ii = Array(24).fill(0), ia = Array(24).fill(0);
      for (let h = 0; h <= lastH; h++) {
        const evening = h >= 19 && h <= 23;
        const n = 120;
        const base = 7 + ((idx * 7 + h) % 5) + (evening ? 8 : 0) + (idx % 6 === 2 && evening ? 12 : 0);
        p[h] = Number((base * n).toFixed(1));
        pn[h] = n;
        pl[h] = evening && (idx + h) % 9 === 0 ? 2 : 0;
        ii[h] = Number(((2.5 + (h % 3) * 0.5) * n).toFixed(1));
        ia[h] = n;
      }

      const dev = {};
      BASE_DEVS.slice(0, 5).forEach((d, di) => {
        const hrs = Array.from({ length: 24 }, (_, h) => (h <= lastH && h >= 7 && ((h + di + idx) % 3 !== 0)) ? 12 + ((h * 7 + di * 13) % 45) : 0);
        dev[d.mac] = { h: hrs, s: { YouTube: 320 + di * 80, GitHub: 180 + idx * 4, Instagram: 210 } };
      });

      const geo = { v: 2, c: {}, o: {}, ca: {}, dg: {}, sr: { lat: 950e6, rdns: 420e6, hdr: 280e6, reg: 190e6 }, ai: 110e6 };
      for (const [app, list] of Object.entries(GEOAPP)) {
        for (const [cc, org, share] of list) {
          const b = Math.round((4e8 + idx * 1e7) * share);
          geo.c[cc] = (geo.c[cc] || 0) + b;
          geo.o[org] = (geo.o[org] || 0) + b;
          geo.ca[cc] = geo.ca[cc] || {};
          geo.ca[cc][app] = (geo.ca[cc][app] || 0) + b;
        }
      }
      BASE_DEVS.slice(0, 4).forEach(d => {
        geo.dg[d.mac] = { c: { IN: 620e6, SG: 110e6, US: 85e6 }, o: { Excitel: 90e6, Google: 280e6, Meta: 160e6, Cloudflare: 110e6, Amazon: 75e6 }, ai: 90e6 };
      });

      days[dt] = { p, pn, pl, i: ii, ia, dev, geo, rx: Math.round((14e9 + (idx % 5) * 4.5e9) * ((lastH + 1) / 24)) };
    });

    const out = [
      [Math.floor(T0 - 18 * 86400), Math.floor(T0 - 18 * 86400 + 480), 'power', 'boot'],
      [Math.floor(T0 - 9 * 86400), Math.floor(T0 - 9 * 86400 + 210), 'drop', 'noinet'],
      [Math.floor(T0 - 3 * 86400), Math.floor(T0 - 3 * 86400 + 140), 'restart', 'boot'],
    ];

    const outObj = {
      v: 1,
      days,
      out,
      now: {
        t: Math.floor(Date.now() / 1000),
        c: { IN: 24e8, SG: 4.2e8, US: 3.1e8, DE: 1.2e8 },
        ca: {},
        top: [
          { d: 'rr4---sn-ci5gup.googlevideo.com', s: 900, cc: 'IN', h: 'rdns', ms: 5, k: 'DEL', o: 'Google' },
          { d: 'api.github.com', s: 420, cc: 'US', h: 'hdr', ms: 168, o: 'GitHub' },
          { d: 'i.instagram.com', s: 340, cc: 'IN', h: 'lat', ms: 14, o: 'Meta' },
          { d: 'valve904.steamcontent.com', s: 680, cc: 'SG', h: 'regl', ms: 58, o: 'Valve' },
          { d: '104.18.9.40', s: 210, cc: 'IN', h: 'hdr', ms: 4, k: 'DEL', o: 'Cloudflare' },
        ],
      },
    };
    if (withMap) {
      if (!pqStart) pqStart = Date.now() / 1000;
      const done = Math.min(24, 10 + Math.floor((Date.now() / 1000 - pqStart) / 2));
      outObj.pq = { todo: 24 - done, done, t: Math.floor(Date.now() / 1000), t0: Math.floor(pqStart) };
    }
    return outObj;
  }

  function buildDay(date) {
    const dev = {};
    BASE_DEVS.slice(0, 7).forEach((d, idx) => {
      const domEntries = DOMS[d.ip] || [['www.google.com', 12]];
      const dom = {};
      const app = {};
      domEntries.forEach(([dm, cnt]) => {
        const scaled = cnt * (6 + (idx % 4));
        dom[dm] = scaled;
        const a = appOf(dm);
        if (a) app[a] = (app[a] || 0) + scaled;
      });
      dev[d.mac] = { b: Math.round(d.baseDown * 280), q: Object.values(dom).reduce((a, b) => a + b, 0), dom, app };
    });
    return { day: date, dev, rx: 14820000000, tx: 2410000000, dns: 18420, blocked: 1842 };
  }

  function buildWifi(op, body) {
    if (op === 'wifi_save') {
      const n = String(body.room || 'Room').slice(0, 32);
      let r = WIFI.rooms.find(x => x.n === n);
      if (!r) { r = { n, r: {} }; WIFI.rooms.push(r); }
      if (!body.only) {
        r.r[String(body.band || '5')] = {
          sig: Math.round(body.sig || -58),
          link: body.link || null,
          rt: body.rt ?? null,
          dev: body.dev || '96:bf:af:10:01:24',
          t: Math.floor(Date.now() / 1000),
        };
      }
    } else if (op === 'wifi_del') {
      WIFI.rooms = WIFI.rooms.filter(x => x.n !== body.room);
    }
    WIFI.txp += rInt(30, 80);
    WIFI.txr += rInt(0, 2);
    return {
      rooms: WIFI.rooms,
      ip: '192.168.2.124',
      mac: '96:bf:af:10:01:24',
      sta: {
        sig: -53 + rInt(-3, 2),
        avg: -54,
        band: '5',
        ssid: 'Lookout-5G',
        link: [1200, 1441, 1729][rInt(0, 2)],
        rx: 1200,
        txp: WIFI.txp,
        txr: WIFI.txr,
        idle: 20,
      },
    };
  }

  const origFetch = window.fetch.bind(window);
  window.fetch = async (input, init = {}) => {
    const rawUrl = typeof input === 'string' ? input : (input && input.url) || '';
    const u = new URL(rawUrl, window.location.href);

    if (u.pathname.startsWith('/lt/')) {
      return new Response(JSON.stringify({ error: 'demo: local mode' }), {
        status: 404,
        headers: { 'Content-Type': 'application/json' },
      });
    }

    if (!u.pathname.endsWith('/api/x') && !u.pathname.includes('api/x')) {
      return origFetch(input, init);
    }

    const op = u.searchParams.get('op') || 'state';
    let body = {};
    if (init.body && typeof init.body === 'string') {
      try { body = JSON.parse(init.body); } catch {}
    }

    const jsonResp = (obj, status = 200) =>
      new Response(JSON.stringify(obj), {
        status,
        headers: { 'Content-Type': 'application/json' },
      });

    switch (op) {
      case 'state': return jsonResp(buildState());
      case 'ins': return jsonResp(buildInsights(u.searchParams.get('map') === '1'));
      case 'day': return jsonResp(buildDay(u.searchParams.get('date') || dateKey(new Date())));
      case 'wifi':
      case 'wifi_save':
      case 'wifi_del': return jsonResp(buildWifi(op, body));
      case 'rename':
        names[body.mac] = body.name || null;
        return jsonResp({ ok: true });
      case 'block':
        blocked[body.mac] = true;
        return jsonResp({ ok: true, blocked: true });
      case 'unblock':
        delete blocked[body.mac];
        return jsonResp({ ok: true, blocked: false });
      case 'capture':
        caps[body.mac] = Date.now();
        return jsonResp({ ok: true, ready_in: 31 });
      case 'adguard_service':
        if (body.action === 'stop') AG.running = false;
        else AG.running = true;
        return jsonResp({ ok: true });
      case 'adguard_settings':
        ['protection', 'filtering', 'safebrowsing', 'parental', 'safesearch', 'querylog', 'upstreams'].forEach(k => {
          if (body[k] !== undefined) AG[k] = body[k];
        });
        return jsonResp({ ok: true });
      case 'adblock':
        AB.on = !!body.on;
        return jsonResp({ ok: true, on: AB.on });
      case 'adblock_update':
        return jsonResp({ ok: true });
      case 'adblock_allow': {
        const d = body.domain || '';
        AB.allow = AB.allow.filter(x => x !== d).concat(body.allow !== false && d ? [d] : []);
        return jsonResp({ ok: true });
      }
      default:
        return jsonResp({ error: 'unknown op' }, 400);
    }
  };

  // Handle demo .pcap download link clicks cleanly without hitting a static 404.
  document.addEventListener('click', e => {
    const a = e.target && e.target.closest ? e.target.closest('a[data-dl]') : null;
    if (!a || !a.href.includes('op=pcap')) return;
    e.preventDefault();
    const hdr = new Uint8Array([0xd4, 0xc3, 0xb2, 0xa1, 2, 0, 4, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0xff, 0xff, 0, 0, 1, 0, 0, 0]);
    const url = URL.createObjectURL(new Blob([hdr], { type: 'application/vnd.tcpdump.pcap' }));
    const tmp = document.createElement('a');
    tmp.href = url;
    tmp.download = a.getAttribute('download') || 'capture.pcap';
    tmp.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  });

  // Subtle floating demo banner
  window.addEventListener('DOMContentLoaded', () => {
    const badge = document.createElement('div');
    badge.style.cssText = 'position:fixed;bottom:14px;right:14px;z-index:9999;display:flex;align-items:center;gap:10px;padding:7px 12px;border-radius:999px;background:rgba(17,22,32,.9);color:#e8eef8;border:1px solid rgba(59,142,255,.4);font:500 12px/1.2 Inter,system-ui,sans-serif;backdrop-filter:blur(8px);box-shadow:0 6px 20px rgba(0,0,0,.28)';
    badge.innerHTML = '<span style="width:7px;height:7px;border-radius:50%;background:#38c46a;display:inline-block"></span><span>Live Demo (Simulated Router)</span><a href="../" style="color:#d4d4dc;text-decoration:none;font-weight:600">Overview</a><a href="https://github.com/vinaykrofficial/lookout-jidu-ax6000/releases/latest" target="_blank" rel="noopener" style="color:#5aa2ff;text-decoration:none;font-weight:600">APK ↗</a><button aria-label="Dismiss" style="background:none;border:none;color:#9aa3b2;cursor:pointer;font-size:14px;padding:0 2px">×</button>';
    badge.querySelector('button').onclick = () => badge.remove();
    document.body.appendChild(badge);
  });
})();
