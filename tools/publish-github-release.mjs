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
const launcherInput = argument('launcher', '');
const launcherRoot = launcherInput ? path.resolve(launcherInput) : '';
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
const manifest = updater.parseManifest(envelope);
const launcherVersion = manifest.launcher?.version ?? 'unchanged';
const releaseTitle = title || `Mix Client ${launcherVersion} · client ${manifest.version}`;

const temp = path.join(os.tmpdir(), 'opencode');
fs.mkdirSync(temp, { recursive: true });
const staging = fs.mkdtempSync(path.join(temp, 'mixclient-release-'));
const uploads = [];
const assetNames = new Set(['update.json']);
function addAsset(file, source) {
  if (!fs.statSync(source).isFile() || sha256(source) !== file.sha256
      || (file.size && fs.statSync(source).size !== file.size)) throw new Error(`Release asset hash or size mismatch: ${source}`);
  const assetName = decodeURIComponent(new URL(file.url).pathname.split('/').pop());
  if (!assetName || /[\\/:<>"|?*\x00-\x1f]/.test(assetName) || assetNames.has(assetName.toLowerCase())) {
    throw new Error(`Invalid or duplicate release asset name: ${assetName}`);
  }
  const url = new URL(file.url);
  const allowed = [`/${repo}/releases/latest/download/`, `/${repo}/releases/download/${tag}/`];
  if (url.hostname !== 'github.com' || !allowed.some(prefix => url.pathname.startsWith(prefix))) {
    throw new Error(`Asset URL does not belong to this GitHub release: ${file.url}`);
  }
  assetNames.add(assetName.toLowerCase());
  const target = path.join(staging, assetName);
  fs.copyFileSync(source, target);
  uploads.push(target);
}
try {
  for (const file of manifest.files) {
    const source = path.join(dist, file.path);
    if (!fs.existsSync(source)) throw new Error(`Missing game asset: ${source}`);
    addAsset(file, source);
  }
  if (manifest.launcher?.files?.length) {
    if (!launcherRoot || !fs.existsSync(launcherRoot)) {
      throw new Error('The manifest includes launcher files; pass --launcher <resources directory>.');
    }
    for (const file of manifest.launcher.files) {
      const source = path.join(launcherRoot, file.path);
      if (!fs.existsSync(source)) throw new Error(`Missing launcher asset: ${source}`);
      addAsset(file, source);
    }
  }
  if (manifest.launcher?.installer) {
    if (!installer) throw new Error('The signed manifest requires an installer; pass --installer <setup.exe>.');
    addAsset(manifest.launcher.installer, path.resolve(installer));
  } else if (installer) {
    throw new Error('Generate the signed manifest with --installer before publishing an installer release.');
  }
  const manifestTarget = path.join(staging, 'update.json');
  fs.copyFileSync(manifestFile, manifestTarget);

  // Validate every byte locally before creating a draft or changing release assets.
  const existing = spawnSync('gh', ['release', 'view', tag, '--repo', repo, '--json', 'isDraft,url'], { cwd: repoRoot, encoding: 'utf8' });
  let releaseUrl;
  if (existing.status === 0) {
    const info = JSON.parse(existing.stdout);
    if (!info.isDraft) throw new Error('Refusing to overwrite an already published release. Create a new tag instead.');
    releaseUrl = info.url;
  } else {
    run('gh', ['release', 'create', tag, '--repo', repo, '--target', 'master', '--title', releaseTitle, '--notes', notes, '--draft']);
    releaseUrl = run('gh', ['release', 'view', tag, '--repo', repo, '--json', 'url', '--jq', '.url'], true);
  }

  for (let index = 0; index < uploads.length; index += 8) {
    run('gh', ['release', 'upload', tag, ...uploads.slice(index, index + 8), '--repo', repo, '--clobber']);
  }
  // The feed becomes visible only after all referenced artifacts have uploaded.
  run('gh', ['release', 'upload', tag, manifestTarget, '--repo', repo, '--clobber']);
  if (publish) {
    run('gh', ['release', 'edit', tag, '--repo', repo, '--draft=false', '--latest']);
    releaseUrl = run('gh', ['release', 'view', tag, '--repo', repo, '--json', 'url', '--jq', '.url'], true);
  }
  console.log(`${publish ? 'Published' : 'Draft ready'}: ${releaseUrl}`);
  console.log(`Client ${manifest.version}, launcher ${launcherVersion}, ${uploads.length + 1} assets.`);
} finally {
  fs.rmSync(staging, { recursive: true, force: true });
}
