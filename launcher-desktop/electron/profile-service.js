import fs from 'node:fs';
import path from 'node:path';
import { profileName, profileRecord, profileGameDir, runtimeSettings } from './profiles.js';
import { profileHudPath } from './backups.js';
import { localFile, readBounded, replaceFiles } from './safe-files.js';
import { fileDigest } from './downloads.js';

const MAX_FILE = 8 * 1024 * 1024;

export function createProfileService({ dataDir, sharedGame, readState, commitState, listMods }) {
  const gameDir = profile => profileGameDir(dataDir, sharedGame, profile);
  const find = (state, id) => {
    const profile = state.profiles.find(profile => profile.id === id);
    if (!profile) throw new Error('That profile no longer exists.');
    return profile;
  };
  function unique(state, raw) {
    const name = profileName(raw);
    if (state.profiles.some(profile => profile.name.toLowerCase() === name.toLowerCase())) throw new Error('A profile with that name already exists.');
    return name;
  }
  async function inventory(profile, current = false) {
    const installed = listMods(gameDir(profile));
    if (installed.error) throw new Error(installed.error);
    const wanted = !current && Array.isArray(profile.mods) ? profile.mods : installed.mods.filter(mod => mod.enabled).map(mod => mod.name);
    const locks = [];
    for (const name of wanted) {
      const mod = installed.mods.find(mod => mod.name.toLowerCase() === name.toLowerCase());
      if (!mod) throw new Error(`Missing ${name}. Re-add it before copying/exporting this profile.`);
      locks.push({ name: mod.name, version: mod.version ?? '', sha256: await fileDigest(localFile(installed.dir, mod.file), 'sha256') });
    }
    return { mods: wanted, modLocks: locks, installed };
  }
  function configFiles(profile) {
    const root = gameDir(profile);
    let hud = localFile(root, profileHudPath(profile.name));
    if (!fs.existsSync(hud)) hud = localFile(root, profileHudPath('Default'));
    return { hud: fs.existsSync(hud) ? readBounded(hud, MAX_FILE).toString('utf8') : null,
      options: Object.fromEntries(['options.txt', 'optionsof.txt'].map(name => {
        const file = localFile(root, name);
        return [name, fs.existsSync(file) ? readBounded(file, MAX_FILE).toString('utf8') : null];
      })) };
  }
  async function change(payload) {
    const state = readState();
    const operation = payload?.operation;
    if (operation === 'edit') {
      const profile = find(state, payload.id);
      const runtime = runtimeSettings(payload.runtime ?? {}, { partial: true });
      const next = { ...profile, runtime, note: String(payload.note ?? profile.note).slice(0, 512) };
      return commitState({ ...state, profiles: state.profiles.map(entry => entry.id === profile.id ? next : entry) });
    }
    if (operation === 'rename') {
      const profile = find(state, payload.id);
      const name = profileName(payload.name);
      if (state.profiles.some(entry => entry.id !== profile.id && entry.name.toLowerCase() === name.toLowerCase())) throw new Error('A profile with that name already exists.');
      const root = gameDir(profile);
      const oldRelative = profileHudPath(profile.name);
      const newRelative = profileHudPath(name);
      const source = localFile(root, oldRelative);
      const target = localFile(root, newRelative);
      const sameFile = oldRelative === newRelative || process.platform === 'win32' && oldRelative.toLowerCase() === newRelative.toLowerCase();
      if (!sameFile && fs.existsSync(target)) throw new Error('An existing HUD file already uses that name. Choose another name.');
      const changes = !sameFile && fs.existsSync(source) ? [{ path: newRelative, bytes: readBounded(source, MAX_FILE) },
        ...(profile.name === 'Default' ? [] : [{ path: oldRelative, bytes: null }])] : [];
      return replaceFiles(root, changes, () => commitState({ ...state,
        activeProfile: state.activeProfile === profile.name ? name : state.activeProfile,
        profiles: state.profiles.map(entry => entry.id === profile.id ? { ...entry, name } : entry) }));
    }
    if (!['create', 'duplicate', 'import'].includes(operation)) throw new Error('Unknown profile action.');
    const source = operation === 'duplicate' ? find(state, payload.id) : null;
    const document = operation === 'import' ? validateProfileDocument(payload.document) : null;
    const name = unique(state, payload.name ?? document?.profile.name);
    const selection = source ? await inventory(source, state.activeProfile === source.name) : null;
    const storage = payload.instance ?? source?.instance ?? document?.profile.instance ?? 'shared';
    if (!['shared', 'isolated'].includes(storage)) throw new Error('Invalid instance mode.');
    const profile = profileRecord({ ...(source ?? document?.profile ?? {}), ...selection, name, instance: storage,
      ...(operation === 'create' ? { mods: [], modLocks: [] } : {}) }, { freshId: true });
    const root = gameDir(profile);
    const config = source ? configFiles(source) : document?.config ?? { hud: null, options: {} };
    const hudPath = profileHudPath(name);
    if (fs.existsSync(localFile(root, hudPath))) throw new Error('A HUD file already uses that name. Nothing was overwritten.');
    const copied = [];
    const changes = config.hud === null ? [] : [{ path: hudPath, bytes: Buffer.from(config.hud, 'utf8') }];
    if (storage === 'isolated') {
      if (fs.existsSync(root)) throw new Error('The new instance directory already exists.');
      changes.push({ path: '.migrated', bytes: Buffer.from('Isolated instance: no shared data migration.\n') });
      for (const [file, text] of Object.entries(config.options)) if (text !== null) changes.push({ path: file, bytes: Buffer.from(text, 'utf8') });
    }
    // Copies duplicate's known local JARs only. Imports never download or execute anything.
    try {
      if (storage === 'isolated' && selection) for (const lock of profile.modLocks ?? []) {
        const mod = selection.installed.mods.find(mod => mod.name === lock.name);
        const target = localFile(root, `mods/${lock.name}`);
        fs.mkdirSync(path.dirname(target), { recursive: true });
        fs.copyFileSync(localFile(selection.installed.dir, mod.file), target, fs.constants.COPYFILE_EXCL);
        copied.push(target);
        if (await fileDigest(target, 'sha256') !== lock.sha256) throw new Error(`Copied JAR changed: ${lock.name}`);
      }
      return replaceFiles(root, changes, () => commitState({ ...state, profiles: [...state.profiles, profile] }));
    } catch (error) {
      for (const file of copied) fs.rmSync(file, { force: true });
      throw error;
    }
  }
  async function exportProfile(id) {
    const state = readState();
    const profile = find(state, id);
    const selection = await inventory(profile, state.activeProfile === profile.name);
    // A Java executable is machine-local, so exported packs inherit the destination default.
    const runtime = { ...profile.runtime };
    delete runtime.javaPath;
    return { format: 'mixclient-profile', version: 1, minecraft: '1.8.9',
      profile: { ...profile, mods: selection.mods, modLocks: selection.modLocks, runtime }, config: configFiles(profile) };
  }
  return { change, exportProfile, gameDir };
}

export function validateProfileDocument(value) {
  if (!value || value.format !== 'mixclient-profile' || value.version !== 1 || value.minecraft !== '1.8.9') throw new Error('Not a supported Mix Client 1.8.9 profile.');
  const profile = profileRecord(value.profile, { freshId: true });
  // Never import a local executable path, even if a document was hand-edited.
  delete profile.runtime.javaPath;
  const hud = value.config?.hud ?? null;
  if (hud !== null) {
    if (typeof hud !== 'string' || Buffer.byteLength(hud) > MAX_FILE) throw new Error('Invalid HUD profile size.');
    const parsed = JSON.parse(hud);
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)
        || Object.keys(parsed).some(key => !['Profile Data', 'Appearance', 'Mods'].includes(key))) throw new Error('Invalid HUD profile contents.');
  }
  const options = {};
  for (const name of ['options.txt', 'optionsof.txt']) {
    const text = value.config?.options?.[name] ?? null;
    if (text !== null && (typeof text !== 'string' || Buffer.byteLength(text) > MAX_FILE)) throw new Error('Invalid video/keybind options.');
    options[name] = text;
  }
  return { profile, config: { hud, options } };
}
