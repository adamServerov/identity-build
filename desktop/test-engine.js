'use strict';
// The PC's rules against answers of the phone's own Kotlin code (test-engine.json), and the edits the PC does by itself.
const assert = require('assert'), R = require('./page/engine.js');
const same = (a, b, m) => assert.deepStrictEqual(JSON.parse(JSON.stringify(a)), JSON.parse(JSON.stringify(b)), m);
const cases = require('./test-engine.json');
cases.forEach(({ in: c, phone }, i) => {
  const { credit, next, ...want } = phone;
  same(R.compute(c.store, c.today, { personal: c.personal, en: c.en }), want, 'diary ' + i);
  same(c.next.map(n => R.nextDue(n.d, n.r)), next);
  const s = { ...c.store, tracker: { trackStart: '2026-01-01' }, days: [c.credit.old] }, x = R.saveDay(s, c.credit.d, {});
  same({ focusMin: x.focusMin, taskMin: x.taskMin, autoMin: x.autoMin }, credit);
});

const at = (d, h, m = 0) => new Date(d + 'T00:00:00').getTime() + (h * 60 + m) * 60000;
const O = { personal: true, en: true }, D = '2026-06-10';
// an empty start is a working app
let s = R.defaults(true), c = R.compute(s, D, O);
assert.deepStrictEqual([c.days.length, c.days[0].colour, c.streak, c.balance7], [1, 'OPEN', 0, null]);
// a ticked focus task adds its minutes once, and the day turns Green
R.saveDay(s, { ...R.dayOf(s, D), marks: Object.fromEntries(s.habits.map(h => [h.id, 'DONE'])) }, O);
c = R.compute(s, D, O); assert.deepStrictEqual([c.days[0].colour, c.streak, s.days[0].focusMin], ['GREEN', 1, 30]);
assert.strictEqual(R.saveDay(s, { ...s.days[0], note: 'x' }, O).focusMin, 30);
assert.strictEqual(R.compute(s, '2026-06-11', O).days.at(-1).date, '2026-06-11', 'the next day appears without the phone');
// timer: minutes, tick at the target, a switch saves the first one, midnight drops it only in the personal edition
s = R.defaults(true); R.startTimer(s, 'h_skill', 30, at(D, 9), O); R.startTimer(s, null, 0, at(D, 9, 20), O);
assert.deepStrictEqual([s.days[0].taskMin.h_skill, s.days[0].focusMin, s.days[0].marks.h_skill], [20, 20, undefined]);
assert.strictEqual(R.stopTimer(s, at(D, 9, 35), O), 15); assert.strictEqual(s.days[0].focusMin, 35);
R.startTimer(s, 'h_skill', 10, at(D, 10), O); assert.strictEqual(R.stopTimer(s, at(D, 11), O), 10, 'never more than the target');
assert.deepStrictEqual([s.days[0].marks.h_skill, s.days[0].focusMin, s.days[0].sessions.length, s.days[0].sessions[2].end], ['DONE', 45, 3, at(D, 10, 10)]);
R.startTimer(s, null, 0, at(D, 23), O); assert.strictEqual(R.stopTimer(s, at('2026-06-11', 1), O), 0); assert.strictEqual(s.days.length, 1);
const pub = R.defaults(true); R.startTimer(pub, null, 0, at(D, 23), {}); assert.strictEqual(R.stopTimer(pub, at('2026-06-11', 1), {}), 120);
// a payment under a contract
s.records = [{ id: 'c', kind: 'CONTRACT', title: 'Internet', repeat: 'MONTHLY', dueDate: '2026-01-31', amountKop: 50000, links: [] }];
const p = R.recordPayment(s, 'c', 'p1', D, 'now', 5, false);
assert.deepStrictEqual([p.payment.title, p.payment.period, p.payment.links, p.contract.dueDate, p.contract.links, s.records.length], ['Оплата: Internet', 'январь 2026', ['c'], '2026-02-28', ['p1'], 2]);
// changing tasks keeps the colours of earlier days (personal edition)
s = R.defaults(true); R.saveDay(s, { ...R.dayOf(s, '2026-06-09'), marks: Object.fromEntries(s.habits.map(h => [h.id, 'DONE'])) }, O);
R.saveHabit(s, { id: 'new', name: 'New', type: 'ANCHOR' }, D, O); assert.strictEqual(R.compute(s, D, O).days[0].colour, 'GREEN');
R.setTracker(s, { ...s.tracker, focusPlanMin: 90 }, D, O); assert.deepStrictEqual(s.tracker.priorPlans, { [D]: 60 });
// language: own texts are renamed, the user's stay
s.missions = [{ id: 'm', name: 'Mission 3', start: D, end: '2026-06-12' }, { id: 'n', name: 'Mine', start: D, end: '2026-06-12' }]; R.setLanguage(s, false);
assert.deepStrictEqual([s.habits[0].name, s.missions[0].name, s.missions[1].name, s.tracker.focusName, s.categories[2]], ['Подъём вовремя', 'Миссия 3', 'Mine', 'Фокус', 'Автомобиль']);
// joining with the phone: both sides' changes stay
const base = { date: D, marks: { a: 'DONE' }, focusMin: 30, taskMin: { a: 30 }, autoMin: { a: 30 }, sessions: [], note: '' };
const phone = { ...base, marks: { a: 'DONE', b: 'DONE', z: 'DONE' }, focusMin: 75, taskMin: { a: 30, b: 30 }, autoMin: { a: 30, b: 30 }, sessions: [{ start: 1, minutes: 15 }], note: 'phone' };
const pc = { ...base, marks: { b: 'DONE', c: 'DONE' }, focusMin: 80, taskMin: { a: 30, b: 30 }, autoMin: { a: 30, b: 30 }, sessions: [{ start: 2, minutes: 20 }], note: 'pc' };
const j = R.mergeDay(phone, base, pc);
assert.deepStrictEqual([j.marks, j.focusMin, j.sessions.length, j.note], [{ b: 'DONE', z: 'DONE', c: 'DONE' }, 95, 2, 'phone\npc']);
same(R.merge({ id: 'r', title: 'New name', notes: '' }, { id: 'r', title: 'Old', notes: '' }, { id: 'r', title: 'Old', notes: 'mine' }), { id: 'r', title: 'New name', notes: 'mine' });
console.log('engine tests OK: ' + cases.length + ' diaries match the phone');
