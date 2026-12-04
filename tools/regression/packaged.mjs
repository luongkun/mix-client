import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import net from 'node:net';
import os from 'node:os';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';
import { connectPage } from './cdp.mjs';
import { mavenPath } from '../../launcher-desktop/electron/minecraft.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const receipt = JSON.parse(fs.readFileSync(path.join(root, 'build/portable/latest.json'), 'utf8'));
const source = path.resolve(process.argv[2] ?? receipt.directory);
const parent = path.join(os.tmpdir(), 'opencode');
fs.mkdirSync(parent, { recursive: true });
const work = fs.mkdtempSync(path.join(parent, 'mix-packaged-'));
const appDir = path.join(work, 'app');
const output = path.join(root, 'build/qa/packaged', new Date().toISOString().replace(/[:.]/g, '-'));
fs.mkdirSync(output, { recursive: true });
assert.ok(fs.existsSync(path.join(source, 'portable.json')), 'Build pack:portable first.');
fs.cpSync(source, appDir, { recursive: true, filter: file => file !== path.join(source, 'data') });
const data = path.join(appDir, 'data');
const userData = path.join(data, 'launcher');
const gameDir = path.join(data, '.mixclient/game');
fs.mkdirSync(userData, { recursive: true });
fs.mkdirSync(path.join(gameDir, 'mixclient/cache'), { recursive: true });
fs.writeFileSync(path.join(gameDir, 'mixclient/cache/first.tmp'), 'QA fixture: onboarding completed.');
fs.writeFileSync(path.join(gameDir, 'options.txt'), 'guiScale:2\n');
fs.writeFileSync(path.join(userData, 'launcher.json'), JSON.stringify({ autoUpdate: false, autoUpdateLauncher: false,
  closeOnLaunch: true, loader: 'forge', profiles: [{ name: 'Default' }], activeProfile: 'Default' }));

