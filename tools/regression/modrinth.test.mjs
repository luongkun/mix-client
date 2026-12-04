import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import * as modrinth from '../../launcher-desktop/electron/modrinth.js';
import { createTrayController } from '../../launcher-desktop/electron/tray.js';

function fakeZipJar(content = 'mix-mod-fixture') {
  // Minimal valid ZIP local file header (PK\x03\x04) + payload
  return Buffer.concat([Buffer.from([0x50, 0x4b, 0x03, 0x04, 0x14, 0x00, 0x00, 0x00]), Buffer.from(content, 'utf8')]);
}

function digest(bytes, algo) {
  return crypto.createHash(algo).update(bytes).digest('hex');
}

async function startMockModrinth(t, handler) {
  const server = http.createServer(handler);
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(() => new Promise(resolve => server.close(resolve)));
  const { port } = server.address();
  return `http://127.0.0.1:${port}/v2`;
}

test('modrinth.searchMods enforces 1.8.9 + forge facets and sanitizes icon URLs', async t => {
  let seenUrl;
  const apiBase = await startMockModrinth(t, (req, res) => {
    seenUrl = new URL(req.url, 'http://127.0.0.1');
    res.setHeader('Content-Type', 'application/json');
    res.end(JSON.stringify({
      total_hits: 2,
      offset: 0,
      limit: 10,
      hits: [
        {
          project_id: 'patcher189',
          slug: 'patcher',
          title: 'Patcher',
          description: '1.8.9 QoL mod',
          author: 'Sk1er',
          icon_url: 'https://cdn.modrinth.com/data/patcher189/icon.png',
          downloads: 123456,
          categories: ['forge', 'optimization']
        },
        {
          project_id: 'badicon1',
          slug: 'bad-icon',
          title: 'Bad Icon Mod',
          description: 'Uses insecure icon',
          author: 'Dev',
          icon_url: 'http://insecure.example/icon.png',
          downloads: 10
        }
      ]
    }));
  });

  const result = await modrinth.searchMods('patcher', { sort: 'downloads', limit: 10, offset: 0, apiBase });
  assert.equal(result.ok, true);
  assert.equal(result.totalHits, 2);
  assert.equal(result.hits.length, 2);
  assert.equal(result.hits[0].iconUrl, 'https://cdn.modrinth.com/data/patcher189/icon.png');
  assert.equal(result.hits[1].iconUrl, '', 'non-HTTPS icon URLs must be stripped');
  assert.equal(seenUrl.pathname, '/v2/search');
  assert.deepEqual(JSON.parse(seenUrl.searchParams.get('facets')), [
    ['versions:1.8.9'],
    ['categories:forge'],
    ['project_type:mod']
  ]);
  assert.equal(seenUrl.searchParams.get('index'), 'downloads');
  assert.equal(seenUrl.searchParams.get('query'), 'patcher');
});

test('modrinth.installMod verifies SHA-512, installs JAR, reports dependencies, and deduplicates repeat installs', async t => {
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'mix-modrinth-'));
  t.after(() => fs.rmSync(work, { recursive: true, force: true }));
  const jarBytes = fakeZipJar('patcher-1.8.9-build');
  const sha1 = digest(jarBytes, 'sha1');
  const sha512 = digest(jarBytes, 'sha512');

  let baseRef = '';
  const apiBase = await startMockModrinth(t, (req, res) => {
    const url = new URL(req.url, 'http://127.0.0.1');
    if (url.pathname === '/v2/project/patcher189/version') {
      assert.deepEqual(JSON.parse(url.searchParams.get('game_versions')), ['1.8.9']);
      assert.deepEqual(JSON.parse(url.searchParams.get('loaders')), ['forge']);
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify([{
        id: 'ver001',
        name: 'Patcher 1.8.9',
        version_number: '1.8.9-1.0',
        version_type: 'release',
        files: [{
          filename: 'Patcher-1.8.9.jar',
          url: `${baseRef}/files/Patcher-1.8.9.jar`,
          primary: true,
          size: jarBytes.length,
          hashes: { sha1, sha512 }
        }],
        dependencies: [{ project_id: 'essentialLib', dependency_type: 'required' }]
      }]));
      return;
    }
    if (url.pathname === '/v2/projects') {
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify([{ id: 'essentialLib', slug: 'essential-lib', title: 'Essential Lib' }]));
      return;
    }
    if (url.pathname === '/v2/files/Patcher-1.8.9.jar') {
      res.setHeader('Content-Type', 'application/java-archive');
      res.end(jarBytes);
      return;
    }
    res.statusCode = 404;
    res.end();
  });
  baseRef = apiBase;

  const first = await modrinth.installMod({ projectId: 'patcher189', gameDir: work, apiBase });
  assert.equal(first.ok, true);
  assert.equal(first.alreadyInstalled, false);
  assert.equal(first.installed, 'Patcher-1.8.9.jar');
  assert.equal(first.requiredDependencies.length, 1);
  assert.equal(first.requiredDependencies[0].title, 'Essential Lib');
  assert.ok(fs.existsSync(path.join(work, 'mods', 'Patcher-1.8.9.jar')));

  // Second install with same hash recognizes already installed without duplicating
  const second = await modrinth.installMod({ projectId: 'patcher189', gameDir: work, apiBase });
  assert.equal(second.ok, true);
  assert.equal(second.alreadyInstalled, true);
  assert.equal(fs.readdirSync(path.join(work, 'mods')).length, 1);
});

