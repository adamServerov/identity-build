import assert from 'node:assert';
import fs from 'node:fs';
import * as B from './src/core.js';
import { pick, DEFAULTS } from './src/graph-model.js';
const S = new Function(fs.readFileSync('page/journal.js', 'utf8') + ';return JOURNAL')();
const C = { today: '2026-12-29', days: S.days.map(d => ({ date: d.date, colour: d.importedColour })), missions: [] };

// ----- the numbers in the spreadsheet (Scorecard and Battle plans sheets) -----
const sc = B.scorecard(S, C), row = id => sc.rows.find(r => r.id === id), near = (a, b, m) => assert.ok(Math.abs(a - b) < 1e-6, `${m}: ${a} != ${b}`);
assert.strictEqual(sc.last, '2026-12-27'); assert.strictEqual(sc.n7, 7); assert.strictEqual(sc.nPrev, 3); assert.strictEqual(sc.nAll, 49);
for (const [id, l7, p7, all] of [['h_wake', 2/7, 1, .7551020408], ['h_sport', 2/7, 1/3, .3061224490], ['h_core', 0, 1, .6530612245], ['h_leet', 0, 1, .5714285714],
  ['h_proj', 3/7, 1/3, .3265306122], ['h_gread', 1/7, 1, .4285714286], ['h_gwords', 0, 0, .1428571429], ['h_eng', 0, 0, .2653061224]]) {
  near(row(id).last7, l7, id + ' last 7'); near(row(id).prev7, p7, id + ' previous 7'); near(row(id).all, all, id + ' all days');
}
assert.strictEqual(row('h_wake').state, 'absent'); assert.strictEqual(row('h_wake').trend, 'down'); assert.strictEqual(row('h_proj').trend, 'up');
assert.strictEqual(sc.weakest.id, 'h_core'); assert.strictEqual(sc.sinceRed, 0); assert.strictEqual(sc.rest[0].n, 1); assert.strictEqual(sc.blueUnderFloor, 2); assert.strictEqual(sc.reds, 19);
const op = n => B.opState(S, C, S.missions.find(m => m.name === n));
assert.deepStrictEqual([op('Operation Dawn').green, op('Operation Dawn').blue, op('Operation Dawn').red, op('Operation Dawn').key], [3, 2, 2, 'LOST']);
assert.deepStrictEqual([op('Operation Mist').key, op('Operation Mist').done, op('Operation Mist').focus], ['WON', 5, 600]);
assert.strictEqual(op('Operation Recoil').key, 'LOST');
assert.deepStrictEqual([op('Operation Rise').neutral, op('Operation Rise').good], [0, 5]);
const sw = op('Operation Switch'); assert.deepStrictEqual([sw.key, sw.red, sw.missing, sw.open, sw.needDays], ['RUNNING', 1, 1, 5, 5]); // 28 Dec has no entry
// a decided operation
const T = { ...S, tracker: { ...S.tracker }, missions: [{ id: 'x', name: 'X', start: '2026-12-28', end: '2027-01-04', objectives: Array.from({ length: 7 }, (_, i) => ({ id: '' + i, text: 'g' + i, done: i < 4 })) }] };
const f = B.opState(T, C, T.missions[0]); assert.deepStrictEqual([f.needDays, f.needGoals, f.open, f.missing, f.chance], [5, 1, 6, 1, 'open']);

// ----- parsing -----
const p = B.parseNote('---\ntags: [work, "deep/focus"]\naliases:\n  - Dusty\nsobran: m:1\n---\n# Head #notatag\n[[A]] ![[pic.png]] [[B#Part|see b]] `[[code]]` #tag/nested #123 https://x.y/#frag\n```\n[[C]] #no\n```\nдело #Работа');
assert.deepStrictEqual(p.links.map(l => [l.target, l.heading, l.alias, l.embed]), [['A', '', '', false], ['pic.png', '', '', true], ['B', 'Part', 'see b', false]]);
assert.deepStrictEqual(p.tags.sort(), ['deep/focus', 'notatag', 'tag/nested', 'work', 'Работа'].sort()); assert.deepStrictEqual(p.aliases, ['Dusty']);
assert.strictEqual(B.parseNote('```\n[[open fence]]').links.length, 0);
// ----- mentions and renames -----
assert.strictEqual(B.findMentions('Sobran is here, Sobranium is not, [[Sobran]] nor `Sobran`. (sobran)', 'Sobran').length, 2);
assert.strictEqual(B.findMentions('Проект Собран растёт, несобран', 'Собран').length, 1);
assert.strictEqual(B.linkMention('see sobran now', 4, 10, 'Sobran'), 'see [[Sobran|sobran]] now');
assert.strictEqual(B.retarget('[[Old]] [[old#H|x]] ![[Old]] [[Older]] `[[Old]]`', t => t.toLowerCase() === 'old', 'New'), '[[New]] [[New#H|x]] ![[New]] [[Older]] `[[Old]]`');

