import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { spawn, spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { setTimeout as delay } from 'node:timers/promises';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const output = path.join(root, 'build/performance', new Date().toISOString().replace(/[:.]/g, '-'));
const gameDir = path.join(output, 'game');
const dist = path.join(root, 'build/dist');
const gameLog = path.join(process.env.APPDATA || process.env.HOME || root, '.mixclient/logs', `perf-${path.basename(output)}.log`);
fs.mkdirSync(path.join(gameDir, 'mixclient/cache'), { recursive: true });
fs.writeFileSync(path.join(gameDir, 'mixclient/cache/first.tmp'), 'Performance fixture: onboarding completed.');
fs.writeFileSync(path.join(gameDir, 'options.txt'), 'guiScale:2\nenableVsync:false\nmaxFps:120\n');
const modes = { plain: {}, optifine: { optifine: true }, forge: { forge: true } };
const mode = process.argv[2] || 'optifine';
assert.ok(modes[mode], 'Usage: menu-performance.mjs [plain|optifine|forge]');
let log = '';
let sampler;
const child = spawn('java', ['-Dfile.encoding=UTF-8', `-Dmixclient.dist=${dist}`, '-jar', path.join(dist, 'MixClient-Launcher.jar'), '--launch-stdin'], {
  cwd: root, windowsHide: true, env: { ...process.env,
    JAVA_TOOL_OPTIONS: `-XX:NativeMemoryTracking=summary -Dmixclient.uicapture=true -Dmixclient.perf=true -Dmixclient.perf.cycles=100 -Dmixclient.perf.output="${output}"` }
});
child.stdin.end(JSON.stringify({ username: 'PerfSuite', ramMb: 2048, width: 1280, height: 720, ...modes[mode],
  profile: 'Performance', gameDir, isolated: true, logName: `perf-${path.basename(output)}.log`, nativesDir: path.join(output, 'natives') }));
child.stdout.on('data', data => { log += data; });
child.stderr.on('data', data => { log += data; });
let exited = false;
const exit = new Promise(resolve => child.once('close', code => { exited = true; resolve(code); }));
const timeout = setTimeout(() => spawnSync('taskkill', ['/PID', String(child.pid), '/T', '/F']), 300000);
try {
  console.log(`Performance: ${mode} · 100 cycles · isolated ${output}`);
  while (!exited && !fs.existsSync(path.join(output, 'runtime.json'))) await delay(100);
  assert.ok(!exited, 'Game exited before the performance probe started.');
  const runtime = JSON.parse(fs.readFileSync(path.join(output, 'runtime.json'), 'utf8'));
  sampler = spawn('powershell.exe', ['-NoProfile', '-File', path.join(root, 'tools/regression/memory-sampler.ps1'),
    '-TargetPid', runtime.pid, '-OutputFile', path.join(output, 'process-memory.jsonl')], { windowsHide: true, stdio: 'ignore' });
  let captured = false;
  while (!exited) {
    const samplesFile = path.join(output, 'samples.jsonl');
    const latest = fs.existsSync(samplesFile) ? fs.readFileSync(samplesFile, 'utf8') : '';
    if (!captured && latest.includes('"cycles":0,')) {
      captured = true;
      const native = spawnSync('jcmd', [runtime.pid, 'VM.native_memory', 'summary'], { encoding: 'utf8', windowsHide: true });
      fs.writeFileSync(path.join(output, 'native-baseline.txt'), native.stdout + native.stderr);
      assert.match(native.stdout, /Total: reserved=/, 'Native memory tracking was not enabled on the game JVM.');
    }
    if (latest.includes('"cycles":90,') && !fs.existsSync(path.join(output, 'native-end.txt'))) {
      const native = spawnSync('jcmd', [runtime.pid, 'VM.native_memory', 'summary'], { encoding: 'utf8', windowsHide: true });
      fs.writeFileSync(path.join(output, 'native-end.txt'), native.stdout + native.stderr);
    }
    await delay(100);
  }
  const code = await exit;
  assert.equal(code, 0);
  const gameText = fs.readFileSync(gameLog, 'utf8');
  fs.writeFileSync(path.join(output, 'game.log'), gameText);
  assert.match(gameText, /MIXCLIENT_PERF_OK cycles=100/);
  assert.doesNotMatch(gameText, /MIXCLIENT_PERF_FAIL|NanoVG draw task failed|Mixin apply failed/);
  const samples = fs.readFileSync(path.join(output, 'samples.jsonl'), 'utf8').trim().split(/\r?\n/).map(JSON.parse);
  assert.equal(samples.at(-1).cycles, 100);
  const memory = fs.readFileSync(path.join(output, 'process-memory.jsonl'), 'utf8').replace(/^\uFEFF/, '').trim().split(/\r?\n/).map(JSON.parse);
  const summary = { mode, runtime, exitCode: code, cycles: 100, samples, processPeakPrivateBytes: Math.max(...memory.map(item => item.privateBytes)),
    processPeakWorkingSet: Math.max(...memory.map(item => item.workingSet)),
    jarSha256: crypto.createHash('sha256').update(fs.readFileSync(path.join(dist, 'MixClient.jar'))).digest('hex'),
    methodology: '10 warmup cycles + 100 measured; each scene 10 ticks; fixed 1280x720, game limit setting 120fps, VSync off (vanilla main-menu cap remains 30fps). Frame interval includes limiter/present; menuDraw measures CPU command submission, not GPU time. Explicit GC samples exclude following 500ms. NMT is JVM-owned memory, not all GL/driver allocations.' };
  fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify(summary, null, 2));
  console.log('PERFORMANCE QA OK · ' + output);
} catch (error) {
  fs.writeFileSync(path.join(output, 'failure.txt'), error.stack ?? String(error));
  console.error(error);
  process.exitCode = 1;
} finally {
  clearTimeout(timeout);
  fs.writeFileSync(path.join(output, 'launcher.log'), log);
  sampler?.kill();
  if (!exited) spawnSync('taskkill', ['/PID', String(child.pid), '/T', '/F']);
}
