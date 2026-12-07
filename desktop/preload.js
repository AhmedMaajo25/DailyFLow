// Small, safe bridge the web app uses to know it runs on the desktop.
const { contextBridge, ipcRenderer } = require('electron');
contextBridge.exposeInMainWorld('DF_DESKTOP', {
  platform: process.platform,
  getAutostart: () => ipcRenderer.invoke('df:autostart'),
  setAutostart: on => ipcRenderer.invoke('df:set-autostart', !!on),
  getCloseToTray: () => ipcRenderer.invoke('df:close-to-tray'),
  setCloseToTray: on => ipcRenderer.invoke('df:set-close-to-tray', !!on),
  notify: (title, body, route) => ipcRenderer.send('df:notify', { title, body, route }),
  retry: () => ipcRenderer.send('df:retry')
});
