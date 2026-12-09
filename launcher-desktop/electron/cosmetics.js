/* Cape & wings, synced with the in-game wardrobe through the files the game
   itself owns inside the active profile's game folder:
     cape   -> mixclient/cape.txt      (plain cape name, "None" = off)
     wings  -> mixclient/wardrobe.json {"WINGS": "<cosmetic id>", ...}
   The catalogs below mirror CapeManager / WardrobeCosmeticManager in the Java
   client — ids and names are the contract between the two sides. */

import fs from 'node:fs';
import path from 'node:path';
import zlib from 'node:zlib';
import { atomicBytes } from './safe-files.js';

const CAPE_ROOT = 'assets/minecraft/mixclient/cosmetics/cape/';

/* Built-in capes, in CapeManager's registration order. `sample` is the card
   thumbnail inside MixClient.jar, `texture` the worn cape texture. */
export const BUILTIN_CAPES = [
  ...['2011', '2012', '2013', '2015', '2016'].map((year) => ({
    name: `Minecon ${year}`, group: 'Minecon',
    sample: `${CAPE_ROOT}minecon/${year}-sample.png`, texture: `${CAPE_ROOT}minecon/${year}.png`
  })),
  ...[['Aurora Wave', 'aurora_wave', 85], ['Cyber Pulse', 'cyber_pulse', 80], ['Galaxy Flow', 'galaxy_flow', 95],
    ['Crimson Flame', 'crimson_flame', 75], ['Sakura Drift', 'sakura_drift', 95]].map(([name, slug, frameMs]) => ({
      name, group: 'Animated', frameMs,
      sample: `${CAPE_ROOT}animated/${slug}/sample.png`, texture: `${CAPE_ROOT}animated/${slug}/0.png`,
      frames: Array.from({ length: 16 }, (_unused, i) => `${CAPE_ROOT}animated/${slug}/${i}.png`)
    })),
  ...['Starlight', 'Crimson', 'Sakura', 'Cyber', 'Samurai', 'Galaxy', 'Emerald', 'Obsidian'].map((name) => {
    const slug = name.toLowerCase();
    return {
      name, group: 'Mix',
      sample: `${CAPE_ROOT}mix/${slug}-sample.png`, texture: `${CAPE_ROOT}mix/${slug}.png`
    };
  }),
  ...[['Canada', 'canada'], ['France', 'france'], ['Germany', 'germany'], ['India', 'india'],
    ['Indonesia', 'indonesia'], ['Italy', 'italy'], ['Japan', 'japan'], ['Korean', 'korean'],
    ['United Kingdom', 'united-kingdom'], ['United States', 'united-states']].map(([name, slug]) => ({
      name, group: 'Flag',
      sample: `${CAPE_ROOT}flag/${slug}-sample.png`, texture: `${CAPE_ROOT}flag/${slug}.png`
    }))
];

/* WardrobeCosmeticManager.Cosmetic WINGS entries (id, display name, accents).
   Dragon is the only wing that ships. */
export const WINGS = [
  { id: 'dragon_wings', name: 'Dragon Wings', accent1: '#9B5DE5', accent2: '#241B2F' }
];

const IMAGE_MIME = { '.png': 'image/png', '.jpg': 'image/jpeg', '.jpeg': 'image/jpeg' };
const dataUrl = (bytes, mime = 'image/png') => `data:${mime};base64,${bytes.toString('base64')}`;

/* Sample/texture PNGs are pulled out of the client jar once and memoized.
   The jar is read into memory a single time and every entry is sliced out of
   that buffer — re-reading the file per cape made the first picker open
   stall for seconds. */
const jarCache = new Map();
function readJarEntry(buffer, entryName) {
  let eocd = -1;
  for (let i = buffer.length - 22; i >= Math.max(0, buffer.length - 65557); i -= 1) {
    if (buffer.readUInt32LE(i) === 0x06054b50 && i + 22 + buffer.readUInt16LE(i + 20) === buffer.length) { eocd = i; break; }
  }
  if (eocd < 0) return null;
  let offset = buffer.readUInt32LE(eocd + 16);
  const count = buffer.readUInt16LE(eocd + 10);
  for (let n = 0; n < count; n += 1) {
    if (offset + 46 > buffer.length || buffer.readUInt32LE(offset) !== 0x02014b50) return null;
    const method = buffer.readUInt16LE(offset + 10);
    const compressedSize = buffer.readUInt32LE(offset + 20);
    const expandedSize = buffer.readUInt32LE(offset + 24);
    const nameLength = buffer.readUInt16LE(offset + 28);
    const extraLength = buffer.readUInt16LE(offset + 30);
    const commentLength = buffer.readUInt16LE(offset + 32);
    const localOffset = buffer.readUInt32LE(offset + 42);
    const name = buffer.toString('utf8', offset + 46, offset + 46 + nameLength);
    offset += 46 + nameLength + extraLength + commentLength;
    if (name !== entryName) continue;
    if (expandedSize > 8 * 1024 * 1024 || compressedSize > buffer.length || ![0, 8].includes(method)
      || localOffset + 30 > buffer.length || buffer.readUInt32LE(localOffset) !== 0x04034b50) return null;
    const localNameLength = buffer.readUInt16LE(localOffset + 26);
    const localExtraLength = buffer.readUInt16LE(localOffset + 28);
    const start = localOffset + 30 + localNameLength + localExtraLength;
    if (start + compressedSize > buffer.length) return null;
    const raw = buffer.subarray(start, start + compressedSize);
    try {
      const bytes = method === 0 ? Buffer.from(raw) : zlib.inflateRawSync(raw, { maxOutputLength: expandedSize });
      return bytes.length === expandedSize ? bytes : null;
    } catch { return null; }
  }
  return null;
}

