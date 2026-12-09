const { contextBridge, ipcRenderer } = require('electron');

contextBridge.exposeInMainWorld('launcher', {
  state: () => ipcRenderer.invoke('state'),
  settings: (patch) => ipcRenderer.invoke('settings', patch),
  login: () => ipcRenderer.invoke('login'),
  cancelLogin: () => ipcRenderer.invoke('login-cancel'),
  switchAccount: (uuid) => ipcRenderer.invoke('switch-account', uuid),
  removeAccount: (uuid) => ipcRenderer.invoke('remove-account', uuid),
  exportAccounts: (password, uuids) => ipcRenderer.invoke('export-accounts', password, uuids),
  pickImport: () => ipcRenderer.invoke('import-accounts-pick'),
  importAccounts: (password) => ipcRenderer.invoke('import-accounts', password),
  play: (opts) => ipcRenderer.invoke('play', opts),
  openFolder: () => ipcRenderer.invoke('open-folder'),
  optifineGet: () => ipcRenderer.invoke('optifine-get'),
  optifinePick: () => ipcRenderer.invoke('optifine-pick'),
  openUrl: (url) => ipcRenderer.invoke('open-url', url),
  updateState: () => ipcRenderer.invoke('update-state'),
  installUpdate: () => ipcRenderer.invoke('update-install'),
  minimize: () => ipcRenderer.invoke('window-minimize'),
  close: () => ipcRenderer.invoke('window-close'),
  on: (channel, fn) => {
    if (['login-code', 'progress', 'game-exit', 'update', 'accounts'].includes(channel)) ipcRenderer.on(channel, (e, data) => fn(data));
  },
});
