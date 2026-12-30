'use strict';
// The Windows app without a phone: it starts, keeps everything over restarts and damage, and joins with the phone later.
// env: EXE (packaged app), EDITION=public (the edition without the built-in journal), SHOTS (folder for pictures)
const { _electron: electron } = require(process.env.PW || 'playwright');
const { spawn } = require('child_process'), fs = require('fs'), os = require('os'), path = require('path');
const root = fs.mkdtempSync(path.join(os.tmpdir(), 'sobran-alone-')), UD = path.join(root, 'user'), DATA = path.join(UD, 'data'), STATE = path.join(root, 'phone.json');
const fails = [], ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) fails.push(m); };
const EN = process.env.EDITION === 'public', wait = ms => new Promise(r => setTimeout(r, ms));
let app, win, phone;
async function open() {
  const args = ['--user-data-dir=' + UD, ...(process.platform === 'linux' ? ['--no-sandbox'] : []), ...(process.env.EXE ? [] : [__dirname])];
  app = await electron.launch({ executablePath: process.env.EXE || require('electron'), args, env: { ...process.env, SOBRAN_VAULT: path.join(root, 'vault') }, timeout: 60000 });
  win = await app.firstWindow(); win.on('pageerror', e => ok(false, 'page error: ' + e.message)); await win.waitForLoadState('load'); await wait(1500);
}
async function close() { const end = app.waitForEvent('close', { timeout: 15000 }); await app.evaluate(({ BrowserWindow }) => { BrowserWindow.getAllWindows()[0].close(); }).catch(() => {}); await end; }
const shot = async n => { if (process.env.SHOTS) await win.screenshot({ path: path.join(process.env.SHOTS, (EN ? 'public-' : '') + n + '.png') }); };
const startPhone = async () => { phone = spawn(process.execPath, [path.join(__dirname, 'fakephone.js')], { env: { ...process.env, PIN: '123456', STATE }, stdio: 'ignore' }); await wait(1200); };
const stopPhone = async () => { phone.kill('SIGKILL'); await wait(400); };
const phoneStore = () => JSON.parse(fs.readFileSync(STATE, 'utf8')).store;
const synced = () => win.waitForFunction(() => CONN.ok && !QUEUE.length, null, { timeout: 40000 });
const pageText = () => win.innerText('#main');

