import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileURLToPath } from 'node:url';
import { spawnSync } from 'node:child_process';
import { releaseUpdateSource } from '../launcher-desktop/electron/update-source.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const desktop = path.join(root, 'launcher-desktop');
const dist = path.join(root, 'build', 'dist');
const receiptPath = path.join(root, 'build', 'release-receipt.json');
/* written into the package when a manifest URL is given, so the installed app
   carries its update source instead of reading one from the environment */
const bakedConfig = path.join(desktop, 'electron', 'update-config.json');
const flags = new Set(process.argv.slice(2));
for (const flag of flags) {
  if (!['--offline', '--prepare-only', '--dir', '--portable', '--no-updates'].includes(flag)) {
    throw new Error(`Unknown release option: ${flag}`);
  }
}
const source = releaseUpdateSource({ url: process.env.MIXCLIENT_UPDATE_URL, disabled: flags.has('--no-updates') });
function run(command, args, cwd) {
  const result = spawnSync(command, args, { cwd, stdio: 'inherit' });
  if (result.error) throw result.error;
  if (result.status !== 0) throw new Error(`${command} failed (exit ${result.status})`);
}
function requireFile(relative) {
  const target = path.join(dist, relative);
  if (!fs.existsSync(target) || !fs.statSync(target).isFile() || fs.statSync(target).size === 0) {
    throw new Error(`Missing or empty distribution file: ${relative}`);
  }
  return target;
}

// Only the known generated game distribution is removed; source and caches stay intact.
fs.rmSync(receiptPath, { force: true });
fs.rmSync(dist, { recursive: true, force: true });
const updateUrl = source.updateUrl;
fs.writeFileSync(bakedConfig, JSON.stringify(source, null, 2) + '\n');
if (process.platform === 'win32') {
  run('cmd.exe', ['/d', '/c', 'gradlew.bat dist --no-parallel --max-workers=1' + (flags.has('--offline') ? ' --offline' : '')], root);
} else {
  run('./gradlew', ['dist', '--no-parallel', '--max-workers=1', ...(flags.has('--offline') ? ['--offline'] : [])], root);
}
const expectedVersion = fs.readFileSync(path.join(root, 'build.gradle'), 'utf8')
  .match(/^version\s*=\s*'([^']+)'/m)?.[1];
const metadata = JSON.parse(fs.readFileSync(requireFile('version.json'), 'utf8'));
if (!expectedVersion || metadata.version !== expectedVersion) {
  throw new Error(`Client version mismatch: expected ${expectedVersion}, got ${metadata.version}`);
}
for (const name of ['MixClient.jar', 'MixClient-notch.jar', 'MixClient-srg.jar',
  'MixClient-Launcher.jar', 'minecraft-1.8.9-mcp.jar',
  'lib/asm-7.2.jar', 'lib/asm-tree-7.2.jar']) requireFile(name);
const optifine = path.join(dist, 'optifine');
if (!fs.existsSync(optifine) || !fs.readdirSync(optifine).some(name => name.endsWith('.jar') && fs.statSync(path.join(optifine, name)).size > 0)) {
  throw new Error('Missing bundled OptiFine jar in optifine/. Restore it before releasing.');
}
run(process.execPath, [path.join(desktop, 'node_modules/vite/bin/vite.js'), 'build'], desktop);

function inventory(dir, prefix = '') {
  return fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name))
    .flatMap(entry => {
      const relative = prefix + entry.name;
      if (entry.isDirectory()) return inventory(path.join(dir, entry.name), relative + '/');
      return [{ path: relative, sha256: crypto.createHash('sha256')
        .update(fs.readFileSync(path.join(dir, entry.name))).digest('hex') }];
    });
}
const launcherVersion = JSON.parse(fs.readFileSync(path.join(desktop, 'package.json'), 'utf8')).version;
const runtime = {
  electron: JSON.parse(fs.readFileSync(path.join(desktop, 'node_modules/electron/package.json'), 'utf8')).version,
  bridgeSha256: crypto.createHash('sha256').update(fs.readFileSync(requireFile('MixClient-Launcher.jar'))).digest('hex')
};
const javaDir = path.join(desktop, 'jre');
if (fs.existsSync(javaDir)) runtime.jreSha256 = crypto.createHash('sha256').update(JSON.stringify(inventory(javaDir))).digest('hex');
fs.writeFileSync(path.join(root, 'build/release-runtime.json'), JSON.stringify(runtime, null, 2) + '\n');
const receipt = { clientVersion: metadata.version, launcherVersion, updateUrl: updateUrl || null,
  updatesDisabled: source.disabled, runtime,
  builtAt: new Date().toISOString(), gameFiles: inventory(dist), rendererFiles: inventory(path.join(desktop, 'dist')) };
fs.writeFileSync(receiptPath, JSON.stringify(receipt, null, 2) + '\n');
console.log(`Release prepared: client ${metadata.version}, launcher ${launcherVersion}`);
console.log(updateUrl ? `Update source baked in: ${updateUrl}` : 'Updates explicitly disabled for this package (--no-updates).');
if (!flags.has('--prepare-only')) {
  if (process.platform !== 'win32') throw new Error('Windows packaging requires Windows. Use --prepare-only here.');
  if (!fs.existsSync(path.join(desktop, 'jre/bin/java.exe'))) throw new Error('Missing bundled JRE: launcher-desktop/jre/bin/java.exe');
  const output = path.join(desktop, 'release', `${launcherVersion}-${crypto.randomUUID()}`);
  run(process.execPath, [path.join(desktop, 'node_modules/electron-builder/cli.js'), '--win',
    ...(flags.has('--dir') || flags.has('--portable') ? ['--dir'] : ['nsis']), `-c.directories.output=${output}`], desktop);
  if (flags.has('--portable')) {
    const unpacked = path.join(output, 'win-unpacked');
    fs.writeFileSync(path.join(unpacked, 'portable.json'), JSON.stringify({ format: 'mixclient-portable', version: 1, dataDir: 'data' }, null, 2));
    fs.writeFileSync(path.join(unpacked, 'PORTABLE-README.txt'), 'Mix Client portable folder\r\n\r\nRun MixClient.exe. Keep this entire folder together.\r\nLauncher, Minecraft files, profiles, mods and saves are stored in data/ next to the executable.\r\nNo data is imported from an installed launcher. Java 8 x64 is bundled.\r\nTo move to another machine, copy the folder. Microsoft sessions are OS-protected: sign in again on the destination.\r\nThis is a test build, not a published release.\r\n');
    fs.mkdirSync(path.join(root, 'build/portable'), { recursive: true });
    fs.writeFileSync(path.join(root, 'build/portable/latest.json'), JSON.stringify({ ...receipt, directory: unpacked }, null, 2));
    console.log(`Portable folder ready: ${unpacked}`);
  }
  console.log(`Windows package ready: ${output}`);
}
