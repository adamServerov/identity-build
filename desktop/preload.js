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
  writeVault: (name, text) => ipcRenderer.invoke('vault:write', name, text),
  onSync: cb => ipcRenderer.on('sync', () => cb()),
});
