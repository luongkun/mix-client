/* The mods folder, as the launcher sees it.

   FML only picks up files that end in `.jar`, so "disabled" is the usual
   `.jar.disabled` rename: the file stays where the player put it, nothing is
   copied around, and turning a mod back on is a rename again. Removing a mod
   moves it to `.mixclient/trash/mods` instead of deleting it — a mis-click in
   a mod list should not cost the player a download. */

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { dataDir, gameDir, readZipEntry } from './minecraft.js';
import { localFile } from './safe-files.js';
import { modFileName } from './profiles.js';
import { dependencies } from './mod-compatibility.js';

const DISABLED = '.disabled';
const MAX_META_BYTES = 96 * 1024 * 1024;
const metaCache = new Map();

/* FML reads `<gameDir>/mods`. The separate `mods-fabric` folder belonged to the
   retired Fabric loader; `loader` stays in the signature so callers and older
   profile records keep working, but every loader now resolves to `mods`. */
export function modsDir(game = gameDir(), loader = 'forge') {
  return localFile(game, 'mods');
}

function ensureDir(game, loader = 'forge') {
  const dir = modsDir(game, loader);
  fs.mkdirSync(dir, { recursive: true });
  return dir;
}

function sameBytes(a, b) {
  try {
    const [sa, sb] = [fs.statSync(a), fs.statSync(b)];
    if (sa.size !== sb.size || sa.size > 96 * 1024 * 1024) return false;
    const hash = (file) => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
    return hash(a) === hash(b);
  } catch {
    return false;
  }
}

/* An enabled copy and its `.disabled` twin with identical bytes are one mod
   wearing two rows in the list. Keep the enabled file and move the disabled
   duplicate to the same trash `remove` uses (recoverable); differing builds
   sharing a base name are left exactly as they are. */
function dedupeOptiFineCopies(dir) {
  let copies;
  try {
    copies = fs.readdirSync(dir).filter((file) => {
      if (!/\.jar(?:\.disabled)?$/i.test(file)) return false;
      const base = file.toLowerCase();
      return base.startsWith('optifine') && base.includes('1.8.9');
    });
  } catch {
    return;
  }
  const byName = new Map();
  for (const file of copies) {
    const key = enabledName(file).toLowerCase();
    if (!byName.has(key)) byName.set(key, []);
    byName.get(key).push(file);
  }
  for (const group of byName.values()) {
    const on = group.find(file => !file.toLowerCase().endsWith(DISABLED));
    const off = group.find(file => file.toLowerCase().endsWith(DISABLED));
    if (!on || !off || !sameBytes(path.join(dir, on), path.join(dir, off))) continue;
    try {
      const trash = path.join(dataDir(), 'trash', 'mods');
      fs.mkdirSync(trash, { recursive: true });
      const stamp = new Date().toISOString().replace(/[:.]/g, '-');
      fs.renameSync(path.join(dir, off), path.join(trash, `${stamp}-${off}`));
    } catch { /* cleanup is best-effort; the duplicate simply stays listed */ }
  }
}

/* Forge has no launchwrapper slot for OptiFine, so it has to arrive as an
   ordinary mod in mods/. The jar ships inside the build (dist/optifine), so
   picking the Forge loader silently drops it in: the player never has to
   download or install OptiFine by hand. An existing copy — any OptiFine
   build, not just the bundled one — is left alone, including a disabled copy. */
export function ensureOptiFine(distDir, game) {
  const dir = ensureDir(game);
  dedupeOptiFineCopies(dir);
  let existing = null;
  try {
    const copies = fs.readdirSync(dir).filter((file) => {
      if (!/\.jar(?:\.disabled)?$/i.test(file)) {
        return false;
      }
      const base = file.toLowerCase();
      return base.startsWith('optifine') && base.includes('1.8.9');
    });
    existing = copies.find(file => file.toLowerCase().endsWith('.jar')) ?? copies[0] ?? null;
  } catch {
    existing = null;
  }
  if (existing) {
    return existing.toLowerCase().endsWith(DISABLED) ? null : path.join(dir, existing);
  }

  const source = path.join(distDir, 'optifine');
  let bundled = null;
  try {
    bundled = fs.readdirSync(source).find((file) => /^optifine.*\.jar$/i.test(file));
  } catch {
    bundled = null;
  }
  if (!bundled) {
    return null;
  }
  const target = path.join(dir, bundled);
  fs.copyFileSync(path.join(source, bundled), target);
  return target;
}

