import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { spawn, spawnSync } from 'node:child_process';
import crypto from 'node:crypto';
import os from 'node:os';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const dist = path.join(root, 'build/dist');
const jar = path.join(dist, 'MixClient-Launcher.jar');
if (!fs.existsSync(jar)) throw new Error('Run npm run release:prepare before smoke tests.');
const options = process.argv.slice(2);
const mainmenuOnly = options.includes('--mainmenu');
const isolated = options.includes('--isolated');
if (options.some(option => !['--mainmenu', '--isolated'].includes(option))) throw new Error('Usage: smoke-matrix.mjs [--mainmenu] [--isolated]');
const output = path.join(root, 'build/smoke', new Date().toISOString().replace(/[:.]/g, '-')
  + (mainmenuOnly ? '-mainmenu' : '') + (isolated ? '-isolated' : ''));
/* Same data-dir resolution as GameLauncher.findDataDir, so the log this
   script reads is the log the launcher jar actually wrote. */
const data = process.env.MIXCLIENT_DATA_HOME
  ? path.join(process.env.MIXCLIENT_DATA_HOME, '.mixclient')
  : process.platform === 'linux'
    ? path.join(process.env.XDG_DATA_HOME || path.join(os.homedir(), '.local', 'share'), 'mixclient')
    : path.join(process.env.APPDATA || process.env.HOME || root, '.mixclient');
