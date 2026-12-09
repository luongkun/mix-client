import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createLaunchCenter } from '../../launcher-desktop/electron/launch-center.js';
import { createRedactor, diagnose } from '../../launcher-desktop/electron/diagnostics.js';
import { createLogTail, readRecentCrashLogs } from '../../launcher-desktop/electron/log-tail.js';
import { bundledJavaHome, inspectJava, resolveJavaExecutable } from '../../launcher-desktop/electron/java-runtime.js';

function work(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-runtime-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

test('play history starts at GAME_STARTED, not preparation or spawn', t => {
  const dir = work(t);
  const file = path.join(dir, 'history.json');
  let time = 1000;
  const center = createLaunchCenter({ file, now: () => time });
  const failed = center.start('launch', { profile: 'Default', loader: 'forge' });
  center.finish(failed, { exitCode: -1, message: 'Network failed' });
  assert.equal(center.snapshot().history.sessions, 0);
  const id = center.start('launch', { profile: 'My Pack', loader: 'forge' });
  time = 2000;
  center.running(id, { account: 'Fixture', accessToken: 'must-not-persist' });
  center.running(id, { account: 'Fixture' });
  time = 62000;
  center.finish(id, { exitCode: 0 });
  const state = center.snapshot();
  assert.equal(state.history.sessions, 1);
  assert.equal(state.history.playtimeMs, 60000);
  assert.equal(state.history.recents[0].profile, 'My Pack');
  assert.equal(fs.readFileSync(file, 'utf8').includes('must-not-persist'), false);
  assert.equal(createLaunchCenter({ file }).snapshot().history.sessions, 1);
});

test('active jobs refuse overlap and cancelled checks never add a play session', t => {
  const center = createLaunchCenter({ file: path.join(work(t), 'history.json') });
  const id = center.start('repair');
  assert.throws(() => center.start('launch'), /already in progress/);
  center.finish(id, { cancelled: true, exitCode: -1 });
  assert.equal(center.snapshot().job.status, 'cancelled');
  assert.equal(center.snapshot().history.sessions, 0);
  assert.equal(center.busy(), false);
});

test('logs are bounded, stale events are ignored, and exported reports redact secrets', t => {
  const center = createLaunchCenter({ file: path.join(work(t), 'history.json') });
  const secret = 'fixture-secret-access-token';
  center.secret(secret);
  const id = center.start('launch');
  for (let i = 0; i < 600; i++) center.log(id, `line ${i} Authorization: Bearer ${secret}`);
  assert.equal(center.snapshot().job.logs.length, 500);
  assert.equal(JSON.stringify(center.exportReport({ accessToken: secret })).includes(secret), false);
  center.finish(id, { exitCode: 1, message: 'Failed' });
  const next = center.start('verify');
  center.log(id, 'stale log');
  center.finish(id, { exitCode: 1 });
  assert.equal(center.snapshot().job.id, next);
  assert.equal(center.snapshot().job.logs.length, 0);
  center.finish(next);
});

test('diagnosis distinguishes mod, memory, Java, native and damaged-file failures', () => {
  for (const [line, kind] of [
    ['java.lang.OutOfMemoryError: Java heap space', 'memory'],
    ['java.lang.UnsupportedClassVersionError: Example', 'java'],
    ['java.util.zip.ZipException: zip END header not found', 'corrupt'],
    ['Mixin apply failed for an incompatible mod', 'mods'],
    ['EXCEPTION_ACCESS_VIOLATION in lwjgl.dll', 'graphics'],
    ['Download returned HTTP 503.', 'network'],
    ['Session expired: Refresh token rejected', 'account']
  ]) assert.equal(diagnose([line], 1).kind, kind);
  assert.equal(diagnose(['[INFO] normal shutdown'], 0), null);
  assert.equal(diagnose([], -805306369).kind, 'unknown');
});

test('redaction covers JSON, CLI, bearer, query and encoded bootstrap tokens without hiding error descriptions', () => {
  const redactor = createRedactor(['known-fixture-token']);
  for (const line of ['{"accessToken":"private-fixture"}', '--accessToken private-fixture',
    'Authorization: Bearer private-fixture', 'https://example.invalid/?code=private-fixture&next=ok',
    '-Dmixclient.gameArgs=private-fixture', 'known-fixture-token']) {
    const output = redactor.redact(line);
    assert.equal(output.includes('private-fixture') || output.includes('known-fixture-token'), false);
    assert.match(output, /redacted/);
  }
  assert.equal(redactor.redact('Refresh token rejected. Sign in again.'), 'Refresh token rejected. Sign in again.');
  const filtered = redactor.redact('accessToken=known-fixture-token');
  assert.equal(filtered, 'accessToken=[redacted]');
  assert.equal(redactor.redact(filtered), filtered);
});

test('verification reports retain honest missing/unverified counts without recording a game', t => {
  const center = createLaunchCenter({ file: path.join(work(t), 'history.json') });
  const id = center.start('verify');
  center.finish(id, { message: 'Missing library files need attention', report: {
    checked: 20, repaired: 0, remaining: 2, unverified: 3, issues: []
  } });
  assert.equal(center.snapshot().job.status, 'failed');
  assert.equal(center.snapshot().lastCheck.remaining, 2);
  assert.equal(center.snapshot().lastCheck.unverified, 3);
  assert.equal(center.snapshot().history.sessions, 0);
});

test('a session interrupted by launcher restart does not invent play time', t => {
  const file = path.join(work(t), 'history.json');
  const a = createLaunchCenter({ file, now: () => 1000 });
  const id = a.start('launch');
  a.running(id, { account: 'Fixture' });
  const b = createLaunchCenter({ file, now: () => 999999 });
  assert.equal(b.snapshot().history.recents[0].status, 'interrupted');
  assert.equal(b.snapshot().history.playtimeMs, 0);
  a.finish(id);
});

test('log tail skips old sessions, preserves split UTF-8 lines and drains the final partial line', async t => {
  const file = path.join(work(t), 'game.log');
  fs.writeFileSync(file, 'old session\n');
  const lines = [];
  const tail = createLogTail({ file, onLine: value => lines.push(value) });
  const bytes = Buffer.from('Tiếng Việt\nlast line');
  fs.appendFileSync(file, bytes.subarray(0, 3));
  await tail.poll();
  assert.deepEqual(lines, []);
  fs.appendFileSync(file, bytes.subarray(3));
  await tail.poll();
  assert.deepEqual(lines, ['Tiếng Việt']);
  await tail.stop();
  assert.deepEqual(lines, ['Tiếng Việt', 'last line']);
});

test('log tail recovers when its file is truncated or rotated', async t => {
  const file = path.join(work(t), 'game.log');
  fs.writeFileSync(file, 'long old file contents\n');
  const lines = [];
  const tail = createLogTail({ file, onLine: value => lines.push(value) });
  fs.writeFileSync(file, 'new\n');
  await tail.poll();
  fs.renameSync(file, file + '.old');
  fs.writeFileSync(file, 'rotated\n');
  await tail.stop();
  assert.deepEqual(lines.filter(line => !line.startsWith('[launcher]')), ['new', 'rotated']);
});

test('Java runtime preflight probes the selected real executable and rejects invalid paths', async () => {
  const executable = process.env.JAVA_HOME ? path.join(process.env.JAVA_HOME, 'bin', process.platform === 'win32' ? 'java.exe' : 'java') : 'java';
  const result = await inspectJava(executable);
  assert.match(result.version, /^(1\.8\.|8\.)/);
  assert.match(result.arch, /amd64|x86_64|x64/i);
  await assert.rejects(inspectJava(path.join(os.tmpdir(), 'mix-no-such-java-executable')), /not found or unavailable/);
});

test('bundled Java resolution prefers the settings path, then the bundled JRE, then JAVA_HOME', t => {
  const resources = path.join(work(t), 'resources');
  const jreHome = path.join(resources, 'jre');
  const linuxJava = path.join(jreHome, 'bin', 'java');
  const windowsJava = path.join(jreHome, 'bin', 'javaw.exe');
  const only = (...names) => candidate => names.includes(candidate);

  assert.equal(bundledJavaHome(resources, 'linux', only(linuxJava)), jreHome);
  assert.equal(bundledJavaHome(resources, 'win32', only(windowsJava)), jreHome);
  assert.equal(bundledJavaHome(resources, 'linux', () => false), null);
  assert.equal(bundledJavaHome(null, 'linux', () => true), null);

  assert.equal(resolveJavaExecutable({ configured: '/opt/custom/bin/java', resourcesPath: resources,
    platform: 'linux', existsSync: only(linuxJava) }), '/opt/custom/bin/java');
  assert.equal(resolveJavaExecutable({ configured: 'java', resourcesPath: resources,
    platform: 'linux', existsSync: only(linuxJava) }), linuxJava);
  assert.equal(resolveJavaExecutable({ configured: '', resourcesPath: resources, platform: 'win32',
    existsSync: only(windowsJava) }), windowsJava);
  /* path.join: on Windows the resolver builds backslash paths too, so a
     POSIX literal expectation never matches the existsSync probe there. */
  const jdk8Java = path.join('/opt/jdk8', 'bin', 'java');
  assert.equal(resolveJavaExecutable({ configured: '', resourcesPath: resources, javaHome: '/opt/jdk8',
    platform: 'linux', existsSync: only(jdk8Java) }), jdk8Java);
  assert.equal(resolveJavaExecutable({ configured: '', resourcesPath: null, javaHome: null,
    platform: 'linux', existsSync: () => false }), 'java');
});

test('native crash evidence only reads new bounded reports, never unrelated personal files', async t => {
  const dir = work(t);
  fs.mkdirSync(path.join(dir, 'crash-reports'));
  fs.writeFileSync(path.join(dir, 'hs_err_pid123.log'), 'EXCEPTION_ACCESS_VIOLATION\nProblematic frame: lwjgl.dll');
  fs.writeFileSync(path.join(dir, 'private-accounts.json'), 'do-not-read');
  fs.writeFileSync(path.join(dir, 'crash-reports', 'crash-old.txt'), 'old-report-do-not-show');
  fs.utimesSync(path.join(dir, 'crash-reports', 'crash-old.txt'), 1, 1);
  const lines = [];
  await readRecentCrashLogs({ gameDir: dir, since: Date.now() - 1000, onLine: line => lines.push(line) });
  assert.equal(diagnose(lines, 1).kind, 'graphics');
  assert.equal(lines.join('\n').includes('do-not-read'), false);
  assert.equal(lines.join('\n').includes('old-report-do-not-show'), false);
});
