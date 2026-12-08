/* Minecraft 1.8.9 installation: version json, client jar, libraries, natives
   and the asset objects. Everything lands in the normal .minecraft layout, so
   the Java launcher and other launchers keep working with it. */

import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import zlib from 'node:zlib';
import { downloadFile, fetchBytes, fetchJson as requestJson, fileMatches } from './downloads.js';

export const MC_VERSION = '1.8.9';
const VERSION_MANIFEST = 'https://piston-meta.mojang.com/mc/game/version_manifest_v2.json';
const ASSET_BASE = 'https://resources.download.minecraft.net';

export function appDataDir() {
  return process.env.MIXCLIENT_DATA_HOME || process.env.APPDATA || os.homedir();
}

export function minecraftDir() {
  if (process.env.MIXCLIENT_DATA_HOME) return path.join(process.env.MIXCLIENT_DATA_HOME, '.minecraft');
  const appdata = path.join(appDataDir(), '.minecraft');
  return fs.existsSync(appdata) ? appdata : path.join(os.homedir(), '.minecraft');
}

export function dataDir() {
  if (process.env.MIXCLIENT_DATA_HOME) return path.join(process.env.MIXCLIENT_DATA_HOME, '.mixclient');
  if (process.platform === 'linux') {
    return path.join(process.env.XDG_DATA_HOME || path.join(os.homedir(), '.local', 'share'), 'mixclient');
  }
  return path.join(appDataDir(), '.mixclient');
}

export function nativesDir() {
  return path.join(dataDir(), 'natives');
}

/* Mix Client plays in its own game folder — like the other clients do — so its
   mods, config and saves are not mixed with a vanilla or Forge install that
   happens to sit in .minecraft. Only the shared bits (client jar, libraries,
   assets) stay where every launcher expects them. */
export function gameDir() {
  return path.join(dataDir(), 'game');
}

export const versionDir = () => path.join(minecraftDir(), 'versions', MC_VERSION);
export const librariesDir = () => path.join(minecraftDir(), 'libraries');
export const assetsDir = () => path.join(minecraftDir(), 'assets');

function platformOs() {
  if (process.platform === 'win32') return 'windows';
  if (process.platform === 'darwin') return 'osx';
  return 'linux';
}

function archBits() {
  return process.arch === 'x64' ? '64' : '32';
}

function osArchName() {
  return process.arch === 'x64' ? 'x86_64' : process.arch === 'ia32' ? 'x86' : process.arch;
}

function allowed(library) {
  if (!Array.isArray(library.rules)) {
    return true;
  }
  let result = false;
  for (const rule of library.rules) {
    let applies = true;
    if (rule.os) {
      if (rule.os.name && rule.os.name !== platformOs()) applies = false;
      if (rule.os.arch && !osArchName().includes(rule.os.arch)) applies = false;
    }
    if (applies) {
      result = rule.action === 'allow';
    }
  }
  return result;
}

export function mavenPath(name, classifier) {
  if (typeof name !== 'string') throw new Error('Invalid library coordinates.');
  const [group, artifact, version, extra] = name.split(':');
  const suffix = classifier ?? extra;
  if ([group, artifact, version].some(value => !value || !/^[A-Za-z0-9_.+\-]+$/.test(value) || value.includes('..'))
      || (suffix && (!/^[A-Za-z0-9_.+\-]+$/.test(suffix) || suffix.includes('..')))) throw new Error('Invalid library coordinates.');
  const file = `${artifact}-${version}${suffix ? `-${suffix}` : ''}.jar`;
  return path.join(...group.split('.'), artifact, version, file);
}

async function fetchJson(url, signal) {
  return requestJson(url, { signal });
}

export async function download(url, target, options = {}) {
  return downloadFile(url, target, options);
}

/* Minimal zip reader: the natives jars only use stored/deflated entries and
   this keeps the launcher free of native or shell dependencies. */
