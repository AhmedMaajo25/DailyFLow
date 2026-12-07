// DailyFlow desktop: a single window around the hosted web app, with tray icon,
// native notifications and an optional start-at-login setting.
const { app, BrowserWindow, Tray, Menu, Notification, ipcMain, shell, nativeImage, session } = require('electron');
const path = require('path');
const fs = require('fs');

const APP_URL = process.env.DF_DEV_URL || 'https://ahmedmaajo25.github.io/DailyFLow/';
const APP_HOST = 'ahmedmaajo25.github.io';
// Sign-in pages that must open inside the window so the session lands in the app.
const AUTH_HOSTS = [/\.supabase\.co$/, /^accounts\.google\.com$/, /^accounts\.youtube\.com$/, /(^|\.)google\.[a-z.]+$/, /(^|\.)gstatic\.com$/];

let win = null, tray = null, quitting = false;
const ICON = path.join(__dirname, 'build', 'icon.png');
const TRAY = path.join(__dirname, 'build', 'tray.png');
const STATE = () => path.join(app.getPath('userData'), 'window.json');

if (!app.requestSingleInstanceLock()) { app.quit(); }
else {
  app.on('second-instance', () => showWin());
  if (process.platform === 'win32') app.setAppUserModelId('com.dailyflow.app');
  app.whenReady().then(start);
}

function readState() { try { return JSON.parse(fs.readFileSync(STATE(), 'utf8')); } catch (e) { return {}; } }
function writeState(s) { try { fs.writeFileSync(STATE(), JSON.stringify(Object.assign(readState(), s))); } catch (e) {} }

function hostOf(u) { try { return new URL(u).hostname; } catch (e) { return ''; } }
function inApp(u) {
  const h = hostOf(u);
  if (u.startsWith('file:')) return true;
  if (h === APP_HOST) return new URL(u).pathname.startsWith('/DailyFLow');
  return AUTH_HOSTS.some(r => r.test(h));
}

function start() {
  // Google refuses sign-in from browsers that announce Electron, so present as plain Chrome.
  const ua = session.defaultSession.getUserAgent().replace(/\s*(Electron|dailyflow-desktop|DailyFlow)\/\S+/gi, '');
  session.defaultSession.setUserAgent(ua);
  app.userAgentFallback = ua;
  session.defaultSession.setPermissionRequestHandler((wc, perm, cb) => cb(['notifications', 'clipboard-sanitized-write', 'clipboard-read', 'media', 'geolocation'].includes(perm)));

  const st = readState();
  win = new BrowserWindow({
    width: st.w || 1280, height: st.h || 820, x: st.x, y: st.y,
    minWidth: 380, minHeight: 560,
    backgroundColor: '#0b0b0d', title: 'DailyFlow', icon: ICON, show: false,
    autoHideMenuBar: true,
    webPreferences: { preload: path.join(__dirname, 'preload.js'), contextIsolation: true, sandbox: true, backgroundThrottling: false, spellcheck: true }
  });
  win.setMenuBarVisibility(false);
  if (st.max) win.maximize();
  win.once('ready-to-show', () => { if (!process.argv.includes('--hidden')) win.show(); });

  const save = () => { if (!win || win.isMinimized()) return; const max = win.isMaximized(); if (max) return writeState({ max }); const b = win.getBounds(); writeState({ x: b.x, y: b.y, w: b.width, h: b.height, max: false }); };
  win.on('resize', save); win.on('move', save);

  win.on('close', e => {
    if (quitting || readState().closeToTray === false) return;
    e.preventDefault(); win.hide();
    if (!readState().trayTip && Notification.isSupported()) {
      writeState({ trayTip: 1 });
      new Notification({ title: 'DailyFlow is still running', body: 'Prayer and reminder alerts keep working. Right-click the tray icon to quit.', icon: ICON }).show();
    }
  });

  // Links that leave the app open in the normal browser.
  win.webContents.setWindowOpenHandler(({ url }) => {
    if (inApp(url) && !/\/download\/?$|privacy\.html/.test(url)) { win.loadURL(url); return { action: 'deny' }; }
    if (/^https?:|^mailto:|^whatsapp:/.test(url)) shell.openExternal(url);
    return { action: 'deny' };
  });
  win.webContents.on('will-navigate', (e, url) => { if (!inApp(url)) { e.preventDefault(); if (/^https?:|^mailto:/.test(url)) shell.openExternal(url); } });

  // No internet on first run: show a small page with a retry button.
  win.webContents.on('did-fail-load', (e, code, desc, url, isMain) => {
    if (isMain && code !== -3 && !url.startsWith('file:')) win.loadFile(path.join(__dirname, 'offline.html'));
  });

  win.loadURL(APP_URL);
  makeTray();
}

function showWin() { if (!win) return; if (win.isMinimized()) win.restore(); win.show(); win.focus(); }

function autostart() { return app.getLoginItemSettings({ args: ['--hidden'] }).openAtLogin; }
function setAutostart(on) { app.setLoginItemSettings({ openAtLogin: !!on, openAsHidden: true, args: ['--hidden'] }); return autostart(); }

function makeTray() {
  tray = new Tray(nativeImage.createFromPath(TRAY));
  tray.setToolTip('DailyFlow');
  const menu = () => Menu.buildFromTemplate([
    { label: 'Open DailyFlow', click: showWin },
    { label: 'Focus timer', click: () => { showWin(); go('focus'); } },
    { label: 'Prayer times', click: () => { showWin(); go('prayer'); } },
    { type: 'separator' },
    { label: 'Start when computer starts', type: 'checkbox', checked: autostart(), click: i => { setAutostart(i.checked); tray.setContextMenu(menu()); } },
    { label: 'Keep running when closed', type: 'checkbox', checked: readState().closeToTray !== false, click: i => writeState({ closeToTray: i.checked }) },
    { type: 'separator' },
    { label: 'Quit DailyFlow', click: () => { quitting = true; app.quit(); } }
  ]);
  tray.setContextMenu(menu());
  tray.on('click', () => { if (win.isVisible() && win.isFocused()) win.hide(); else showWin(); });
  ipcMain.on('df:refresh-tray', () => tray.setContextMenu(menu()));
}

function go(route) { if (win) win.webContents.executeJavaScript(`location.hash='#${route}'`).catch(() => {}); }

ipcMain.handle('df:autostart', () => autostart());
ipcMain.handle('df:set-autostart', (e, on) => { const r = setAutostart(on); ipcMain.emit('df:refresh-tray'); return r; });
ipcMain.handle('df:close-to-tray', () => readState().closeToTray !== false);
ipcMain.handle('df:set-close-to-tray', (e, on) => { writeState({ closeToTray: !!on }); ipcMain.emit('df:refresh-tray'); return !!on; });
ipcMain.on('df:notify', (e, o) => {
  if (!Notification.isSupported() || !o) return;
  const n = new Notification({ title: String(o.title || 'DailyFlow').slice(0, 120), body: String(o.body || '').slice(0, 400), icon: ICON, silent: !!o.silent });
  n.on('click', () => { showWin(); if (o.route) go(String(o.route).replace(/[^a-z0-9-]/gi, '')); });
  n.show();
});
ipcMain.on('df:retry', () => { if (win) win.loadURL(APP_URL); });

app.on('before-quit', () => { quitting = true; });
app.on('activate', showWin);
app.on('window-all-closed', () => { if (process.platform !== 'darwin') app.quit(); });
