/* Real Electron ASAR replacement and automatic reopen, entirely in a temp folder. */
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { createRequire } from 'node:module';
import { fileURLToPath, pathToFileURL } from 'node:url';
import { lastAttempt, pending } from '../../launcher-desktop/electron/launcher-update.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const require = createRequire(path.join(root, 'launcher-desktop/package.json'));
const asar = require('@electron/asar');
const electron = require('electron');
const parent = path.join(os.tmpdir(), 'opencode');
fs.mkdirSync(parent, { recursive: true });
const work = fs.mkdtempSync(path.join(parent, 'mix-electron-asar-'));
const resources = path.join(work, 'resources');
const staged = path.join(work, 'staged-fixture');
fs.mkdirSync(resources);
fs.mkdirSync(staged);
let completed = false;
try {
  const main = `const { app } = require('electron');
const fs = require('node:fs');
const path = require('node:path');
const work = process.env.MIX_ASAR_QA;
app.setPath('userData', path.join(work, 'electron-data'));
app.disableHardwareAcceleration();
app.whenReady().then(async () => {
  if (app.getVersion() === '999.0.1') {
    fs.writeFileSync(path.join(work, 'reopened.json'), JSON.stringify({ version: app.getVersion(), pid: process.pid }));
    app.exit(0); return;
  }
  const updater = await import(${JSON.stringify(pathToFileURL(path.join(root, 'launcher-desktop/electron/launcher-update.js')).href)});
  const { createUpdateSession } = await import(${JSON.stringify(pathToFileURL(path.join(root, 'launcher-desktop/electron/update-session.js')).href)});
  const session = createUpdateSession({ check: async () => {}, pending: () => updater.pending(work),
    canRestart: () => true, busy: () => false, countdownMs: 200,
    notify: event => fs.appendFileSync(path.join(work, 'events.jsonl'), JSON.stringify(event) + '\\n'),
    restart: async () => {
      const result = await updater.applyOnQuit({ workDir: work, targetDir: path.join(work, 'resources'),
        exe: process.execPath, args: [path.join(work, 'resources/app.asar')], relaunch: true });
      fs.writeFileSync(path.join(work, 'handoff.json'), JSON.stringify(result));
      if (result.ok) setTimeout(() => app.exit(0), 50);
      return result;
    } });
  session.ready();
}).catch(error => { console.error(error.stack); app.exit(1); });`;
  for (const version of ['999.0.0', '999.0.1']) {
    const source = path.join(work, version);
    fs.mkdirSync(source);
    fs.writeFileSync(path.join(source, 'package.json'), JSON.stringify({ name: 'mix-updater-fixture', version, main: 'main.cjs' }));
    fs.writeFileSync(path.join(source, 'main.cjs'), main);
    await asar.createPackage(source, version === '999.0.0' ? path.join(resources, 'app.asar') : path.join(staged, 'app.asar.download'));
  }
  const bytes = fs.readFileSync(path.join(staged, 'app.asar.download'));
  const sha256 = crypto.createHash('sha256').update(bytes).digest('hex');
  fs.writeFileSync(path.join(work, 'pending.json'), JSON.stringify({ kind: 'asar', version: '999.0.1', dir: staged,
    files: [{ path: 'app.asar', staged: 'app.asar.download', sha256 }] }));
  const env = { ...process.env, MIX_ASAR_QA: work };
  delete env.ELECTRON_RUN_AS_NODE;
  delete env.NODE_OPTIONS;
  const first = spawnSync(electron, [path.join(resources, 'app.asar')], { env, cwd: work, encoding: 'utf8', timeout: 25000 });
  assert.equal(first.status, 0, first.error?.message || first.stderr || first.stdout);
  const deadline = Date.now() + 20000;
  while (Date.now() < deadline && !fs.existsSync(path.join(work, 'reopened.json'))) await new Promise(resolve => setTimeout(resolve, 100));
  assert.ok(fs.existsSync(path.join(work, 'reopened.json')), fs.existsSync(path.join(work, 'apply-launcher.log'))
    ? fs.readFileSync(path.join(work, 'apply-launcher.log'), 'utf8') : 'No ASAR helper log');
  const reopened = JSON.parse(fs.readFileSync(path.join(work, 'reopened.json')));
  assert.equal(reopened.version, '999.0.1');
  assert.equal(lastAttempt(work).phase, 'installed');
  assert.equal(pending(work), null);
  assert.equal(crypto.createHash('sha256').update(fs.readFileSync(path.join(resources, 'app.asar'))).digest('hex'), sha256);
  const events = fs.readFileSync(path.join(work, 'events.jsonl'), 'utf8').trim().split('\n').map(line => JSON.parse(line));
  assert.equal(events.filter(event => event.phase === 'launcher-countdown').length, 1);
  const output = path.join(root, 'build/qa/updates');
  fs.mkdirSync(output, { recursive: true });
  fs.writeFileSync(path.join(output, 'electron-asar-handoff.json'), JSON.stringify({ passed: true,
    automaticRestartWithoutClick: true, realElectronAsarLoad: true, helperSurvivedParentExit: true,
    replacementVerified: true, reopenedVersion: reopened.version, productInstallationTouched: false }, null, 2));
  completed = true;
  console.log('ELECTRON ASAR HANDOFF OK: automatic countdown, actual ASAR load, helper after exit, verified swap and automatic reopen.');
} finally {
  if (completed) await fs.promises.rm(work, { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
  else console.error(`Failed fixture evidence retained at ${work}`);
}
