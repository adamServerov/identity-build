'use strict';
// Finds Sobran phones on the local network: asks every address of each /24 subnet for /api/hello on port 8765.
const http = require('http');
const os = require('os');

const PORT = 8765;

function subnets() {
  const out = new Set();
  for (const list of Object.values(os.networkInterfaces())) {
    for (const a of list || []) {
      if (a.family !== 'IPv4' && a.family !== 4) continue;
      if (a.internal) continue;
      if (a.address.startsWith('169.254.')) continue; // no DHCP lease
      out.add(a.address.split('.').slice(0, 3).join('.'));
    }
  }
  return [...out];
}

function probe(ip, timeout = 900) {
  return new Promise(resolve => {
    const req = http.get({ host: ip, port: PORT, path: '/api/hello', timeout }, res => {
      let body = '';
      res.setEncoding('utf8');
      res.on('data', c => { body += c; if (body.length > 4096) req.destroy(); });
      res.on('end', () => {
        try {
          const j = JSON.parse(body);
          resolve(j && j.app === 'sobran' ? { base: `http://${ip}:${PORT}`, id: String(j.id || ''), name: String(j.name || 'Phone') } : null);
        } catch (e) { resolve(null); }
      });
    });
    req.on('timeout', () => { req.destroy(); resolve(null); });
    req.on('error', () => resolve(null));
  });
}

async function scan({ nets = subnets(), probeFn = probe, concurrency = 96 } = {}) {
  const ips = [];
  for (const n of nets) for (let i = 1; i < 255; i++) ips.push(`${n}.${i}`);
  const found = [];
  let next = 0;
  async function worker() {
    while (next < ips.length) {
      const ip = ips[next++];
      const r = await probeFn(ip);
      if (r && !found.some(f => f.id && f.id === r.id)) found.push(r);
    }
  }
  await Promise.all(Array.from({ length: Math.min(concurrency, ips.length) }, worker));
  return found;
}

module.exports = { scan, subnets, probe };
