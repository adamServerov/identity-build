'use strict';
// Checks the phone finder with a fake network: finds the phone, ignores other devices, de-duplicates by id.
const assert = require('assert');
const { scan, subnets } = require('./scan');

(async () => {
  const fake = async ip => {
    if (ip === '192.168.1.37') return { base: 'http://192.168.1.37:8765', id: 'abc', name: 'Pixel 8' };
    if (ip === '10.0.0.5') return { base: 'http://10.0.0.5:8765', id: 'abc', name: 'Pixel 8' }; // same phone, 2nd adapter
    return null;
  };
  const found = await scan({ nets: ['192.168.1', '10.0.0'], probeFn: fake, concurrency: 16 });
  assert.strictEqual(found.length, 1);
  assert.strictEqual(found[0].id, 'abc');
  const none = await scan({ nets: ['172.16.0'], probeFn: async () => null });
  assert.strictEqual(none.length, 0);
  assert.ok(Array.isArray(subnets()));
  console.log('scan tests passed');
})().catch(e => { console.error(e); process.exit(1); });
