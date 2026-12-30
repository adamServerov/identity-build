'use strict';
const { app, BrowserWindow, ipcMain, shell, Menu, Tray, nativeImage, Notification, dialog } = require('electron');
const path = require('path');
const fs = require('fs');
const { scan } = require('./scan');
const { Vault } = require('./vault');
const { DataStore } = require('./datastore');

if (!app.requestSingleInstanceLock()) { app.quit(); return; }
app.setAppUserModelId('app.sobran.desktop'); // needed for Windows notifications

const ICON = path.join(__dirname, 'build', 'icon.png');
const PAGE = path.join(__dirname, 'page', 'index.html');
const RELEASES = 'https://github.com/adamServerov/identity-build/releases/latest';

// ---- settings kept next to the app's data ----
const SETTINGS_FILE = () => path.join(app.getPath('userData'), 'settings.json');
const DEFAULTS = { startWithWindows: false, closeToTray: false, closeBehaviorVersion: 2, trayHintShown: false };
let settings = { ...DEFAULTS };
function loadSettings() {
  try { const saved = JSON.parse(fs.readFileSync(SETTINGS_FILE(), 'utf8'));
    settings = { ...DEFAULTS, ...saved };
    if (saved.closeBehaviorVersion !== 2) {
      settings.closeToTray = false;
      settings.closeBehaviorVersion = 2;
      saveSettings();
    } } catch (e) { settings = { ...DEFAULTS }; }
}
function saveSettings() {
  try { fs.mkdirSync(path.dirname(SETTINGS_FILE()), { recursive: true }); fs.writeFileSync(SETTINGS_FILE(), JSON.stringify(settings, null, 2)); } catch (e) {}
}
function applyLogin() {
  if (process.platform !== 'win32' || !app.isPackaged) return;
  app.setLoginItemSettings({ openAtLogin: !!settings.startWithWindows, args: ['--hidden'] });
}

let win = null, tray = null, quitting = false;

function showWin() {
  if (!win) return create(false);
  if (win.isMinimized()) win.restore();
  win.show(); win.focus();
}

function create(hidden) {
  win = new BrowserWindow({
    width: 1400, height: 900, minWidth: 900, minHeight: 600,
    show: !hidden,
    title: 'Sobran',
    backgroundColor: '#f4f5f9',
    icon: ICON,
    autoHideMenuBar: true,
    webPreferences: {
      preload: path.join(__dirname, 'preload.js'),
      contextIsolation: true,
      nodeIntegration: false,
      sandbox: true,
    },
  });
  Menu.setApplicationMenu(null);
  win.loadFile(PAGE);
  // links (attached files, backups) open in the normal browser / viewer
  win.webContents.setWindowOpenHandler(({ url }) => { if (/^https?:/.test(url)) shell.openExternal(url); return { action: 'deny' }; });
  // never navigate away from the app: e.g. a file dropped outside a drop zone
  win.webContents.on('will-navigate', (e, url) => {
    if (url === win.webContents.getURL()) return; // the page reloading itself, e.g. after changing the language
    e.preventDefault();
    if (/^https?:/.test(url)) shell.openExternal(url);
  });
  win.on('session-end', () => { quitting = true; });
  let prompting = false;
  win.on('unresponsive', async () => {
    if (prompting || !win) return;
    prompting = true;
    const target = win;
    try {
      const result = await require('electron').dialog.showMessageBox(target,{
        type:'warning', buttons:['Wait / Подождать','Close / Закрыть'], cancelId:0, defaultId:0,
        message:'Sobran — приложение не отвечает / App unresponsive',
        detail:'Несохранённые изменения могут быть потеряны. Unsaved changes may be lost.'
      });
      if (result.response === 1 && !target.isDestroyed()) { quitting = true; target.destroy(); }
    } finally { prompting = false; }
  });
  win.on('close', e => {
    if (quitting || !settings.closeToTray) return;
    e.preventDefault();
    win.hide();
    if (!settings.trayHintShown && Notification.isSupported()) {
      new Notification({ title: 'Sobran', body: 'Sobran keeps running in the tray, so reminders still arrive. Right-click the tray icon to quit.', icon: ICON }).show();
      settings.trayHintShown = true; saveSettings();
    }
  });
  let flushed = false;
  win.on('close', e => {
    if (e.defaultPrevented || flushed) return;
    e.preventDefault(); flushed = true;
    const target = win, done = () => { if (!target.isDestroyed()) target.destroy(); };
    Promise.race([target.webContents.executeJavaScript('Promise.allSettled([window.Brain?Brain.flush():0,window.saveNow?saveNow():0]).then(()=>0)').catch(() => {}), new Promise(r => setTimeout(r, 5000))]).then(done);
  });
  win.on('closed', () => { win = null; if (quitting || !settings.closeToTray) app.quit(); });
}