fs.mkdirSync(output, { recursive: true });
fs.writeFileSync(path.join(output, 'build.json'), JSON.stringify({
  startedAt: new Date().toISOString(),
  distribution: dist,
  version: JSON.parse(fs.readFileSync(path.join(dist, 'version.json'), 'utf8')),
  jars: ['MixClient.jar', 'MixClient-notch.jar', 'MixClient-srg.jar', 'MixClient-Launcher.jar']
    .map(name => ({ name, sha256: crypto.createHash('sha256')
      .update(fs.readFileSync(path.join(dist, name))).digest('hex') }))
}, null, 2) + '\n');
const modes = [
  ['plain', '--smoke-test', 'latest.log'],
  ['forge', '--forge-smoke', 'forge-smoke.log'],
  ['optifine', '--optifine-smoke', 'optifine-smoke.log']
];
const results = [];
for (const [mode, flag, logName] of modes) {
  const started = Date.now();
  const folder = path.join(output, mode);
  fs.mkdirSync(folder);
  const gameDir = isolated ? path.join(folder, 'game') : path.join(data, 'smoke');
  const profileName = isolated ? `Smoke ${mode}` : 'Default';
  const currentLogName = isolated ? `isolated-${path.basename(output)}-${mode}.log` : logName;
  if (isolated) {
    // This matrix tests menu/profile persistence, not the separate first-run wizard.
    fs.mkdirSync(path.join(gameDir, 'mixclient/cache'), { recursive: true });
    fs.writeFileSync(path.join(gameDir, 'mixclient/cache/first.tmp'), 'Smoke fixture: onboarding already completed.\n');
  }
  console.log(`Smoke ${mode}: starting (180s timeout)`);
  let consoleLog = '';
  let timedOut = false;
  let spawnError = null;
  const child = spawn('java', ['-Dfile.encoding=UTF-8', `-Dmixclient.dist=${dist}`,
    ...(mainmenuOnly ? ['-Dmixclient.uicapture.mainmenu=true'] : []), '-jar', jar, isolated ? '--launch-stdin' : flag],
     { cwd: root, windowsHide: true, detached: process.platform !== 'win32' });
  if (isolated) child.stdin.end(JSON.stringify({ username: 'SmokeSuite', ramMb: 2048, width: 1280, height: 720,
    gameDir, profile: profileName, isolated: true, smokeTest: true, forge: mode === 'forge', optifine: mode === 'optifine',
    nativesDir: path.join(folder, 'natives'), logName: currentLogName }), 'utf8');
  child.stdout.on('data', chunk => { consoleLog += chunk.toString(); });
  child.stderr.on('data', chunk => { consoleLog += chunk.toString(); });
  const timer = setTimeout(() => {
    timedOut = true;
    if (process.platform === 'win32') {
      spawnSync('taskkill', ['/pid', String(child.pid), '/t', '/f'], { windowsHide: true });
    } else {
      try { process.kill(-child.pid, 'SIGKILL'); } catch {}
    }
  }, 180_000);
  const code = await new Promise(resolve => {
    child.on('error', error => { spawnError = error.message; });
    child.on('close', resolve);
  });
  clearTimeout(timer);
  fs.writeFileSync(path.join(folder, 'launcher.log'), consoleLog);
  const sourceLog = path.join(data, 'logs', currentLogName);
  let gameLog = '';
  if (fs.existsSync(sourceLog) && fs.statSync(sourceLog).mtimeMs >= started) {
    const fullLog = fs.readFileSync(sourceLog, 'utf8');
    gameLog = fullLog.slice(Math.max(0, fullLog.lastIndexOf('===== Mix Client launch ')));
    fs.writeFileSync(path.join(folder, 'game.log'), gameLog);
  }
  const screenshots = [];
  const crashReports = [];
  const smokeDir = gameDir;
  if (fs.existsSync(smokeDir)) {
    for (const name of fs.readdirSync(smokeDir)) {
      const source = path.join(smokeDir, name);
      if (/^hs_err_pid\d+\.log$/.test(name) && fs.statSync(source).mtimeMs >= started) {
        fs.copyFileSync(source, path.join(folder, name));
        crashReports.push(name);
      }
    }
  }
  const sourceShots = path.join(gameDir, 'screenshots');
  if (fs.existsSync(sourceShots)) {
    for (const name of fs.readdirSync(sourceShots)) {
      const source = path.join(sourceShots, name);
      if (fs.statSync(source).isFile() && fs.statSync(source).mtimeMs >= started) {
        fs.copyFileSync(source, path.join(folder, name));
        screenshots.push(name);
      }
    }
  }
  const mixinFailures = gameLog.split(/\r?\n/).filter(line => line.includes('Mixin apply failed'));
  const runtimeErrors = gameLog.split(/\r?\n/).filter(line =>
    line.includes('NullPointerException') || line.includes('[wardrobe] model draw failed'));
  const diagnostics = {
    lwjglSealingWarnings: gameLog.includes('security seal') || gameLog.includes('trying to seal'),
    legacyForgeJarScanWarnings: gameLog.includes('probably a corrupt zip'),
    shutdownDisplayError: gameLog.includes('java.lang.IllegalStateException: Display not created'),
    runtimeErrors
  };
  const expectedShots = mainmenuOnly
    ? ['ui-mainmenu', 'ui-mainmenu-account', 'ui-mainmenu-wardrobe',
      'ui-mainmenu-wardrobe-search', 'ui-mainmenu-wardrobe-effects',
      'ui-mainmenu-wardrobe-worn', 'ui-mainmenu-wardrobe-focus']
    : ['ui-mainmenu', 'ui-home', 'ui-module', 'ui-setting', 'ui-music', 'ui-hud'];
  const missingScreenshots = expectedShots.filter(name => !screenshots.includes(name) && !screenshots.includes(name + '.png'));
  const previewVerified = !mainmenuOnly || /\[wardrobe\] preview pixels:.*ready=true/.test(gameLog);
  const shotHash = name => {
    const shot = screenshots.find(file => file === name || file === name + '.png');
    return shot ? crypto.createHash('sha256').update(fs.readFileSync(path.join(folder, shot))).digest('hex') : null;
  };
  const accountHash = mainmenuOnly ? shotHash('ui-mainmenu-account') : null;
  const wardrobeHash = mainmenuOnly ? shotHash('ui-mainmenu-wardrobe') : null;
  const distinctMainmenuScenes = !mainmenuOnly || Boolean(accountHash && wardrobeHash && accountHash !== wardrobeHash);
  /* The default sequence checks all four Spotify HUD modes (card/island/adapt/lyric).
     The marker is only printed after every geometry and lyric assertion passed. */
  const spotifyModesVerified = mainmenuOnly
    || /\[uicapture\] Spotify modes verified card=true island=true both=true lyric=true/.test(gameLog);
  const passed = code === 0 && !timedOut && !spawnError
    && gameLog.includes('[MixClient] MIXCLIENT_SMOKE_OK')
    && !gameLog.includes('MIXCLIENT_SMOKE_FAIL')
    && (mainmenuOnly || gameLog.includes('[uicapture] world ready'))
    && !gameLog.includes('world wait timeout')
    && mixinFailures.length === 0 && runtimeErrors.length === 0
    && missingScreenshots.length === 0 && crashReports.length === 0
    && previewVerified && distinctMainmenuScenes && spotifyModesVerified
    && (!isolated || fs.existsSync(path.join(gameDir, 'mixclient/profile', profileName + '.json')));
  results.push({ mode, mainmenuOnly, isolated, profileHudSaved: !isolated || fs.existsSync(path.join(gameDir, 'mixclient/profile', profileName + '.json')),
    passed, previewVerified, distinctMainmenuScenes, spotifyModesVerified,
    exitCode: code, timedOut, spawnError,
    durationMs: Date.now() - started, screenshots, missingScreenshots, mixinFailures, runtimeErrors, diagnostics, crashReports,
    dangoUnavailable: gameLog.includes('available=false') });
  fs.writeFileSync(path.join(output, 'results.json'), JSON.stringify(results, null, 2) + '\n');
  console.log(`Smoke ${mode}: ${passed ? 'PASS' : 'FAIL'} (${screenshots.length} screenshots)`);
}
console.log(`Smoke results: ${output}`);
if (results.some(result => !result.passed)) process.exitCode = 1;