(async () => {
  // ---- never connected to a phone
  await open();
  await win.waitForSelector('#login:not(.hidden)'); if (EN !== await win.evaluate(() => EN)) { await win.click('#loginLang'); await wait(1500); }
  await shot('1-first-start'); await win.click('#aloneBtn'); await win.waitForSelector('#app:not(.hidden)');
  ok((await win.evaluate(() => S.days.length)) === (EN ? 0 : await win.evaluate(() => JOURNAL.days.length)), EN ? 'starts empty without a phone' : 'starts with the built-in journal without a phone');
  ok(!await win.isVisible('#offline'), 'no warning strip about the phone');
  await win.evaluate(async () => {
    for (let i = 1; i <= 4; i++) { const r = await op({ op: 'newRec', kind: 'PAYMENT', title: 'Pay ' + i }); saveRec(r.id, { amountKop: i * 10000, category: 'Home' }); }
    const c = await op({ op: 'newRec', kind: 'CONTRACT', title: 'Internet' }); saveRec(c.id, { repeat: 'MONTHLY', dueDate: todayIso(), amountKop: 50000 });
    await op({ op: 'recordPayment', id: c.id });
    for (const h of habits()) setMark(todayIso(), h.id, 'DONE');
    await op({ op: 'timerStart', habit: null, target: '0', at: Date.now() - 12 * 60000 }); await op({ op: 'timerStop' });
  });
  await wait(500);
  const now = () => win.evaluate(() => ({ recs: S.records.length, day: C.days.at(-1), focus: S.days.find(d => d.date === todayIso()).focusMin, streak: C.streak, queue: QUEUE.length }));
  const a = await now(); ok(a.recs === 6 && a.day.colour === 'GREEN' && a.streak >= 1, 'payments, tasks and the day colour work alone: ' + JSON.stringify({ ...a, day: a.day.colour }));
  for (const t of ['journal', 'missions', 'archive', 'places', 'payments', 'stats', 'settings']) { await win.evaluate(x => go(x), t); await wait(150); const txt = await pageText(); ok(txt.length > 60 && !/could not be shown|не удалось показать/.test(txt), 'tab ' + t + ' is filled'); if (EN) ok(!/[А-Яа-яЁё]/.test(txt.replace(/Русский/, '')), 'tab ' + t + ' is in English' + (/[А-Яа-яЁё]/.test(txt.replace(/Русский/, '')) ? ': ' + txt.match(/.{0,20}[А-Яа-яЁё]+.{0,20}/)[0] : '')); }
  await win.evaluate(() => go('payments')); await shot('2-payments-alone'); await win.evaluate(() => go('journal')); await shot('3-journal-alone');
  // closed right after a change
  await win.evaluate(() => { op({ op: 'newRec', kind: 'THING', title: 'Last second' }); }); await close(); await open();
  const same = async (m, n = 7) => { const x = await win.evaluate(() => ({ s: !!S, n: S ? S.records.length : 0, last: !!S && S.records.some(r => r.title === 'Last second'), login: !document.getElementById('login').classList.contains('hidden'), main: document.getElementById('main').innerText.length, days: C ? C.days.length : 0, q: QUEUE.length })); ok(x.s && x.n === n && x.last && !x.login && x.main > 60 && x.days > 0, m + ': ' + JSON.stringify(x)); return x; };
  const q0 = (await same('restart without a phone: everything is there')).q;
  // the browser database is wiped
  await win.evaluate(async () => { for (const k of await idbKeys('state')) await idbDel('state', k); }); await close(); await open(); await same('browser database wiped');
  // the main file is damaged
  await close(); fs.writeFileSync(path.join(DATA, 'sobran.json'), 'damaged'); await open(); await same('data file damaged');
  // files gone, the browser database is left, and it has a higher version (the December build)
  await win.evaluate(async () => { const db = await IDB(), v = db.version; db.close(); await new Promise((r, j) => { const q = indexedDB.open('sobran', v + 1); q.onupgradeneeded = () => {}; q.onsuccess = () => { q.result.close(); r(); }; q.onerror = j; q.onblocked = j; }); });
  await app.evaluate(({ app }) => app.exit(0)).catch(() => {}); await wait(800); fs.rmSync(DATA, { recursive: true, force: true }); await open(); await same('data files deleted, database of the December build');
  // tomorrow
  const next = await win.evaluate(() => { const D0 = Date; Date = class extends D0 { constructor(...a) { a.length ? super(...a) : super(D0.now() + 864e5); } static now() { return D0.now() + 864e5; } }; newDay(); const r = [C.today, C.days.at(-1).date, todayIso(), C.days.at(-1).colour]; Date = D0; DAYNOW = ''; newDay(); return r; });
  ok(next[0] === next[2] && next[1] === next[2] && next[3] === 'OPEN', 'a new day starts by itself: ' + next);

  // ---- a phone with its own data appears
  const today = await win.evaluate(() => todayIso()), h0 = await win.evaluate(() => S.habits[0].id), store = require('./page/engine.js').defaults(EN);
  store.habits = await win.evaluate(() => S.habits); store.journalImported = !EN; store.tracker.trackStart = today;
  store.days = [{ date: today, type: 'NORMAL', marks: {}, focusMin: 45, phoneMin: 0, breach: false, note: 'from the phone', taskMin: {}, autoMin: {}, sessions: [], upd: Date.now() }];
  store.records = Array.from({ length: 6 }, (_, i) => ({ id: 'ph' + i, kind: 'DOCUMENT', title: 'Phone ' + i, category: '', repeat: 'NONE', paid: true, links: [], files: [], dueDate: null, date: null, amountKop: null, counterparty: '', number: '', period: '', notes: '', placeId: null, updated: '2026-01-01' }));
  fs.writeFileSync(STATE, JSON.stringify({ store, version: 5, tokens: [] })); await startPhone();
  await win.evaluate(() => pairAgain()); await win.waitForSelector('#login:not(.hidden)'); await shot('4-connect');
  await win.fill('#addr', '127.0.0.1:8765'); await win.click('#manual button'); await win.waitForFunction(() => document.querySelector('#phones').innerText.includes('·')); await win.fill('#pin', '123456'); await win.click('#loginBtn'); await synced(); await wait(800);
  let ph = phoneStore(), d = ph.days.find(x => x.date === today);
  ok(ph.records.length === 13 && q0 > 0, 'first sync: phone records and PC records are together (' + ph.records.length + ')');
  ok(d.focusMin === 45 + a.focus && d.note === 'from the phone' && d.marks[h0] === 'DONE', 'first sync: the same day is joined, minutes add up: ' + d.focusMin + ', note "' + d.note + '"');
  ok(await win.evaluate(() => S.records.length) === 13 && await win.evaluate(() => !FRESH), 'the PC shows both');

  // ---- phone away: edits, a file, a restart, and back
  await stopPhone(); await win.waitForFunction(() => !CONN.ok, null, { timeout: 40000 });
  await win.evaluate(async () => { const r = await op({ op: 'newRec', kind: 'DOCUMENT', title: 'Scan' }); await uploadFile(r.id, new File(['hello'], 'scan.txt', { type: 'text/plain' })); saveRec(r.id, { notes: 'after the file' }); saveDay(todayIso(), { note: 'edited on the PC' }); });
  await wait(300); await close(); await open(); await same('phone away, restart', 14);
  ok(await win.evaluate(async () => (await (await fileLoad('blobs', S.records.find(r => r.title === 'Scan').files[0].path.slice(6))).text())) === 'hello', 'an attached file opens without the phone');
  ok(/^(Saved · to sync|Сохранено · ждут синхронизации): 4/.test(await win.innerText('#connText')), 'status: ' + await win.innerText('#connText')); await shot('5-phone-away');
  await startPhone(); await win.evaluate(() => syncNow()); await synced(); await wait(800); ph = phoneStore(); const scan = ph.records.find(r => r.title === 'Scan');
  ok(scan && scan.notes === 'after the file' && scan.files.length === 1 && scan.files[0].path.startsWith('att/'), 'the file and the later edit both reached the phone: ' + JSON.stringify(scan && scan.files));
  ok(ph.days.find(x => x.date === today).note === 'edited on the PC' && ph.days.find(x => x.date === today).focusMin === 45 + a.focus, 'the edited day reached the phone, minutes are not counted twice');

  // ---- the phone was reset: this computer keeps its data and can fill the phone
  await stopPhone(); const s = JSON.parse(fs.readFileSync(STATE)); s.version += 5; s.store = { ...s.store, days: [], records: [], missions: [], places: [] }; fs.writeFileSync(STATE, JSON.stringify(s)); await startPhone(); await win.evaluate(() => syncNow());
  await win.waitForSelector('#offline:not(.hidden)', { timeout: 40000 }); await shot('6-empty-phone'); ok(await win.evaluate(() => S.records.length) === 14, 'an empty phone does not wipe the computer');
  await win.click('#offline button'); await synced(); await wait(1500); await synced(); ph = phoneStore(); ok(ph.records.length === 14 && ph.records.find(r => r.title === 'Scan').files.length === 1 && ph.days.length >= 1, 'the computer fills the empty phone: ' + ph.records.length + ' records, ' + ph.days.length + ' days');

  // ---- the phone forgets this computer
  await stopPhone(); const t = JSON.parse(fs.readFileSync(STATE)); t.tokens = []; fs.writeFileSync(STATE, JSON.stringify(t)); await startPhone(); await win.evaluate(() => syncNow()); await win.waitForFunction(() => !token, null, { timeout: 40000 });
  ok(!await win.isVisible('#login') && (await pageText()).length > 60, 'the phone asks for the code again: the app stays open with the data'); await win.evaluate(() => openConn()); await shot('7-connection'); await win.evaluate(() => closeModal());
  // other language
  await win.evaluate(() => { go('settings'); }); await win.waitForSelector('#langSel'); await win.selectOption('#langSel', EN ? 'ru' : 'en'); await wait(2500);
  ok(await win.evaluate(() => EN) === !EN && await win.evaluate(() => S.records.length) === 14 && (await win.innerText('#tabs')).includes(EN ? 'Дневник' : 'Journal'), 'language switches on the PC: ' + (await win.innerText('#tabs')).slice(0, 20)); await shot('8-other-language');
  await close(); await stopPhone(); fs.rmSync(root, { recursive: true, force: true });
  console.log(fails.length ? 'ALONE FAILED: ' + fails.join(' | ') : 'ALONE ALL PASSED'); process.exit(fails.length ? 1 : 0);
})().catch(e => { console.log('ALONE CRASH ' + (e.stack || e)); if (phone) phone.kill('SIGKILL'); process.exit(1); });
