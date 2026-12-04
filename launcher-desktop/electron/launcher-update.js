/* Launcher self-update.

   The Electron app is `resources/app.asar`, and Windows will not let a running
   process replace the file it booted from. So the new asar is downloaded into
   the user data folder, and a small helper — the same Electron binary running
   with ELECTRON_RUN_AS_NODE=1, so no extra runtime is needed — waits for this
   process to exit, swaps the file (keeping the old one until the copy has been
   verified) and starts the app again.

   Only `app.asar` and `app.asar.unpacked/*` are handled here: the Electron
   runtime and the bundled JRE change only with a full installer. */

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { setTimeout as delay } from 'node:timers/promises';
import { downloadFile } from './downloads.js';
import { atomicBytes, localFile, readBounded } from './safe-files.js';

const HELPER = 'apply-launcher.cjs';
const PENDING = 'pending.json';
const LOG = 'apply-launcher.log';
const ATTEMPT = 'launcher-attempt.json';

function digest(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

export const pendingPath = (workDir) => path.join(workDir, PENDING);
export const logPath = (workDir) => path.join(workDir, LOG);

const attemptKey = state => JSON.stringify([state.version, state.files.map(file => [file.path, file.sha256])]);
export function lastAttempt(workDir) {
  try { return JSON.parse(readBounded(path.join(workDir, ATTEMPT), 32768)); }
  catch { return null; }
}
export function attempted(workDir, state = pending(workDir)) {
  return Boolean(state && lastAttempt(workDir)?.key === attemptKey(state));
}

/* Electron patches `fs` so that any path with an `app.asar` segment is treated
   as an archive: writing to `<staging>/app.asar` from the main process fails
   with "Invalid package". The staged copy therefore gets a different name and
   the helper — plain Node, no asar patching — renames it into place. */
const STAGED_ASAR = 'app.asar.download';
const stagedName = (file) => (file === 'app.asar' ? STAGED_ASAR : file);

/* The staged update is only usable while every file is still there and still
   hashes to what the manifest said. */
export function pending(workDir) {
  try {
    const state = JSON.parse(fs.readFileSync(pendingPath(workDir), 'utf8'));
    const tail = state?.dir ? path.relative(workDir, state.dir) : '';
    if (!tail || tail.startsWith('..') || path.isAbsolute(tail) || tail.includes(path.sep)
        || !Array.isArray(state.files) || !state.files.length || !fs.existsSync(localFile(workDir, tail))) {
      return null;
    }
    for (const file of state.files ?? []) {
      if (!/^[0-9a-f]{64}$/i.test(file.sha256 ?? '')) return null;
      const full = localFile(state.dir, file.staged ?? stagedName(file.path));
      if (!fs.existsSync(full)) {
        return null;
      }
      if (file.sha256 && digest(full) !== file.sha256.toLowerCase()) {
        return null;
      }
    }
    return state;
  } catch {
    return null;
  }
}

export function clear(workDir) {
  try {
    const state = pending(workDir);
    if (state?.dir) {
      fs.rmSync(state.dir, { recursive: true, force: true });
    }
  } catch {
    /* nothing to clean */
  }
  fs.rmSync(pendingPath(workDir), { force: true });
}

export async function stage({ version, files, workDir, onProgress = () => {}, signal }) {
  if (!/^\d+(?:\.\d+){0,2}(?:[-+][\w.+-]+)?$/.test(version) || !files.length) throw new Error('Invalid launcher stage.');
  const current = pending(workDir);
  if (current?.version === version && files.length === current.files.length
      && files.every(file => current.files.some(saved => saved.path === file.path && saved.sha256 === file.sha256))) return current;
  const dir = localFile(workDir, `staged-${version}-${crypto.randomUUID()}`);
  fs.mkdirSync(dir, { recursive: true });

  const staged = [];
  let index = 0;
  for (const file of files) {
    if (signal?.aborted) {
      throw new Error('Update cancelled.');
    }
    onProgress({ done: index, total: files.length, label: `Downloading launcher ${file.path}` });
    const target = localFile(dir, stagedName(file.path));
    await downloadFile(file.url, target, { sha256: file.sha256, size: file.size, signal,
      onProgress: value => onProgress({ done: index, total: files.length, label: `Downloading launcher ${file.path}`,
        bytes: value.current, totalBytes: value.total, rate: value.rate, stage: value.stage }) });
    if (file.sha256 && digest(target) !== file.sha256.toLowerCase()) {
      throw new Error(`SHA-256 mismatch for the launcher ${file.path}`);
    }
    staged.push({ path: file.path, staged: stagedName(file.path), sha256: file.sha256 ?? null });
    index += 1;
  }

  const state = { kind: 'asar', version, dir, files: staged, stagedAt: Date.now() };
  fs.mkdirSync(workDir, { recursive: true });
  atomicBytes(pendingPath(workDir), JSON.stringify(state, null, 2));
  if (current) { try { fs.rmSync(current.dir, { recursive: true, force: true }); } catch { /* stale staging is harmless */ } }
  onProgress({ done: files.length, total: files.length, label: `Launcher ${version} is ready` });
  return state;
}

/* The helper is plain CommonJS run by the Electron binary as Node: it has to
   work with no app, no window and no preload. */
const HELPER_SOURCE = `/* RUN_AS_NODE still exposes Electron's ASAR-aware fs wrappers. Disable them
   before the first stat: otherwise existsSync(app.asar) opens the archive and
   the helper itself prevents Windows from renaming it. */
process.noAsar = true;
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { spawn } = require('node:child_process');

const config = JSON.parse(fs.readFileSync(process.argv[2], 'utf8'));
const logFile = config.logFile;

function log(line) {
  try {
    fs.appendFileSync(logFile, '[' + new Date().toISOString() + '] ' + line + '\\n');
  } catch (error) {
    /* logging must never stop the update */
  }
}

function record(phase, message) {
  if (!config.attemptFile) return;
  const temporary = config.attemptFile + '.tmp';
  fs.writeFileSync(temporary, JSON.stringify({ key: config.attemptKey, version: config.version,
    phase, message, helperPid: process.pid, attemptedAt: Date.now() }));
  fs.renameSync(temporary, config.attemptFile);
}

function sleep(ms) {
  Atomics.wait(new Int32Array(new SharedArrayBuffer(4)), 0, 0, ms);
}

function alive(pid) {
  try {
    process.kill(pid, 0);
    return true;
  } catch (error) {
    return false;
  }
}

function copyFile(from, to) {
  fs.mkdirSync(path.dirname(to), { recursive: true });
  fs.copyFileSync(from, to);
}

log('helper started for pid ' + config.pid + ' (launcher ' + config.version + ')');
record('queued', 'Waiting for the launcher to close.');
if (config.readyFile) fs.writeFileSync(config.readyFile, config.token || String(process.pid));

/* wait for the app to release app.asar, 60 s at most */
for (let attempt = 0; attempt < 120 && alive(config.pid); attempt += 1) {
  sleep(500);
}
if (alive(config.pid)) {
  record('failed', 'The launcher did not close within 60 seconds.');
  log('pid ' + config.pid + ' is still running after 60 s, giving up');
  process.exit(1);
}

const replaced = [];
let failed = null;
for (const file of config.files) {
  const source = path.join(config.dir, file.staged || file.path);
  const target = path.join(config.targetDir, file.path);
  const backup = target + '.old';
  const replacement = target + '.new';
  const change = { target, backup, replacement, backedUp: false, installed: false };
  replaced.push(change);
  let copied = false;
  for (let attempt = 0; attempt < 40 && !copied; attempt += 1) {
    try {
      copyFile(source, replacement);
      if (crypto.createHash('sha256').update(fs.readFileSync(replacement)).digest('hex') !== file.sha256) {
        throw new Error('SHA-256 mismatch after copying ' + file.path);
      }
      if (!change.backedUp && fs.existsSync(target)) {
        if (fs.existsSync(change.backup)) {
          try {
            fs.rmSync(change.backup, { force: true });
          } catch (removeError) {
            /* a leftover .old from an earlier successful install may still be locked */
          }
          if (fs.existsSync(change.backup)) {
            change.backup = target + '.old.' + Date.now() + '.' + process.pid;
          }
        }
        fs.renameSync(target, change.backup);
        change.backedUp = true;
      }
      fs.renameSync(replacement, target);
      change.installed = true;
      copied = true;
    } catch (error) {
      if (attempt === 39) {
        failed = file.path + ': ' + error.message;
      } else {
        sleep(250);
      }
    }
  }
  if (!copied) {
    break;
  }
  log('replaced ' + file.path);
}

if (failed) {
  record('failed', failed);
  log('update failed: ' + failed);
  for (const entry of replaced.reverse()) {
    try {
      if (entry.installed) fs.rmSync(entry.target, { force: true });
      if (entry.backedUp) fs.renameSync(entry.backup, entry.target);
      fs.rmSync(entry.replacement, { force: true });
    } catch (error) {
      log('rollback failed for ' + entry.target + ': ' + error.message);
    }
  }
  log('rolled back ' + replaced.length + ' file(s)');
} else {
  for (const entry of replaced) {
    try {
      fs.rmSync(entry.backup, { force: true });
    } catch (error) {
      /* a leftover .old is harmless */
    }
  }
  log('launcher ' + config.version + ' installed');
  record('installed', 'Launcher files replaced and verified.');
}

if (!failed) try {
  fs.rmSync(path.join(config.workDir, 'pending.json'), { force: true });
} catch (error) {
  /* ignore */
}

if (config.relaunch) {
  const env = { ...process.env };
  /* the child must not inherit ELECTRON_RUN_AS_NODE or it starts as plain node */
  delete env.ELECTRON_RUN_AS_NODE;
  delete env.NODE_OPTIONS;
  try {
    const child = spawn(config.exe, config.args ?? [], { cwd: path.dirname(config.exe), detached: true, stdio: 'ignore', env, windowsHide: false });
    child.once('spawn', () => log('relaunched ' + config.exe));
    child.once('error', error => log('could not relaunch: ' + error.message));
    child.unref();
  } catch (error) {
    log('could not relaunch: ' + error.message);
  }
}
`;

function writeHelper(workDir) {
  fs.mkdirSync(workDir, { recursive: true });
  const file = path.join(workDir, HELPER);
  let current = '';
  try {
    current = fs.readFileSync(file, 'utf8');
  } catch {
    current = '';
  }
  if (current !== HELPER_SOURCE) {
    fs.writeFileSync(file, HELPER_SOURCE, 'utf8');
  }
  return file;
}

/**
 * Hand the staged files to the helper. `relaunch` decides whether the app
 * comes back on its own (the "Restart & update" button) or the player starts
 * it again later (a normal quit).
 */
export async function applyOnQuit({ workDir, targetDir, exe, args = [], relaunch = false, retry = false, pid = process.pid }) {
  const state = pending(workDir);
  if (!state) {
    return { ok: false, message: 'No launcher update is staged.' };
  }
  const previous = lastAttempt(workDir);
  if (previous?.phase === 'queued' && Number.isSafeInteger(previous.helperPid) && previous.helperPid > 0) {
    let alive = false;
    try { process.kill(previous.helperPid, 0); alive = true; } catch { /* exited helper */ }
    if (alive) return { ok: false, message: 'A launcher update helper is already running.', log: logPath(workDir) };
  }
  if (!retry && attempted(workDir, state)) return { ok: false, message: 'This launcher update was already attempted. Retry explicitly from the update panel.', log: logPath(workDir) };
  if (!fs.existsSync(path.join(targetDir, 'app.asar'))) {
    return { ok: false, message: `app.asar not found in ${targetDir}` };
  }

  const helper = writeHelper(workDir);
  const configFile = path.join(workDir, 'apply.json');
  const token = crypto.randomUUID();
  const readyFile = path.join(workDir, `helper-ready-${token}`);
  fs.writeFileSync(
    configFile,
    JSON.stringify(
      {
        pid,
        version: state.version,
        dir: state.dir,
        workDir,
        files: state.files,
        targetDir,
        exe,
        readyFile,
        token,
        attemptFile: path.join(workDir, ATTEMPT),
        attemptKey: attemptKey(state),
        args,
        relaunch,
        logFile: logPath(workDir)
      },
      null,
      2
    ),
    'utf8'
  );

  const env = { ...process.env, ELECTRON_RUN_AS_NODE: '1' };
  const child = spawn(process.execPath, [helper, configFile], {
    cwd: workDir,
    detached: true,
    stdio: 'ignore',
    windowsHide: true,
    env
  });
  let failure;
  child.once('error', error => {
    failure = error;
    try { fs.appendFileSync(logPath(workDir), `Could not start update helper: ${error.message}\n`); } catch { /* read-only data */ }
  });
  child.unref();
  const deadline = Date.now() + 15000;
  while (Date.now() < deadline && !failure && !fs.existsSync(readyFile)) await delay(50);
  if (failure || !fs.existsSync(readyFile) || fs.readFileSync(readyFile, 'utf8') !== token) return { ok: false, message: 'Update helper did not start. The staged update is retained; see the update log.', log: logPath(workDir) };
  fs.rmSync(readyFile, { force: true });
  return { ok: true, version: state.version, log: logPath(workDir) };
}
