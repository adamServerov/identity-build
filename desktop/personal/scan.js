'use strict';
// Finds Sobran phones on the local network by asking addresses for /api/hello on port 8765.
// Uses each adapter's real netmask (capped at /22 = 1022 addresses), tries real Wi-Fi/Ethernet
// adapters before virtual ones (Hyper-V, VirtualBox, VPN…), and waits long enough for a phone
// whose Wi-Fi is dozing with the screen off.
const http = require('http');
const os = require('os');

const PORT = 8765;
const VIRTUAL = /vEthernet|Virtual|VMware|Hyper-V|WSL|docker|Loopback|vbox|Tailscale|ZeroTier|TAP|VPN|Radmin|Hamachi|utun|tun\d/i;

const toInt = ip => ip.split('.').reduce((a, b) => ((a << 8) >>> 0) + Number(b), 0) >>> 0;
const toIp = n => [24, 16, 8, 0].map(s => (n >>> s) & 255).join('.');

/** Address ranges to search, one per adapter, real adapters first. */
function ranges(ifaces = os.networkInterfaces()) {
  const out = [];
  for (const [name, list] of Object.entries(ifaces)) {
    for (const a of list || []) {
      if (!(a.family === 'IPv4' || a.family === 4) || a.internal) continue;
      if (a.address.startsWith('169.254.')) continue; // no DHCP lease
      let bits = Number(String(a.cidr || '').split('/')[1]);
      if (!bits && a.netmask) bits = toInt(a.netmask).toString(2).replace(/0+$/, '').length;
      if (!bits || bits > 30) bits = 24;
      bits = Math.max(bits, 22);
      const mask = (0xffffffff << (32 - bits)) >>> 0;
      const self = toInt(a.address);
      const net = (self & mask) >>> 0;
      if (out.some(r => r.net === net)) continue;
      out.push({ name, net, size: 2 ** (32 - bits), self, virtual: VIRTUAL.test(name) });
    }
  }
  return out.sort((x, y) => x.virtual - y.virtual);
}

/** Addresses to probe, nearest to this computer first (phones usually get nearby leases). */
function hosts(r) {
  const list = [];
  for (let i = 1; i < r.size - 1; i++) list.push(r.net + i); // own address too: costs one probe, helps tests
  list.sort((a, b) => Math.abs(a - r.self) - Math.abs(b - r.self));
  return list.map(toIp);
}

function probe(ip, timeout = 2500) {
  return new Promise(resolve => {
    let done = false;
    const finish = v => { if (!done) { done = true; clearTimeout(t); resolve(v); } };
    const req = http.get({ host: ip, port: PORT, path: '/api/hello', timeout }, res => {
      let body = '';
      res.setEncoding('utf8');
      res.on('data', c => { body += c; if (body.length > 4096) req.destroy(); });
      res.on('end', () => {
        try {
          const j = JSON.parse(body);
          finish(j && j.app === 'sobran' ? { base: `http://${ip}:${PORT}`, id: String(j.id || ''), name: String(j.name || 'Phone') } : null);
        } catch (e) { finish(null); }
      });
    });
    // hard stop: socket timeouts alone do not always fire while Windows is still resolving ARP
    const t = setTimeout(() => { req.destroy(); finish(null); }, timeout + 300);
    req.on('timeout', () => { req.destroy(); finish(null); });
    req.on('error', () => finish(null));
  });
}

/**
 * Probes every address; resolves with all phones found.
 * want: a phone id — stop as soon as that phone answers. Otherwise stop graceMs after the first phone answers.
 * nets: optional list like ['192.168.1'] (tests), instead of the adapters' ranges.
 */
async function scan({ want = '', nets = null, rangesList = null, probeFn = probe, concurrency = 128, graceMs = 4000 } = {}) {
  let ips = [];
  if (nets) for (const n of nets) for (let i = 1; i < 255; i++) ips.push(`${n}.${i}`);
  else for (const r of rangesList || ranges()) ips = ips.concat(hosts(r));
  const found = [];
  let next = 0, stop = false;
  async function worker() {
    while (!stop && next < ips.length) {
      const ip = ips[next++];
      const r = await probeFn(ip);
      if (r && !found.some(f => f.id && f.id === r.id)) {
        found.push(r);
        if (want && r.id === want) stop = true;
        // a phone answered: give others a few seconds to answer too, then stop
        else if (found.length === 1 && graceMs >= 0) setTimeout(() => { stop = true; }, graceMs);
      }
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, ips.length) }, worker));
  return found;
}

module.exports = { scan, ranges, hosts, probe, toInt, toIp };