function enabledName(file) {
  return file.toLowerCase().endsWith(DISABLED) ? file.slice(0, -DISABLED.length) : file;
}

function isModFile(file) {
  const name = enabledName(file);
  return name.toLowerCase().endsWith('.jar');
}

function firstString(value) {
  if (Array.isArray(value)) {
    return value.filter(Boolean).join(', ');
  }
  return typeof value === 'string' ? value : '';
}

function formatFabricAuthors(authors) {
  if (!Array.isArray(authors)) return firstString(authors);
  return authors
    .map(entry => (typeof entry === 'string' ? entry : typeof entry?.name === 'string' ? entry.name : ''))
    .filter(Boolean)
    .join(', ');
}

function parseFabricDepends(depends) {
  if (!depends || typeof depends !== 'object') return [];
  const result = [];
  for (const [rawId, rawRange] of Object.entries(depends).slice(0, 60)) {
    const id = String(rawId).trim().toLowerCase();
    if (!id || id === 'minecraft' || id === 'java' || id === 'fabricloader') continue;
    const range = Array.isArray(rawRange) ? rawRange.join(' || ') : String(rawRange ?? '');
    result.push({ id, range: range.slice(0, 128), required: true, raw: `${id}@${range}`.slice(0, 200) });
  }
  return result;
}

/* Read Fabric (fabric.mod.json), Forge (mcmod.info), or manifest metadata. */
function readMeta(fullPath, size) {
  if (size > MAX_META_BYTES) {
    return { metadataStatus: 'error', metadataError: 'JAR exceeds metadata scan size limit' };
  }
  let metadataError;
  try {
    const fabricRaw = readZipEntry(fullPath, 'fabric.mod.json', { maxBytes: 512 * 1024 });
    if (fabricRaw) {
      const parsed = JSON.parse(fabricRaw.toString('utf8'));
      const modId = typeof parsed?.id === 'string' && /^[a-z0-9][a-z0-9_-]*$/i.test(parsed.id)
        ? parsed.id.toLowerCase()
        : '';
      if (modId) {
        const mcDep = parsed?.depends?.minecraft;
        const minecraft = Array.isArray(mcDep) ? mcDep.join(' || ') : firstString(mcDep);
        return {
          records: [{
            id: modId,
            version: firstString(parsed.version).slice(0, 128),
            minecraft,
            dependencies: parseFabricDepends(parsed.depends)
          }],
          modLoader: 'fabric',
          metadataStatus: 'parsed',
          title: firstString(parsed.name) || modId,
          version: firstString(parsed.version),
          author: formatFabricAuthors(parsed.authors)
        };
      }
      metadataError = 'fabric.mod.json has no usable mod ID';
    }
  } catch (error) {
    metadataError = String(error.message).slice(0, 200);
  }
  try {
    const raw = readZipEntry(fullPath, 'mcmod.info', { maxBytes: 512 * 1024 });
    if (raw) {
      const parsed = JSON.parse(raw.toString('utf8'));
      /* 1.8.9 mods ship either a bare array or an object with modList/mods */
      const entries = Array.isArray(parsed) ? parsed : parsed?.modList ?? parsed?.mods ?? [parsed];
      const records = (Array.isArray(entries) ? entries : []).slice(0, 100)
        .filter(entry => entry && typeof entry === 'object' && typeof entry.modid === 'string')
        .map(entry => ({ id: /^[A-Za-z0-9_][A-Za-z0-9_.-]*$/.test(entry.modid) ? entry.modid.toLowerCase() : '',
          version: firstString(entry.version).slice(0, 128),
          minecraft: firstString(entry.acceptedMinecraftVersions) || firstString(entry.mcversion),
          dependencies: dependencies(entry) }));
      const entry = entries[0];
      if (records.length) {
        return {
          records, modLoader: 'forge', metadataStatus: 'parsed',
          title: firstString(entry.name) || firstString(entry.modid),
          version: firstString(entry.version),
          author: firstString(entry.authorList) || firstString(entry.author)
        };
      }
      metadataError = 'mcmod.info has no usable mod IDs';
    }
  } catch (error) {
    metadataError = String(error.message).slice(0, 200);
  }
  try {
    const manifest = readZipEntry(fullPath, 'META-INF/MANIFEST.MF', { maxBytes: 128 * 1024 });
    if (manifest) {
      const text = manifest.toString('utf8');
      const pick = (key) => {
        const match = text.match(new RegExp(`^${key}:\\s*(.+)$`, 'mi'));
        return match ? match[1].trim() : '';
      };
      return { title: pick('Implementation-Title'), version: pick('Implementation-Version'), records: [],
        metadataStatus: metadataError ? 'error' : 'manifest', metadataError };
    }
  } catch (error) {
    metadataError ??= String(error.message).slice(0, 200);
  }
  return { records: [], metadataStatus: metadataError ? 'error' : 'unavailable', metadataError };
}

