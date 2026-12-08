import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import vm from 'node:vm';
import * as downloads from '../../launcher-desktop/electron/downloads.js';
import * as minecraft from '../../launcher-desktop/electron/minecraft.js';

const sha1 = value => crypto.createHash('sha1').update(value).digest('hex');

async function installation(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-verify-fixture-'));
  const minecraft = path.join(dir, '.minecraft');
  const dist = path.join(dir, 'dist');
  const version = path.join(minecraft, 'versions', '1.8.9', '1.8.9.json');
  const bodies = { '/client': Buffer.from('client-jar'), '/library': Buffer.from('library-jar'), '/asset': Buffer.from('asset-bytes') };
  let hits = 0;
  const server = http.createServer((request, response) => {
    hits++;
    if (bodies[request.url]) response.end(bodies[request.url]);
    else response.writeHead(404).end();
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(async () => {
    server.closeAllConnections();
    await new Promise(resolve => server.close(resolve));
    fs.rmSync(dir, { recursive: true, force: true });
  });
  const base = `http://127.0.0.1:${server.address().port}`;
  const artifact = name => ({ url: base + name, size: bodies[name].length, sha1: sha1(bodies[name]) });
  const hash = sha1(bodies['/asset']);
  bodies['/index'] = Buffer.from(JSON.stringify({ objects: {
    a: { hash, size: bodies['/asset'].length }, duplicate: { hash, size: bodies['/asset'].length }
  } }));
  const meta = { downloads: { client: artifact('/client') }, assetIndex: { id: 'fixture', ...artifact('/index') },
    libraries: [{ name: 'fixture:library:1.0', downloads: { artifact: artifact('/library') } }] };
  bodies['/version'] = Buffer.from(JSON.stringify(meta));
  fs.mkdirSync(path.dirname(version), { recursive: true });
  fs.writeFileSync(version, bodies['/version']);
  fs.mkdirSync(dist);
  for (const name of ['MixClient.jar', 'minecraft-1.8.9-mcp.jar', 'MixClient-Launcher.jar']) fs.writeFileSync(path.join(dist, name), 'fixture');
  fs.mkdirSync(path.join(minecraft, 'assets', 'indexes'), { recursive: true });
  fs.writeFileSync(path.join(minecraft, 'assets', 'indexes', 'fixture.json'), bodies['/index']);
  const asset = path.join(minecraft, 'assets', 'objects', hash.slice(0, 2), hash);
  fs.mkdirSync(path.dirname(asset), { recursive: true });
  fs.writeFileSync(asset, Buffer.alloc(bodies['/asset'].length, 0));
  fs.writeFileSync(path.join(path.dirname(version), '1.8.9.jar'), bodies['/client']);
  const personal = path.join(dir, '.mixclient', 'game');
  for (const name of ['saves/world.dat', 'mods/personal.jar', 'mixclient/Account.json', 'config/settings.json']) {
    const file = path.join(personal, name);
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, 'never-touch-this-personal-file');
  }
  const context = vm.createContext({ Buffer, console, AbortSignal, process: { ...process, env: { ...process.env, APPDATA: dir } } });
  const source = fs.readFileSync(new URL('../../launcher-desktop/electron/minecraft.js', import.meta.url), 'utf8');
  const module = new vm.SourceTextModule(source, { context });
  await module.link(async specifier => {
    const exports = specifier === './downloads.js' ? { ...downloads,
      fetchJson: (url, options) => url.includes('version_manifest_v2')
        ? Promise.resolve({ versions: [{ id: '1.8.9', url: base + '/version', sha1: sha1(bodies['/version']) }] })
        : downloads.fetchJson(url, options),
      downloadFile: (url, target, options) => downloads.downloadFile(url.startsWith('https://resources.download.minecraft.net/')
        ? base + '/asset' : url, target, options)
    } : await import(specifier);
    return new vm.SyntheticModule(Object.keys(exports), function () {
      for (const [name, value] of Object.entries(exports)) this.setExport(name, value);
    }, { context });
  });
  await module.evaluate();
  return { api: module.namespace, dir, dist, personal, asset, bodies, hits: () => hits };
}

test('verification detects equal-sized corrupt assets and missing libraries without modifying anything', async t => {
  const f = await installation(t);
  const before = fs.readFileSync(f.asset);
  const report = await f.api.verifyInstallation({ distDir: f.dist });
  assert.equal(report.remaining, 2);
  assert.equal(report.checked, 4, 'duplicate asset objects are checked once');
  assert.deepEqual(fs.readFileSync(f.asset), before);
  assert.equal(f.hits(), 0, 'verification can use valid cached metadata offline');
  assert.equal(report.repaired, 0);
});

test('repair fetches canonical metadata and repairs only managed files, leaving saves/mods/accounts untouched', async t => {
  const f = await installation(t);
  const report = await f.api.verifyInstallation({ distDir: f.dist, repair: true });
  assert.equal(report.remaining, 0);
  assert.equal(report.repaired, 2);
  assert.deepEqual(fs.readFileSync(f.asset), f.bodies['/asset']);
  for (const name of ['saves/world.dat', 'mods/personal.jar', 'mixclient/Account.json', 'config/settings.json']) {
    assert.equal(fs.readFileSync(path.join(f.personal, name), 'utf8'), 'never-touch-this-personal-file');
  }
  const verified = await f.api.verifyInstallation({ distDir: f.dist });
  assert.equal(verified.remaining, 0);
});

test('client build files are reported as not repairable from Mojang rather than silently replaced', async t => {
  const f = await installation(t);
  fs.rmSync(path.join(f.dist, 'MixClient.jar'));
  const report = await f.api.verifyInstallation({ distDir: f.dist, repair: true });
  assert.equal(report.remaining, 1);
  assert.equal(report.issues.find(issue => issue.path === 'Mix Client/MixClient.jar').repairable, false);
  assert.equal(fs.existsSync(path.join(f.dist, 'MixClient.jar')), false);
});

test('data and Minecraft directories follow MIXCLIENT_DATA_HOME, then XDG_DATA_HOME on Linux', t => {
  const keys = ['MIXCLIENT_DATA_HOME', 'APPDATA', 'XDG_DATA_HOME'];
  const saved = Object.fromEntries(keys.map(key => [key, process.env[key]]));
  t.after(() => {
    for (const key of keys) {
      if (saved[key] === undefined) delete process.env[key]; else process.env[key] = saved[key];
    }
  });
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'opencode', 'mix-dirs-'));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));

  process.env.MIXCLIENT_DATA_HOME = root;
  assert.equal(minecraft.dataDir(), path.join(root, '.mixclient'));
  assert.equal(minecraft.minecraftDir(), path.join(root, '.minecraft'));

  delete process.env.MIXCLIENT_DATA_HOME;
  if (process.platform === 'linux') {
    const xdg = path.join(root, 'xdg');
    process.env.XDG_DATA_HOME = xdg;
    assert.equal(minecraft.dataDir(), path.join(xdg, 'mixclient'));
    delete process.env.XDG_DATA_HOME;
    assert.equal(minecraft.dataDir(), path.join(os.homedir(), '.local', 'share', 'mixclient'));
  }
});

