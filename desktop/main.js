'use strict';
const { app, BrowserWindow, ipcMain, shell, Menu, Tray, nativeImage, Notification } = require('electron');
const path = require('path');
const fs = require('fs');
const { scan } = require('./scan');

if (!app.requestSingleInstanceLock()) { app.quit(); }
app.setAppUserModelId('app.sobran.desktop'); // needed for Windows notifications

const ICON = path.join(__dirname, 'build', 'icon.png');
const PAGE = path.join(__dirname, 'page', 'index.html');
const RELEASES = 'https://github.com/adamServerov/identity-build/releases/latest';

// ---- settings kept next to the app's data ----
const SETTINGS_FILE = () => path.join(app.getPath('userData'), 'settings.json');
const DEFAULTS = { startWithWindows: false, closeToTray: true, trayHintShown: false };
let settings = { ...DEFAULTS };
function loadSettings() {
  try { settings = { ...DEFAULTS, ...JSON.parse(fs.readFileSync(SETTINGS_FILE(), 'utf8')) }; } catch (e) { settings = { ...DEFAULTS }; }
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
    e.preventDefault();
    if (/^https?:/.test(url)) shell.openExternal(url);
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
  win.on('closed', () => { win = null; });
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
  fs.mkdirSync(dir, { recursive: true });
  const f = path.join(dir, safe);
  fs.writeFileSync(f, Buffer.from(bytes));
  const err = await shell.openPath(f);
  return err || '';
});

ipcMain.handle('vault:write', async (_e, name, text) => {
  const safe = String(name || 'note.md').replace(/[\\/:*?"<>|]+/g, '_');
  const root = path.join(app.getPath('userData'), 'vault');
  const file = path.join(root, safe);
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, String(text || ''), 'utf8');
  return file;
});

app.on('second-instance', showWin);
app.on('before-quit', () => { quitting = true; });
app.whenReady().then(() => {
  loadSettings();
  applyLogin();
  createTray();
  create(process.argv.includes('--hidden'));
});
app.on('window-all-closed', () => { if (quitting || !settings.closeToTray) app.quit(); });
