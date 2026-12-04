import crypto from 'node:crypto';
import fs from 'node:fs';
import { profileRecord, profileName, runtimeSettings } from './profiles.js';
import { atomicBytes, localFile, readBounded, replaceFiles } from './safe-files.js';

const MAX_FILE = 8 * 1024 * 1024;
const MAX_SNAPSHOT = 32 * 1024 * 1024;
const OPTIONS = ['options.txt', 'optionsof.txt'];
const digest = bytes => crypto.createHash('sha256').update(bytes).digest('hex');

export function profileHudPath(name) { return `mixclient/profile/${profileName(name)}.json`; }

export function createBackupStore({ dir, keep = 5, maxBytes = 160 * 1024 * 1024, now = Date.now }) {
  const cache = new Map();
  const summaryCache = new Map();
  const fileFor = id => {
    if (!/^[a-f0-9-]{36}$/.test(id ?? '')) throw new Error('Invalid backup identifier.');
    return localFile(dir, `${id}.json`);
  };
  const summaryFrom = (id, value, size) => ({
    id, at: value.at, profile: value.profile.name, profileId: value.profile.id,
    instance: value.profile.instance, reason: value.reason, size,
    files: value.files.filter(file => file.data !== null).length,
    mods: value.profile.mods?.length ?? 0
  });
  function read(id) {
    const bytes = readBounded(fileFor(id), MAX_SNAPSHOT);
    const value = JSON.parse(bytes.toString('utf8'));
    if (value.format !== 'mixclient-backup' || value.version !== 1 || value.id !== id || !Array.isArray(value.files)) throw new Error('Unsupported or damaged backup.');
    const profile = profileRecord(value.profile);
    const allowed = new Set([...OPTIONS, profileHudPath(profile.name)]);
    if (value.files.length !== 3 || new Set(value.files.map(file => file.path)).size !== value.files.length) throw new Error('Invalid backup file inventory.');
    for (const file of value.files) {
      if (!allowed.has(file.path) || (file.data !== null && typeof file.data !== 'string')) throw new Error('Backup contains a file outside its declared scope.');
      const content = file.data === null ? null : Buffer.from(file.data, 'base64');
      if (content && (content.length > MAX_FILE || digest(content) !== file.sha256)) throw new Error('Backup file checksum mismatch.');
    }
    return { ...value, profile, defaults: runtimeSettings(value.defaults) };
  }
  function list() {
    if (!fs.existsSync(dir)) {
      summaryCache.clear();
      return { backups: [], bytes: 0, keep, maxBytes };
    }
    const backups = [];
    const seen = new Set();
    let bytes = 0;
    for (const name of fs.readdirSync(dir).filter(name => /^[a-f0-9-]{36}\.json$/.test(name))) {
      const id = name.slice(0, -5);
      seen.add(id);
      let size = 0;
      try {
        const stat = fs.statSync(fileFor(id));
        size = stat.size;
        bytes += stat.size;
        const cached = summaryCache.get(id);
        if (cached && cached.size === stat.size && cached.mtimeMs === stat.mtimeMs && cached.ctimeMs === stat.ctimeMs) {
          backups.push({ ...cached.entry });
          continue;
        }
        const value = read(id);
        const entry = summaryFrom(id, value, stat.size);
        summaryCache.set(id, { size: stat.size, mtimeMs: stat.mtimeMs, ctimeMs: stat.ctimeMs, entry });
        backups.push({ ...entry });
      } catch {
        summaryCache.delete(id);
        backups.push({ id, damaged: true, reason: 'Unreadable backup — kept for inspection', size });
      }
    }
    for (const id of summaryCache.keys()) {
      if (!seen.has(id)) summaryCache.delete(id);
    }
    return { backups: backups.sort((a, b) => (b.at ?? 0) - (a.at ?? 0)), bytes, keep, maxBytes };
  }
  function prune(protectedIds = [], inventory = list()) {
    let bytes = inventory.bytes;
    let count = inventory.backups.length;
    for (const entry of [...inventory.backups].reverse()) {
      if (count <= keep && bytes <= maxBytes) break;
      if (entry.damaged || protectedIds.includes(entry.id)) continue;
      fs.unlinkSync(fileFor(entry.id));
      summaryCache.delete(entry.id);
      bytes -= entry.size;
      count--;
    }
  }
  async function create(context, reason = 'Manual snapshot', { automatic = false, protect = [] } = {}) {
    const profile = profileRecord(context.profile);
    if (context.mods.error) throw new Error(context.mods.error);
    const key = `${profile.id}:${reason}`;
    // One pre-change snapshot per editing burst, never skip a manual/pre-restore snapshot.
    const prior = cache.get(key);
    if (automatic && prior && now() - prior.at < 60000 && fs.existsSync(fileFor(prior.id))) return prior;
    const selection = context.mods.mods.filter(mod => mod.enabled);
    const locks = [];
    for (const mod of selection) {
      const source = localFile(context.gameDir, `mods/${mod.file}`);
      const hash = crypto.createHash('sha256');
      for await (const chunk of fs.createReadStream(source)) hash.update(chunk);
      locks.push({ name: mod.name, sha256: hash.digest('hex'), version: mod.version ?? '' });
    }
    const files = [...OPTIONS, profileHudPath(profile.name)].map(relative => {
      const target = localFile(context.gameDir, relative);
      const bytes = fs.existsSync(target) ? readBounded(target, MAX_FILE) : null;
      return { path: relative, data: bytes?.toString('base64') ?? null, sha256: bytes ? digest(bytes) : null };
    });
    const value = { format: 'mixclient-backup', version: 1, id: crypto.randomUUID(), at: now(),
      reason: String(reason).slice(0, 160), profile: { ...profile, mods: selection.map(mod => mod.name), modLocks: locks },
      defaults: runtimeSettings(context.defaults), files };
    const bytes = Buffer.from(JSON.stringify(value));
    if (bytes.length > Math.min(MAX_SNAPSHOT, maxBytes)) throw new Error('Snapshot exceeds the backup size limit. No existing files were changed.');
    const inventory = list();
    const reserved = inventory.backups.filter(entry => entry.damaged || protect.includes(entry.id)).reduce((sum, entry) => sum + entry.size, 0);
    if (reserved + bytes.length > maxBytes) throw new Error('Backup storage is full of protected or unreadable snapshots. Move those snapshots out of the backup folder before retrying. No settings were changed.');
    const targetFile = fileFor(value.id);
    atomicBytes(targetFile, bytes);
    const stat = fs.statSync(targetFile);
    const summary = summaryFrom(value.id, value, stat.size);
    summaryCache.set(value.id, { size: stat.size, mtimeMs: stat.mtimeMs, ctimeMs: stat.ctimeMs, entry: summary });
    const entry = { id: value.id, at: value.at };
    cache.set(key, entry);
    prune([value.id, ...protect], {
      ...inventory,
      bytes: inventory.bytes + stat.size,
      backups: [summary, ...inventory.backups].sort((a, b) => (b.at ?? 0) - (a.at ?? 0))
    });
    return entry;
  }
  function prepare(id, context) {
    const backup = read(id);
    if (backup.profile.id !== context.profile.id || backup.profile.instance !== context.profile.instance) throw new Error('Select the original profile and storage mode before restoring this backup.');
    const files = backup.files.map(file => ({ path: file.path === profileHudPath(backup.profile.name)
      ? profileHudPath(context.profile.name) : file.path, bytes: file.data === null ? null : Buffer.from(file.data, 'base64') }));
    return { backup, files };
  }
  function restore(plan, context, commit) {
    // No files or launcher metadata outside the allowlist can be restored.
    return replaceFiles(context.gameDir, plan.files, () => commit(plan.backup));
  }
  return { create, list, prepare, restore, read };
}
