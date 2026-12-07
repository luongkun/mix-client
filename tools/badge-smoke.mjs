import fs from 'node:fs';
import path from 'node:path';
import { spawn, spawnSync } from 'node:child_process';

const root = process.cwd();
const folder = path.join(root, 'build', 'badge-smoke');
const gameDir = path.join(folder, 'game');
fs.mkdirSync(path.join(gameDir, 'mixclient', 'cache'), { recursive: true });
fs.writeFileSync(path.join(gameDir, 'mixclient', 'cache', 'first.tmp'), 'Badge smoke fixture\n');
const child = spawn(process.env.MIXCLIENT_JAVA || 'java', [
  '-Dmixclient.uicapture.badges=true', '-jar', 'build/dist/MixClient-Launcher.jar', '--launch-stdin'
], { cwd: root, stdio: ['pipe', 'inherit', 'inherit'] });
child.stdin.end(JSON.stringify({ username: 'BadgeSmoke', ramMb: 2048, width: 1280, height: 900,
  gameDir, profile: 'Badge Smoke', isolated: true, smokeTest: true, forge: true,
  nativesDir: path.join(folder, 'natives'), logName: 'badge-smoke.log',
  badge: 'none', badgeFile: path.join(folder, 'badge.json') }));
const timer = setTimeout(() => {
  if (process.platform === 'win32') spawnSync('taskkill', ['/pid', String(child.pid), '/t', '/f']);
  else child.kill('SIGTERM');
}, 180_000);
child.on('error', error => { console.error(error); process.exitCode = 1; clearTimeout(timer); });
child.on('close', code => { clearTimeout(timer); process.exitCode = code ?? 1; });