test('Forge verify uses pinned SHA-1 checksums for legacy 1.8.9 libraries missing metadata hashes', async t => {
  const forge = await import('../../launcher-desktop/electron/forge.js');
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-forge-pin-'));
  const previousAppData = process.env.APPDATA;
  const previousPortable = process.env.MIXCLIENT_DATA_HOME;
  process.env.MIXCLIENT_DATA_HOME = dir;
  t.after(() => {
    if (previousAppData === undefined) delete process.env.APPDATA; else process.env.APPDATA = previousAppData;
    if (previousPortable === undefined) delete process.env.MIXCLIENT_DATA_HOME; else process.env.MIXCLIENT_DATA_HOME = previousPortable;
    fs.rmSync(dir, { recursive: true, force: true });
  });

  // Verify the pinned table covers every frozen 1.8.9 Forge library.
  assert.ok(Object.keys(forge.PINNED_LIBRARIES).length >= 17);
  for (const [name, entry] of Object.entries(forge.PINNED_LIBRARIES)) {
    assert.match(entry.sha1, /^[0-9a-f]{40}$/, `invalid pinned sha1 for ${name}`);
    assert.ok(Number.isSafeInteger(entry.size) && entry.size > 0, `invalid pinned size for ${name}`);
  }

  // Write a legacy Forge profile WITHOUT downloads.artifact.sha1 on a pinned library and a corrupted jar.
  const versionDir = path.join(dir, '.minecraft', 'versions', forge.FORGE_ID);
  fs.mkdirSync(versionDir, { recursive: true });
  const forgeLib = `net.minecraftforge:forge:${forge.FORGE_VERSION}:universal`;
  const lzmaLib = 'lzma:lzma:0.0.1';
  fs.writeFileSync(path.join(versionDir, `${forge.FORGE_ID}.json`), JSON.stringify({
    id: forge.FORGE_ID,
    libraries: [
      { name: forgeLib, url: 'https://maven.minecraftforge.net/' },
      { name: lzmaLib }
    ]
  }));
  const lzmaPath = path.join(dir, '.minecraft', 'libraries', 'lzma', 'lzma', '0.0.1', 'lzma-0.0.1.jar');
  fs.mkdirSync(path.dirname(lzmaPath), { recursive: true });
  fs.writeFileSync(lzmaPath, Buffer.alloc(forge.PINNED_LIBRARIES[lzmaLib].size, 0x42));

  const report = await forge.verify({ repair: false });
  assert.equal(report.checked, 2);
  assert.equal(report.unverified, 0, 'pinned legacy Forge libraries must be hash-verified, not unverified');
  assert.equal(report.remaining, 2, 'missing forge jar and equal-sized corrupt lzma jar must both fail pinned SHA-1');
});