/* Display fallback for jars without usable metadata (OptiFine ships no
   mcmod.info): show a tidy name instead of the raw file name. OptiFine gets
   its product name with the build suffix as the version; anything else
   falls back to the file stem with separators spaced out. Cosmetic only —
   metadataStatus stays 'unavailable'. */
function fallbackDisplay(file) {
  const base = enabledName(file).replace(/\.jar$/i, '');
  const optifine = base.match(/^optifine(?:[-_ ]+(.+))?$/i);
  if (optifine) {
    return {
      title: 'OptiFine',
      version: (optifine[1] ?? '').replace(/_+/g, ' ').replace(/\s+/g, ' ').trim(),
      author: 'OptiFine'
    };
  }
  const spaced = base.replace(/[-_]+/g, ' ').replace(/\s+/g, ' ').trim();
  return { title: spaced || base, version: '', author: '' };
}

function describe(file, game, loader = 'forge') {
  const fullPath = localFile(modsDir(game, loader), file);
  const stat = fs.statSync(fullPath);
  const key = `${fullPath}:${stat.size}:${stat.mtimeMs}:${stat.ctimeMs}`;
  let meta = metaCache.get(key);
  if (!meta) {
    meta = readMeta(fullPath, stat.size);
    /* the cache only has to survive one listing pass; keep it tiny */
    if (metaCache.size > 200) {
      metaCache.clear();
    }
    metaCache.set(key, meta);
  }
  const fallback = meta.title ? null : fallbackDisplay(file);
  return {
    file,
    name: enabledName(file),
    enabled: !file.toLowerCase().endsWith(DISABLED),
    size: stat.size,
    modified: stat.mtimeMs,
    title: meta.title || fallback?.title || '',
    version: meta.version || fallback?.version || '',
    author: meta.author || fallback?.author || '',
    modLoader: meta.modLoader || '',
    records: meta.records ?? [],
    metadataStatus: meta.metadataStatus,
    metadataError: meta.metadataError
  };
}

export function list(game, loader = 'forge') {
  const dir = ensureDir(game, loader);
  let entries;
  try {
    entries = fs.readdirSync(dir, { withFileTypes: true });
  } catch (error) {
    return { dir, mods: [], error: String(error.message ?? error) };
  }
  const mods = entries
    .filter((entry) => entry.isFile() && isModFile(entry.name))
    .map((entry) => {
      try {
        return describe(entry.name, game, loader);
      } catch {
        return null;
      }
    })
    .filter(Boolean)
    .sort((a, b) => a.name.localeCompare(b.name));
  return { dir, mods };
}

/* Windows keeps a jar the running game has open, so a rename fails with
   EBUSY/EPERM; say what to do instead of leaking the errno. */
function explain(error) {
  const message = String(error?.message ?? error);
  if (/EBUSY|EPERM|EACCES/.test(message)) {
    return 'The game has that jar open — close Minecraft and try again.';
  }
  return message;
}

