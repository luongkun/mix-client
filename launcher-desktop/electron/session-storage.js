import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';

const ENCRYPTED = 'os:v1:';
const MEMORY = 'memory:v1:';
const ACTIVE = 'mixclient-session:v1:';
const MEMORY_NOTICE = 'OS credential protection is unavailable. New sign-ins stay in memory until the launcher closes.';

export function createSessionStorage({ file, safeStorage, platform = process.platform, onWarning = () => {} }) {
  const temporary = new Map();
  let active;
  let loaded = false;
  let encryptionFailed = false;
  let warned = false;

  function available() {
    try {
      return !encryptionFailed && safeStorage.isEncryptionAvailable()
        && (platform !== 'linux' || safeStorage.getSelectedStorageBackend?.() !== 'basic_text');
    } catch {
      return false;
    }
  }

  function warn() {
    if (!warned) {
      warned = true;
      onWarning(MEMORY_NOTICE);
    }
  }

  function status() {
    const persistent = available();
    return { persistent, message: persistent ? 'Sign-ins are protected by the OS credential store.' : MEMORY_NOTICE };
  }

  function seal(session) {
    if (!session) return null;
    if (available()) {
      try {
        return ENCRYPTED + safeStorage.encryptString(JSON.stringify(session)).toString('base64');
      } catch {
        encryptionFailed = true;
      }
    }
    warn();
    const id = MEMORY + crypto.randomUUID();
    temporary.set(id, session);
    return id;
  }

  function unseal(value) {
    if (typeof value !== 'string') return null;
    if (value.startsWith(MEMORY)) return temporary.get(value) ?? null;
    const current = value.startsWith(ENCRYPTED);
    const buffer = Buffer.from(current ? value.slice(ENCRYPTED.length) : value, 'base64');
    if (available()) {
      try {
        return JSON.parse(safeStorage.decryptString(buffer));
      } catch {
        // Only legacy, untagged records may contain plain JSON.
      }
    }
    if (!current) {
      try { return JSON.parse(buffer.toString('utf8')); } catch { /* not a legacy record */ }
    }
    return null;
  }

  function writeActive(session) {
    loaded = true;
    active = session;
    if (!session) {
      fs.rmSync(file, { force: true });
      return;
    }
    const sealed = seal(session);
    if (sealed.startsWith(MEMORY)) {
      temporary.delete(sealed);
      fs.rmSync(file, { force: true });
      return;
    }
    fs.mkdirSync(path.dirname(file), { recursive: true });
    const temp = file + '.tmp';
    try {
      fs.writeFileSync(temp, ACTIVE + sealed, { encoding: 'utf8', mode: 0o600 });
      fs.renameSync(temp, file);
    } finally {
      fs.rmSync(temp, { force: true });
    }
  }

  function readActive() {
    if (loaded) return active ?? null;
    loaded = true;
    active = null;
    let payload;
    try { payload = fs.readFileSync(file); } catch { return null; }
    const text = payload.toString('utf8');
    if (text.startsWith(ACTIVE)) {
      active = unseal(text.slice(ACTIVE.length));
    } else {
      if (available()) {
        try { active = JSON.parse(safeStorage.decryptString(payload)); } catch { /* legacy plaintext below */ }
      }
      if (!active) {
        try { active = JSON.parse(text); } catch { /* preserve an unreadable encrypted file */ }
      }
      if (active) writeActive(active);
    }
    return active;
  }

  function migrate(sealed) {
    if (typeof sealed !== 'string' || sealed.startsWith(ENCRYPTED) || sealed.startsWith(MEMORY)) return sealed;
    const session = unseal(sealed);
    return session ? seal(session) : sealed;
  }

  function forget(sealed) {
    temporary.delete(sealed);
  }

  return { seal, unseal, migrate, forget, readActive, writeActive, status };
}
