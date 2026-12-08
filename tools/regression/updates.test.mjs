import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import vm from 'node:vm';
import http from 'node:http';
import { spawn, spawnSync } from 'node:child_process';
import * as downloads from '../../launcher-desktop/electron/downloads.js';
import * as safeFiles from '../../launcher-desktop/electron/safe-files.js';
import * as updater from '../../launcher-desktop/electron/update.js';
import * as installerUpdate from '../../launcher-desktop/electron/installer-update.js';
import * as launcherUpdate from '../../launcher-desktop/electron/launcher-update.js';
import { launcherDelivery, runtimeIdentity } from '../../launcher-desktop/electron/update-policy.js';
import { DEFAULT_UPDATE_URL, releaseUpdateSource } from '../../launcher-desktop/electron/update-source.js';
import { signManifest, keyId } from '../lib/update-signing.mjs';

async function fixture(t, fail) {
  const root = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(root, { recursive: true });
  const dir = fs.mkdtempSync(path.join(root, 'mix-update-rollback-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  fs.writeFileSync(path.join(dir, 'MixClient.jar'), 'previous-client');
  fs.writeFileSync(path.join(dir, 'version.json'), JSON.stringify({ version: '1.0.0' }));
  const context = vm.createContext({ Buffer, URL, Date, fetch: async () => new Response('new-client') });
  const file = new URL('../../launcher-desktop/electron/update.js', import.meta.url);
  const module = new vm.SourceTextModule(fs.readFileSync(file, 'utf8'), { context });
  await module.link(async specifier => {
    const exports = specifier === './safe-files.js' ? safeFiles : specifier === './downloads.js' ? { ...downloads, downloadFile: async (_url, target) => {
      fs.mkdirSync(path.dirname(target), { recursive: true });
      fs.writeFileSync(target, 'new-client');
      return true;
    } } : specifier === 'node:fs' ? { default: { ...fs, renameSync(from, to) {
      if (fail(from, to)) throw new Error('fixture rename failure');
      fs.renameSync(from, to);
    } } } : await import(specifier);
    return new vm.SyntheticModule(Object.keys(exports), function () {
      for (const [name, value] of Object.entries(exports)) this.setExport(name, value);
    }, { context });
  });
  await module.evaluate();
  return { dir, api: module.namespace, update: { version: '2.0.0', files: [{ path: 'MixClient.jar',
    url: 'https://fixture.invalid/client.jar', sha256: crypto.createHash('sha256').update('new-client').digest('hex') }] } };
}

test('a failed replacement restores the current jar even after its backup rename succeeded', async t => {
  const f = await fixture(t, (from, to) => path.basename(from) === 'MixClient.jar'
    && path.basename(path.dirname(from)) === '.update' && path.dirname(to) === path.dirname(path.dirname(from)));
  await assert.rejects(f.api.apply(f.update, f.dir), /Could not replace/);
  assert.equal(fs.readFileSync(path.join(f.dir, 'MixClient.jar'), 'utf8'), 'previous-client');
  assert.equal(JSON.parse(fs.readFileSync(path.join(f.dir, 'version.json'))).version, '1.0.0');
  assert.equal(fs.existsSync(path.join(f.dir, '.update')), false);
});

test('failure to commit version metadata rolls back every game file too', async t => {
  const f = await fixture(t, (from, to) => path.basename(from) === 'version.json'
    && path.basename(path.dirname(from)) === '.update' && path.dirname(to) === path.dirname(path.dirname(from)));
  await assert.rejects(f.api.apply(f.update, f.dir), /Could not replace/);
  assert.equal(fs.readFileSync(path.join(f.dir, 'MixClient.jar'), 'utf8'), 'previous-client');
  assert.equal(JSON.parse(fs.readFileSync(path.join(f.dir, 'version.json'))).version, '1.0.0');
});

test('an unsuccessful rollback retains its backups instead of deleting the last working jar', async t => {
  const f = await fixture(t, (from, to) => path.basename(from) === 'MixClient.jar'
    && (path.basename(path.dirname(from)) === '.update' || path.basename(path.dirname(from)) === 'backup')
    && path.basename(to) === 'MixClient.jar');
  await assert.rejects(f.api.apply(f.update, f.dir), /Recovery files retained/);
  assert.equal(fs.readFileSync(path.join(f.dir, '.update', 'backup', 'MixClient.jar'), 'utf8'), 'previous-client');
  await assert.rejects(f.api.apply(f.update, f.dir), /unfinished update/);
  assert.equal(fs.readFileSync(path.join(f.dir, '.update', 'backup', 'MixClient.jar'), 'utf8'), 'previous-client');
});

function workDir(t) {
  const root = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(root, { recursive: true });
  const dir = fs.mkdtempSync(path.join(root, 'mix-update-v2-'));
  t.after(async () => {
    // The detached cmd host may be releasing its cwd just after the final ledger.
    await fs.promises.rm(dir, { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
  });
  return dir;
}

const digest = bytes => crypto.createHash('sha256').update(bytes).digest('hex');
const pair = crypto.generateKeyPairSync('ed25519');
const trusted = { keyId: keyId(pair.publicKey), publicKey: pair.publicKey };
const signed = body => signManifest(body, pair.privateKey);
const body = sequence => ({ version: '2.0.0', sequence, files: [] });

async function feed(t) {
  let status = 200;
  let content = Buffer.from(JSON.stringify(signed(body(100))));
  const server = http.createServer((_request, response) => {
    response.writeHead(status, { 'content-type': 'application/json', 'content-length': content.length });
    response.end(content);
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(() => { server.closeAllConnections(); server.close(); });
  return { url: `http://127.0.0.1:${server.address().port}/update.json`, set(value, code = 200) {
    content = Buffer.isBuffer(value) ? value : Buffer.from(JSON.stringify(value)); status = code;
  } };
}

test('release builds always include the default feed unless updates are explicitly disabled', () => {
  assert.equal(releaseUpdateSource().updateUrl, DEFAULT_UPDATE_URL);
  assert.equal(releaseUpdateSource({ url: '  ' }).updateUrl, DEFAULT_UPDATE_URL);
  assert.deepEqual(releaseUpdateSource({ disabled: true }), { updateUrl: '', disabled: true });
  assert.throws(() => releaseUpdateSource({ url: 'http://example.com/list.json' }), /HTTPS/);
  assert.throws(() => releaseUpdateSource({ url: 'https://secret:password@example.com/list.json' }), /HTTPS/);
});

test('signed feed cache refuses lower sequences and conflicting same-sequence payloads', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const options = { trusted, cacheDir: dir, now: 1000 };
  assert.equal((await updater.check(f.url, options)).sequence, 100);
  f.set(signed(body(99)));
  await assert.rejects(updater.check(f.url, options), /older than/);
  f.set(signed({ ...body(100), changelog: 'Conflicting release' }));
  await assert.rejects(updater.check(f.url, options), /conflicts/);
  f.set(signed(body(101)));
  assert.equal((await updater.check(f.url, options)).sequence, 101);
});

test('offline fallback re-verifies the saved signature and expires without masking bad online signatures', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const options = { trusted, cacheDir: dir, now: 1000, allowCached: true, attempts: 1 };
  await updater.check(f.url, options);
  f.set({}, 503);
  assert.equal((await updater.check(f.url, { ...options, now: 2000 })).fromCache, true);
  await assert.rejects(updater.check(f.url, { ...options, now: 1000 + 25 * 60 * 60 * 1000 }), /503/);
  f.set({ ...signed(body(101)), signature: '00'.repeat(64) });
  await assert.rejects(updater.check(f.url, options), /signature/);
  f.set({}, 503);
  const cached = path.join(dir, fs.readdirSync(dir)[0]);
  const root = JSON.parse(fs.readFileSync(cached));
  root.envelope.payload += ' ';
  fs.writeFileSync(cached, JSON.stringify(root));
  await assert.rejects(updater.check(f.url, options), /503/);
});

test('the legacy generatedAt field establishes a cache high-water mark', async t => {
  const f = await feed(t);
  const options = { trusted, cacheDir: workDir(t) };
  f.set(signed({ version: '1.0.0', generatedAt: 100, files: [] }));
  assert.equal((await updater.check(f.url, options)).sequence, 100);
  f.set(signed({ version: '1.0.0', generatedAt: 99, files: [] }));
  await assert.rejects(updater.check(f.url, options), /older/);
});

test('semver comparison prevents stable-to-prerelease and build-metadata downgrade loops', () => {
  for (const [local, remote, expected] of [
    ['2.0.0', '2.0.1', true], ['2.0.10', '2.0.9', false], ['2.0.0', '2.0.0-beta.1', false],
    ['2.0.0-beta.1', '2.0.0', true], ['2.0.0-beta.2', '2.0.0-beta.10', true],
    ['2.0.0+local', '2.0.0+remote', false], ['2.0', '2.0.0', false]
  ]) assert.equal(updater.isNewer(local, remote), expected, `${local} -> ${remote}`);
});

test('manifest validation rejects version paths, duplicate files, malformed installers and runtime identities', () => {
  const file = { path: 'MixClient.jar', url: 'https://example.com/client.jar', sha256: 'a'.repeat(64), size: 1 };
  for (const invalid of [
    { ...body(1), version: '../../other' },
    { ...body(1), files: [{ ...file, path: 'a/../outside.jar' }] },
    { ...body(1), files: [{ ...file, path: 'folder\\outside.jar' }] },
    { ...body(1), files: [file, { ...file, path: 'mixclient.jar' }] },
    { ...body(1), launcher: { version: '2.0.0', files: [], installer: { url: 'https://example.com/update.exe', sha256: 'a'.repeat(64), size: -1 } } },
    { ...body(1), launcher: { version: '2.0.0', files: [{ ...file, path: 'app.asar' }], runtime: { electron: '../runtime' } } }
  ]) assert.throws(() => updater.parseManifest(signed(invalid), trusted));
});

test('installer delivery respects runtime compatibility and never silently installs a portable folder', () => {
  const launcher = { files: [{ path: 'app.asar' }], installer: {}, mode: 'installer', runtime: { electron: '33.0.0' } };
  const installed = { packaged: true, platform: 'win32', runtime: { electron: '33.0.0' } };
  assert.equal(launcherDelivery(launcher, installed).kind, 'installer');
  assert.equal(launcherDelivery(launcher, { ...installed, portable: true }).kind, 'asar');
  assert.equal(launcherDelivery(launcher, { ...installed, portable: true, runtime: {} }).kind, 'manual');
  assert.equal(launcherDelivery({ ...launcher, installer: null }, { ...installed, runtime: {} }).kind, 'manual');
  assert.equal(launcherDelivery(launcher, { ...installed, packaged: false }).kind, 'none');
});

test('Linux delivery falls back to a manual package update when the install folder is read-only', () => {
  const launcher = { files: [{ path: 'app.asar' }] };
  const readOnly = launcherDelivery(launcher, { packaged: true, platform: 'linux', canReplace: false });
  assert.equal(readOnly.kind, 'manual');
  assert.match(readOnly.message, /Linux package/);
  assert.equal(launcherDelivery(launcher, { packaged: true, platform: 'linux', canReplace: true }).kind, 'asar');
  assert.equal(launcherDelivery({ ...launcher, runtime: { electron: '2.0.0' } },
    { packaged: true, platform: 'linux', canReplace: false, runtime: { electron: '1.0.0' } }).kind, 'manual');
  const windows = launcherDelivery({ ...launcher, installer: null },
    { packaged: true, platform: 'win32', canReplace: false });
  assert.equal(windows.kind, 'manual');
  assert.doesNotMatch(windows.message, /Linux/);
});

test('failed ASAR staging preserves the previously verified pending build', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const bytes = Buffer.from('verified-asar');
  f.set(bytes);
  const files = [{ path: 'app.asar', url: f.url, size: bytes.length, sha256: digest(bytes) }];
  const first = await launcherUpdate.stage({ version: '2.0.0', files, workDir: dir });
  f.set({}, 404);
  await assert.rejects(launcherUpdate.stage({ version: '2.0.1', files: [{ ...files[0], sha256: 'b'.repeat(64) }], workDir: dir }));
  assert.equal(launcherUpdate.pending(dir).version, first.version);
  assert.equal(fs.readFileSync(path.join(first.dir, 'app.asar.download')).toString(), bytes.toString());
});

test('installer staging rejects corrupted bytes and revalidates a tampered download before handoff', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const bytes = Buffer.from('not-executed-fixture');
  f.set(bytes);
  const installer = { url: f.url, sha256: digest(bytes), size: bytes.length };
  const staged = await installerUpdate.stage({ version: '2.0.0', installer, workDir: dir });
  assert.equal(installerUpdate.pending(dir).version, '2.0.0');
  fs.writeFileSync(staged.file, 'x'.repeat(bytes.length));
  const rejected = await installerUpdate.applyOnQuit({ workDir: dir, exe: process.execPath });
  assert.equal(rejected.ok, false);
  assert.match(rejected.message, /changed|Windows/);
  const invalid = { ...installer, sha256: 'b'.repeat(64) };
  await assert.rejects(installerUpdate.stage({ version: '2.0.1', installer: invalid, workDir: dir }), /Checksum/);
  assert.equal(installerUpdate.pending(dir).version, '2.0.0');
});

test('a receipt-less old launcher uses measured runtime identity instead of an unnecessary installer', t => {
  const dir = workDir(t);
  fs.mkdirSync(path.join(dir, 'dist'));
  fs.mkdirSync(path.join(dir, 'jre', 'bin'), { recursive: true });
  fs.writeFileSync(path.join(dir, 'dist', 'MixClient-Launcher.jar'), 'fixture-bridge');
  fs.writeFileSync(path.join(dir, 'jre', 'bin', 'java.exe'), 'fixture-java-not-executable');
  const expected = { electron: '33.4.11', bridgeSha256: digest('fixture-bridge'),
    jreSha256: digest(JSON.stringify([{ path: 'bin/java.exe', sha256: digest('fixture-java-not-executable') }])) };
  assert.deepEqual(runtimeIdentity(dir, '33.4.11'), expected);
  const release = { version: '2.0.0', files: [{ path: 'app.asar' }], installer: { url: 'https://fixture.invalid/setup.exe' }, runtime: expected };
  assert.equal(launcherDelivery(release, { packaged: true, platform: 'win32', runtime: runtimeIdentity(dir, '33.4.11') }).kind, 'asar');
  assert.equal(launcherDelivery(release, { packaged: true, platform: 'win32', runtime: { ...expected, bridgeSha256: 'a'.repeat(64) } }).kind, 'installer');
});

test('a failed ASAR package is not automatically retried across launcher sessions', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const bytes = Buffer.from('verified-asar-attempt');
  f.set(bytes);
  const staged = await launcherUpdate.stage({ version: '2.0.0', workDir: dir,
    files: [{ path: 'app.asar', url: f.url, sha256: digest(bytes), size: bytes.length }] });
  fs.writeFileSync(path.join(dir, 'launcher-attempt.json'), JSON.stringify({ version: staged.version, phase: 'failed', message: 'Fixture lock',
    key: JSON.stringify([staged.version, staged.files.map(file => [file.path, file.sha256])]) }));
  assert.equal(launcherUpdate.attempted(dir), true);
  const result = await launcherUpdate.applyOnQuit({ workDir: dir, targetDir: dir, exe: process.execPath });
  assert.equal(result.ok, false);
  assert.match(result.message, /already attempted/);
  assert.equal(launcherUpdate.pending(dir).version, '2.0.0');
});

test('ASAR helper waits for exit, rejects duplicate helpers and records its verified replacement', { timeout: 20000 }, async t => {
  const dir = workDir(t);
  const target = path.join(dir, 'resources');
  fs.mkdirSync(target);
  fs.writeFileSync(path.join(target, 'app.asar'), 'old-fixture');
  const f = await feed(t);
  const bytes = Buffer.from('verified-new-fixture');
  f.set(bytes);
  await launcherUpdate.stage({ version: '2.0.0', workDir: dir,
    files: [{ path: 'app.asar', url: f.url, sha256: digest(bytes), size: bytes.length }] });
  const dummy = spawn(process.execPath, ['-e', 'setTimeout(() => {}, 60000)'], { stdio: 'ignore' });
  t.after(() => { try { dummy.kill(); } catch { /* exited */ } });
  assert.equal((await launcherUpdate.applyOnQuit({ workDir: dir, targetDir: target, exe: process.execPath, pid: dummy.pid })).ok, true);
  assert.equal(fs.readFileSync(path.join(target, 'app.asar'), 'utf8'), 'old-fixture');
  assert.equal(launcherUpdate.lastAttempt(dir).phase, 'queued');
  const duplicate = await launcherUpdate.applyOnQuit({ workDir: dir, targetDir: target, exe: process.execPath, retry: true });
  assert.equal(duplicate.ok, false);
  assert.match(duplicate.message, /already running/);
  dummy.kill();
  await waitFor(() => launcherUpdate.lastAttempt(dir), value => value?.phase === 'installed');
  assert.equal(fs.readFileSync(path.join(target, 'app.asar'), 'utf8'), bytes.toString());
  assert.equal(launcherUpdate.pending(dir), null);
});

test('ASAR helper cleans up or rotates a stale app.asar.old leftover instead of failing future updates', { timeout: 20000 }, async t => {
  const dir = workDir(t);
  const target = path.join(dir, 'resources');
  fs.mkdirSync(target);
  fs.writeFileSync(path.join(target, 'app.asar'), 'live-v1');
  fs.writeFileSync(path.join(target, 'app.asar.old'), 'stale-leftover-from-earlier-update');
  const f = await feed(t);
  const bytes = Buffer.from('verified-v2-fixture');
  f.set(bytes);
  await launcherUpdate.stage({ version: '2.0.1', workDir: dir,
    files: [{ path: 'app.asar', url: f.url, sha256: digest(bytes), size: bytes.length }] });
  const dummy = spawn(process.execPath, ['-e', 'setTimeout(() => {}, 60000)'], { stdio: 'ignore' });
  t.after(() => { try { dummy.kill(); } catch { /* exited */ } });
  assert.equal((await launcherUpdate.applyOnQuit({ workDir: dir, targetDir: target, exe: process.execPath, pid: dummy.pid })).ok, true);
  dummy.kill();
  await waitFor(() => launcherUpdate.lastAttempt(dir), value => value?.phase === 'installed');
  assert.equal(fs.readFileSync(path.join(target, 'app.asar'), 'utf8'), bytes.toString());
  assert.equal(fs.existsSync(path.join(target, 'app.asar.old')), false);
});

test('NSIS arguments preserve shortcuts and keep the unquoted target directory last', () => {
  const installDir = path.resolve('fixture install with spaces');
  const args = installerUpdate.installerArguments(installDir, true);
  assert.ok(args.includes('--updated'));
  assert.ok(args.includes('--force-run'));
  assert.ok(args.includes('--keep-shortcuts'));
  assert.equal(args.at(-1), `/D=${installDir}`);
  assert.throws(() => installerUpdate.installerArguments('relative'));
});

test('same-version installer repair is not confirmed until its expected bundled runtime is present', async t => {
  const dir = workDir(t);
  const f = await feed(t);
  const bytes = Buffer.from('not-executed-runtime-fixture');
  f.set(bytes);
  const runtime = { electron: '33.4.11', bridgeSha256: 'a'.repeat(64) };
  await installerUpdate.stage({ version: '2.0.0', runtime,
    installer: { url: f.url, sha256: digest(bytes), size: bytes.length }, workDir: dir });
  installerUpdate.confirmInstalled(dir, '2.0.0', { electron: '33.4.11' });
  assert.ok(installerUpdate.pending(dir), 'same app version with old bridge must retain the pending repair');
  installerUpdate.confirmInstalled(dir, '2.0.0', runtime);
  assert.equal(installerUpdate.pending(dir), null);
});

async function waitFor(read, predicate, timeout = 15000) {
  const deadline = Date.now() + timeout;
  while (Date.now() < deadline) {
    const value = read();
    if (predicate(value)) return value;
    await new Promise(resolve => setTimeout(resolve, 80));
  }
  throw new Error('Timed out waiting for the isolated updater fixture.');
}

for (const exitCode of [0, 7]) test(`PowerShell handoff waits for app exit and records fake installer exit ${exitCode}`, { skip: process.platform !== 'win32', timeout: 45000 }, async t => {
  const dir = workDir(t);
  const source = path.join(dir, 'FakeInstaller.cs');
  const exe = path.join(dir, 'FakeInstaller.exe');
  fs.writeFileSync(source, `using System; using System.IO; using System.Reflection; class Program { static int Main(string[] args) { File.WriteAllText(Assembly.GetExecutingAssembly().Location + ".ran", Environment.CommandLine); return ${exitCode}; } }`);
  const compiler = path.join(process.env.SystemRoot, 'Microsoft.NET/Framework64/v4.0.30319/csc.exe');
  const compiled = spawnSync(compiler, ['/nologo', '/target:exe', `/out:${exe}`, source], { encoding: 'utf8', timeout: 15000 });
  assert.equal(compiled.status, 0, compiled.stderr || compiled.stdout || compiled.error?.message);
  const f = await feed(t);
  const bytes = fs.readFileSync(exe);
  f.set(bytes);
  const staged = await installerUpdate.stage({ version: '2.0.0', installer: { url: f.url, sha256: digest(bytes), size: bytes.length }, workDir: dir });
  const dummy = spawn(process.execPath, ['-e', 'setTimeout(() => {}, 60000)'], { stdio: 'ignore' });
  t.after(() => { try { dummy.kill(); } catch { /* ended */ } });
  const result = await installerUpdate.applyOnQuit({ workDir: dir, exe: process.execPath, pid: dummy.pid });
  assert.equal(result.ok, true, result.message + '\n' + (fs.existsSync(installerUpdate.logPath(dir)) ? fs.readFileSync(installerUpdate.logPath(dir), 'utf8') : 'No helper log'));
  assert.equal(fs.existsSync(staged.file + '.ran'), false, 'installer must not run before the launcher exits');
  const duplicate = await installerUpdate.applyOnQuit({ workDir: dir, exe: process.execPath, retry: true });
  assert.equal(duplicate.ok, false, 'even an explicit retry must not overlap a running helper');
  assert.match(duplicate.message, /already running/);
  dummy.kill();
  const attempt = await waitFor(() => installerUpdate.lastAttempt(dir), value => value?.phase === (exitCode === 0 ? 'installed' : 'failed'));
  assert.equal(attempt.version, '2.0.0');
  const command = fs.readFileSync(staged.file + '.ran', 'utf8');
  assert.ok(command.includes('--updated'));
  assert.ok(command.includes('--keep-shortcuts'));
  assert.equal(installerUpdate.attempted(dir), true);
  assert.equal((await installerUpdate.applyOnQuit({ workDir: dir, exe: process.execPath })).ok, false, 'failed or unconfirmed update must not loop');
  if (exitCode === 0) {
    installerUpdate.confirmInstalled(dir, '2.0.0');
    assert.equal(installerUpdate.pending(dir), null);
    assert.equal(installerUpdate.lastAttempt(dir).phase, 'confirmed');
  } else assert.match(attempt.message, /code 7/);
});

test('parseManifest validates app.asar lexically without touching fs.lstatSync (Electron ASAR hook safe)', () => {
  const { privateKey, publicKey } = crypto.generateKeyPairSync('ed25519');
  const trusted = { keyId: keyId(publicKey), publicKey };
  const originalLstat = fs.lstatSync;
  fs.lstatSync = (target, ...args) => {
    if (String(target).includes('.asar')) {
      throw new Error(`Invalid package ${target}`);
    }
    return originalLstat(target, ...args);
  };
  try {
    const manifest = updater.parseManifest(signManifest({
      version: '1.8.12',
      sequence: 100,
      files: [{ path: 'MixClient.jar', url: 'https://example.com/MixClient.jar', sha256: 'a'.repeat(64), size: 10 }],
      launcher: {
        version: '1.9.19',
        files: [
          { path: 'app.asar', url: 'https://example.com/app.asar', sha256: 'b'.repeat(64), size: 10 },
          { path: 'app.asar.unpacked/helper.node', url: 'https://example.com/helper.node', sha256: 'c'.repeat(64), size: 10 }
        ]
      }
    }, privateKey, publicKey), trusted);
    assert.equal(manifest.launcher.files[0].path, 'app.asar');
    assert.equal(manifest.launcher.files[1].path, 'app.asar.unpacked/helper.node');
    assert.throws(() => updater.parseManifest(signManifest({
      version: '1.8.12',
      sequence: 101,
      files: [{ path: '../escape.jar', url: 'https://example.com/e.jar', sha256: 'a'.repeat(64), size: 10 }]
    }, privateKey, publicKey), trusted), /Invalid update path/);
  } finally {
    fs.lstatSync = originalLstat;
  }
});
