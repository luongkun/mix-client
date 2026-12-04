import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { createSessionStorage } from '../../launcher-desktop/electron/session-storage.js';

const file = fileURLToPath(import.meta.url);
const root = path.resolve(path.dirname(file), '../..');

if (!process.versions.electron) {
  const electron = createRequire(path.join(root, 'launcher-desktop/package.json'))('electron');
  const env = { ...process.env };
  delete env.ELECTRON_RUN_AS_NODE;
  const result = spawnSync(electron, [file], { env, encoding: 'utf8', timeout: 30000 });
  process.stdout.write(result.stdout ?? '');
  process.stderr.write(result.stderr ?? '');
  if (result.error) console.error(result.error.message);
  process.exit(result.status ?? 1);
} else {
  const { app, safeStorage } = await import('electron');
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const work = fs.mkdtempSync(path.join(parent, 'mix-electron-storage-'));
  app.setPath('userData', work);
  app.disableHardwareAcceleration();
  app.whenReady().then(() => {
    let code = 0;
    try {
      const config = { file: path.join(work, 'session.bin'), safeStorage };
      const store = createSessionStorage(config);
      assert.equal(store.status().persistent, true, 'OS keystore is unavailable in this environment');
      const session = { name: 'Fixture', accessToken: 'fixture-access-only', refreshToken: 'fixture-refresh-only' };
      store.writeActive(session);
      assert.equal(fs.readFileSync(config.file).includes(Buffer.from(session.refreshToken)), false);
      assert.deepEqual(createSessionStorage(config).readActive(), session);
      const sealed = store.seal(session);
      assert.deepEqual(createSessionStorage(config).unseal(sealed), session);
      console.log('ELECTRON STORAGE OK: real safeStorage availability, encrypted disk round-trip and saved-account round-trip');
    } catch (error) {
      code = 1;
      console.error(error.message);
    } finally {
      try { fs.rmSync(work, { recursive: true, force: true }); } catch { /* Electron may still hold its log */ }
      app.exit(code);
    }
  });
}
