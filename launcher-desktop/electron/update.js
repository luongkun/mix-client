/* Client update: a signed manifest lists the files to replace in the build folder.

   Three things this module guarantees, because a half-written jar means a client
   that will not start — and an unsigned one means a client nobody released:
   - the manifest is only read after its Ed25519 signature is verified against
     the public key compiled into the launcher. The file hashes are inside the
     signed payload, so a tampered feed or CDN cannot pass a build off as yours;
   - every download is verified (sha256) before it is allowed near the build folder;
   - the swap keeps the previous file until the whole set is in place, so a
     failure half way through puts everything back.

   Paths and URLs are validated too: a manifest must not be able to write
   outside the folder it names, and files only come over HTTPS. Plain HTTP is
   accepted from 127.0.0.1 alone, which is the loopback feed the update tests
   run — and it still has to carry a valid signature. */

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { downloadFile, fileDigest, fileMatches, fetchJson } from './downloads.js';
import { assertRelativePath, atomicBytes, localFile, readBounded } from './safe-files.js';

/* The release signing key. The private half stays on the release machine
   (tools/make-update-key.mjs); a manifest is trusted only when it carries an
   Ed25519 signature made with this public key. To rotate: generate a new pair,
   publish a launcher carrying the new key first, then sign with the new key. */
const UPDATE_PUBLIC_KEY_HEX = '302a300506032b6570032100b6cb389783b6fdf9c843b52e56db428881a890ef7e4a364781435e18937399fc';
export const UPDATE_KEY_ID = 'dc13a4e42f945e1c';

const UPDATE_PUBLIC_KEY = crypto.createPublicKey({
  key: Buffer.from(UPDATE_PUBLIC_KEY_HEX, 'hex'),
  format: 'der',
  type: 'spki'
});

export const TRUSTED_UPDATE_KEY = { keyId: UPDATE_KEY_ID, publicKey: UPDATE_PUBLIC_KEY };

export function validateUrl(url) {
  let parsed;
  try {
    parsed = new URL(url);
  } catch {
    throw new Error(`Update URL must be HTTPS: ${url}`);
  }
  /* compared as a parsed hostname, so "http://127.0.0.1.example.com" is not
     mistaken for the loopback exception */
  const loopback = parsed.protocol === 'http:' && parsed.hostname === '127.0.0.1';
  if ((parsed.protocol !== 'https:' && !loopback) || parsed.username !== '' || parsed.password !== '') {
    throw new Error(`Update URL must be HTTPS: ${url}`);
  }
}

function validatePath(entry) {
  try {
    /* Pure lexical validation: inside a packaged Electron app, fs.lstatSync
       is ASAR-patched and throws "Invalid package" on any non-existent path
       containing an app.asar segment, so manifest parsing must never probe
       the filesystem. Real disk writes still enforce localFile() on target. */
    assertRelativePath(entry);
  } catch {
    throw new Error(`Invalid update path: ${entry}`);
  }
}

/* The launcher's own files live next to the Electron binary; only the asar and
   its unpacked side-car are updatable this way (the runtime itself needs the
   installer). */
function validateLauncherPath(entry) {
  validatePath(entry);
  if (entry !== 'app.asar' && !entry.startsWith('app.asar.unpacked/')) {
    throw new Error(`Invalid launcher update path: ${entry}`);
  }
}

async function readJson(url, options) {
  validateUrl(url);
  return fetchJson(url, { maxBytes: 2 * 1024 * 1024, ...options });
}

/** Checks the envelope's signature and returns the manifest inside it.
 *  `trusted` is the release key; the update tests pass their own throwaway. */
export function verifyManifest(root, trusted = TRUSTED_UPDATE_KEY) {
  if (!root || typeof root !== 'object' || typeof root.payload !== 'string' || typeof root.signature !== 'string') {
    throw new Error('The update manifest is not signed.');
  }
  if (root.keyId !== trusted.keyId) {
    throw new Error(`The update manifest was signed with an unknown key (${String(root.keyId)}).`);
  }
  const signature = /^[0-9a-f]{128}$/i.test(root.signature) ? Buffer.from(root.signature, 'hex') : null;
  if (!signature || !crypto.verify(null, Buffer.from(root.payload, 'utf8'), trusted.publicKey, signature)) {
    throw new Error('The update manifest signature does not match its content.');
  }
  return JSON.parse(root.payload);
}