export function setEnabled(file, enabled, game, loader = 'forge') {
  const dir = modsDir(game, loader);
  modFileName(enabledName(file));
  const current = localFile(dir, file);
  if (!fs.existsSync(current)) {
    return { ok: false, message: 'That mod is no longer in the folder.' };
  }
  const target = path.join(dir, enabled ? enabledName(path.basename(file)) : `${enabledName(path.basename(file))}${DISABLED}`);
  if (target === current) {
    return { ok: true };
  }
  if (fs.existsSync(target)) {
    return { ok: false, message: `${path.basename(target)} already exists.` };
  }
  try {
    fs.renameSync(current, target);
    return { ok: true, file: path.basename(target) };
  } catch (error) {
    return { ok: false, message: explain(error) };
  }
}

/** Restore a pack's enabled set without deleting jars or enabling new downloads. */
export function applySelection(files, game, loader = 'forge') {
  if (!Array.isArray(files) || files.some(file => typeof file !== 'string'
      || path.basename(file) !== file || !file.toLowerCase().endsWith('.jar'))) {
    throw new Error('This profile contains an invalid mod file name.');
  }
  const installed = list(game, loader);
  if (installed.error) throw new Error(installed.error);
  const wanted = new Set(files.map(file => file.toLowerCase()));
  const present = new Set(installed.mods.map(entry => entry.name.toLowerCase()));
  const missing = files.filter(file => !present.has(file.toLowerCase()));
  if (missing.length) throw new Error(`This profile is missing mods: ${missing.slice(0, 3).join(', ')}. Add them or save the profile again.`);
  const changed = [];
  try {
    for (const entry of installed.mods) {
      const enabled = wanted.has(entry.name.toLowerCase());
      if (entry.enabled === enabled) continue;
      const result = setEnabled(entry.file, enabled, game, loader);
      if (!result.ok) throw new Error(result.message);
      changed.push({ file: result.file, enabled: entry.enabled });
    }
  } catch (error) {
    const failures = changed.reverse().filter(entry => !setEnabled(entry.file, entry.enabled, game, loader).ok);
    throw new Error(`${error.message}${failures.length ? ' Some mod states could not be restored; check the mods folder.' : ''}`);
  }
  return list(game, loader);
}

export function remove(file, game, loader = 'forge') {
  const dir = modsDir(game, loader);
  modFileName(enabledName(file));
  const current = localFile(dir, file);
  if (!fs.existsSync(current)) {
    return { ok: false, message: 'That mod is no longer in the folder.' };
  }
  const trash = path.join(dataDir(), 'trash', 'mods');
  fs.mkdirSync(trash, { recursive: true });
  const stamp = new Date().toISOString().replace(/[:.]/g, '-');
  const target = path.join(trash, `${stamp}-${path.basename(file)}`);
  try {
    try {
      fs.renameSync(current, target);
    } catch (renameError) {
      if (renameError?.code !== 'EXDEV') throw renameError;
      fs.copyFileSync(current, target);
      fs.unlinkSync(current);
    }
    return { ok: true, message: `Moved to ${trash}`, trash: target };
  } catch (error) {
    return { ok: false, message: explain(error) };
  }
}

function freeName(dir, name) {
  const extension = path.extname(name);
  const stem = name.slice(0, name.length - extension.length);
  let candidate = name;
  let index = 2;
  while (fs.existsSync(path.join(dir, candidate))) {
    candidate = `${stem} (${index})${extension}`;
    index += 1;
  }
  return candidate;
}

export function add(paths, game, loader = 'forge') {
  const dir = ensureDir(game, loader);
  const added = [];
  const skipped = [];
  for (const source of paths ?? []) {
    try {
      const stat = fs.statSync(source);
      if (!stat.isFile() || !source.toLowerCase().endsWith('.jar')) {
        skipped.push(path.basename(source));
        continue;
      }
      const target = localFile(dir, freeName(dir, modFileName(path.basename(source))));
      fs.copyFileSync(source, target);
      added.push(path.basename(target));
    } catch (error) {
      skipped.push(`${path.basename(source)}: ${String(error.message ?? error)}`);
    }
  }
  return { ok: added.length > 0, added, skipped, ...list(game, loader) };
}
