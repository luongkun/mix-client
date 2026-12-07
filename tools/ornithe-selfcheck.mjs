/* Phase 2.2 harness: drive the real Fabric (Vulkan) client through the ported
   MainMenu -> ModMenu -> toggle -> flat world -> HUD sequence and collect the
   screenshots it saves.

   The mod's own SelfCheck (gated by -Dmixclient.ornithe.selfcheck=true) walks
   the UI and shuts the client down with MIXCLIENT_ORNITHE_SELFCHECK_OK, so this
   script only needs to launch, wait for markers and copy the evidence.

     node tools/ornithe-selfcheck.mjs
     node tools/ornithe-selfcheck.mjs --keep-game-dir

   Prerequisites: build/dist/MixClient-ornithe.jar (cd mixclient-ornithe &&
   ./gradlew dist) and the Vulkan runtime the launcher installs. */
import { spawn } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as fabricVulkan from '../launcher-desktop/electron/fabric-vulkan.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const keep = process.argv.includes('--keep-game-dir');
const compact = process.argv.includes('--compact');
const workDir = path.join(root, '.tmp', compact ? 'ornithe-selfcheck-compact' : 'ornithe-selfcheck');
const gameDir = path.join(workDir, 'game');
const modsDir = path.join(gameDir, 'mods-fabric');
const evidenceDir = path.join(root, 'build', 'qa', 'fabric-ui', compact ? 'compact' : 'standard');

const modJar = path.join(root, 'build', 'dist', 'MixClient-ornithe.jar');
if (!fs.existsSync(modJar)) {
  console.error(`Missing ${modJar}. Run: cd mixclient-ornithe && ./gradlew dist`);
  process.exit(2);
}

if (!keep) fs.rmSync(gameDir, { recursive: true, force: true });
fs.mkdirSync(path.join(gameDir, 'logs'), { recursive: true });
fs.mkdirSync(modsDir, { recursive: true });
fs.mkdirSync(evidenceDir, { recursive: true });

const env = await fabricVulkan.ensure({});
const spec = fabricVulkan.buildLaunchSpec({
  javaExecutablePath: env.java.cli,
  classpath: env.classpath,
  nativesDirPath: env.nativesDir,
  rendererModsDirPath: env.rendererModsDir,
  mixclientModPath: modJar,
  gameDir,
  modsDir,
  username: 'MixSmoke',
  ramMb: 2048,
  width: compact ? 640 : 1280,
  height: compact ? 400 : 720
});
spec.args.splice(spec.args.indexOf(fabricVulkan.MAIN_CLASS), 0, '-Dmixclient.ornithe.selfcheck=true');

const stdoutPath = path.join(workDir, 'stdout.log');
const stderrPath = path.join(workDir, 'stderr.log');
const stdoutFd = fs.openSync(stdoutPath, 'w');
const stderrFd = fs.openSync(stderrPath, 'w');
const child = spawn(spec.executable, spec.args, { cwd: spec.cwd, stdio: ['ignore', stdoutFd, stderrFd] });
console.log(`spawned pid=${child.pid} java=${spec.executable}`);

const logFile = path.join(gameDir, 'logs', 'latest.log');
const markers = {
  entrypoint: /\[MixClient\] MixLite ready/,
  mainmenu: /\[MixClient\] main menu \((Ornithe|Vulkan|Sodium)\)/,
  modmenu: /\[MixClient\] mod menu (opened|\((Ornithe|Vulkan|Sodium)\))/,
  module: /\[MixClient\] module Clock -> on/,
  hud: /\[selfcheck\] HUD drawn in world/,
  ok: /MIXCLIENT_ORNITHE_SELFCHECK_OK/
};
const seen = Object.fromEntries(Object.keys(markers).map((key) => [key, false]));
const deadline = Date.now() + 240_000;

while (Date.now() < deadline) {
  await new Promise((resolve) => setTimeout(resolve, 2000));
  if (fs.existsSync(logFile)) {
    const text = fs.readFileSync(logFile, 'utf8');
    for (const [key, re] of Object.entries(markers)) {
      if (!seen[key] && re.test(text)) {
        seen[key] = true;
        console.log(`marker ${key}: OK`);
      }
    }
    if (seen.ok) break;
  }
  if (child.exitCode !== null) break;
}

await new Promise((resolve) => setTimeout(resolve, 3000));
try { child.kill(); } catch { /* already gone */ }
try { spawn('taskkill', ['/PID', String(child.pid), '/T', '/F'], { stdio: 'ignore' }); } catch { /* ignore */ }

const shotsDir = path.join(gameDir, 'screenshots');
const shots = fs.existsSync(shotsDir) ? fs.readdirSync(shotsDir).filter((name) => name.endsWith('.png')) : [];
for (const name of shots) {
  fs.copyFileSync(path.join(shotsDir, name), path.join(evidenceDir, name));
}

console.log('--- markers ---', JSON.stringify(seen));
console.log('--- screenshots ---', shots.join(', ') || '(none)');
console.log(`--- evidence --- ${evidenceDir}`);
const expectedShots = ['fabric-main-menu.png', 'fabric-module-list.png', 'fabric-module-inspector.png', 'fabric-hud.png', 'fabric-hud-editor.png'];
if (!Object.values(seen).every(Boolean) || !expectedShots.every((name) => shots.includes(name))) {
  const text = fs.existsSync(logFile) ? fs.readFileSync(logFile, 'utf8') : '';
  console.error(text.split(/\r?\n/).slice(-30).join('\n'));
  process.exit(1);
}
