'use strict';
const { contextBridge, ipcRenderer } = require('electron');
const calls = (group, names) => Object.fromEntries(names.map(n => [n, async (...a) => { const r = await ipcRenderer.invoke(group + ':' + n, ...a); if (!r.ok) throw new Error(r.error); return r.value; }]));

contextBridge.exposeInMainWorld('desk', {
  scan: want => ipcRenderer.invoke('scan', want || ''),
  version: () => ipcRenderer.invoke('version'),
  getSettings: () => ipcRenderer.invoke('settings:get'),
  setSettings: patch => ipcRenderer.invoke('settings:set', patch),
  open: url => ipcRenderer.invoke('open', url),
  show: () => ipcRenderer.invoke('show'),
  openFile: (name, bytes) => ipcRenderer.invoke('openFile', name, bytes),
  vault: calls('vault', ['load', 'write', 'writeMany', 'rename', 'remove', 'mkdir', 'attach', 'bytes', 'reveal', 'choose']),
  data: { ...calls('data', ['load', 'save', 'keep', 'put', 'get', 'drop', 'keys']), reveal: () => ipcRenderer.invoke('data:reveal') },
  onVault: cb => ipcRenderer.on('vault:changed', () => cb()),
  onSync: cb => ipcRenderer.on('sync', () => cb()),
});
