'use strict';
// A stand-in for the phone's PC server, for testing the Windows app where no Android phone exists.
// Same endpoints and rules as the real one: /api/hello, /api/login (PIN), /api/state (long-poll), /api/op, /api/upload.
const http = require('http'), fs = require('fs'), Rules = require('./page/engine.js');
const PIN = process.env.PIN || '123456';
let version = 1, downUntil = 0;
const tokens = new Set();
const FILE = process.env.STATE || ''; // keeps the phone's data and its paired computers between runs
let store = {
  records: [], categories: ['Документы'], places: [], settings: { language: 'ru' },
  habits: [{ id: 'h1', name: 'Код', type: 'CORE', allowRest: false, lightOk: true, archived: false, minutes: 30, countsFocus: true }],
  days: [], missions: [], rules: [],
  tracker: { focusName: 'Фокус', focusPlanMin: 60, phoneLimit: 0, streakGoal: 30, freeLabel: '', freeSince: null, timer: null },
};
if (FILE && fs.existsSync(FILE)) { const j = JSON.parse(fs.readFileSync(FILE, 'utf8')); store = j.store; version = j.version; j.tokens.forEach(t => tokens.add(t)); }
const keep = () => { if (FILE) fs.writeFileSync(FILE, JSON.stringify({ store, version, tokens: [...tokens] })); };
const computed = () => Rules.compute(store, Rules.localDay(Date.now()), { en: store.settings.language === 'en' });
const waiters = [];
const bump = () => { version++; keep(); while (waiters.length) waiters.shift()(); };
const send = (res, code, obj) => {
  res.writeHead(code, { 'Content-Type': 'application/json', 'Access-Control-Allow-Origin': '*', 'Access-Control-Allow-Headers': 'x-token, content-type, x-name', 'Access-Control-Allow-Methods': 'GET, POST, OPTIONS', 'Cache-Control': 'no-store' });
  res.end(typeof obj === 'string' ? obj : JSON.stringify(obj));
};
const body = req => new Promise(r => { const c = []; req.on('data', d => c.push(d)); req.on('end', () => r(Buffer.concat(c))); });
const open = new Set();
const server = http.createServer(async (req, res) => {
  const u = new URL(req.url, 'http://x');
  if (u.pathname === '/__down') {
    downUntil = Date.now() + Number(u.searchParams.get('ms') || 15000);
    for (const s of open) if (s !== req.socket) s.destroy(); // like Wi-Fi dropping: every open connection dies
    return send(res, 200, {});
  }
  if (Date.now() < downUntil) return req.socket.destroy();
  if (req.method === 'OPTIONS') return send(res, 200, '');
  const tok = req.headers['x-token'] || u.searchParams.get('t') || '';
  if (u.pathname === '/api/hello') return send(res, 200, { app: 'sobran', id: 'fake-phone-1', name: 'Test Phone', lang: 'ru', paired: tokens.has(tok) });
  if (u.pathname === '/api/login') {
    const j = JSON.parse((await body(req)).toString() || '{}');
    if (j.pin !== PIN) return send(res, 403, { error: 'pin' });
    const t = 'tok' + Math.random().toString(36).slice(2); tokens.add(t); keep(); return send(res, 200, { token: t });
  }
  if (!tokens.has(tok)) return send(res, 401, { error: 'login' });
  if (u.pathname === '/api/state') {
    const since = u.searchParams.get('since');
    if (since != null && Number(since) >= version) await new Promise(r => { waiters.push(r); setTimeout(r, 25000); });
    if (Date.now() < downUntil) return req.socket.destroy();
    return send(res, 200, { version, store, computed: computed() });
  }
  if (u.pathname === '/api/op') {
    const b = JSON.parse((await body(req)).toString()); let out = {};
    if (b.op === 'newRec') { const id = 'r' + Date.now(); store.records.push({ id, kind: b.kind || 'DOCUMENT', title: b.title || '', category: b.category || '', placeId: null, counterparty: '', number: '', notes: '', date: null, dueDate: null, amountKop: null, files: [], links: [], paid: false, repeat: 'NONE', period: '', updated: new Date().toISOString() }); out = { id }; }
    const upsert = (k, v, key = 'id') => { const i = store[k].findIndex(x => x[key] === v[key]); if (i >= 0) store[k][i] = v; else store[k].push(v); };
    if (b.op === 'saveRec') upsert('records', b.value);
    if (b.op === 'savePlace') upsert('places', b.value);
    if (b.op === 'saveMission') upsert('missions', b.value);
    if (b.op === 'saveHabit') upsert('habits', b.value);
    if (b.op === 'saveDay') Rules.saveDay(store, b.value, {});
    if (b.op === 'setTracker') store.tracker = b.value;
    if (b.op === 'setRules') store.rules = b.value;
    if (b.op === 'setLanguage') Rules.setLanguage(store, b.lang === 'en');
    if (b.op === 'addCategory' && !store.categories.includes(b.name)) store.categories.push(b.name);
    if (b.op === 'deleteRec') store.records = store.records.filter(r => r.id !== b.id);
    if (b.op === 'timerStart') Rules.startTimer(store, b.habit || null, Number(b.target) || 0, Number(b.at) || Date.now(), {});
    if (b.op === 'timerStop') Rules.stopTimer(store, Number(b.at) || Date.now(), {});
    bump(); return send(res, 200, out);
  }
  if (u.pathname === '/api/upload') { await body(req); const r = store.records.find(x => x.id === u.searchParams.get('rec')); if (r) r.files.push({ name: u.searchParams.get('name'), path: 'att/' + Date.now() + '.bin', mime: 'application/octet-stream', added: new Date().toISOString() }); bump(); return send(res, 200, {}); }
  send(res, 404, {});
});
server.on('connection', s => { open.add(s); s.on('close', () => open.delete(s)); });
server.listen(8765, '0.0.0.0', () => console.log('fake phone on :8765, PIN ' + PIN));
