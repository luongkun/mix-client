/* CommonJS on purpose: this package sets "type": "module", and an Electron
   preload script still has to be CommonJS to run with context isolation. */

const { contextBridge, ipcRenderer, webUtils } = require('electron');

function subscribe(channel, callback) {
  const listener = (_event, payload) => callback(payload);
  ipcRenderer.on(channel, listener);
  return () => ipcRenderer.removeListener(channel, listener);
}

contextBridge.exposeInMainWorld('mixclient', {
  state: () => ipcRenderer.invoke('app:state'),
  save: (patch) => ipcRenderer.invoke('app:save', patch),
  saveProfile: (profile) => ipcRenderer.invoke('profiles:save', profile),
  backups: {
    list: () => ipcRenderer.invoke('backups:list'),
    create: () => ipcRenderer.invoke('backups:create'),
    restore: (id) => ipcRenderer.invoke('backups:restore', id)
  },
  profiles: {
    change: (payload) => ipcRenderer.invoke('profiles:change', payload),
    openFolder: (id) => ipcRenderer.invoke('profiles:open-folder', id),
    export: (id) => ipcRenderer.invoke('profiles:export', id),
    import: (payload) => ipcRenderer.invoke('profiles:import', payload)
  },
  servers: {
    list: () => ipcRenderer.invoke('servers:list'),
    change: payload => ipcRenderer.invoke('servers:change', payload),
    status: payload => ipcRenderer.invoke('servers:status', payload),
    connect: payload => ipcRenderer.invoke('servers:connect', payload)
  },

  beginLogin: () => ipcRenderer.invoke('auth:begin'),
  loginOffline: (username) => ipcRenderer.invoke('auth:offline', username),
  accounts: {
    list: () => ipcRenderer.invoke('accounts:list'),
    addOffline: (name) => ipcRenderer.invoke('accounts:add-offline', name),
    select: (id) => ipcRenderer.invoke('accounts:select', id),
    remove: (id) => ipcRenderer.invoke('accounts:remove', id)
  },
  cancelLogin: () => ipcRenderer.invoke('auth:cancel'),
  signOut: () => ipcRenderer.invoke('auth:signout'),

  launch: (options) => ipcRenderer.invoke('game:launch', options),
  ensureInstalled: () => ipcRenderer.invoke('install:ensure'),
  runtime: {
    state: () => ipcRenderer.invoke('runtime:state'),
    cancel: () => ipcRenderer.invoke('runtime:cancel'),
    verify: (repair = false) => ipcRenderer.invoke('runtime:verify', { repair }),
    export: () => ipcRenderer.invoke('runtime:export'),
    onState: (callback) => subscribe('runtime:state', callback),
    onLogs: (callback) => subscribe('runtime:logs', callback)
  },

  mods: {
    list: () => ipcRenderer.invoke('mods:list'),
    check: () => ipcRenderer.invoke('mods:check'),
    add: () => ipcRenderer.invoke('mods:add'),
    addFiles: (paths) => ipcRenderer.invoke('mods:add-files', paths),
    toggle: (file, enabled) => ipcRenderer.invoke('mods:toggle', { file, enabled }),
    remove: (file) => ipcRenderer.invoke('mods:remove', file),
    reveal: (file) => ipcRenderer.invoke('mods:reveal', file),
    searchModrinth: (payload) => ipcRenderer.invoke('mods:modrinth-search', payload),
    modrinthVersions: (projectId) => ipcRenderer.invoke('mods:modrinth-versions', { projectId }),
    installModrinth: (payload) => ipcRenderer.invoke('mods:modrinth-install', payload)
  },
  filePath: (file) => {
    try {
      return webUtils?.getPathForFile?.(file) || file?.path || '';
    } catch {
      return '';
    }
  },
  forge: {
    status: () => ipcRenderer.invoke('forge:status'),
    ensure: () => ipcRenderer.invoke('forge:ensure')
  },

  checkUpdate: () => ipcRenderer.invoke('update:check'),
  applyUpdate: (payload) => ipcRenderer.invoke('update:apply', payload),
  restartForUpdate: () => ipcRenderer.invoke('update:restart'),
  updatesReady: () => ipcRenderer.invoke('update:ready'),
  updateState: () => ipcRenderer.invoke('update:state'),
  accountSkin: (username) => ipcRenderer.invoke('skin:account', username),
  localSkins: () => ipcRenderer.invoke('skin:local'),
  addSkin: () => ipcRenderer.invoke('skin:add'),
  wardrobeState: () => ipcRenderer.invoke('wardrobe:state'),
  setCape: (name) => ipcRenderer.invoke('wardrobe:cape', name),
  setWings: (id) => ipcRenderer.invoke('wardrobe:wings', id),

  openDir: (target) => ipcRenderer.invoke('app:open-dir', target),
  openUrl: (url) => ipcRenderer.invoke('app:open-url', url),
  window: (action) => ipcRenderer.invoke('app:window', action),

  onLog: (callback) => subscribe('game:log', callback),
  onExit: (callback) => subscribe('game:exit', callback),
  onAuthCode: (callback) => subscribe('auth:code', callback),
  onAuthStatus: (callback) => subscribe('auth:status', callback),
  onAuthDone: (callback) => subscribe('auth:done', callback),
  onAuthError: (callback) => subscribe('auth:error', callback),
  onStorageStatus: (callback) => subscribe('auth:storage', callback),
  onProgress: (callback) => subscribe('install:progress', callback),
  onUpdateProgress: (callback) => subscribe('update:progress', callback),
  onUpdateStatus: (callback) => subscribe('update:status', callback),
  onNavigate: (callback) => subscribe('ui:navigate', callback)
});
