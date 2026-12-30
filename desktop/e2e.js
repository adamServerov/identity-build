'use strict';
// End-to-end check of the real Windows app (Electron) against a phone server.
// env: PIN (required), ADDR (connect by address; otherwise the app must find the phone itself),
//      EXE (packaged app to launch), DOWN_CMD / UP_CMD (cut and restore the connection), STATE_URL (phone API to verify writes)
const { _electron: electron } = require('playwright');
const { execSync } = require('child_process');
const path = require('path');

const PIN = process.env.PIN, ADDR = process.env.ADDR || '';
const fails = [];
const ok = (c, m) => { console.log((c ? 'PASS ' : 'FAIL ') + m); if (!c) fails.push(m); };
async function shot(win, name) {
  try { const b = await win.screenshot({ type: 'jpeg', quality: 55 }); if (process.env.SHOTS) require('fs').writeFileSync(path.join(process.env.SHOTS, name + '.jpg'), b); else console.log('SHOT ' + name + ' ' + b.toString('base64')); } catch (e) { console.log('shot failed ' + e.message); }
}

(async () => {
  const opts = process.env.EXE
    ? { executablePath: process.env.EXE, args: [] }
    : { executablePath: require('electron'), args: [...(process.platform === 'linux' ? ['--no-sandbox'] : []), path.join(__dirname)] };
  const app = await electron.launch({ ...opts, timeout: 60000 });
  const win = await app.firstWindow();
  win.on('pageerror', e => { console.log('PAGEERROR ' + e.message); fails.push('page error: ' + e.message); });
  win.on('console', m => { if (m.type() === 'error') console.log('CONSOLE ' + m.text()); });
  await win.waitForSelector('#login:not(.hidden)', { timeout: 20000 });
  ok(await win.evaluate(() => !!window.desk), 'runs as the Windows app (desk bridge present)');

  if (ADDR) {
    await win.fill('#addr', ADDR);
    await win.click('#manual button');
    await win.waitForFunction(() => document.querySelector('#phones').innerText.includes('·'), null, { timeout: 15000 });
  } else {
    const t0 = Date.now();
    await win.waitForSelector('#phones button', { timeout: 90000 });
    ok(true, 'found the phone on the network by itself in ' + Math.round((Date.now() - t0) / 1000) + ' s: ' + await win.innerText('#phones'));
  }
  await shot(win, 'login');
  await win.fill('#pin', '000000'); await win.click('#loginBtn');
  await win.waitForFunction(() => document.querySelector('#loginErr').innerText.length > 0, null, { timeout: 15000 });
  ok(/код|code/i.test(await win.innerText('#loginErr')), 'wrong code is explained: ' + await win.innerText('#loginErr'));
  await win.fill('#pin', PIN); await win.click('#loginBtn');
  await win.waitForSelector('#app:not(.hidden)', { timeout: 20000 });
  await win.waitForSelector('.dot.ok', { timeout: 30000 });
  ok(true, 'paired and synced');
  await win.waitForTimeout(1500);
  await shot(win, 'journal');

  // interact: tabs, new record with a title, check it reached the phone
  await win.click('nav >> text=Архив');
  await win.click('text=+ Новая запись');
  await win.waitForSelector('.panel input[data-k="rtitle"]', { timeout: 15000 });
  await win.fill('.panel input[data-k="rtitle"]', 'E2E документ');
  await win.press('.panel input[data-k="rtitle"]', 'Tab');
  await win.waitForFunction(() => S && S.records.some(r => r.title === 'E2E документ'), null, { timeout: 15000 });
  ok(true, 'record created and titled from the PC');
  const tok = await win.evaluate(() => localStorage.getItem('sobran_token'));
  const base = await win.evaluate(() => BASE);
  await win.waitForFunction(() => CONN.ok && !QUEUE.length, null, { timeout: 15000 });
  const st = await (await fetch(base + '/api/state', { headers: { 'X-Token': tok } })).json();
  ok(st.store.records.some(r => r.title === 'E2E документ'), 'the phone itself has the record (checked directly on ' + base + ')');
  await shot(win, 'archive');

  // timer
  await win.click('#timerW >> text=Таймер');
  await win.waitForSelector('#tTime', { timeout: 15000 });
  const a = await win.innerText('#tTime'); await win.waitForTimeout(2200); const b = await win.innerText('#tTime');
  ok(a !== b, 'header timer runs: ' + a + ' -> ' + b);
  await win.waitForFunction(() => CONN.ok && !QUEUE.length, null, { timeout: 15000 });
  const st2 = await (await fetch(base + '/api/state', { headers: { 'X-Token': tok } })).json();
  ok(!!st2.store.tracker.timer, 'timer started on the phone');
  await win.click('#timerW >> text=Готово');
  await win.waitForSelector('#tSel', { timeout: 15000 });

  // search
  await win.keyboard.press('Control+k');
  await win.fill('#sq', 'e2e');
  await win.waitForSelector('#sres div', { timeout: 5000 });
  await win.keyboard.press('Enter');
  ok(await win.inputValue('.panel input[data-k="rtitle"]') === 'E2E документ', 'Ctrl+K search opens the record');

  // theme
  const t1 = await win.evaluate(() => document.documentElement.dataset.theme);
  await win.click('#themeBtn');
  const t2 = await win.evaluate(() => document.documentElement.dataset.theme);
  ok(t1 !== t2, 'theme switches ' + t1 + ' -> ' + t2);
  await win.click('#themeBtn'); await win.click('#themeBtn');

  // connection panel
  await win.click('.connbtn');
  await win.waitForSelector('.log', { timeout: 5000 });
  await shot(win, 'connection');
  ok((await win.innerText('.log')).length > 5, 'connection panel shows a log');
  await win.keyboard.press('Escape');

  // lose the phone and get it back
  if (process.env.DOWN_CMD) {
    execSync(process.env.DOWN_CMD, { stdio: 'inherit' });
    await win.waitForSelector('.dot.pc', { timeout: 60000 });
    await shot(win, 'offline');
    ok(!await win.isVisible('#offline'), 'without the phone the app just keeps working');
    // keep working without the phone
    await win.click('nav >> text=Архив');
    await win.click('text=+ Новая запись');
    await win.waitForSelector('.panel input[data-k="rtitle"]', { timeout: 15000 });
    await win.fill('.panel input[data-k="rtitle"]', 'Офлайн запись');
    await win.press('.panel input[data-k="rtitle"]', 'Tab');
    await win.waitForTimeout(500);
    ok(await win.evaluate(() => S.records.some(r => r.title === 'Офлайн запись') && QUEUE.length > 0), 'offline: record made on the computer and queued');
    ok(/ждут синхронизации|to sync/.test(await win.innerText('#connText')), 'badge says what waits for the phone: ' + await win.innerText('#connText'));
    if (process.env.UP_CMD) execSync(process.env.UP_CMD, { stdio: 'inherit' });
    await win.waitForTimeout(process.env.UP_WAIT ? Number(process.env.UP_WAIT) : 500);
    await win.evaluate(() => syncNow());
    await win.waitForSelector('.dot.ok', { timeout: 60000 });
    ok(true, 'reconnected');
    await win.waitForFunction(() => QUEUE.length === 0, null, { timeout: 60000 });
    const st3 = await (await fetch(base + '/api/state', { headers: { 'X-Token': tok } })).json();
    ok(st3.store.records.some(r => r.title === 'Офлайн запись'), 'the offline record reached the phone after reconnecting');
  }

  const vault = process.env.SOBRAN_VAULT;
  if (vault) await require('./e2e-brain')({ win, ok, shot, vault });
  await win.click('nav >> text=Статистика'); await win.waitForTimeout(800);
  ok((await win.innerText('main')).includes('Траектория') && (await win.innerText('main')).includes('Какие привычки держатся'), 'stats tab shows the scorecard and Trajectory');
    // restart the app: pairing and data must survive
  if (vault) { await win.click('nav >> text=Второй мозг'); await win.click('.cm-content'); await win.keyboard.press('Control+End'); await win.keyboard.type(' LAST WORDS'); }
  await Promise.all([app.waitForEvent('close', { timeout: 15000 }).catch(() => ok(false, 'the window closes')), app.evaluate(({ BrowserWindow }) => { BrowserWindow.getAllWindows()[0].close(); }).catch(() => {})]);
  if (vault) ok(/LAST WORDS/.test(require('fs').readFileSync(path.join(vault, 'Marketplace.md'), 'utf8')), 'words typed right before closing are not lost');
  const app2 = await electron.launch({ ...opts, timeout: 60000 });
  const win2 = await app2.firstWindow();
  await win2.waitForSelector('#app:not(.hidden)', { timeout: 30000 });
  await win2.waitForSelector('.dot.ok', { timeout: 60000 });
  ok(true, 'after restart: connects without the code');
  await shot(win2, 'restart');
  await app2.evaluate(({ app }) => app.exit(0)).catch(() => {});

  console.log(fails.length ? 'E2E FAILED: ' + fails.join(' | ') : 'E2E ALL PASSED');
  process.exit(fails.length ? 1 : 0);
})().catch(async e => { console.log('E2E CRASH ' + (e.stack || e)); process.exit(1); });