function extractZip(zipPath, destination) {
  const buffer = fs.readFileSync(zipPath);
  let eocd = -1;
  for (let i = buffer.length - 22; i >= 0; i -= 1) {
    if (buffer.readUInt32LE(i) === 0x06054b50) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) {
    throw new Error(`Not a zip archive: ${zipPath}`);
  }
  const count = buffer.readUInt16LE(eocd + 10);
  let offset = buffer.readUInt32LE(eocd + 16);
  for (let index = 0; index < count; index += 1) {
    if (buffer.readUInt32LE(offset) !== 0x02014b50) {
      break;
    }
    const method = buffer.readUInt16LE(offset + 10);
    const compressedSize = buffer.readUInt32LE(offset + 20);
    const nameLength = buffer.readUInt16LE(offset + 28);
    const extraLength = buffer.readUInt16LE(offset + 30);
    const commentLength = buffer.readUInt16LE(offset + 32);
    const localOffset = buffer.readUInt32LE(offset + 42);
    const name = buffer.toString('utf8', offset + 46, offset + 46 + nameLength);
    offset += 46 + nameLength + extraLength + commentLength;
    if (name.endsWith('/') || name.startsWith('META-INF/')) {
      continue;
    }
    const localNameLength = buffer.readUInt16LE(localOffset + 26);
    const localExtraLength = buffer.readUInt16LE(localOffset + 28);
    const start = localOffset + 30 + localNameLength + localExtraLength;
    const raw = buffer.subarray(start, start + compressedSize);
    const content = method === 0 ? raw : zlib.inflateRawSync(raw);
    const target = path.join(destination, name);
    /* an entry called ../../something would otherwise be written outside the
       natives folder; the archives are ours, but the check costs nothing */
    const relative = path.relative(destination, target);
    if (!relative || relative.startsWith('..') || path.isAbsolute(relative)) {
      continue;
    }
    fs.mkdirSync(path.dirname(target), { recursive: true });
    fs.writeFileSync(target, content);
  }
}

/* One entry out of a zip, read through the central directory. The Forge
   installer keeps its version profile and universal jar inside itself, and
   pulling those two entries out is cheaper than unzipping 4 MB to disk. */
export function readZipEntry(zipPath, entryName, { maxBytes = 64 * 1024 * 1024 } = {}) {
  const buffer = fs.readFileSync(zipPath);
  let eocd = -1;
  for (let i = buffer.length - 22; i >= Math.max(0, buffer.length - 65557); i -= 1) {
    if (buffer.readUInt32LE(i) === 0x06054b50 && i + 22 + buffer.readUInt16LE(i + 20) === buffer.length) {
      eocd = i;
      break;
    }
  }
  if (eocd < 0) {
    throw new Error(`Not a zip archive: ${zipPath}`);
  }
  const count = buffer.readUInt16LE(eocd + 10);
  let offset = buffer.readUInt32LE(eocd + 16);
  for (let index = 0; index < count; index += 1) {
    if (offset + 46 > buffer.length || buffer.readUInt32LE(offset) !== 0x02014b50) {
      throw new Error('Invalid ZIP central directory.');
    }
    const method = buffer.readUInt16LE(offset + 10);
    const compressedSize = buffer.readUInt32LE(offset + 20);
    const expandedSize = buffer.readUInt32LE(offset + 24);
    const nameLength = buffer.readUInt16LE(offset + 28);
    const extraLength = buffer.readUInt16LE(offset + 30);
    const commentLength = buffer.readUInt16LE(offset + 32);
    const localOffset = buffer.readUInt32LE(offset + 42);
    const name = buffer.toString('utf8', offset + 46, offset + 46 + nameLength);
    offset += 46 + nameLength + extraLength + commentLength;
    if (name !== entryName) {
      continue;
    }
    if (expandedSize > maxBytes || compressedSize > buffer.length || ![0, 8].includes(method)
        || localOffset + 30 > buffer.length || buffer.readUInt32LE(localOffset) !== 0x04034b50) throw new Error('ZIP entry is invalid or exceeds its size limit.');
    const localNameLength = buffer.readUInt16LE(localOffset + 26);
    const localExtraLength = buffer.readUInt16LE(localOffset + 28);
    const start = localOffset + 30 + localNameLength + localExtraLength;
    if (start + compressedSize > buffer.length) throw new Error('Truncated ZIP entry.');
    const raw = buffer.subarray(start, start + compressedSize);
    const content = method === 0 ? Buffer.from(raw) : zlib.inflateRawSync(raw, { maxOutputLength: maxBytes });
    if (content.length > maxBytes || content.length !== expandedSize) throw new Error('ZIP entry size mismatch.');
    return content;
  }
  return null;
}