// Copy only the 1.8.9 metadata, libraries and objects referenced by its index.
const originalMc = path.join(process.env.APPDATA || os.homedir(), '.minecraft');
const targetMc = path.join(data, '.minecraft');
let copied = 0;
function copy(relative) {
  const file = path.join(originalMc, relative);
  if (!fs.existsSync(file)) return;
  const target = path.join(targetMc, relative);
  fs.mkdirSync(path.dirname(target), { recursive: true });
  fs.copyFileSync(file, target);
  copied++;
}
const meta = JSON.parse(fs.readFileSync(path.join(originalMc, 'versions/1.8.9/1.8.9.json'), 'utf8'));
copy('versions/1.8.9/1.8.9.json');
copy('versions/1.8.9/1.8.9.jar');
for (const library of meta.libraries ?? []) {
  copy(path.join('libraries', mavenPath(library.name)));
  for (const artifact of Object.values(library.downloads?.classifiers ?? {})) {
    if (artifact.path) copy(path.join('libraries', artifact.path));
  }
}
copy(`assets/indexes/${meta.assetIndex.id}.json`);
const index = JSON.parse(fs.readFileSync(path.join(originalMc, 'assets/indexes', meta.assetIndex.id + '.json'), 'utf8'));
for (const { hash } of Object.values(index.objects)) {
  assert.match(hash, /^[a-f0-9]{40}$/i);
  copy(`assets/objects/${hash.slice(0, 2)}/${hash}`);
}
const originalAsar = crypto.createHash('sha256').update(fs.readFileSync(path.join(appDir, 'resources/app.asar'))).digest('hex');
const checks = [];
let app;
let cdp;
let feed;
function check(name, condition) { assert.ok(condition, name); checks.push(name); console.log('  ok ' + name); }
async function port() {
  const socket = net.createServer();
  await new Promise(resolve => socket.listen(0, '127.0.0.1', resolve));
  const value = socket.address().port;
  await new Promise(resolve => socket.close(resolve));
  return value;
}
async function start() {
  const debugPort = await port();
  const env = { ...process.env, JAVA_HOME: 'C:\\not-used-by-portable-fixture',
    JAVA_TOOL_OPTIONS: '-Dmixclient.uicapture=true -Dmixclient.uicapture.mainmenu=true' };
  for (const key of ['ELECTRON_RUN_AS_NODE', 'NODE_OPTIONS', 'VITE_DEV_SERVER_URL', 'MIXCLIENT_DATA_HOME', 'MIXCLIENT_DIST', '_JAVA_OPTIONS']) delete env[key];
  app = spawn(path.join(appDir, 'MixClient.exe'), [`--remote-debugging-port=${debugPort}`, '--remote-debugging-address=127.0.0.1'], { env, windowsHide: true });
  fs.writeFileSync(path.join(output, 'session.json'), JSON.stringify({ work, appDir, pid: app.pid, port: debugPort }, null, 2));
  app.stdout.on('data', chunk => fs.appendFileSync(path.join(output, 'app.stdout.log'), chunk));
  app.stderr.on('data', chunk => fs.appendFileSync(path.join(output, 'app.stderr.log'), chunk));
  cdp = await connectPage(debugPort);
  return cdp;
}
const invoke = (method, ...args) => cdp.evaluate(`window.mixclient.${method}(...${JSON.stringify(args)})`);
async function close() {
  if (!app || app.exitCode !== null) return;
  await cdp.evaluate('setTimeout(() => window.mixclient.window("close"), 50); true');
  const deadline = Date.now() + 10000;
  while (Date.now() < deadline && alive(app.pid)) await delay(100);
  assert.ok(!alive(app.pid), 'Packaged app did not close.');
  app.exitCode = 0;
  cdp.close();
}
function alive(pid) {
  try { process.kill(pid, 0); return true; } catch { return false; }
}
async function clickRestore(button) {
  const child = spawn('powershell.exe', ['-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', path.join(root, 'tools/regression/native-dialog.ps1'), '-OwnerPid', String(app.pid), '-AppExecutable', path.join(appDir, 'MixClient.exe'), '-Button', button], { windowsHide: true });
  let text = '';
  child.stdout.on('data', chunk => { text += chunk; });
  child.stderr.on('data', chunk => { text += chunk; });
  const code = await new Promise(resolve => child.once('close', resolve));
  if (code !== 0) throw new Error(text);
}
try {
  console.log(`Packaged QA: ${source}\nIsolated copy: ${appDir}\nCopied ${copied} managed cache files.`);
  await start();
  let info = await invoke('state');
  check('packaged preload and portable storage are active', info.packaged && info.portable?.root === data);
  check('bundled Java is selected without JAVA_HOME', info.bundledJava && info.java.startsWith(appDir));
  await invoke('accounts.addOffline', 'PortableQA');
  const created = await invoke('profiles.change', { operation: 'duplicate', id: info.state.profiles[0].id, name: 'Portable QA', instance: 'shared' });
  await invoke('save', { activeProfile: 'Portable QA' });
  const profile = created.state.profiles.find(profile => profile.name === 'Portable QA');
  await invoke('profiles.change', { operation: 'edit', id: profile.id, runtime: { ramMb: 3072, width: 1280, height: 720, loader: 'forge' } });
  const snapshot = await invoke('backups.create');
  fs.writeFileSync(path.join(gameDir, 'options.txt'), 'guiScale:3\n');
  let restoring = invoke('backups.restore', snapshot.id);
  restoring.catch(() => {});
  await clickRestore('Cancel');
  check('native Cancel does not replace options', (await restoring).canceled && fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8').includes('guiScale:3'));
  restoring = invoke('backups.restore', snapshot.id);
  restoring.catch(() => {});
  await clickRestore('Restore');
  check('native Restore commits options and saves a recovery point', (await restoring).ok && fs.readFileSync(path.join(gameDir, 'options.txt'), 'utf8').includes('guiScale:2'));
  await cdp.evaluate('window.__qaExit = new Promise(resolve => { const off = window.mixclient.onExit(code => { off(); resolve(code); }); }); true');
  check('actual packaged launch succeeds', (await invoke('launch', { profile: 'Portable QA' })).ok);
  const exit = await cdp.evaluate('window.__qaExit', 180000);
  info = await invoke('state');
  check('Minecraft exits normally and one actual play session is recorded', exit === 0 && info.runtime.history.sessions === 1);
  const log = fs.readFileSync(path.join(data, '.mixclient/logs/latest.log'), 'utf8');
  fs.writeFileSync(path.join(output, 'game.log'), log);
  check('real menu capture completed and per-profile HUD was persisted', log.includes('MIXCLIENT_SMOKE_OK') && fs.existsSync(path.join(gameDir, 'mixclient/profile/Portable QA.json')));
  for (const name of fs.readdirSync(path.join(gameDir, 'screenshots'))) fs.copyFileSync(path.join(gameDir, 'screenshots', name), path.join(output, name));
  const screen = await cdp.call('Page.captureScreenshot', { format: 'png' });
  fs.writeFileSync(path.join(output, 'packaged-home.png'), Buffer.from(screen.data, 'base64'));
  const signedManifest = path.join(work, 'update.json');
  const asar = path.join(appDir, 'resources/app.asar');
  const updateResources = path.join(work, 'update-resources');
  const unpackedSource = path.join(work, 'update-source');
  const restartMarker = path.join(work, 'restarted.json');
  const restartPort = await port();
  // Only this disposable update payload exposes a QA port and a process receipt.
  // Production builds never get these switches or machine-local test paths.
  fs.mkdirSync(updateResources, { recursive: true });
  const repack = spawnSync(process.execPath, ['--input-type=module', '-e', `
    import { createRequire } from 'node:module';
    import fs from 'node:fs';
    import path from 'node:path';
    const require = createRequire(${JSON.stringify(path.join(root, 'launcher-desktop/package.json'))});
    const asar = require('@electron/asar');
    asar.extractAll(${JSON.stringify(asar)}, ${JSON.stringify(unpackedSource)});
    fs.appendFileSync(path.join(${JSON.stringify(unpackedSource)}, 'electron/main.js'), ${JSON.stringify(`\napp.commandLine.appendSwitch('remote-debugging-port', '${restartPort}');\napp.commandLine.appendSwitch('remote-debugging-address', '127.0.0.1');\nfs.writeFileSync(${JSON.stringify(restartMarker)}, JSON.stringify({ pid: process.pid }));\n`)});
    await asar.createPackage(${JSON.stringify(unpackedSource)}, ${JSON.stringify(path.join(updateResources, 'app.asar'))});
  `], { encoding: 'utf8' });
  if (repack.status !== 0) throw new Error(repack.stderr || repack.stdout);
  const updatedHash = crypto.createHash('sha256').update(fs.readFileSync(path.join(updateResources, 'app.asar'))).digest('hex');
  feed = http.createServer((request, response) => {
    const file = request.url === '/update.json' ? signedManifest : request.url === '/launcher/app.asar' ? asar : null;
    if (!file) return response.writeHead(404).end();
    response.writeHead(200, { 'content-length': fs.statSync(file).size });
    fs.createReadStream(file).pipe(response);
  });
  await new Promise(resolve => feed.listen(0, '127.0.0.1', resolve));
  const base = `http://127.0.0.1:${feed.address().port}`;
  const manifest = spawnSync(process.execPath, [path.join(root, 'tools/make-update-manifest.mjs'), '--base', base,
    '--dist', path.join(appDir, 'resources/dist'), '--out', signedManifest, '--version', receipt.clientVersion,
    '--launcher', updateResources, '--launcher-version', '99.0.0', '--changelog', 'Local packaged QA'], { encoding: 'utf8' });
  if (manifest.status !== 0) throw new Error(manifest.stderr || manifest.stdout);
  // The generator includes unpacked files too; serve only paths validated from that manifest.
  const envelope = JSON.parse(fs.readFileSync(signedManifest, 'utf8'));
  const manifestData = JSON.parse(envelope.payload);
  const allowed = new Map((manifestData.launcher?.files ?? []).map(file => [new URL(file.url).pathname, path.join(updateResources, file.path)]));
  feed.removeAllListeners('request');
  feed.on('request', (request, response) => {
    const file = request.url === '/update.json' ? signedManifest : allowed.get(request.url);
    if (!file || !fs.existsSync(file)) return response.writeHead(404).end();
    response.writeHead(200, { 'content-length': fs.statSync(file).size });
    fs.createReadStream(file).pipe(response);
  });
  await invoke('save', { updateUrl: base + '/update.json' });
  const stagedUpdate = await invoke('applyUpdate', { parts: 'launcher' });
  fs.writeFileSync(path.join(output, 'update-result.json'), JSON.stringify(stagedUpdate, null, 2));
  check('signed launcher update stages from the actual packaged app', stagedUpdate.ok);
  check('staging does not overwrite the running app.asar', crypto.createHash('sha256').update(fs.readFileSync(asar)).digest('hex') === originalAsar);
  await new Promise(resolve => feed.close(resolve));
  feed = null;
  const offline = await invoke('checkUpdate');
  check('unavailable feed is reported without losing the installed build', offline.ok === false);
  await invoke('save', { updateUrl: '', autoUpdate: false, autoUpdateLauncher: false });
  await close();
  await start();
  info = await invoke('state');
  check('account, profile/runtime, history and backups survive a packaged restart', info.account?.name === 'PortableQA'
    && info.state.activeProfile === 'Portable QA' && info.state.profiles.find(profile => profile.name === 'Portable QA').runtime.ramMb === 3072
    && info.runtime.history.sessions === 1 && (await invoke('backups.list')).backups.length > 0);
  check('no renderer exceptions were observed after restart', cdp.errors.length === 0);
  const old = app;
  check('Restart & update hands the staged package to the real helper', (await invoke('restartForUpdate')).ok);
  cdp.close();
  const deadline = Date.now() + 30000;
  while (Date.now() < deadline && alive(old.pid)) await delay(100);
  const locks = spawnSync('powershell.exe', ['-NoProfile', '-File', path.join(root, 'tools/regression/file-locks.ps1'), '-Path', asar], { encoding: 'utf8', windowsHide: true });
  fs.writeFileSync(path.join(output, 'update-locks.txt'), locks.stdout + locks.stderr);
  const processes = spawnSync('powershell.exe', ['-NoProfile', '-Command', `Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -eq '${path.join(appDir, 'MixClient.exe').replace(/'/g, "''")}' } | Select-Object ProcessId, ParentProcessId, CommandLine | ConvertTo-Json`], { encoding: 'utf8', windowsHide: true });
  fs.writeFileSync(path.join(output, 'update-processes.json'), processes.stdout);
  while (Date.now() < deadline && !fs.existsSync(restartMarker)) await delay(100);
  assert.ok(fs.existsSync(restartMarker), 'Updated launcher did not start.');
  check('update helper replaces app.asar with the signed payload', !alive(old.pid)
    && crypto.createHash('sha256').update(fs.readFileSync(asar)).digest('hex') === updatedHash);
  app = { pid: JSON.parse(fs.readFileSync(restartMarker, 'utf8')).pid, exitCode: null };
  cdp = await connectPage(restartPort);
  info = await invoke('state');
  check('updated executable relaunches with the same portable account/profile/history', info.packaged && info.portable?.root === data
    && info.account?.name === 'PortableQA' && info.state.activeProfile === 'Portable QA' && info.runtime.history.sessions === 1);
  check('installed update no longer reports a pending package', !info.pendingLauncher && cdp.errors.length === 0);
  await close();
  fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify({ passed: true, source, isolatedCopy: appDir, checks,
    limits: ['Microsoft OAuth requires interactive account sign-in', 'Public multiplayer not exercised'] }, null, 2));
  console.log(`PACKAGED QA OK: ${checks.length} checks · ${output}`);
} catch (error) {
  fs.writeFileSync(path.join(output, 'failure.txt'), error.stack ?? String(error));
  console.error(error.stack ?? error);
  process.exitCode = 1;
} finally {
  cdp?.close();
  feed?.close();
  if (app && app.exitCode === null) spawnSync('taskkill', ['/PID', String(app.pid), '/T', '/F'], { windowsHide: true });
  // A failed update may have relaunched the old executable before a receipt existed.
  const cleanup = `$exe = '${path.join(appDir, 'MixClient.exe').replace(/'/g, "''")}'; Get-CimInstance Win32_Process | Where-Object { $_.ExecutablePath -eq $exe -and $_.CommandLine -notmatch '--type=' } | ForEach-Object { taskkill.exe /PID $_.ProcessId /T /F }`;
  spawnSync('powershell.exe', ['-NoProfile', '-Command', cleanup], { windowsHide: true });
}
