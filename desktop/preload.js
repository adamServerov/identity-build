'use strict';
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('desk', {
  scan: want => ipcRenderer.invoke('scan', want || ''),
  version: () => ipcRenderer.invoke('version'),
  getSettings: () => ipcRenderer.invoke('settings:get'),
  setSettings: patch => ipcRenderer.invoke('settings:set', patch),
  open: url => ipcRenderer.invoke('open', url),
  show: () => ipcRenderer.invoke('show'),
  openFile: (name, bytes) => ipcRenderer.invoke('openFile', name, bytes),
  vault: Object.fromEntries(['load', 'write', 'writeMany', 'rename', 'remove', 'mkdir', 'attach', 'bytes', 'reveal', 'choose']
    .map(n => [n, async (...a) => { const r = await ipcRenderer.invoke('vault:' + n, ...a); if (!r.ok) throw new Error(r.error); return r.value; }])),
  onVault: cb => ipcRenderer.on('vault:changed', () => cb()),
  onSync: cb => ipcRenderer.on('sync', () => cb()),
});
