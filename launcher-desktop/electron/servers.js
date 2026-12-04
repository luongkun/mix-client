import crypto from 'node:crypto';
import path from 'node:path';
import { atomicBytes, localFile, readBounded } from './safe-files.js';
import { parseServerAddress } from './server-status.js';

const UUID = /^[a-f\d]{8}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{4}-[a-f\d]{12}$/i;
const PROFILE_ID = /^(?:[a-f0-9-]{36}|legacy-[a-f0-9]{24})$/;
export function createServerStore({ file, profiles }) {
  function list() {
    localFile(path.dirname(file), path.basename(file));
    let document;
    try { document = JSON.parse(readBounded(file, 128 * 1024).toString('utf8')); }
    catch (error) { if (error.code === 'ENOENT') return { favorites: [], defaultId: null }; throw new Error('Could not read the saved server list. The original file was not replaced.'); }
    if (document.version !== 1 || !Array.isArray(document.favorites) || document.favorites.length > 100) throw new Error('Unsupported saved server list.');
    const seen = new Set();
    const favorites = document.favorites.map(entry => {
      if (!UUID.test(entry?.id ?? '') || seen.has(entry.id) || typeof entry.name !== 'string' || !entry.name.trim() || entry.name.length > 64
        || /[\x00-\x1f\x7f]/.test(entry.name) || (entry.profileId != null && !PROFILE_ID.test(entry.profileId))) throw new Error('Invalid saved server record.');
      seen.add(entry.id);
      return { id: entry.id, name: entry.name, address: parseServerAddress(entry.address).address, profileId: entry.profileId ?? null };
    });
    return { favorites, defaultId: seen.has(document.defaultId) ? document.defaultId : favorites[0]?.id ?? null };
  }
  function change(payload = {}) {
    const current = list();
    const existing = current.favorites.find(entry => entry.id === payload.id);
    if (payload.operation === 'save') {
      if (payload.id && !existing) throw new Error('That saved server no longer exists.');
      const name = typeof payload.name === 'string' ? payload.name.trim() : '';
      if (!name || name.length > 64 || /[\x00-\x1f\x7f]/.test(name)) throw new Error('Server name must contain 1–64 characters.');
      const address = parseServerAddress(payload.address).address;
      const profileId = payload.profileId || null;
      if (profileId && !profiles().some(profile => profile.id === profileId)) throw new Error('That profile no longer exists. Select another profile.');
      if (current.favorites.some(entry => entry.id !== payload.id && entry.address === address)) throw new Error('That address is already in your favorites. Edit its saved entry instead.');
      const entry = { id: existing?.id ?? crypto.randomUUID(), name, address, profileId };
      if (existing) current.favorites = current.favorites.map(item => item.id === entry.id ? entry : item);
      else {
        if (current.favorites.length >= 100) throw new Error('You can save up to 100 favorite servers.');
        current.favorites.push(entry);
      }
      current.defaultId ??= entry.id;
    } else if (payload.operation === 'remove') {
      if (!existing) throw new Error('That saved server no longer exists.');
      current.favorites = current.favorites.filter(entry => entry !== existing);
      if (current.defaultId === existing.id) current.defaultId = current.favorites[0]?.id ?? null;
    } else if (payload.operation === 'default') {
      if (!existing) throw new Error('That saved server no longer exists.');
      current.defaultId = existing.id;
    } else throw new Error('Unknown server action.');
    atomicBytes(file, Buffer.from(JSON.stringify({ version: 1, ...current }, null, 2)));
    return current;
  }
  function connection(payload = {}) {
    const saved = payload.id ? list().favorites.find(entry => entry.id === payload.id) : null;
    if (payload.id && !saved) throw new Error('That saved server no longer exists.');
    const target = parseServerAddress(saved?.address ?? payload.address);
    const profileId = saved ? saved.profileId : payload.profileId;
    const profile = profileId ? profiles().find(profile => profile.id === profileId) : null;
    if (profileId && !profile) throw new Error('The linked profile no longer exists. Edit this server and choose another profile.');
    return { server: target.host, port: target.port, ...(profile ? { profile: profile.name } : {}) };
  }
  return { list, change, connection };
}
