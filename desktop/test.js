'use strict';
// Unit checks for the phone finder (no network needed).
const assert = require('assert');
const { scan, ranges, hosts } = require('./scan');

(async () => {
  // finds the phone, de-duplicates the same phone seen on two adapters
  const fake = async ip => {
    if (ip === '192.168.1.37') return { base: 'http://192.168.1.37:8765', id: 'abc', name: 'Pixel 8' };
    if (ip === '10.0.0.5') return { base: 'http://10.0.0.5:8765', id: 'abc', name: 'Pixel 8' };
    return null;
  };
  const found = await scan({ nets: ['192.168.1', '10.0.0'], probeFn: fake, concurrency: 16, graceMs: -1 });
  assert.strictEqual(found.length, 1);
  assert.strictEqual(found[0].id, 'abc');
  assert.strictEqual((await scan({ nets: ['172.16.0'], probeFn: async () => null })).length, 0);

  // stops early when the wanted phone answers
  let probes = 0;
  const early = await scan({ nets: ['192.168.1'], want: 'abc', concurrency: 1, probeFn: async ip => { probes++; return fake(ip); } });
  assert.strictEqual(early.length, 1);
  assert.ok(probes < 254, 'should stop early, probed ' + probes);

  // ranges: real netmask, /16 capped to /22, virtual adapters last, link-local and loopback ignored
  const r = ranges({
    'vEthernet (WSL)': [{ family: 'IPv4', address: '172.22.80.1', netmask: '255.255.240.0', cidr: '172.22.80.1/20', internal: false }],
    'Wi-Fi': [{ family: 'IPv4', address: '192.168.0.104', netmask: '255.255.255.0', cidr: '192.168.0.104/24', internal: false }],
    'Ethernet 2': [{ family: 'IPv4', address: '10.20.30.40', netmask: '255.255.0.0', internal: false }],
    'Loopback Pseudo-Interface 1': [{ family: 'IPv4', address: '127.0.0.1', netmask: '255.0.0.0', internal: true }],
    'Ethernet 3': [{ family: 'IPv4', address: '169.254.10.2', netmask: '255.255.0.0', internal: false }],
  });
  assert.deepStrictEqual(r.map(x => x.name), ['Wi-Fi', 'Ethernet 2', 'vEthernet (WSL)']);
  assert.strictEqual(r[0].size, 256);
  assert.strictEqual(r[1].size, 1024);
  const h = hosts(r[0]);
  assert.strictEqual(h.length, 254);
  assert.strictEqual(h[0], '192.168.0.104');
  assert.deepStrictEqual(h.slice(1, 3).sort(), ['192.168.0.103', '192.168.0.105']);
  const h2 = hosts(r[1]);
  assert.ok(h2.every(ip => ip.startsWith('10.20.28.') || ip.startsWith('10.20.29.') || ip.startsWith('10.20.30.') || ip.startsWith('10.20.31.')));
  console.log('scan tests passed');
})().catch(e => { console.error(e); process.exit(1); });
