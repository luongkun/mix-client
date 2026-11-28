import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { spawnSync } from 'node:child_process';
import { fileURLToPath, pathToFileURL } from 'node:url';

const repoRoot = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const args = process.argv.slice(2);

function argument(name, fallback = '') {
  const index = args.indexOf(`--${name}`);
  if (index >= 0 && args[index + 1]) return args[index + 1];
  const inline = args.find((entry) => entry.startsWith(`--${name}=`));
  return inline ? inline.slice(name.length + 3) : fallback;
}

function run(command, commandArgs, capture = false) {
  const result = spawnSync(command, commandArgs, {
    cwd: repoRoot,
    encoding: capture ? 'utf8' : undefined,
    stdio: capture ? ['ignore', 'pipe', 'pipe'] : 'inherit'
  });
  if (result.error) throw result.error;
  if (result.status !== 0) {
    if (capture) process.stderr.write(result.stderr ?? '');
    throw new Error(`${command} failed (exit ${result.status})`);
  }
  return capture ? result.stdout.trim() : '';
}

function sha256(file) {
  return crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
}

const repo = argument('repo', 'luongkun/mix-client');
const tag = argument('tag');
const dist = path.resolve(argument('dist', path.join(repoRoot, 'build/dist')));
const manifestFile = path.resolve(argument('manifest', path.join(dist, 'update.json')));
const launcherRoot = path.resolve(argument('launcher', ''));
const installer = argument('installer', '');
const title = argument('title', '');
const notes = argument('notes', 'Binary release with signed automatic updates.');
const publish = args.includes('--publish');

if (!tag) {
  console.error('Missing --tag (for example v1.9.8).');
  process.exit(1);
}
if (!fs.existsSync(manifestFile)) {
  console.error(`Missing signed manifest: ${manifestFile}`);
  process.exit(1);
}

const updater = await import(pathToFileURL(path.join(repoRoot, 'launcher-desktop/electron/update.js')).href);
const envelope = JSON.parse(fs.readFileSync(manifestFile, 'utf8'));
const manifest = updater.verifyManifest(envelope);
const launcherVersion = manifest.launcher?.version ?? 'unchanged';
const releaseTitle = title || `Mix Client ${launcherVersion} · client ${manifest.version}`;

const existing = spawnSync('gh', ['release', 'view', tag, '--repo', repo, '--json', 'isDraft,url'], {
  cwd: repoRoot,
  encoding: 'utf8'
});
let releaseUrl = '';
if (existing.status === 0) {
  const info = JSON.parse(existing.stdout);
  releaseUrl = info.url;
} else {
  const createArgs = ['release', 'create', tag, '--repo', repo, '--target', 'master',
    '--title', releaseTitle, '--notes', notes, '--draft'];
  run('gh', createArgs);
  releaseUrl = run('gh', ['release', 'view', tag, '--repo', repo, '--json', 'url', '--jq', '.url'], true);
}

const staging = fs.mkdtempSync(path.join(os.tmpdir(), 'mixclient-release-'));
const uploads = [];
try {
  for (const file of manifest.files) {
    const source = path.join(dist, file.path);
    if (!fs.existsSync(source)) throw new Error(`Missing game asset: ${source}`);
    if (sha256(source) !== file.sha256) throw new Error(`Game asset hash mismatch: ${file.path}`);
    const assetName = decodeURIComponent(new URL(file.url).pathname.split('/').pop());
    const target = path.join(staging, assetName);
    fs.copyFileSync(source, target);
    uploads.push(target);
  }
  if (manifest.launcher?.files?.length) {
    if (!launcherRoot || !fs.existsSync(launcherRoot)) {
      throw new Error('The manifest includes launcher files; pass --launcher <resources directory>.');
    }
    for (const file of manifest.launcher.files) {
      const source = path.join(launcherRoot, file.path);
      if (!fs.existsSync(source)) throw new Error(`Missing launcher asset: ${source}`);
      if (sha256(source) !== file.sha256) throw new Error(`Launcher asset hash mismatch: ${file.path}`);
      const assetName = decodeURIComponent(new URL(file.url).pathname.split('/').pop());
      const target = path.join(staging, assetName);
      fs.mkdirSync(path.dirname(target), { recursive: true });
      fs.copyFileSync(source, target);
      uploads.push(target);
    }
  }
  const manifestTarget = path.join(staging, 'update.json');
  fs.copyFileSync(manifestFile, manifestTarget);
  uploads.push(manifestTarget);
  if (installer) {
    const installerPath = path.resolve(installer);
    if (!fs.existsSync(installerPath)) throw new Error(`Missing installer: ${installerPath}`);
    const installerTarget = path.join(staging, path.basename(installerPath));
    fs.copyFileSync(installerPath, installerTarget);
    uploads.push(installerTarget);
  }

  for (let index = 0; index < uploads.length; index += 8) {
    run('gh', ['release', 'upload', tag, ...uploads.slice(index, index + 8), '--repo', repo, '--clobber']);
  }
  if (publish) {
    run('gh', ['release', 'edit', tag, '--repo', repo, '--draft=false', '--latest']);
    releaseUrl = run('gh', ['release', 'view', tag, '--repo', repo, '--json', 'url', '--jq', '.url'], true);
  }
  console.log(`${publish ? 'Published' : 'Draft ready'}: ${releaseUrl}`);
  console.log(`Client ${manifest.version}, launcher ${launcherVersion}, ${uploads.length} assets.`);
} finally {
  fs.rmSync(staging, { recursive: true, force: true });
}
