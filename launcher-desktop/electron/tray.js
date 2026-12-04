/* System tray integration for the Electron launcher.
   Keeps Mix Client reachable when hidden during gameplay and exposes quick
   shortcuts (Show/Hide, Launch Center, Game Folder, Quit). */

import fs from 'node:fs';
import path from 'node:path';

export function resolveTrayIcon({ rootDir, nativeImage, existsSync = fs.existsSync } = {}) {
  if (!nativeImage) return null;
  const candidates = [
    path.join(rootDir, 'dist', 'assets', 'mix-app-icon.png'),
    path.join(rootDir, 'public', 'assets', 'mix-app-icon.png'),
    path.join(rootDir, 'build', 'icon.png'),
    path.join(rootDir, 'build', 'icon.ico')
  ];
  for (const candidate of candidates) {
    if (!existsSync(candidate)) continue;
    try {
      const image = nativeImage.createFromPath(candidate);
      if (image && (!image.isEmpty || !image.isEmpty())) {
        if (typeof image.resize === 'function' && candidate.toLowerCase().endsWith('.png')) {
          return image.resize({ width: 32, height: 32 });
        }
        return image;
      }
    } catch {
      /* try the next candidate */
    }
  }
  return typeof nativeImage.createEmpty === 'function' ? nativeImage.createEmpty() : null;
}

export function createTrayController({
  Tray,
  Menu,
  nativeImage,
  rootDir,
  onShow = () => {},
  onHide = () => {},
  onNavigate = () => {},
  onOpenGameDir = () => {},
  onQuit = () => {},
  isVisible = () => true,
  isGameRunning = () => false,
  existsSync = fs.existsSync
} = {}) {
  if (typeof Tray !== 'function' || typeof Menu?.buildFromTemplate !== 'function') {
    return {
      update() {},
      notifyHidden() {},
      destroy() {},
      isActive: () => false
    };
  }

  let tray = null;
  try {
    const icon = resolveTrayIcon({ rootDir, nativeImage, existsSync });
    tray = new Tray(icon);
  } catch {
    return {
      update() {},
      notifyHidden() {},
      destroy() {},
      isActive: () => false
    };
  }

  function update() {
    if (!tray || tray.isDestroyed?.()) return;
    const running = Boolean(isGameRunning());
    const visible = Boolean(isVisible());
    tray.setToolTip?.(running ? 'Mix Client — Game running' : 'Mix Client Launcher');
    const template = [
      { label: running ? 'Mix Client · Running' : 'Mix Client · Ready', enabled: false },
      { type: 'separator' },
      visible
        ? { label: 'Hide Launcher', click: () => onHide() }
        : { label: 'Show Launcher', click: () => onShow() },
      { label: 'Open Launch Center', click: () => onNavigate('launch-center') },
      { label: 'Open Game Folder', click: () => onOpenGameDir() },
      { type: 'separator' },
      { label: 'Quit', click: () => onQuit() }
    ];
    tray.setContextMenu(Menu.buildFromTemplate(template));
  }

  function notifyHidden() {
    if (!tray || tray.isDestroyed?.()) return;
    tray.setToolTip?.('Mix Client — Running in background');
    update();
  }

  function destroy() {
    if (tray && !tray.isDestroyed?.()) {
      tray.destroy();
    }
    tray = null;
  }

  tray.on?.('click', () => onShow());
  tray.on?.('double-click', () => onShow());
  update();

  return {
    update,
    notifyHidden,
    destroy,
    isActive: () => Boolean(tray && !tray.isDestroyed?.())
  };
}