/* Version metadata, cached next to the game. */
export async function versionMeta(signal, { refresh = false } = {}) {
  const cached = path.join(versionDir(), `${MC_VERSION}.json`);
  if (!refresh && fs.existsSync(cached)) {
    try {
      return validateMeta(JSON.parse(fs.readFileSync(cached, 'utf8')));
    } catch {
      /* refetch below */
    }
  }
  const manifest = await fetchJson(VERSION_MANIFEST, signal);
  const entry = manifest.versions.find((version) => version.id === MC_VERSION);
  if (!entry) {
    throw new Error(`Minecraft ${MC_VERSION} is missing from the version manifest.`);
  }
  const bytes = await fetchBytes(entry.url, { signal, sha1: entry.sha1 });
  const meta = validateMeta(JSON.parse(bytes.toString('utf8')));
  fs.mkdirSync(versionDir(), { recursive: true });
  const temp = cached + '.mixmeta';
  fs.writeFileSync(temp, bytes);
  fs.renameSync(temp, cached);
  return meta;
}

function validateMeta(meta) {
  if (!meta || !meta.downloads?.client?.url || !Array.isArray(meta.libraries)
      || !/^[A-Za-z0-9_.\-]+$/.test(meta.assetIndex?.id ?? '') || meta.assetIndex.id.includes('..')
      || !meta.assetIndex.url) throw new Error('Invalid Minecraft installation metadata.');
  for (const library of meta.libraries) mavenPath(library.name);
  return meta;
}

function distProblems(distDir) {
  const required = ['MixClient.jar', 'minecraft-1.8.9-mcp.jar', 'MixClient-Launcher.jar'];
  return required
    .filter((name) => !fs.existsSync(path.join(distDir, name)) || fs.statSync(path.join(distDir, name)).size === 0)
    .map((name) => path.join(distDir, name));
}

