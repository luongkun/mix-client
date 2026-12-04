import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import { spawnSync } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { testProfileSuite } from './electron-profile-suite.mjs';
import { testServerSuite } from './electron-server-suite.mjs';

const file = fileURLToPath(import.meta.url);
const root = path.resolve(path.dirname(file), '../..');

if (!process.versions.electron) {
  const electron = createRequire(path.join(root, 'launcher-desktop/package.json'))('electron');
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const work = fs.mkdtempSync(path.join(parent, 'mix-electron-runtime-'));
  const dist = path.join(work, 'dist');
  fs.mkdirSync(dist);
  const bin = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin') : '';
  try {
    for (const [command, args] of [
      ['javac', ['-encoding', 'UTF-8', '-d', work, path.join(root, 'tools/regression/fixtures/LaunchProbe.java')]],
      ['jar', ['cfe', path.join(dist, 'MixClient-Launcher.jar'), 'LaunchProbe', '-C', work, 'LaunchProbe.class']]
    ]) {
      const result = spawnSync(bin ? path.join(bin, command + (process.platform === 'win32' ? '.exe' : '')) : command,
        args, { encoding: 'utf8', timeout: 15000 });
      if (result.status !== 0) throw new Error(result.stderr || result.error?.message || `${command} failed`);
    }
    for (const name of ['MixClient.jar', 'minecraft-1.8.9-mcp.jar']) fs.writeFileSync(path.join(dist, name), 'fixture');
    const mc = path.join(work, 'appdata', '.minecraft');
    const version = path.join(mc, 'versions', '1.8.9');
    fs.mkdirSync(version, { recursive: true });
    const client = Buffer.from('cached-client-fixture');
    const index = Buffer.from('{"objects":{}}');
    const info = value => ({ url: 'https://fixture.invalid/not-requested', sha1: crypto.createHash('sha1').update(value).digest('hex'), size: value.length });
    fs.writeFileSync(path.join(version, '1.8.9.jar'), client);
    fs.writeFileSync(path.join(version, '1.8.9.json'), JSON.stringify({ downloads: { client: info(client) },
      libraries: [], assetIndex: { id: 'fixture', ...info(index) } }));
    fs.mkdirSync(path.join(mc, 'assets', 'indexes'), { recursive: true });
    fs.writeFileSync(path.join(mc, 'assets', 'indexes', 'fixture.json'), index);
    const forgeId = '1.8.9-forge1.8.9-11.15.1.2318-1.8.9';
    const forgeDir = path.join(mc, 'versions', forgeId);
    const forgeLibDir = path.join(mc, 'libraries', 'net', 'minecraftforge', 'forge', '1.8.9-11.15.1.2318-1.8.9');
    fs.mkdirSync(forgeDir, { recursive: true });
    fs.mkdirSync(forgeLibDir, { recursive: true });
    fs.writeFileSync(path.join(forgeDir, `${forgeId}.json`), JSON.stringify({ id: forgeId, libraries: [] }));
    fs.writeFileSync(path.join(forgeLibDir, 'forge-1.8.9-11.15.1.2318-1.8.9-universal.jar'), 'fixture');
    fs.mkdirSync(path.join(work, 'userdata'));
    fs.writeFileSync(path.join(work, 'userdata', 'launcher.json'), JSON.stringify({ activeProfile: 'Default', profiles: [{ name: 'Default' }],
      javaPath: bin ? path.join(bin, process.platform === 'win32' ? 'java.exe' : 'java') : 'java',
      autoUpdate: false, autoUpdateLauncher: false, loader: 'forge' }));
    const env = { ...process.env, APPDATA: path.join(work, 'appdata'), MIXCLIENT_DIST: dist, MIX_QA_WORK: work, MIXCLIENT_UPDATE_URL: '' };
    delete env.ELECTRON_RUN_AS_NODE;
    delete env.VITE_DEV_SERVER_URL;
    const result = spawnSync(electron, [file], { env, encoding: 'utf8', timeout: 45000 });
    process.stdout.write(result.stdout ?? '');
    process.stderr.write(result.stderr ?? '');
    if (result.error) throw result.error;
    process.exitCode = result.status ?? 1;
  } catch (error) {
    console.error(error.message);
    process.exitCode = 1;
  } finally {
    try { fs.rmSync(work, { recursive: true, force: true }); } catch { /* Electron may be closing its log */ }
  }
} else {
  const { app, BrowserWindow, safeStorage, dialog, shell } = await import('electron');
  const work = process.env.MIX_QA_WORK;
  app.setPath('userData', path.join(work, 'userdata'));
  app.disableHardwareAcceleration();
  app.whenReady().then(async () => {
    const deadline = setTimeout(() => { console.error('Electron runtime fixture timed out.'); app.exit(1); }, 30000);
    try {
      const { createSessionStorage } = await import('../../launcher-desktop/electron/session-storage.js');
      const secret = 'fixture-electron-runtime-access-token';
      createSessionStorage({ file: path.join(work, 'userdata', 'session.bin'), safeStorage }).writeActive({
        name: 'Fixture', uuid: 'fixture-uuid', accessToken: secret, refreshToken: 'fixture-electron-runtime-refresh-token', offline: true
      });
      // Avoid skin-network lookups by providing a valid local cache entry.
      const cache = path.join(work, 'userdata', 'skin-cache');
      fs.mkdirSync(cache);
      fs.writeFileSync(path.join(cache, 'fixture.png'), Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVQIHWP4z8DwHwAFgAI/ScLbtAAAAABJRU5ErkJggg==', 'base64'));
      fs.writeFileSync(path.join(cache, 'fixture.png.json'), JSON.stringify({ fetchedAt: Date.now(), slim: false }));
      const loaded = new Promise(resolve => app.once('browser-window-created', (_event, window) => {
        window.webContents.once('did-finish-load', () => resolve(window));
      }));
      await import(pathToFileURL(path.join(root, 'launcher-desktop/electron/main.js')).href);
      const window = await loaded;
      const result = await window.webContents.executeJavaScript(`(async () => {
        const api = window.mixclient;
        const messages = [];
        const off = api.runtime.onLogs(event => messages.push(...event.lines));
        const exited = new Promise(resolve => { const offExit = api.onExit(code => { offExit(); resolve(code); }); });
        const launched = await api.launch({ profile: 'Default', loader: 'forge', ramMb: 2048 });
        if (!launched.ok) throw new Error(launched.message);
        const exitCode = await exited;
        const runtime = await api.runtime.state();
        off();
        return { exitCode, runtime, logEvents: messages };
      })()`);
      assert.equal(result.exitCode, 7);
      assert.equal(result.runtime.history.sessions, 1);
      assert.equal(result.runtime.job.diagnosis.kind, 'memory');
      assert.ok(result.runtime.job.logs.some(line => line.source === 'game'));
      assert.ok(result.logEvents.some(line => line.text.includes('OutOfMemoryError')));
      assert.equal(JSON.stringify(result).includes(secret), false);
      const history = fs.readFileSync(path.join(work, 'userdata', 'play-history.json'), 'utf8');
      assert.equal(history.includes(secret), false);
      const out = path.join(root, 'build/qa/launch-center');
      fs.mkdirSync(out, { recursive: true });
      fs.writeFileSync(path.join(out, 'electron-runtime.json'), JSON.stringify(result, null, 2));
      console.log('ELECTRON LAUNCH CENTER OK: real preload IPC, Java preflight/spawn, live file tail, secret redaction, crash diagnosis, history and original exit code');
      await testServerSuite({ window, work, root, secret });
      await testProfileSuite({ window, dialog, shell, work, root, secret });
      clearTimeout(deadline);
      for (const win of BrowserWindow.getAllWindows()) win.destroy();
      app.exit(0);
    } catch (error) {
      clearTimeout(deadline);
      console.error(error.stack ?? error.message);
      app.exit(1);
    }
  });
}
