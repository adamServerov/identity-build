'use strict';
const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('desk', {
  scan: () => ipcRenderer.invoke('scan'),
  version: () => ipcRenderer.invoke('version'),
});