function jarDataUrl(jarPath, entry) {
  if (!jarPath) return null;
  let cached = jarCache.get(jarPath);
  if (!cached) {
    try {
      cached = { buffer: fs.readFileSync(jarPath), entries: new Map() };
    } catch { return null; }
    jarCache.set(jarPath, cached);
  }
  if (!cached.entries.has(entry)) {
    const bytes = readJarEntry(cached.buffer, entry);
    cached.entries.set(entry, bytes?.length ? dataUrl(bytes) : null);
  }
  return cached.entries.get(entry);
}

const mixDir = (gameDir) => path.join(gameDir, 'mixclient');
const capeFile = (gameDir) => path.join(mixDir(gameDir), 'cape.txt');
const wardrobeFile = (gameDir) => path.join(mixDir(gameDir), 'wardrobe.json');
const customDir = (gameDir) => path.join(mixDir(gameDir), 'custom-cape');

/* Mirrors CapeManager: image files in custom-cape/, named by file stem.
   A custom cape whose name collides with a built-in is shadowed in game
   (built-ins register first), so it is not listed twice here either. */
export function customCapes(gameDir) {
  const builtin = new Set(BUILTIN_CAPES.map((cape) => cape.name));
  let names = [];
  try {
    names = fs.readdirSync(customDir(gameDir), { withFileTypes: true })
      .filter((entry) => entry.isFile() && IMAGE_MIME[path.extname(entry.name).toLowerCase()])
      .map((entry) => entry.name)
      .sort((a, b) => a.localeCompare(b));
  } catch { return []; }
  return names.flatMap((file) => {
    const name = path.basename(file, path.extname(file));
    if (!name || builtin.has(name)) return [];
    let url = null;
    try {
      const bytes = fs.readFileSync(path.join(customDir(gameDir), file));
      if (bytes.length && bytes.length <= 8 * 1024 * 1024) url = dataUrl(bytes, IMAGE_MIME[path.extname(file).toLowerCase()]);
    } catch { /* unreadable custom cape: listed without a thumbnail */ }
    return [{ name, group: 'Custom', custom: true, thumb: url, texture: url }];
  });
}

export function capeCatalog(gameDir, jarPath) {
  const builtins = BUILTIN_CAPES.map((cape) => {
    const entry = {
      name: cape.name, group: cape.group,
      thumb: jarDataUrl(jarPath, cape.sample), texture: jarDataUrl(jarPath, cape.texture)
    };
    if (cape.frames) {
      const frames = cape.frames.map((frame) => jarDataUrl(jarPath, frame)).filter(Boolean);
      if (frames.length > 1) {
        entry.frames = frames;
        entry.frameMs = cape.frameMs;
      }
    }
    return entry;
  });
  return [...builtins, ...customCapes(gameDir)];
}

export function readCape(gameDir, jarPath) {
  const capes = capeCatalog(gameDir, jarPath);
  let saved = 'None';
  try {
    saved = fs.readFileSync(capeFile(gameDir), 'utf8').trim() || 'None';
  } catch { /* no cape.txt yet: nothing equipped */ }
  const cape = capes.some((entry) => entry.name === saved) ? saved : 'None';
  return { capes, cape };
}

export function setCape(gameDir, jarPath, name) {
  const wanted = typeof name === 'string' ? name.trim() : '';
  const { capes } = readCape(gameDir, jarPath);
  if (wanted !== 'None' && !capes.some((entry) => entry.name === wanted)) {
    throw new Error(`Unknown cape: ${wanted || '(empty)'}`);
  }
  atomicBytes(capeFile(gameDir), Buffer.from(wanted || 'None', 'utf8'));
  return readCape(gameDir, jarPath);
}

function readWardrobeJson(gameDir) {
  try {
    const value = JSON.parse(fs.readFileSync(wardrobeFile(gameDir), 'utf8'));
    return value && typeof value === 'object' && !Array.isArray(value) ? value : {};
  } catch { return {}; }
}

/* Preview metadata for the dragon wing, mirroring the game's procedural
   Canelex geometry tinted with its primary color. */
const WING_TEX_ROOT = 'assets/minecraft/mixclient/cosmetics/wardrobe/textures/';

export function wingsCatalog(jarPath) {
  return WINGS.map((wing) => ({
    ...wing,
    kind: 'dragon',
    texture: jarDataUrl(jarPath, `${WING_TEX_ROOT}${wing.id}.png`),
    model: null,
    flap: 12,
    axis: 'y'
  }));
}

export function readWings(gameDir, jarPath) {
  const id = readWardrobeJson(gameDir).WINGS;
  const wingsEquipped = typeof id === 'string' && WINGS.some((wing) => wing.id === id) ? id : null;
  return { wings: wingsCatalog(jarPath), wingsEquipped };
}

export function setWings(gameDir, jarPath, id) {
  if (id !== null && !WINGS.some((wing) => wing.id === id)) {
    throw new Error(`Unknown wings: ${id}`);
  }
  const config = readWardrobeJson(gameDir);
  if (id === null) delete config.WINGS;
  else config.WINGS = id;
  atomicBytes(wardrobeFile(gameDir), Buffer.from(`${JSON.stringify(config, null, 2)}\n`, 'utf8'));
  return readWings(gameDir, jarPath);
}

export function wardrobeState(gameDir, jarPath) {
  return { ...readCape(gameDir, jarPath), ...readWings(gameDir, jarPath) };
}