function createTray() {
  const img = nativeImage.createFromPath(ICON).resize({ width: 16, height: 16 });
  tray = new Tray(img);
  tray.setToolTip('Sobran');
  tray.setContextMenu(Menu.buildFromTemplate([
    { label: 'Open Sobran', click: showWin },
    { label: 'Sync now', click: () => { showWin(); if (win) win.webContents.send('sync'); } },
    { type: 'separator' },
    { label: 'Quit', click: () => { quitting = true; app.quit(); } },
  ]));
  tray.on('click', showWin);
}

ipcMain.handle('scan', (_e, want) => scan({ want: typeof want === 'string' ? want : '' }));
ipcMain.handle('version', () => app.getVersion());
ipcMain.handle('settings:get', () => ({ ...settings }));
ipcMain.handle('settings:set', (_e, patch) => {
  if (patch && typeof patch === 'object') {
    for (const k of ['startWithWindows', 'closeToTray']) if (k in patch) settings[k] = !!patch[k];
    saveSettings(); applyLogin();
  }
  return { ...settings };
});
ipcMain.handle('open', (_e, url) => {
  if (url === 'releases') return shell.openExternal(RELEASES);
  if (typeof url === 'string' && /^https?:\/\//.test(url)) return shell.openExternal(url);
});
ipcMain.handle('show', () => showWin());
// opens an attached file with the normal Windows program, from a temporary copy
ipcMain.handle('openFile', async (_e, name, bytes) => {
  const safe = String(name || 'file').replace(/[\\/:*?"<>|]+/g, '_').slice(0, 120) || 'file';
  const dir = path.join(app.getPath('temp'), 'sobran-files');
  await fs.promises.mkdir(dir, { recursive: true });
  const f = path.join(dir, safe);
  await fs.promises.writeFile(f, Buffer.from(bytes));
  const err = await shell.openPath(f);
  return err || '';
});

// ---- the notes vault: ordinary .md files in a folder the user can open with any editor ----
let vault = null;
function openVault(dir) {
  if (vault) vault.close();
  vault = new Vault(dir, {
    backups: path.join(app.getPath('userData'), 'vault-backups'),
    trash: f => shell.trashItem(f),
    onChange: () => { if (win && !win.isDestroyed()) win.webContents.send('vault:changed'); },
  });
  return vault;
}
function theVault() {
  return vault || openVault(process.env.SOBRAN_VAULT || settings.vaultDir || path.join(app.getPath('documents'), 'Sobran Vault'));
}
const call = (name, fn) => ipcMain.handle('vault:' + name, async (_e, ...a) => {
  try { return { ok: true, value: await fn(theVault(), ...a) }; }
  catch (e) { return { ok: false, error: e.code || e.message || 'error' }; }
});
call('load', v => v.load());
call('write', (v, p, text) => v.write(p, text));
call('writeMany', (v, list) => v.writeMany(list));
call('rename', (v, a, b) => v.rename(a, b));
call('remove', (v, p) => v.remove(p));
call('mkdir', (v, p) => v.mkdir(p));
call('attach', (v, name, bytes) => v.attach(name, Buffer.from(bytes)));
call('bytes', (v, p) => v.bytes(p));
call('reveal', (v, p) => shell.openPath(p ? v.resolve(p) : v.dir));
call('choose', async () => {
  const r = await dialog.showOpenDialog(win, { properties: ['openDirectory', 'createDirectory'], defaultPath: theVault().dir });
  if (r.canceled || !r.filePaths[0]) return null;
  settings.vaultDir = r.filePaths[0]; saveSettings();
  return openVault(settings.vaultDir).dir;
});

// ---- the app's data: ordinary files next to the settings, so the app works without the phone ----
let data = null;
const theData = () => data || (data = new DataStore(path.join(app.getPath('userData'), 'data')));
for (const n of ['load', 'save', 'keep', 'put', 'get', 'drop', 'keys']) ipcMain.handle('data:' + n, async (_e, ...a) => {
  try { return { ok: true, value: await theData()[n](...a) }; } catch (e) { return { ok: false, error: e.code || e.message || 'error' }; }
});
ipcMain.handle('data:reveal', () => { fs.mkdirSync(theData().dir, { recursive: true }); return shell.openPath(theData().dir); });

app.on('second-instance', showWin);
app.on('before-quit', () => { quitting = true; if (vault) vault.close(); });
app.whenReady().then(() => {
  loadSettings();
  applyLogin();
  createTray();
  create(process.argv.includes('--hidden'));
});
app.on('window-all-closed', () => { if (quitting || !settings.closeToTray) app.quit(); });
