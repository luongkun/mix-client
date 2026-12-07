export function profileName(value = 'Default') {
  if (typeof value !== 'string') {
    throw new Error('Profile name must be text.');
  }
  const name = value.trim();
  if (!name || name.length > 64 || /[\x00-\x1f<>:"/\\|?*]/.test(name)
      || name === '.' || name === '..' || name.endsWith('.')
      || /^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\.|$)/i.test(name)) {
    throw new Error('Use a profile name of 1–64 characters without file-path characters.');
  }
  return /^default$/i.test(name) ? 'Default' : name;
}

export function normalizeProfiles(state) {
  const profiles = [];
  const seen = new Set();
  for (const entry of Array.isArray(state.profiles) ? state.profiles : []) {
    try {
      if (!entry || typeof entry.name !== 'string') continue;
      const name = profileName(entry?.name);
      const key = name.toLowerCase();
      if (seen.has(key)) continue;
      const sanitizedRuntime = entry.runtime && typeof entry.runtime === 'object' && !Array.isArray(entry.runtime)
        && ['optifine', 'forge-optifine'].includes(entry.runtime.loader)
        ? { ...entry.runtime, loader: 'forge' }
        : entry.runtime;
      const record = profileRecord({ ...entry, name, runtime: sanitizedRuntime });
      seen.add(key);
      profiles.push(record);
    } catch {
      // Old malformed entries must not stop the launcher opening.
    }
  }
  if (!profiles.length) profiles.push(profileRecord({ name: 'Default', note: 'Balanced settings, every visual module available.' }));
  const active = profiles.find(entry => entry.name.toLowerCase() === String(state.activeProfile ?? '').toLowerCase());
  return { profiles, activeProfile: active?.name ?? profiles[0].name };
}
import crypto from 'node:crypto';
import path from 'node:path';

export const RUNTIME_DEFAULTS = { ramMb: 2048, javaPath: 'java', width: 1600, height: 900, fullscreen: false, loader: 'forge' };

export function runtimeSettings(value = {}, { partial = false } = {}) {
  if (!value || typeof value !== 'object' || Array.isArray(value)) throw new Error('Invalid runtime settings.');
  const result = partial ? {} : { ...RUNTIME_DEFAULTS };
  for (const [key, min, max] of [['ramMb', 1024, 32768], ['width', 640, 7680], ['height', 480, 4320]]) {
    if (value[key] == null) continue;
    if (!Number.isInteger(value[key]) || value[key] < min || value[key] > max) throw new Error(`${key} must be a whole number between ${min} and ${max}.`);
    result[key] = value[key];
  }
  if (value.javaPath != null) {
    if (typeof value.javaPath !== 'string' || value.javaPath.length > 1024 || /[\x00-\x1f]/.test(value.javaPath)) throw new Error('Invalid Java executable.');
    result.javaPath = value.javaPath.trim() || 'java';
  }
  if (value.fullscreen != null) {
    if (typeof value.fullscreen !== 'boolean') throw new Error('Fullscreen must be on or off.');
    result.fullscreen = value.fullscreen;
  }
  if (value.loader != null) {
    /* Only Forge ships. A profile saved against the retired Fabric loader is
       folded into it rather than rejected, so existing installs keep opening. */
    if (!['forge', 'fabric'].includes(value.loader)) throw new Error('Unknown loader.');
    result.loader = 'forge';
  }
  return result;
}

export function modFileName(value) {
  if (typeof value !== 'string' || !/\.jar$/i.test(value) || value.length > 220
      || /[\x00-\x1f<>:"/\\|?*]/.test(value) || /^(con|prn|aux|nul|com[1-9]|lpt[1-9])\./i.test(value)) throw new Error('Invalid mod file name.');
  return value;
}

export function profileRecord(entry, { freshId = false } = {}) {
  const name = profileName(entry?.name);
  const result = { id: !freshId && /^(?:[a-f0-9-]{36}|legacy-[a-f0-9]{24})$/.test(entry.id ?? '') ? entry.id
    : freshId ? crypto.randomUUID() : `legacy-${crypto.createHash('sha256').update(name.toLowerCase()).digest('hex').slice(0, 24)}`,
    name, note: String(entry.note ?? '').slice(0, 512), instance: entry.instance === 'isolated' ? 'isolated' : 'shared',
    runtime: runtimeSettings(entry.runtime ?? {}, { partial: true }) };
  if (Array.isArray(entry.mods)) result.mods = [...new Set(entry.mods.map(modFileName))];
  if (Array.isArray(entry.modLocks)) result.modLocks = entry.modLocks.slice(0, 1000).map(lock => {
    if (!/^[a-f0-9]{64}$/i.test(lock.sha256 ?? '')) throw new Error('Invalid mod checksum in profile.');
    return { name: modFileName(lock.name), sha256: lock.sha256.toLowerCase(), version: String(lock.version ?? '').slice(0, 128) };
  });
  return result;
}

export function effectiveRuntime(state, profile) {
  return { ...runtimeSettings(state), ...runtimeSettings(profile?.runtime ?? {}, { partial: true }) };
}

export function profileGameDir(dataRoot, sharedGame, profile) {
  if (profile?.instance !== 'isolated') return sharedGame;
  if (!/^(?:[a-f0-9-]{36}|legacy-[a-f0-9]{24})$/.test(profile.id ?? '')) throw new Error('Invalid instance identifier.');
  return path.join(dataRoot, 'instances', profile.id, 'game');
}