export async function ensureInstalled({ distDir, onProgress = () => {}, signal } = {}) {
  const missing = distProblems(distDir);
  if (missing.length) {
    throw new Error(`Build files are missing: ${missing.join(', ')}. Run gradlew dist.`);
  }

  const meta = await versionMeta(signal);
  onProgress({ phase: 'client', done: 0, total: 1, label: 'Checking the game files…' });

  const jar = path.join(versionDir(), `${MC_VERSION}.jar`);
  const transfer = phase => value => onProgress({ phase, label: `${value.stage === 'retrying' ? 'Retrying' : value.stage === 'verifying' ? 'Verifying' : 'Downloading'} ${value.file}`,
    bytes: value.current, totalBytes: value.total, rate: value.rate, attempt: value.attempt, stage: value.stage });
  await download(meta.downloads.client.url, jar, { sha1: meta.downloads.client.sha1,
    size: meta.downloads.client.size, signal, onProgress: transfer('client') });
  onProgress({ phase: 'client', done: 1, total: 1, label: 'Game jar ready' });

  const libraries = (meta.libraries ?? []).filter(allowed);
  let done = 0;
  for (const library of libraries) {
    if (signal?.aborted) throw new Error('Download cancelled.');
    const artifact = library.downloads?.artifact;
    if (!artifact) continue;
    await download(artifact.url, path.join(librariesDir(), mavenPath(library.name)), {
       sha1: artifact.sha1,
      size: artifact.size,
      signal,
      onProgress: transfer('libraries')
    });
    done += 1;
    onProgress({
      phase: 'libraries',
      done,
      total: libraries.length,
      label: `Libraries ${done}/${libraries.length}`
    });
  }

  const natives = nativesDir();
  fs.mkdirSync(natives, { recursive: true });
  for (const library of libraries) {
    const nativeClassifier = library.natives?.[platformOs()];
    if (!nativeClassifier) continue;
    const resolved = nativeClassifier.replace('${arch}', archBits());
    const target = path.join(librariesDir(), mavenPath(library.name, resolved));
    const artifact = library.downloads?.classifiers?.[resolved];
    if (artifact?.url) {
      await download(artifact.url, target, { sha1: artifact.sha1, size: artifact.size, signal, onProgress: transfer('libraries') });
    }
    if (fs.existsSync(target)) {
      extractZip(target, natives);
    } else {
      throw new Error(`Missing native library: ${library.name}:${resolved}`);
    }
  }
  onProgress({ phase: 'natives', done: 1, total: 1, label: 'Natives extracted' });

  const assetIndex = meta.assetIndex;
  const indexFile = path.join(assetsDir(), 'indexes', `${assetIndex.id}.json`);
  await download(assetIndex.url, indexFile, { sha1: assetIndex.sha1, size: assetIndex.size, signal,
    onProgress: transfer('assets') });
  const index = JSON.parse(fs.readFileSync(indexFile, 'utf8'));

  const entries = Object.entries(index.objects ?? {});
  const assetController = new AbortController();
  const assetSignal = AbortSignal.any([...(signal ? [signal] : []), assetController.signal]);
  let downloaded = 0;
  let cursor = 0;
  const worker = async () => {
    while (cursor < entries.length) {
      assetSignal.throwIfAborted();
      const [, object] = entries[cursor];
      cursor += 1;
      const hash = object.hash;
      if (!/^[a-f0-9]{40}$/i.test(hash) || !Number.isSafeInteger(object.size) || object.size < 0) throw new Error('Invalid asset metadata.');
      const target = path.join(assetsDir(), 'objects', hash.slice(0, 2), hash);
      if (!await fileMatches(target, { sha1: hash, size: object.size, signal: assetSignal })) {
        await download(`${ASSET_BASE}/${hash.slice(0, 2)}/${hash}`, target, { sha1: hash, size: object.size,
          signal: assetSignal, onProgress: transfer('assets') });
      }
      downloaded += 1;
      if (downloaded % 25 === 0 || downloaded === entries.length) {
        onProgress({
          phase: 'assets',
          done: downloaded,
          total: entries.length,
          label: `Assets ${downloaded}/${entries.length}`
        });
      }
    }
  };
  const workers = await Promise.allSettled(Array.from({ length: 8 }, async () => {
    try { await worker(); } catch (error) { assetController.abort(error); throw error; }
  }));
  const failed = workers.find(result => result.status === 'rejected');
  if (failed) throw failed.reason;
  if (signal?.aborted) throw new Error('Download cancelled.');
  onProgress({ phase: 'assets', done: entries.length, total: entries.length, label: 'Assets ready' });

  return { dir: minecraftDir(), assets: assetIndex.id, jar };
}

export function installationStatus(distDir) {
  return {
    minecraftDir: minecraftDir(),
    gameDir: gameDir(),
    dataDir: dataDir(),
    distDir,
    jar: fs.existsSync(path.join(versionDir(), `${MC_VERSION}.jar`)),
    assets: fs.existsSync(path.join(assetsDir(), 'indexes', '1.8.json')),
    libraries: fs.existsSync(librariesDir()),
    missingBuild: distProblems(distDir)
  };
}