// ----- the index -----
S.places = [{ id: 'room', name: 'Room', kind: 'ROOM' }, { id: 'box', name: 'Box', kind: 'BOX', code: '3', parentId: 'room' }];
S.records = [{ id: 'pass', kind: 'DOCUMENT', title: 'Passport', placeId: 'box', links: [], files: [], notes: '' }, { id: 'rent1', kind: 'PAYMENT', title: 'Rent', links: ['rent2'], files: [], notes: '' }, { id: 'rent2', kind: 'PAYMENT', title: 'Rent', links: ['rent1'], files: [], notes: 'about [[Plan]]' }];
const files = [{ path: 'Projects/Plan.md', text: 'In [[Operation Dust]] I use [[Passport]] and [[Idea]] on [[2026-12-21]] #biz ![[scan.png]]', ctime: 1 },
  { path: 'Dust.md', text: '---\nsobran: m:dust-20261221\n---\n[[Plan]] Operation Mist V2 mattered', ctime: 1 }, { path: 'Other.md', text: 'The Plan is good. [[Box №3]] [[Box]]', ctime: 1 }];
const ix = B.buildIndex({ S, C, files, attachments: [{ path: 'Attachments/scan.png' }] }), N = id => ix.nodes.get(id);
assert.strictEqual(N('m:dust-20261221').path, 'Dust.md'); assert.ok(!N('n:Dust.md'), 'an entity page is not a second node');
for (const x of ['m:dust-20261221', 'r:pass', 'g:idea', 'd:2026-12-21', 't:biz', 'a:Attachments/scan.png']) assert.ok(N('n:Projects/Plan.md').out.has(x), 'plan links ' + x);
assert.ok(N('r:pass').out.has('p:box') && N('p:box').out.has('p:room'), 'containment'); assert.ok(N('n:Other.md').out.has('p:box'));
assert.ok(N('d:2026-12-25').out.has('h:h_wake'), 'a red day points at the anchor that was missed'); assert.ok(!N('d:2026-12-22').out.has('h:h_wake'));
assert.ok(N('d:2026-12-22').out.has('m:dust-20261221')); assert.ok(N('m:op9').out.has('m:op10'), 'operations are a chain');
assert.deepStrictEqual(B.backlinks(ix, 'n:Projects/Plan.md').map(x => x.id).sort(), ['m:dust-20261221', 'r:rent2']);
assert.strictEqual(B.backlinks(ix, 'g:idea').length, 1);
assert.deepStrictEqual(B.unlinked(ix, 'n:Projects/Plan.md').map(x => x.id), ['n:Other.md']); assert.strictEqual(B.unlinked(ix, 'm:mist-v2-20261210').length, 1);
assert.strictEqual(ix.linkText('r:rent1'), 'Rent'); assert.strictEqual(ix.linkText('r:rent2'), 'r:rent2|Rent'); assert.strictEqual(ix.resolve('r:rent2'), 'r:rent2');
// ----- graph filters -----
const g = pick(ix, DEFAULTS); assert.strictEqual(g.nodes.length, ix.nodes.size);
const only = pick(ix, { ...DEFAULTS, show: { ...DEFAULTS.show, day: false }, orphans: false }); assert.ok(only.nodes.every(x => x.n.type !== 'day' && x.deg));
assert.deepStrictEqual(pick(ix, DEFAULTS, 'g:idea', 1).nodes.map(x => x.n.id).sort(), ['g:idea', 'n:Projects/Plan.md']);
assert.ok(B.fuzzy('dust', 'Operation Dust') > B.fuzzy('dust', 'Document status')); assert.strictEqual(B.fuzzy('zzz', 'Dust'), 0);
// ----- notes from version 1.3 -----
const old = B.convertOldPages({ 'n:1': { name: 'Launch', folder: 'Projects/Dust', body: 'go [[Pilot]]', links: ['m:op9'] }, 'm:op9': { body: 'annotated' }, 'h:h_core': {}, 'u:7': { name: 'Read docs', parent: 'h:h_core', done: true } }, id => ({ 'm:op9': 'Operation Dawn', 'h:h_core': 'Code core 30 min' })[id], { untitled: 'Untitled', checklist: 'Checklist', links: 'Links' });
assert.deepStrictEqual(old.map(f => f.path).sort(), ['Projects/Dust/Launch.md', 'Sobran/Code core 30 min.md', 'Sobran/Operation Dawn.md']);
assert.ok(old.find(f => /Launch/.test(f.path)).text.includes('[[Operation Dawn]]') && old.find(f => /core/.test(f.path)).text.includes('- [x] [[Read docs]]'));
// ----- size: three years of days and two thousand notes -----
const big = Array.from({ length: 2000 }, (_, i) => ({ path: `N/${i}.md`, text: `note [[${(i * 7) % 2000}]] [[${(i * 13) % 2000}]] #t${i % 30}`, ctime: 1 }));
const t0 = performance.now(); const bi = B.buildIndex({ S, C, files: big }); const ms = performance.now() - t0; assert.ok(ms < 1500, 'index took ' + ms);
console.log(`brain tests passed (2000 notes indexed in ${Math.round(ms)} ms, ${bi.nodes.size} nodes)`);