function readFiles(list, validate) {
  if (!Array.isArray(list)) {
    throw new Error('The update manifest has no file list.');
  }
  return list.map((file) => {
    validate(file?.path);
    validateUrl(file.url);
    /* a file without a hash would be installed unverified, so there is no
       fallback: the manifest tool always writes one */
    if (!/^[0-9a-f]{64}$/i.test(String(file.sha256 ?? ''))) {
      throw new Error(`Every update file needs a sha256: ${file.path}`);
    }
    if (path.basename(file.path) === 'MixClient-Launcher.jar') {
      throw new Error('The manifest must not replace the running launcher jar.');
    }
    if (validate === validatePath && file.path.toLowerCase() === 'version.json') {
      throw new Error('version.json is managed by the updater, not the manifest file list.');
    }
    return {
      path: file.path,
      url: file.url,
      sha256: file.sha256.toLowerCase(),
      size: Number(file.size) || 0
    };
  });
}

function validVersion(value) {
  return typeof value === 'string' && /^\d+(?:\.\d+){0,2}(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?(?:\+[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?$/.test(value);
}

function readInstaller(value) {
  if (!value) return null;
  validateUrl(value.url);
  if (!/^[0-9a-f]{64}$/i.test(value.sha256 ?? '') || !Number.isSafeInteger(value.size) || value.size <= 0) {
    throw new Error('The launcher installer needs a sha256 and a positive file size.');
  }
  if (!new URL(value.url).pathname.toLowerCase().endsWith('.exe')) throw new Error('The launcher installer must be an EXE.');
  return { url: value.url, sha256: value.sha256.toLowerCase(), size: value.size };
}

function readRuntime(value) {
  if (!value) return null;
  if (typeof value !== 'object' || Array.isArray(value) || !Object.keys(value).length) throw new Error('Invalid launcher runtime identity.');
  for (const [key, entry] of Object.entries(value)) {
    if (!['electron', 'jreSha256', 'bridgeSha256'].includes(key)
        || !(key === 'electron' ? validVersion(entry) : /^[0-9a-f]{64}$/.test(entry ?? ''))) {
      throw new Error('Invalid launcher runtime identity.');
    }
  }
  return value;
}

export function parseManifest(root, trusted = TRUSTED_UPDATE_KEY) {
  const signed = verifyManifest(root, trusted);
  if (!validVersion(signed?.version)) {
    throw new Error('The update manifest has no version.');
  }
  const sequence = signed.sequence ?? signed.generatedAt ?? 0;
  if (!Number.isSafeInteger(sequence) || sequence < 0) throw new Error('The update sequence must be a non-negative safe integer.');
  const files = readFiles(signed.files, validatePath);
  const launcher = signed.launcher
    ? {
        version: String(signed.launcher.version ?? signed.version),
        files: readFiles(signed.launcher.files ?? [], validateLauncherPath),
        installer: readInstaller(signed.launcher.installer),
        runtime: readRuntime(signed.launcher.runtime),
        mode: signed.launcher.mode ?? 'asar'
      }
    : null;
  if (launcher && (!validVersion(launcher.version) || !['asar', 'installer'].includes(launcher.mode))) {
    throw new Error('Invalid launcher version or delivery mode.');
  }
  if (launcher && launcher.files.length === 0 && !launcher.installer) {
    throw new Error('The manifest has an empty launcher section.');
  }
  const unique = list => new Set(list.map(file => file.path.toLowerCase())).size === list.length;
  if (!unique(files) || (launcher && !unique(launcher.files))) throw new Error('The update manifest has duplicate file paths.');
  return { version: String(signed.version), sequence, changelog: String(signed.changelog ?? ''), files, launcher };
}

function offlineError(error) {
  return ['TypeError', 'TimeoutError', 'AbortError'].includes(error?.name) || error?.status >= 500
    || [408, 429].includes(error?.status) || /fetch failed|ENOTFOUND|ECONN|ETIMEDOUT/i.test(String(error?.message ?? error));
}

/** The high-water mark is the signed cached payload, never an unsigned counter. */
export async function check(manifestUrl, { trusted = TRUSTED_UPDATE_KEY, cacheDir, allowCached = false,
  signal, timeoutMs = 8000, attempts = 1, now = Date.now(), maxCacheAgeMs = 24 * 60 * 60 * 1000 } = {}) {
  validateUrl(manifestUrl);
  const cacheFile = cacheDir ? localFile(cacheDir, crypto.createHash('sha256').update(manifestUrl + '\0' + trusted.keyId).digest('hex') + '.json') : null;
  let saved;
  try {
    const cached = JSON.parse(readBounded(cacheFile, 3 * 1024 * 1024));
    if (cached.url === manifestUrl) saved = { ...cached, update: parseManifest(cached.envelope, trusted) };
  } catch { /* An absent or invalid cache is never a trusted fallback. */ }

  let root;
  try { root = await readJson(manifestUrl, { signal, timeoutMs, attempts }); }
  catch (error) {
    signal?.throwIfAborted();
    if (allowCached && offlineError(error) && saved && Number.isSafeInteger(saved.fetchedAt)
        && now >= saved.fetchedAt && now - saved.fetchedAt <= maxCacheAgeMs) {
      return { ...saved.update, fromCache: true, checkedAt: saved.fetchedAt };
    }
    throw error;
  }
  // Never fall back on a bad signature, malformed manifest or replayed release.
  const update = parseManifest(root, trusted);
  if (saved && (update.sequence < saved.update.sequence
      || (update.sequence > 0 && update.sequence === saved.update.sequence && root.payload !== saved.envelope.payload))) {
    throw new Error('The update manifest is older than or conflicts with the last accepted release.');
  }
  signal?.throwIfAborted();
  if (cacheFile) atomicBytes(cacheFile, JSON.stringify({ url: manifestUrl, fetchedAt: now, envelope: root }));
  return { ...update, fromCache: false, checkedAt: now };
}

export function localVersion(distDir) {
  try {
    const file = path.join(distDir, 'version.json');
    return JSON.parse(fs.readFileSync(file, 'utf8')).version ?? 'unknown';
  } catch {
    return 'unknown';
  }
}

export function isNewer(local, remote) {
  if (!local || local === 'unknown') {
    return true;
  }
  if (local === remote) {
    return false;
  }
  const parts = value => String(value).split('+')[0].split(/-(.*)/s);
  const [localCore, localPre] = parts(local);
  const [remoteCore, remotePre] = parts(remote);
  const left = localCore.split('.');
  const right = remoteCore.split('.');
  const length = Math.max(left.length, right.length);
  for (let index = 0; index < length; index += 1) {
    const a = Number((left[index] ?? '0').replace(/\D/g, '')) || 0;
    const b = Number((right[index] ?? '0').replace(/\D/g, '')) || 0;
    if (a !== b) {
      return b > a;
    }
  }
  if (localPre === remotePre) return false;
  if (localPre === undefined) return false;
  if (remotePre === undefined) return true;
  const a = localPre.split('.');
  const b = remotePre.split('.');
  for (let index = 0; index < Math.max(a.length, b.length); index++) {
    if (a[index] === b[index]) continue;
    if (a[index] === undefined) return true;
    if (b[index] === undefined) return false;
    const numericA = /^\d+$/.test(a[index]);
    const numericB = /^\d+$/.test(b[index]);
    if (numericA && numericB) return Number(b[index]) > Number(a[index]);
    if (numericA !== numericB) return numericA;
    return b[index] > a[index];
  }
  return false;
}

export async function filesCurrent(update, distDir, signal) {
  for (const file of update.files) {
    if (!await fileMatches(localFile(distDir, file.path), { sha256: file.sha256, size: file.size, signal })) return false;
  }
  return true;
}

async function download(file, target, signal, onProgress) {
  const url = file.url;
  validateUrl(url);
  try {
    await downloadFile(url, target, { sha256: file.sha256, size: file.size, signal, onProgress });
  } catch (error) {
    if (error.code === 'INTEGRITY') throw new Error(`SHA-256 or size mismatch for ${file.path}`);
    throw error;
  }
}

async function verify(file, target) {
  if (await fileDigest(target, 'sha256') !== file.sha256) {
    throw new Error(`SHA-256 mismatch for ${file.path}`);
  }
  if (file.size && fs.statSync(target).size !== file.size) {
    throw new Error(`Size mismatch for ${file.path}`);
  }
}

/* A second check on the same build is the common case (every start), so a file
   that already matches is not downloaded again. */
async function matches(file, target) {
  try {
    return await fileMatches(target, { sha256: file.sha256, size: file.size });
  } catch {
    return false;
  }
}

export async function apply(update, distDir, onProgress = () => {}, signal) {
  const staging = path.join(distDir, '.update');
  const backups = path.join(staging, 'backup');
  if (fs.existsSync(backups) && fs.readdirSync(backups).length) {
    throw new Error(`An unfinished update has recovery files in ${backups}. Restore them before retrying.`);
  }
  fs.rmSync(staging, { recursive: true, force: true });
  fs.mkdirSync(staging, { recursive: true });
  let preserveBackups = false;

  try {
    const staged = [];
    let index = 0;
    for (const file of update.files) {
      if (signal?.aborted) {
        throw new Error('Update cancelled.');
      }
      const target = localFile(distDir, file.path);
      index += 1;
      signal?.throwIfAborted();
      if (await matches(file, target)) {
        onProgress({ done: index, total: update.files.length, label: `${file.path} is current` });
        continue;
      }
      onProgress({ done: index - 1, total: update.files.length, label: `Downloading ${file.path}` });
      const temp = localFile(staging, file.path);
      await download(file, temp, signal, value => onProgress({ done: index - 1, total: update.files.length,
        label: `${value.stage === 'verifying' ? 'Verifying' : 'Downloading'} ${file.path}`, bytes: value.current,
        totalBytes: value.total, rate: value.rate, stage: value.stage }));
      await verify(file, temp);
      staged.push({ file, temp, target });
      onProgress({ done: index, total: update.files.length, label: `Downloaded ${file.path}` });
    }

    signal?.throwIfAborted();
    const metadata = path.join(staging, 'version.json');
    fs.writeFileSync(metadata, JSON.stringify({ version: update.version, updatedAt: Date.now() }, null, 2), 'utf8');
    staged.push({ file: { path: 'version.json' }, temp: metadata, target: path.join(distDir, 'version.json') });

    /* Metadata commits last and rolls back with the jars. Record a backup before
       attempting its replacement, including the file whose rename might fail. */
    const swapped = [];
    try {
      for (const item of staged) {
        fs.mkdirSync(path.dirname(item.target), { recursive: true });
        const change = { ...item, backup: null, installed: false };
        if (fs.existsSync(item.target)) {
          const backup = path.join(backups, item.file.path);
          fs.mkdirSync(path.dirname(backup), { recursive: true });
          fs.renameSync(item.target, backup);
          change.backup = backup;
        }
        swapped.push(change);
        fs.renameSync(item.temp, item.target);
        change.installed = true;
      }
    } catch (error) {
      const failures = [];
      for (const item of swapped.reverse()) {
        try {
          if (item.installed) fs.rmSync(item.target, { force: true });
          if (item.backup) fs.renameSync(item.backup, item.target);
        } catch {
          failures.push(item.file.path);
        }
      }
      preserveBackups = failures.length > 0;
      throw new Error(`Could not replace the game files: ${String(error.message ?? error)}${preserveBackups
        ? `. Recovery files retained in ${backups} (${failures.join(', ')})` : ''}`);
    }

    onProgress({ done: update.files.length, total: update.files.length, label: `Updated to ${update.version}` });
  } finally {
    if (!preserveBackups) fs.rmSync(staging, { recursive: true, force: true });
  }
}
