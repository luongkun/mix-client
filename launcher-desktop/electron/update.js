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
import { pipeline } from 'node:stream/promises';
import { Readable } from 'node:stream';

const USER_AGENT = 'MixClient/1.0';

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
  if (typeof entry !== 'string' || entry === '' || entry.includes('..') || entry.startsWith('/') || entry.startsWith('\\') || /^[A-Za-z]:/.test(entry)) {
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

async function readJson(url) {
  validateUrl(url);
  const response = await fetch(url, { headers: { 'User-Agent': USER_AGENT } });
  if (!response.ok) {
    throw new Error(`HTTP ${response.status} for ${url}`);
  }
  return response.json();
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
    return {
      path: file.path,
      url: file.url,
      sha256: file.sha256.toLowerCase(),
      size: Number(file.size) || 0
    };
  });
}

export async function check(manifestUrl, { trusted } = {}) {
  const root = await readJson(manifestUrl);
  const signed = verifyManifest(root, trusted ?? TRUSTED_UPDATE_KEY);
  if (!signed?.version) {
    throw new Error('The update manifest has no version.');
  }
  const files = readFiles(signed.files, validatePath);
  const launcher = signed.launcher
    ? {
        version: String(signed.launcher.version ?? signed.version),
        files: readFiles(signed.launcher.files, validateLauncherPath)
      }
    : null;
  if (launcher && launcher.files.length === 0) {
    throw new Error('The manifest has an empty launcher section.');
  }
  return { version: String(signed.version), changelog: signed.changelog ?? '', files, launcher };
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
  const left = String(local).split('.');
  const right = String(remote).split('.');
  const length = Math.max(left.length, right.length);
  for (let index = 0; index < length; index += 1) {
    const a = Number((left[index] ?? '0').replace(/\D/g, '')) || 0;
    const b = Number((right[index] ?? '0').replace(/\D/g, '')) || 0;
    if (a !== b) {
      return b > a;
    }
  }
  return local !== remote;
}

function sha256(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

async function download(url, target, signal) {
  validateUrl(url);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  const response = await fetch(url, { headers: { 'User-Agent': USER_AGENT }, signal });
  if (!response.ok) {
    throw new Error(`HTTP ${response.status} for ${url}`);
  }
  await pipeline(Readable.fromWeb(response.body), fs.createWriteStream(target));
}

function verify(file, target) {
  if (sha256(target) !== file.sha256) {
    throw new Error(`SHA-256 mismatch for ${file.path}`);
  }
  if (file.size && fs.statSync(target).size !== file.size) {
    throw new Error(`Size mismatch for ${file.path}`);
  }
}

/* A second check on the same build is the common case (every start), so a file
   that already matches is not downloaded again. */
function matches(file, target) {
  try {
    return fs.existsSync(target) && sha256(target) === file.sha256;
  } catch {
    return false;
  }
}

export async function apply(update, distDir, onProgress = () => {}, signal) {
  const staging = path.join(distDir, '.update');
  const backups = path.join(staging, 'backup');
  fs.rmSync(staging, { recursive: true, force: true });
  fs.mkdirSync(staging, { recursive: true });

  try {
    const staged = [];
    let index = 0;
    for (const file of update.files) {
      if (signal?.aborted) {
        throw new Error('Update cancelled.');
      }
      const target = path.join(distDir, file.path);
      index += 1;
      if (matches(file, target)) {
        onProgress({ done: index, total: update.files.length, label: `${file.path} is current` });
        continue;
      }
      onProgress({ done: index - 1, total: update.files.length, label: `Downloading ${file.path}` });
      const temp = path.join(staging, file.path);
      await download(file.url, temp, signal);
      verify(file, temp);
      staged.push({ file, temp, target });
      onProgress({ done: index, total: update.files.length, label: `Downloaded ${file.path}` });
    }

    /* Swap only after every file is downloaded and verified. The old file is
       kept under .update/backup until the whole set is in place. */
    const swapped = [];
    try {
      for (const item of staged) {
        fs.mkdirSync(path.dirname(item.target), { recursive: true });
        if (fs.existsSync(item.target)) {
          const backup = path.join(backups, item.file.path);
          fs.mkdirSync(path.dirname(backup), { recursive: true });
          fs.renameSync(item.target, backup);
        }
        fs.renameSync(item.temp, item.target);
        swapped.push(item);
      }
    } catch (error) {
      for (const item of swapped.reverse()) {
        try {
          fs.rmSync(item.target, { force: true });
          const backup = path.join(backups, item.file.path);
          if (fs.existsSync(backup)) {
            fs.renameSync(backup, item.target);
          }
        } catch {
          /* restoring is best effort; the error below is what the player sees */
        }
      }
      throw new Error(`Could not replace the game files: ${String(error.message ?? error)}`);
    }

    fs.writeFileSync(
      path.join(distDir, 'version.json'),
      JSON.stringify({ version: update.version, updatedAt: Date.now() }, null, 2),
      'utf8'
    );
    onProgress({ done: update.files.length, total: update.files.length, label: `Updated to ${update.version}` });
  } finally {
    fs.rmSync(staging, { recursive: true, force: true });
  }
}