test('modrinth.installMod rejects SHA-512 mismatch and leaves no corrupt file behind', async t => {
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'mix-modrinth-bad-'));
  t.after(() => fs.rmSync(work, { recursive: true, force: true }));
  const jarBytes = fakeZipJar('tampered-payload');
  const sha1 = digest(jarBytes, 'sha1');
  const wrongSha512 = '0'.repeat(128);

  let baseRef = '';
  const apiBase = await startMockModrinth(t, (req, res) => {
    const url = new URL(req.url, 'http://127.0.0.1');
    if (url.pathname === '/v2/project/tampered1/version') {
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify([{
        id: 'verBad',
        name: 'Tampered',
        version_number: '1.0',
        version_type: 'release',
        files: [{
          filename: 'Tampered.jar',
          url: `${baseRef}/files/Tampered.jar`,
          primary: true,
          size: jarBytes.length,
          hashes: { sha1, sha512: wrongSha512 }
        }]
      }]));
      return;
    }
    if (url.pathname === '/v2/files/Tampered.jar') {
      res.end(jarBytes);
      return;
    }
    res.statusCode = 404;
    res.end();
  });
  baseRef = apiBase;

  await assert.rejects(
    modrinth.installMod({ projectId: 'tampered1', gameDir: work, apiBase }),
    /SHA-512 checksum mismatch/
  );
  assert.deepEqual(fs.readdirSync(path.join(work, 'mods')), [], 'corrupt or temp files must not remain in mods/');
});

test('modrinth.installMod rejects non-ZIP downloads and invalid project IDs', async t => {
  const work = fs.mkdtempSync(path.join(os.tmpdir(), 'mix-modrinth-nonzip-'));
  t.after(() => fs.rmSync(work, { recursive: true, force: true }));
  await assert.rejects(modrinth.installMod({ projectId: '../escape', gameDir: work }), /Invalid Modrinth project ID/);

  const htmlBytes = Buffer.from('<html>not a jar</html>', 'utf8');
  let baseRef = '';
  const apiBase = await startMockModrinth(t, (req, res) => {
    const url = new URL(req.url, 'http://127.0.0.1');
    if (url.pathname === '/v2/project/htmlmod/version') {
      res.setHeader('Content-Type', 'application/json');
      res.end(JSON.stringify([{
        id: 'verHtml',
        name: 'Fake',
        version_number: '1.0',
        version_type: 'release',
        files: [{
          filename: 'Fake.jar',
          url: `${baseRef}/files/Fake.jar`,
          primary: true,
          size: htmlBytes.length,
          hashes: { sha1: digest(htmlBytes, 'sha1'), sha512: digest(htmlBytes, 'sha512') }
        }]
      }]));
      return;
    }
    if (url.pathname === '/v2/files/Fake.jar') {
      res.end(htmlBytes);
      return;
    }
    res.statusCode = 404;
    res.end();
  });
  baseRef = apiBase;

  await assert.rejects(
    modrinth.installMod({ projectId: 'htmlmod', gameDir: work, apiBase }),
    /not a valid JAR archive/
  );
  assert.deepEqual(fs.readdirSync(path.join(work, 'mods')), []);
});

test('createTrayController builds menu, restores on click, routes shortcuts, and destroys cleanly', () => {
  const events = [];
  let visible = true;
  let running = false;
  let lastTemplate = [];
  let lastTooltip = '';
  let destroyed = false;
  const listeners = new Map();

  class FakeTray {
    constructor(icon) { this.icon = icon; }
    on(event, fn) { listeners.set(event, fn); }
    setToolTip(tip) { lastTooltip = tip; }
    setContextMenu(menu) { lastTemplate = menu; }
    isDestroyed() { return destroyed; }
    destroy() { destroyed = true; }
  }
  const FakeMenu = { buildFromTemplate: template => template };
  const FakeNativeImage = { createEmpty: () => ({ empty: true }), createFromPath: () => ({ isEmpty: () => false, resize: () => ({ resized: true }) }) };

  const tray = createTrayController({
    Tray: FakeTray,
    Menu: FakeMenu,
    nativeImage: FakeNativeImage,
    rootDir: os.tmpdir(),
    onShow: () => { visible = true; events.push('show'); },
    onHide: () => { visible = false; events.push('hide'); },
    onNavigate: target => events.push(`nav:${target}`),
    onOpenGameDir: () => events.push('game-dir'),
    onQuit: () => events.push('quit'),
    isVisible: () => visible,
    isGameRunning: () => running,
    existsSync: () => false
  });

  assert.equal(tray.isActive(), true);
  assert.equal(lastTooltip, 'Mix Client Launcher');
  assert.ok(lastTemplate.some(item => item.label === 'Hide Launcher'));

  // Clicking Hide updates state; notifyHidden updates tooltip & switches menu to Show Launcher
  lastTemplate.find(item => item.label === 'Hide Launcher').click();
  running = true;
  tray.notifyHidden();
  assert.equal(lastTooltip, 'Mix Client — Game running');
  assert.ok(lastTemplate.some(item => item.label === 'Show Launcher'));

  // Clicking tray icon restores window
  listeners.get('click')();
  lastTemplate.find(item => item.label === 'Open Launch Center').click();
  lastTemplate.find(item => item.label === 'Open Game Folder').click();
  lastTemplate.find(item => item.label === 'Quit').click();

  assert.deepEqual(events, ['hide', 'show', 'nav:launch-center', 'game-dir', 'quit']);

  tray.destroy();
  assert.equal(tray.isActive(), false);

  // Degrades safely when Tray is unavailable
  const noop = createTrayController({});
  assert.equal(noop.isActive(), false);
  noop.update();
  noop.notifyHidden();
  noop.destroy();
});
