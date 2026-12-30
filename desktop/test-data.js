'use strict';
// The data files: nothing is lost by a crash, a damaged file or a refused write.
const assert = require('assert'), fs = require('fs'), os = require('os'), path = require('path'), { DataStore, dayName } = require('./datastore');
const doc = (n, at) => JSON.stringify({ S: { days: [], records: [{ id: 'r' + n }] }, at });
(async () => {
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'sobran-')), d = new DataStore(dir), id = t => JSON.parse(t).S.records[0].id;
  assert.strictEqual(d.load(), null);
  await Promise.all([1, 2, 3, 4].map(n => d.save(doc(n, n)))); assert.strictEqual(id(d.load()), 'r4', 'saves keep their order');
  await assert.rejects(d.save('{"S":')); await assert.rejects(d.save('{}')); assert.strictEqual(id(new DataStore(dir).load()), 'r4', 'bad text never replaces good data');
  fs.writeFileSync(d.tmp, '{"S": half'); assert.strictEqual(id(d.load()), 'r4', 'cut off while writing');
  fs.writeFileSync(d.main, '\0\0\0'); assert.strictEqual(id(d.load()), 'r3', 'damaged file: the copy before it'); assert.ok(fs.readdirSync(dir).some(n => n.startsWith('sobran.damaged')));
  fs.rmSync(d.prev); fs.rmSync(d.tmp); assert.strictEqual(id(d.load()), 'r1', 'then the daily copy');
  await d.save(doc(5, 5)); fs.renameSync(d.main, d.tmp); assert.strictEqual(id(d.load()), 'r5', 'stopped between the two renames');
  for (let i = 10; i < 40; i++) fs.writeFileSync(path.join(d.daily, 'sobran-2026-01-' + i + '.json'), doc(1, 1));
  fs.rmSync(path.join(d.daily, 'sobran-' + dayName() + '.json')); await d.save(doc(6, 6)); await d.save(doc(7, 7)); assert.strictEqual(fs.readdirSync(d.daily).length, 14, 'old daily copies are trimmed');
  await d.keep(doc(8, 8)); assert.strictEqual(id(d.load()), 'r7');
  const bytes = Buffer.from([0, 1, 255]); await d.put('files', 'att/Счёт: 1?.pdf', bytes);
  assert.deepStrictEqual([await d.get('files', 'att/Счёт: 1?.pdf'), await d.keys('files'), await d.get('files', 'x')], [bytes, ['att/Счёт: 1?.pdf'], null]);
  await d.drop('files', 'att/Счёт: 1?.pdf'); assert.deepStrictEqual(await d.keys('files'), []); await assert.rejects(d.put('..', 'x', bytes));
  fs.rmSync(dir, { recursive: true, force: true }); console.log('data tests OK');
})().catch(e => { console.error(e); process.exit(1); });
