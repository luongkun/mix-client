import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createSessionStorage } from '../../launcher-desktop/electron/session-storage.js';

const session = { name: 'Fixture', accessToken: 'secret-access', refreshToken: 'secret-refresh' };

function fixture(t, options = {}) {
  const root = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(root, { recursive: true });
  const dir = fs.mkdtempSync(path.join(root, 'mix-storage-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const key = crypto.randomBytes(32);
  const safeStorage = {
    isEncryptionAvailable: () => true,
    encryptString(value) {
      const iv = crypto.randomBytes(12);
      const cipher = crypto.createCipheriv('aes-256-gcm', key, iv);
      const encrypted = Buffer.concat([cipher.update(value, 'utf8'), cipher.final()]);
      return Buffer.concat([iv, cipher.getAuthTag(), encrypted]);
    },
    decryptString(value) {
      const decipher = crypto.createDecipheriv('aes-256-gcm', key, value.subarray(0, 12));
      decipher.setAuthTag(value.subarray(12, 28));
      return Buffer.concat([decipher.update(value.subarray(28)), decipher.final()]).toString('utf8');
    },
    ...options
  };
  const warnings = [];
  const file = path.join(dir, 'session.bin');
  const make = (platform = 'linux') => createSessionStorage({ file, safeStorage, platform, onWarning: text => warnings.push(text) });
  return { store: make(), make, file, safeStorage, warnings };
}

test('protected sessions survive a store restart without plaintext on disk', t => {
  const f = fixture(t);
  f.store.writeActive(session);
  assert.equal(fs.readFileSync(f.file).includes(Buffer.from(session.refreshToken)), false);
  assert.deepEqual(f.make().readActive(), session);
  assert.equal(f.store.status().persistent, true);
});

test('unavailable OS encryption keeps new sign-ins in memory only', t => {
  const f = fixture(t, { isEncryptionAvailable: () => false });
  f.store.writeActive(session);
  const sealed = f.store.seal(session);
  assert.match(sealed, /^memory:v1:/);
  assert.equal(sealed.includes(session.refreshToken), false);
  assert.equal(fs.existsSync(f.file), false);
  assert.deepEqual(f.store.readActive(), session);
  assert.deepEqual(f.store.unseal(sealed), session);
  assert.equal(f.make().unseal(sealed), null);
  assert.equal(f.make().readActive(), null);
  assert.equal(f.warnings.length, 1);
});

test('encryption failures never fall back to base64 JSON', t => {
  const f = fixture(t, { encryptString() { throw new Error('Key store unavailable'); } });
  f.store.writeActive(session);
  assert.equal(f.store.status().persistent, false);
  assert.equal(fs.existsSync(f.file), false);
  assert.deepEqual(f.store.readActive(), session);
});

test('basic_text backends are treated as memory-only storage', t => {
  const f = fixture(t, { getSelectedStorageBackend: () => 'basic_text' });
  assert.equal(f.store.status().persistent, false);
  assert.match(f.store.seal(session), /^memory:/);
});

test('Windows never calls the Linux-only backend getter', t => {
  const f = fixture(t, { getSelectedStorageBackend() { throw new Error('Linux only'); } });
  const windows = f.make('win32');
  assert.equal(windows.status().persistent, true);
  windows.writeActive(session);
  assert.deepEqual(f.make('win32').readActive(), session);
});

test('an OS keystore availability error does not prevent sign-in', t => {
  const f = fixture(t, { isEncryptionAvailable() { throw new Error('OS key store unavailable'); } });
  f.store.writeActive(session);
  assert.equal(f.store.status().persistent, false);
  assert.deepEqual(f.store.readActive(), session);
  assert.equal(fs.existsSync(f.file), false);
});

test('legacy plaintext active sessions are migrated to encryption on read', t => {
  const f = fixture(t);
  fs.writeFileSync(f.file, JSON.stringify(session));
  assert.deepEqual(f.store.readActive(), session);
  assert.equal(fs.readFileSync(f.file, 'utf8').includes(session.refreshToken), false);
  assert.deepEqual(f.make().readActive(), session);
});

test('legacy plaintext sessions are removed from disk when encryption is unavailable', t => {
  const f = fixture(t, { isEncryptionAvailable: () => false });
  fs.writeFileSync(f.file, JSON.stringify(session));
  assert.deepEqual(f.store.readActive(), session);
  assert.equal(fs.existsSync(f.file), false);
});

test('legacy encrypted sessions and base64 account records remain readable', t => {
  const f = fixture(t);
  fs.writeFileSync(f.file, f.safeStorage.encryptString(JSON.stringify(session)));
  assert.deepEqual(f.store.readActive(), session);
  const old = Buffer.from(JSON.stringify(session)).toString('base64');
  const migrated = f.store.migrate(old);
  assert.match(migrated, /^os:v1:/);
  assert.deepEqual(f.store.unseal(migrated), session);
});

test('tagged encrypted records never downgrade to plaintext after a decrypt failure', t => {
  const f = fixture(t);
  const forged = 'os:v1:' + Buffer.from(JSON.stringify(session)).toString('base64');
  assert.equal(f.store.unseal(forged), null);
});

test('an unreadable encrypted active session is preserved for recovery', t => {
  const f = fixture(t, { isEncryptionAvailable: () => false });
  const data = Buffer.from('encrypted-data-from-another-user');
  fs.writeFileSync(f.file, data);
  assert.equal(f.store.readActive(), null);
  assert.deepEqual(fs.readFileSync(f.file), data);
});

test('sign-out removes the active file and forgetting a temporary account removes its session', t => {
  const f = fixture(t);
  f.store.writeActive(session);
  f.store.writeActive(null);
  assert.equal(fs.existsSync(f.file), false);
  assert.equal(f.store.readActive(), null);
  const transient = fixture(t, { isEncryptionAvailable: () => false });
  const sealed = transient.store.seal(session);
  transient.store.forget(sealed);
  assert.equal(transient.store.unseal(sealed), null);
});