/** Hashes managed Minecraft files; user configs, mods and saves are never enumerated. */
export async function verifyInstallation({ distDir, repair = false, onProgress = () => {}, signal } = {}) {
  const meta = await versionMeta(signal, { refresh: repair });
  const indexFile = path.join(assetsDir(), 'indexes', `${meta.assetIndex.id}.json`);
  let index;
  if (await fileMatches(indexFile, { sha1: meta.assetIndex.sha1, size: meta.assetIndex.size, signal })) {
    try { index = JSON.parse(await fs.promises.readFile(indexFile, 'utf8')); } catch { /* canonical metadata below */ }
  }
  index ??= await requestJson(meta.assetIndex.url, { sha1: meta.assetIndex.sha1, signal });
  const files = [];
  const targets = new Set();
  const add = (phase, target, artifact, native = false) => {
    if (artifact?.url && !targets.has(target)) {
      targets.add(target);
      files.push({ phase, target, ...artifact, native });
    }
  };
  add('client', path.join(versionDir(), MC_VERSION + '.jar'), meta.downloads.client);
  add('assets', indexFile, meta.assetIndex);
  for (const library of (meta.libraries ?? []).filter(allowed)) {
    add('libraries', path.join(librariesDir(), mavenPath(library.name)), library.downloads?.artifact);
    const classifier = library.natives?.[platformOs()]?.replace('${arch}', archBits());
    if (classifier) add('libraries', path.join(librariesDir(), mavenPath(library.name, classifier)),
      library.downloads?.classifiers?.[classifier], true);
  }
  for (const object of Object.values(index.objects ?? {})) {
    if (!/^[a-f0-9]{40}$/i.test(object.hash) || !Number.isSafeInteger(object.size) || object.size < 0) {
      throw new Error('Invalid asset metadata.');
    }
    add('assets', path.join(assetsDir(), 'objects', object.hash.slice(0, 2), object.hash), {
      url: `${ASSET_BASE}/${object.hash.slice(0, 2)}/${object.hash}`, sha1: object.hash, size: object.size
    });
  }
  const report = { scope: 'Minecraft files', checked: 0, total: files.length, repaired: 0, remaining: 0,
    unverified: 0, issues: [], at: Date.now() };
  for (const missing of distProblems(distDir)) {
    report.remaining++;
    report.issues.push({ path: `Mix Client/${path.basename(missing)}`, reason: 'Missing client build file; rebuild or update Mix Client.', repairable: false, fixed: false });
  }
  for (const file of files) {
    signal?.throwIfAborted();
    if (!await fileMatches(file.target, { sha1: file.sha1, size: file.size, signal })) {
      const issue = { path: path.relative(minecraftDir(), file.target).split(path.sep).join('/'),
        reason: 'Missing file or checksum/size mismatch.', repairable: true, fixed: false };
      if (repair) {
        try {
          await download(file.url, file.target, { sha1: file.sha1, size: file.size, signal,
            onProgress: value => onProgress({ phase: file.phase, stage: value.stage, bytes: value.current,
              totalBytes: value.total, rate: value.rate, done: report.checked, total: report.total,
              label: `Repairing ${path.basename(file.target)}` }) });
          report.repaired++;
          issue.fixed = true;
        } catch (error) {
          report.remaining++;
          if (report.issues.length < 100) report.issues.push(issue);
          error.report = report;
          throw error;
        }
      }
      if (!issue.fixed) report.remaining++;
      if (report.issues.length < 100) report.issues.push(issue);
    }
    if (!file.sha1) report.unverified++;
    report.checked++;
    if (report.checked % 20 === 0 || report.checked === report.total) onProgress({ phase: file.phase,
      stage: 'verifying', done: report.checked, total: report.total, label: `Verified ${report.checked}/${report.total} game files` });
  }
  if (repair && report.remaining === 0) {
    onProgress({ phase: 'libraries', stage: 'extracting', label: 'Restoring native libraries' });
    for (const file of files.filter(file => file.native)) extractZip(file.target, nativesDir());
  }
  return report;
}
