/* Verifies a packaged release's baked source without contacting that source. */
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { spawn } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { connectPage } from '../regression/cdp.mjs';
import { DEFAULT_UPDATE_URL } from '../../launcher-desktop/electron/update-source.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const output = path.join(root, 'build/qa/updates');
const folder = path.resolve(process.argv[2] || path.join(fs.readFileSync(path.join(output, 'package-path.txt'), 'utf8').trim(), 'win-unpacked'));
const asar = path.join(folder, 'resources/app.asar');
const expected = JSON.parse(fs.readFileSync(path.join(root, 'launcher-desktop/package.json'), 'utf8')).version;
const runtime = JSON.parse(fs.readFileSync(path.join(folder, 'resources/update-runtime.json'), 'utf8'));
const before = crypto.createHash('sha256').update(fs.readFileSync(asar)).digest('hex');
const temp = path.join(os.tmpdir(), 'opencode');
fs.mkdirSync(temp, { recursive: true });
const work = fs.mkdtempSync(path.join(temp, 'mix-package-source-'));
const userData = path.join(work, 'userdata');
fs.mkdirSync(userData);
fs.writeFileSync(path.join(userData, 'launcher.json'), JSON.stringify({ autoUpdate: false, autoUpdateLauncher: false }));
const socket = net.createServer();
await new Promise(resolve => socket.listen(0, '127.0.0.1', resolve));
const port = socket.address().port;
await new Promise(resolve => socket.close(resolve));
const env = { ...process.env, APPDATA: path.join(work, 'appdata'), MIXCLIENT_DATA_HOME: path.join(work, 'game-data'),
  MIXCLIENT_UPDATE_URL: 'http://127.0.0.1:1/ignored-runtime-override.json' };
for (const key of ['ELECTRON_RUN_AS_NODE', 'NODE_OPTIONS', 'VITE_DEV_SERVER_URL', 'MIXCLIENT_DIST']) delete env[key];
const app = spawn(path.join(folder, 'MixClient.exe'), [`--user-data-dir=${userData}`, `--remote-debugging-port=${port}`, '--remote-debugging-address=127.0.0.1'], { env, windowsHide: true, stdio: 'ignore' });
let page;
let exited = false;
const exit = new Promise(resolve => { app.once('close', () => { exited = true; resolve(); }); });
try {
  page = await connectPage(port);
  const state = await page.evaluate('window.mixclient.state()');
  assert.equal(state.packaged, true);
  assert.equal(state.version, expected);
  assert.equal(state.updateUrl, DEFAULT_UPDATE_URL);
  assert.equal(state.updateConfigured, true);
  assert.equal(state.pendingLauncher, null);
  assert.equal(state.state.autoUpdate, false);
  assert.match(runtime.bridgeSha256, /^[0-9a-f]{64}$/);
  assert.match(runtime.jreSha256, /^[0-9a-f]{64}$/);
  assert.equal(page.errors.length, 0);
  await page.evaluate('window.mixclient.window("close"); true');
  const deadline = Date.now() + 10000;
  while (!exited && Date.now() < deadline) await new Promise(resolve => setTimeout(resolve, 50));
  assert.equal(exited, true, 'packaged app must close normally');
  assert.equal(crypto.createHash('sha256').update(fs.readFileSync(asar)).digest('hex'), before);
  fs.writeFileSync(path.join(output, 'packaged-source.json'), JSON.stringify({ passed: true, version: state.version,
    updateUrl: state.updateUrl, runtime, ignoredRuntimeEnvironmentOverride: true, realInstallerExecuted: false,
    originalAsarUnchanged: true, rendererErrors: page.errors }, null, 2));
  console.log('PACKAGED UPDATE SOURCE OK: version, baked default feed, runtime receipt, isolated IPC, environment override ignored, original ASAR unchanged.');
} finally {
  page?.close();
  if (!exited) app.kill();
  await exit;
  await fs.promises.rm(work, { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
}
