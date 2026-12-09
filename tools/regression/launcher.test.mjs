import assert from 'node:assert/strict';
import { EventEmitter } from 'node:events';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { PassThrough } from 'node:stream';
import test from 'node:test';
import { fileURLToPath, pathToFileURL } from 'node:url';
import vm from 'node:vm';
import { transform } from '../../launcher-desktop/node_modules/esbuild/lib/main.js';
import * as profiles from '../../launcher-desktop/electron/profiles.js';
import * as sessionStorage from '../../launcher-desktop/electron/session-storage.js';
import * as launchCenter from '../../launcher-desktop/electron/launch-center.js';
import * as logTail from '../../launcher-desktop/electron/log-tail.js';
import * as backupModule from '../../launcher-desktop/electron/backups.js';
import * as downloads from '../../launcher-desktop/electron/downloads.js';
import * as profileService from '../../launcher-desktop/electron/profile-service.js';
import * as safeFiles from '../../launcher-desktop/electron/safe-files.js';
import * as compatibility from '../../launcher-desktop/electron/mod-compatibility.js';
import * as portableModule from '../../launcher-desktop/electron/portable.js';
import * as serversModule from '../../launcher-desktop/electron/servers.js';
import * as serverStatusModule from '../../launcher-desktop/electron/server-status.js';
import * as updatePolicy from '../../launcher-desktop/electron/update-policy.js';
import * as updateModule from '../../launcher-desktop/electron/update.js';
import * as updateSessionModule from '../../launcher-desktop/electron/update-session.js';
import * as javaRuntime from '../../launcher-desktop/electron/java-runtime.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const mainFile = path.join(root, 'launcher-desktop/electron/main.js');

function deferred() {
  let resolve;
  const promise = new Promise(done => { resolve = done; });
  return { promise, resolve };
}

async function sourceModule(file, source, context, mocks) {
  const module = new vm.SourceTextModule(source, {
    context,
    identifier: file,
    initializeImportMeta(meta) { meta.url = pathToFileURL(file).href; }
  });
  const dependencies = new Map();
  await module.link(async specifier => {
    if (!dependencies.has(specifier)) {
      const exports = mocks[specifier] ?? await import(specifier);
      const dependency = new vm.SyntheticModule(Object.keys(exports), function () {
        for (const [name, value] of Object.entries(exports)) {
          this.setExport(name, value);
        }
      }, { context });
      dependencies.set(specifier, dependency);
    }
    return dependencies.get(specifier);
  });
  await module.evaluate();
  return module.namespace;
}

async function launcher(t, overrides = {}) {
  const tempRoot = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(tempRoot, { recursive: true });
  const work = fs.mkdtempSync(path.join(tempRoot, 'mix-regression-'));
  const dist = path.join(work, 'dist');
  fs.mkdirSync(dist);
  fs.writeFileSync(path.join(dist, 'MixClient-Launcher.jar'), 'fixture');
  const children = [];
  const handlers = new Map();
  const messages = [];
  const window = {
    isDestroyed: () => false, hides: 0, shows: 0,
    hide() { this.hides++; }, show() { this.shows++; },
    webContents: { send(channel, payload) { messages.push({ channel, payload }); } }
  };
  let spawnFailure = false;
  const spawn = () => {
    const child = new EventEmitter();
    child.exitCode = null;
    child.signalCode = null;
    child.stdin = new PassThrough();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
    child.on('exit', code => child.emit('close', code));
    children.push(child);
    queueMicrotask(() => child.emit(spawnFailure ? 'error' : 'spawn',
      ...(spawnFailure ? [new Error('Java executable not found')] : [])));
    return child;
  };
  const electron = {
    app: {
      isPackaged: false,
      getPath: () => work,
      getVersion: () => 'test',
      whenReady: () => new Promise(() => {}),
      on() {},
      ...overrides.app
    },
    BrowserWindow: class {},
    dialog: { showMessageBox: async () => ({ response: 1 }), ...overrides.dialog },
    ipcMain: { handle(channel, handler) { handlers.set(channel, handler); } },
    Menu: overrides.Menu ?? { buildFromTemplate: template => template },
    nativeImage: overrides.nativeImage ?? { createFromPath: () => ({ isEmpty: () => true }), createEmpty: () => ({}) },
    Tray: overrides.Tray,
    safeStorage: {
      isEncryptionAvailable: () => true,
      encryptString: value => Buffer.from(`encrypted:${value}`),
      decryptString: value => {
        assert.ok(value.toString().startsWith('encrypted:'));
        return value.toString().slice('encrypted:'.length);
      },
      ...overrides.safeStorage
    },
    shell: { ...overrides.shell }
  };
  const context = vm.createContext({
    console, Buffer, setTimeout, clearTimeout, AbortController, DOMException, URL,
    /* The suite drives the Windows delivery/update flows; pin the sandbox platform
       so installer expectations stay valid when the suite runs on Linux/macOS. */
    process: { ...process, platform: 'win32', resourcesPath: work, env: { ...process.env, MIXCLIENT_DIST: dist, MIXCLIENT_UPDATE_URL: '' } }
  });
  const source = fs.readFileSync(mainFile, 'utf8')
    + '\nexport { launch, readState, writeState, saveSession, readSession, beginLogin, cancelLogin, signOut, sealSession, unsealSession, applyUpdate, runAutoUpdate, verifyFiles, cancelRuntime, center, updateSession };'
    + '\nexport function setTestWindow(value) { win = value; }';
  const api = await sourceModule(mainFile, source, context, {
    electron,
    'node:fs': { default: { ...fs, readFileSync(file, ...args) {
      if (file === path.join(root, 'launcher-desktop/electron/update-config.json')) return JSON.stringify({ updateUrl: '' });
      return fs.readFileSync(file, ...args);
    } } },
    'node:child_process': { spawn },
    './auth.js': { ensureSession: async value => value, ...overrides.auth },
    './forge.js': { status: () => ({}), ensure: async () => {}, verify: async () => ({ checked: 1, repaired: 0, remaining: 0, unverified: 0, total: 1, issues: [] }), FORGE_VERSION: 'fixture', ...overrides.forge },
    './minecraft.js': { ensureInstalled: async () => {}, dataDir: () => work, gameDir: () => path.join(work, 'game'), installationStatus: () => ({}),
      verifyInstallation: async () => ({ checked: 1, repaired: 0, remaining: 0, unverified: 0, total: 1, issues: [] }), ...overrides.minecraft },
    './mods.js': { ensureOptiFine: () => null, modsDir: (game) => path.join(game ?? path.join(work, 'game'), 'mods'), list: (game) => ({ mods: [], dir: path.join(game ?? path.join(work, 'game'), 'mods') }), applySelection() {}, ...overrides.mods },
    './modrinth.js': { searchMods: async () => ({ ok: true, hits: [], totalHits: 0 }), projectVersions: async () => [], installMod: async () => ({ ok: true, installed: 'fixture.jar', mods: [], dir: work }), ...overrides.modrinth },
    './tray.js': { createTrayController: () => ({ update() {}, notifyHidden() {}, destroy() {}, isActive: () => false }), ...overrides.tray },
    './launcher-update.js': { pending: () => null, attempted: () => false, lastAttempt: () => null, clear() {}, ...overrides.launcherUpdate },
    './installer-update.js': { pending: () => null, lastAttempt: () => null, attempted: () => false, clear() {}, ...overrides.installerUpdate },
    './update-policy.js': { ...updatePolicy,
      launcherDelivery: (value, opts = {}) => updatePolicy.launcherDelivery(value, { platform: 'win32', ...opts }) },
    './update-session.js': updateSessionModule,
    './skins.js': {},
    './cosmetics.js': { wardrobeState: async () => ({ capes: [], cape: 'None', wings: [], wingsEquipped: null }),
      setCape: async (_gameDir, _jar, name) => ({ capes: [], cape: name ?? 'None' }),
      setWings: async (_gameDir, id) => ({ wings: [], wingsEquipped: id ?? null }), ...overrides.cosmetics },
    './update.js': { ...updateModule, localVersion: () => '1.8.12', ...overrides.updater },
    './profiles.js': profiles,
    './session-storage.js': sessionStorage,
    './launch-center.js': launchCenter,
    './log-tail.js': logTail,
    './backups.js': backupModule,
    './downloads.js': downloads,
    './profile-service.js': profileService,
    './safe-files.js': safeFiles,
    './mod-compatibility.js': compatibility,
    './portable.js': { ...portableModule, ...overrides.portable },
    './servers.js': serversModule,
    './server-status.js': serverStatusModule,
    './java-runtime.js': { ...javaRuntime, inspectJava: async executable => ({ executable, version: '1.8.0_fixture', arch: 'amd64' }), ...overrides.java }
  });
  api.setTestWindow(window);
  t.after(async () => {
    api.updateSession.dispose();
    for (const child of children) child.emit('close', 0);
    await new Promise(resolve => setImmediate(resolve));
    await new Promise(resolve => setTimeout(resolve, 20));
    fs.rmSync(work, { recursive: true, force: true });
  });
  return { api, work, children, window, handlers, messages, failSpawn(value) { spawnFailure = value; } };
}

test('badge selection shares a cosmetic-only file with the game and survives unrelated settings saves', async t => {
  const f = await launcher(t);
  f.api.writeState({ badge: 'founder' });
  const file = path.join(f.work, 'badge.json');
  assert.deepEqual(JSON.parse(fs.readFileSync(file, 'utf8')), { badge: 'founder' });
  fs.writeFileSync(file, JSON.stringify({ badge: 'champion' }));
  assert.equal(f.api.readState().badge, 'champion');
  assert.equal(f.api.writeState({ ramMb: 3072 }).badge, 'champion');
  assert.equal(JSON.parse(fs.readFileSync(file, 'utf8')).badge, 'champion');
  f.api.writeState({ badge: null });
  assert.equal(f.api.readState().badge, null);
  assert.deepEqual(JSON.parse(fs.readFileSync(file, 'utf8')), { badge: null });
  assert.throws(() => f.api.writeState({ badge: 'invalid' }), /Unknown badge/);
});

test('launch stdin carries the validated badge selection and shared state path', async t => {
  const f = await launcher(t);
  f.api.writeState({ badge: 'beta' });
  assert.equal((await f.api.launch()).ok, true);
  const config = JSON.parse(f.children[0].stdin.read().toString());
  assert.equal(config.badge, 'beta');
  assert.equal(config.badgeFile, path.join(f.work, 'badge.json'));
});

test('Play refuses a second launch while downloads are in flight', async t => {
  const install = deferred();
  const started = deferred();
  let installs = 0;
  const fixture = await launcher(t, { minecraft: { ensureInstalled: () => {
    installs++;
    started.resolve();
    return install.promise;
  } } });
  const first = fixture.api.launch({ loader: 'forge' });
  await started.promise;
  const second = await fixture.api.launch({ loader: 'forge' });
  assert.equal(second.ok, false);
  assert.match(second.message, /prepared/);
  assert.equal(installs, 1);
  install.resolve();
  assert.equal((await first).ok, true);
  assert.equal(fixture.children.length, 1);
  assert.equal((await fixture.api.launch()).ok, false);
});

test('a failed preparation releases the Play lock for retry', async t => {
  let fail = true;
  const fixture = await launcher(t, { minecraft: { ensureInstalled: async () => {
    if (fail) throw new Error('Download failed');
  } } });
  assert.match((await fixture.api.launch()).message, /Download failed/);
  fail = false;
  assert.equal((await fixture.api.launch()).ok, true);
});

test('Quick Connect uses saved profile/runtime and validated host/port through the standard launch path', async t => {
  const f = await launcher(t);
  const base = f.api.readState().profiles[0];
  const created = await f.handlers.get('profiles:change')(null, { operation: 'duplicate', id: base.id, name: 'Server profile', instance: 'isolated' });
  const profile = created.state.profiles.find(profile => profile.name === 'Server profile');
  await f.handlers.get('profiles:change')(null, { operation: 'edit', id: profile.id, runtime: { ramMb: 4096, loader: 'forge' } });
  const list = await f.handlers.get('servers:change')(null, { operation: 'save', name: 'Local QA', address: '[::1]:25566', profileId: profile.id });
  const result = await f.handlers.get('servers:connect')(null, { id: list.favorites[0].id });
  assert.equal(result.ok, true);
  const config = JSON.parse(f.children[0].stdin.read().toString());
  assert.equal(config.server, '::1');
  assert.equal(config.port, 25566);
  assert.equal(config.profile, 'Server profile');
  assert.equal(config.ramMb, 4096);
  assert.equal(config.isolated, true);
  assert.equal(f.api.readState().activeProfile, profile.name);
  assert.equal(f.api.center().snapshot().job.server, '[::1]:25566');
  assert.equal((await f.handlers.get('servers:connect')(null, { id: list.favorites[0].id })).ok, false);
});

test('invalid Quick Connect requests fail before spawning Java or contacting an endpoint', async t => {
  const f = await launcher(t);
  assert.equal((await f.api.launch({ server: 'https://invalid.example' })).ok, false);
  assert.equal((await f.api.launch({ server: 'host', port: 0 })).ok, false);
  assert.equal((await f.handlers.get('servers:connect')(null, { id: 'missing' })).ok, false);
  assert.equal(f.children.length, 0);
});

test('Java spawn failure is reported and does not block the next launch', async t => {
  const fixture = await launcher(t);
  fixture.failSpawn(true);
  const failed = await fixture.api.launch();
  assert.equal(failed.ok, false);
  assert.match(failed.message, /Java executable not found/);
  fixture.failSpawn(false);
  assert.equal((await fixture.api.launch()).ok, true);
  fixture.children[0].emit('exit', 1);
  assert.equal((await fixture.api.launch()).ok, false, 'stale exit must not forget the running child');
});

test('legacy OptiFine settings and the retired Fabric loader migrate cleanly to Forge', async t => {
  const fixture = await launcher(t);
  const file = path.join(fixture.work, 'launcher.json');
  fs.writeFileSync(file, JSON.stringify({ forge: false, optifine: true }));
  assert.equal(fixture.api.readState().loader, 'forge');
  assert.equal(JSON.parse(fs.readFileSync(file)).loader, 'forge');
  fs.writeFileSync(file, JSON.stringify({ loader: 'optifine', ramMb: 3072 }));
  assert.equal(fixture.api.readState().loader, 'forge');
  /* Fabric was dropped: a saved config pointing at it folds into Forge instead of
     leaving the install on a loader that no longer ships. */
  fs.writeFileSync(file, JSON.stringify({ loader: 'fabric', ramMb: 3072 }));
  assert.equal(fixture.api.readState().loader, 'forge');
});

test('rotated refresh tokens are saved to the account list as well as the active session', async t => {
  const previous = { name: 'Fixture', uuid: 'fixture-uuid', accessToken: 'old', refreshToken: 'old-refresh' };
  const refreshed = { ...previous, accessToken: 'new', refreshToken: 'rotated-refresh' };
  const fixture = await launcher(t, { auth: { ensureSession: async () => refreshed } });
  fixture.api.saveSession(previous);
  const file = path.join(fixture.work, 'accounts.json');
  fs.writeFileSync(file, JSON.stringify({ selectedId: 'microsoft:fixture', accounts: [{
    id: 'microsoft:fixture', name: previous.name, uuid: previous.uuid,
    type: 'microsoft', sealed: Buffer.from(`encrypted:${JSON.stringify(previous)}`).toString('base64')
  }] }));
  assert.equal((await fixture.api.launch()).ok, true);
  assert.equal(fixture.api.readSession().refreshToken, 'rotated-refresh');
  const stored = JSON.parse(fs.readFileSync(file)).accounts[0];
  assert.equal(JSON.parse(Buffer.from(stored.sealed.slice('os:v1:'.length), 'base64').toString().slice(10)).refreshToken,
    'rotated-refresh');
});

test('failed Microsoft refresh never falls through to an offline launch', async t => {
  const fixture = await launcher(t, { auth: { ensureSession: async () => {
    throw new Error('Refresh token rejected');
  } } });
  fixture.api.saveSession({
    name: 'Fixture', uuid: 'fixture-uuid', accessToken: 'fixture-expired-access-token', refreshToken: 'fixture-invalid-refresh-token'
  });
  const result = await fixture.api.launch();
  assert.equal(result.ok, false);
  assert.match(result.message, /Refresh token rejected/);
  assert.deepEqual(fixture.children, []);
});

test('signing out during refresh does not restore the old session or start the game', async t => {
  const refresh = deferred();
  const fixture = await launcher(t, { auth: { ensureSession: () => refresh.promise } });
  fixture.api.saveSession({ name: 'Fixture', uuid: 'fixture-uuid', accessToken: 'old' });
  const pending = fixture.api.launch();
  fixture.api.signOut();
  refresh.resolve({ name: 'Fixture', uuid: 'fixture-uuid', accessToken: 'new' });
  const result = await pending;
  assert.equal(result.ok, false);
  assert.match(result.message, /Account changed/);
  assert.equal(fixture.api.readSession(), null);
  assert.equal(fixture.children.length, 0);
});

test('changing accounts during installation does not launch with the previous account', async t => {
  const install = deferred();
  const fixture = await launcher(t, { minecraft: { ensureInstalled: () => install.promise } });
  fixture.api.saveSession({ name: 'First', uuid: 'first-uuid', offline: true });
  const pending = fixture.api.launch();
  fixture.api.saveSession({ name: 'Second', uuid: 'second-uuid', offline: true });
  install.resolve();
  assert.equal((await pending).ok, false);
  assert.equal(fixture.api.readSession().name, 'Second');
  assert.equal(fixture.children.length, 0);
});

for (const action of ['cancelLogin', 'signOut']) {
  test(`${action} ignores a late OAuth result instead of logging back in`, async t => {
    const login = deferred();
    const fixture = await launcher(t, { auth: { loginWindow: () => login.promise } });
    await fixture.api.beginLogin();
    fixture.api[action]();
    login.resolve({ name: 'Late', uuid: 'late-uuid', accessToken: 'fixture' });
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(fixture.api.readSession(), null);
    assert.equal(fs.existsSync(path.join(fixture.work, 'accounts.json')), false);
  });
}

async function renderer(api, page = 'home') {
  const file = path.join(root, 'launcher-desktop/src/App.jsx');
  const { code } = await transform(fs.readFileSync(file, 'utf8'), { loader: 'jsx', jsx: 'automatic' });
  const states = [];
  const effects = [];
  let index = 0;
  const element = (type, props) => ({ type, props });
  const context = vm.createContext({
    window: { mixclient: api, addEventListener() {}, removeEventListener() {} },
    document: { documentElement: { dataset: {} } },
    localStorage: { setItem() {}, getItem: () => null }
  });
  const imports = [...fs.readFileSync(file, 'utf8').matchAll(/import \w+ from '([^']+)';/g)];
  const components = Object.fromEntries(imports.map(match => [match[1], { default: match[1] }]));
  const module = await sourceModule(file, code, context, {
    ...components,
    react: {
      lazy: () => 'lazy', Suspense: 'suspense', useEffect: effect => { effects.push(effect); },
      useRef: value => ({ current: value }),
      useState: initial => {
        const slot = index++;
        states[slot] = slot === 0 ? page : slot === 1 ? { activeProfile: 'Default', ramMb: 2048 } : initial;
        return [states[slot], value => { states[slot] = typeof value === 'function' ? value(states[slot]) : value; }];
      }
    },
    'react/jsx-runtime': { jsx: element, jsxs: element }
  });
  const tree = module.default();
  function find(node, component) {
    if (!node || typeof node !== 'object') return null;
    if (Array.isArray(node)) return node.map(child => find(child, component)).find(Boolean);
    if (node.type === component) return node;
    return find(node.props?.children, component);
  }
  return { launch: find(tree, './views/HomeView.tsx')?.props.onLaunch, states, effects,
    props: component => find(tree, component)?.props };
}

test('renderer leaves the loading screen and reports an initial state IPC failure', async () => {
  const subscriptions = Object.fromEntries([
    'onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'
  ].map(name => [name, () => () => {}]));
  const fixture = await renderer({
    ...subscriptions,
    state: async () => { throw new Error('State unavailable'); }
  });
  fixture.effects[2](); /* state-load effect: color-mode and badge-refresh effects run first */
  await new Promise(resolve => setImmediate(resolve));
  assert.ok(fixture.states[1]);
  assert.equal(fixture.states[1].activeProfile, 'Default');
  assert.equal(fixture.states[8].tone, 'error');
  assert.match(fixture.states[8].text, /State unavailable/);
});

test('renderer recovers the Play button when launch IPC rejects', async () => {
  const fixture = await renderer({ launch: async () => { throw new Error('IPC disconnected'); } });
  await fixture.launch();
  assert.equal(fixture.states[9], false);
  assert.equal(fixture.states[8].tone, 'error');
  assert.equal(fixture.states[8].text, 'IPC disconnected');
});

test('rapid renderer clicks submit only one launch request', async () => {
  const pending = deferred();
  let launches = 0;
  const fixture = await renderer({ launch: () => { launches++; return pending.promise; } });
  const first = fixture.launch();
  await fixture.launch();
  assert.equal(launches, 1);
  pending.resolve({ ok: true });
  await first;
  assert.equal(fixture.states[9], true, 'Play stays busy until the game exits');
});

test('a saved profile reaches the Java stdin configuration and retains configured memory', async t => {
  const selections = [];
  const fixture = await launcher(t, { mods: { applySelection: files => selections.push([...files]) } });
  fixture.api.writeState({ ramMb: 4096, profiles: [{ name: 'Default' }, { name: 'My Pack', mods: ['fixture.jar'] }], activeProfile: 'My Pack' });
  assert.equal((await fixture.api.launch()).ok, true);
  const config = JSON.parse(fixture.children[0].stdin.read().toString());
  assert.equal(config.profile, 'My Pack');
  assert.equal(config.ramMb, 4096);
  assert.deepEqual(selections.at(-1), ['fixture.jar']);
  assert.equal(fixture.api.readState().activeProfile, 'My Pack');
});

test('profile creation snapshots enabled mods and survives settings reload', async t => {
  const fixture = await launcher(t, { mods: { list: dir => ({ dir: path.join(dir, 'mods'), mods: [
    { name: 'enabled.jar', file: 'enabled.jar', enabled: true }, { name: 'disabled.jar', file: 'disabled.jar.disabled', enabled: false }
  ] }) } });
  fs.mkdirSync(path.join(fixture.work, 'game/mods'), { recursive: true });
  fs.writeFileSync(path.join(fixture.work, 'game/mods/enabled.jar'), 'fixture-mod');
  const result = await fixture.handlers.get('profiles:save')(null, { name: 'Pack One', note: 'Fixture summary' });
  const stored = JSON.parse(JSON.stringify(result.state));
  assert.deepEqual(stored.profiles.find(entry => entry.name === 'Pack One').mods, ['enabled.jar']);
  assert.equal(fixture.api.readState().activeProfile, 'Pack One');
  assert.equal(fixture.api.readState().profiles[1].note, 'Fixture summary');
});

test('invalid profile paths and memory are refused before downloading or spawning', async t => {
  let installs = 0;
  const fixture = await launcher(t, { minecraft: { ensureInstalled: async () => { installs++; } } });
  assert.equal((await fixture.api.launch({ profile: '../outside' })).ok, false);
  assert.equal((await fixture.api.launch({ ramMb: -1 })).ok, false);
  assert.equal((await fixture.api.launch({ profile: 'Missing' })).ok, false);
  assert.equal(installs, 0);
  assert.equal(fixture.children.length, 0);
});

test('close-on-launch hides only after spawn and restores the window on exit', async t => {
  const install = deferred();
  const fixture = await launcher(t, { minecraft: { ensureInstalled: () => install.promise } });
  fixture.api.writeState({ closeOnLaunch: true });
  const pending = fixture.api.launch();
  assert.equal(fixture.window.hides, 0);
  install.resolve();
  assert.equal((await pending).ok, true);
  assert.equal(fixture.window.hides, 1);
  fixture.children[0].emit('exit', 0);
  await new Promise(resolve => setTimeout(resolve, 20));
  assert.equal(fixture.window.shows, 1);
});

test('a failed spawn never hides the launcher', async t => {
  const fixture = await launcher(t);
  fixture.api.writeState({ closeOnLaunch: true });
  fixture.failSpawn(true);
  assert.equal((await fixture.api.launch()).ok, false);
  assert.equal(fixture.window.hides, 0);
});

test('manual updates block Play and a second update until the first finishes', async t => {
  const check = deferred();
  let applies = 0;
  const fixture = await launcher(t, { updater: { check: () => check.promise, apply: async () => { applies++; } } });
  fixture.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const update = fixture.api.applyUpdate({ parts: 'game' });
  assert.match((await fixture.api.launch()).message, /update is in progress/);
  await assert.rejects(fixture.api.applyUpdate(), /already in progress/);
  check.resolve({ version: '1.8.13', files: [] });
  assert.equal((await update).ok, true);
  assert.equal(applies, 1);
  assert.equal((await fixture.api.launch()).ok, true);
});

test('an update cannot start while game preparation is in flight', async t => {
  const install = deferred();
  const fixture = await launcher(t, { minecraft: { ensureInstalled: () => install.promise }, updater: {
    check: async () => ({ version: '1.8.13', files: [] })
  } });
  /* Updates are always automatic now (no settings toggle): the launch may
     already be running its before-Play check, so applyUpdate must refuse
     either because an update is running or because the game is busy. */
  fixture.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const game = fixture.api.launch();
  await assert.rejects(fixture.api.applyUpdate(), /Close Minecraft|already in progress/);
  await fixture.api.runAutoUpdate();
  install.resolve();
  assert.equal((await game).ok, true);
});

test('Play checks signed updates and commits the client before Minecraft preparation', async t => {
  const order = [];
  let version = '1.8.12';
  const f = await launcher(t, { updater: {
    localVersion: () => version,
    check: async (_url, options) => {
      assert.equal(options.allowCached, true);
      assert.ok(options.signal);
      order.push('check');
      return { version: '1.8.13', files: [] };
    },
    apply: async (_update, _dist, _progress, signal) => { assert.equal(signal.aborted, false); order.push('apply'); version = '1.8.13'; }
  }, minecraft: { ensureInstalled: async () => { order.push('minecraft'); } } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  assert.equal((await f.api.launch()).ok, true);
  assert.deepEqual(order, ['check', 'apply', 'minecraft']);
  assert.equal(f.api.center().snapshot().job.kind, 'launch');
});

test('Play verifies managed files at the current version and repairs damaged files', async t => {
  let repaired = false;
  const f = await launcher(t, { updater: {
    check: async () => ({ version: '1.8.12', files: [] }),
    filesCurrent: async () => false,
    apply: async () => { repaired = true; }
  } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  assert.equal((await f.api.launch()).ok, true);
  assert.equal(repaired, true);
});

test('Play keeps the installed client on a failed feed check and never downgrades a newer client', async t => {
  let fail = true;
  const f = await launcher(t, { updater: {
    check: async () => { if (fail) throw new TypeError('fetch failed'); return { version: '1.8.5', files: [] }; },
    apply: async () => { throw new Error('An older client must never be installed'); }
  } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  assert.equal((await f.api.launch()).ok, true);
  assert.ok(f.messages.some(event => event.channel === 'update:status' && event.payload.phase === 'offline'));
  f.children[0].emit('close', 0);
  await new Promise(resolve => setTimeout(resolve, 30));
  fail = false;
  assert.equal((await f.api.applyUpdate({ parts: 'game' })).ok, true);
  assert.equal((await f.api.launch()).ok, true);
});

test('cancelling the pre-Play update aborts its fetch and prevents Java spawn', async t => {
  const started = deferred();
  const f = await launcher(t, { updater: { check: (_url, { signal }) => new Promise((_resolve, reject) => {
    signal.addEventListener('abort', () => reject(signal.reason), { once: true });
    started.resolve();
  }) } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const launching = f.api.launch();
  await started.promise;
  assert.equal(f.api.cancelRuntime().ok, true);
  assert.equal((await launching).cancelled, true);
  assert.equal(f.children.length, 0);
});

test('disabling client auto-update still permits launcher checks but never changes game files', async t => {
  let checks = 0;
  const f = await launcher(t, { updater: {
    check: async () => { checks++; return { version: '9.0.0', files: [] }; },
    apply: async () => { throw new Error('Client auto-update is disabled'); }
  } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json', autoUpdate: false });
  assert.equal((await f.api.launch()).ok, true);
  assert.equal(checks, 1);
});

test('restart IPC refuses to close the launcher while Minecraft is active', async t => {
  const f = await launcher(t, { app: { isPackaged: true } });
  assert.equal((await f.api.launch()).ok, true);
  const result = await f.handlers.get('update:restart')();
  assert.equal(result.ok, false);
  assert.match(result.message, /Close Minecraft/);
});

test('a packaged startup stages the signed full installer instead of swapping app files', async t => {
  let pending = null;
  let staged = 0;
  const f = await launcher(t, { app: { isPackaged: true, getVersion: () => '1.9.18' },
    updater: { check: async () => ({ version: '1.8.12', files: [], launcher: {
      version: '1.9.19', mode: 'installer', files: [], installer: { sha256: 'a'.repeat(64), size: 1, url: 'https://fixture.invalid/setup.exe' }
    } }) },
    launcherUpdate: { stage: async () => { throw new Error('ASAR must not be selected'); } },
    installerUpdate: { pending: () => pending, stage: async options => {
      staged++; pending = { kind: 'installer', version: options.version, sha256: options.installer.sha256 }; return pending;
    } }
  });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  await f.api.runAutoUpdate();
  assert.equal(staged, 1);
  const status = f.handlers.get('app:state')().updateStatus;
  assert.equal(status.phase, 'launcher-ready');
  assert.equal(status.kind, 'installer');
});

test('matching app version still requests the installer when the old bundled runtime lacks its new receipt', async t => {
  let stages = 0;
  const f = await launcher(t, { app: { isPackaged: true, getVersion: () => '1.9.19' },
    updater: { check: async () => ({ version: '1.8.12', files: [], launcher: {
      version: '1.9.19', mode: 'installer', files: [], runtime: { electron: '999.0.0' },
      installer: { sha256: 'a'.repeat(64), size: 1, url: 'https://fixture.invalid/setup.exe' }
    } }) },
    installerUpdate: { stage: async options => { stages++; return { kind: 'installer', version: options.version }; } }
  });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  await f.api.runAutoUpdate();
  assert.equal(stages, 1);
});

test('Luka-style launcher-first update does not download the old client or start Minecraft before restart', async t => {
  const events = [];
  let staged;
  const f = await launcher(t, {
    app: { isPackaged: true, getVersion: () => '1.9.19' },
    updater: { check: async () => ({ version: '1.8.13', files: [], launcher: {
      version: '1.9.20', files: [{ path: 'app.asar', sha256: 'a'.repeat(64), size: 1, url: 'https://fixture.invalid/app.asar' }]
    } }), apply: async () => events.push('client-download') },
    launcherUpdate: { pending: () => staged, stage: async options => {
      events.push('launcher-download');
      staged = { kind: 'asar', version: options.version, files: options.files };
      options.onProgress({ bytes: 5, totalBytes: 10, rate: 1 });
      return staged;
    } }
  });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const result = await f.api.launch();
  assert.equal(result.updating, true);
  assert.deepEqual(events, ['launcher-download']);
  assert.equal(f.children.length, 0);
  assert.equal(f.api.center().busy(), false);
  const snapshot = f.handlers.get('update:state')();
  assert.equal(snapshot.pendingLauncher, '1.9.20');
  assert.equal(snapshot.progress.bytes, 5);
  assert.ok(snapshot.revision >= snapshot.status.revision);
});

test('an already staged launcher also postpones pre-Play until automatic restart', async t => {
  const staged = { kind: 'asar', version: '1.9.20', files: [{ sha256: 'a' }] };
  const f = await launcher(t, { app: { isPackaged: true, getVersion: () => '1.9.20' },
    updater: { check: async () => ({ version: '1.8.12', files: [], launcher: { version: '1.9.20', files: [] } }), filesCurrent: async () => true },
    launcherUpdate: { pending: () => staged } });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const result = await f.api.launch();
  assert.equal(result.updating, true);
  assert.equal(f.children.length, 0);
});

test('renderer rolls settings back and reports a failed save', async () => {
  const fixture = await renderer({ save: async () => { throw new Error('Disk is read-only'); } }, 'settings');
  await fixture.props('./views/SettingsView.tsx').update({ activeProfile: 'Other' });
  assert.equal(fixture.states[1].activeProfile, 'Default');
  assert.match(fixture.states[8].text, /Disk is read-only/);
});

test('a later failed preference save restores the last confirmed write, not the initial defaults', async () => {
  const first = deferred();
  let calls = 0;
  const fixture = await renderer({ save: () => {
    calls++;
    if (calls === 1) return first.promise;
    throw new Error('Second write failed');
  } }, 'settings');
  const update = fixture.props('./views/SettingsView.tsx').update;
  const a = update({ ramMb: 4096 });
  const b = update({ closeOnLaunch: true });
  first.resolve({ activeProfile: 'Default', ramMb: 4096, closeOnLaunch: false });
  await Promise.all([a, b]);
  assert.equal(fixture.states[1].ramMb, 4096);
  assert.equal(fixture.states[1].closeOnLaunch, false);
  assert.match(fixture.states[8].text, /Second write failed/);
});

test('offline accounts remain selectable when a memory-only session belonged to a previous run', async t => {
  const fixture = await launcher(t, { safeStorage: { isEncryptionAvailable: () => false } });
  fs.writeFileSync(path.join(fixture.work, 'accounts.json'), JSON.stringify({ selectedId: 'offline:fixture', accounts: [{
    id: 'offline:fixture', name: 'Fixture', uuid: 'fixture-uuid', type: 'offline', sealed: 'memory:v1:previous-run'
  }] }));
  assert.equal(fixture.handlers.get('accounts:select')(null, 'offline:fixture').ok, true);
  assert.equal(fixture.api.readSession().name, 'Fixture');
  assert.equal(fixture.api.readSession().accessToken, '0');
  assert.equal(fs.existsSync(path.join(fixture.work, 'session.bin')), false);
  assert.equal(fixture.handlers.get('accounts:add-offline')(null, 'Fixture').ok, true);
});

test('a failed update releases its lock so Play can be retried', async t => {
  const fixture = await launcher(t, { updater: { check: async () => { throw new Error('Network failed'); } } });
  fixture.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  await assert.rejects(fixture.api.applyUpdate(), /Network failed/);
  assert.equal((await fixture.api.launch()).ok, true);
});

test('renderer handles update IPC rejection instead of leaving Checking stuck', async () => {
  const fixture = await renderer({ checkUpdate: async () => { throw new Error('Feed unavailable'); } }, 'settings');
  await fixture.props('./views/SettingsView.tsx').onCheckUpdate();
  assert.equal(fixture.states[8].tone, 'error');
  assert.equal(fixture.states[8].text, 'Feed unavailable');
});

test('renderer consumes the updater done/current phases', async () => {
  let onStatus;
  const api = Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress'].map(name => [name, () => () => {}]));
  const fixture = await renderer({ ...api, state: async () => ({ state: {}, mods: { mods: [] } }),
    onUpdateStatus(callback) { onStatus = callback; return () => {}; } });
  fixture.effects[2](); /* state-load effect: color-mode and badge-refresh effects run first */
  onStatus({ phase: 'done', version: '1.8.13' });
  assert.equal(fixture.states[8].text, 'Client 1.8.13 downloaded');
  onStatus({ phase: 'current' });
  assert.equal(fixture.states[8].text, 'Mix Client is up to date');
});

test('cancelling account preparation ignores its late refresh result and starts no Java process', async t => {
  const refresh = deferred();
  const f = await launcher(t, { auth: { ensureSession: () => refresh.promise } });
  f.api.saveSession({ name: 'Fixture', uuid: 'fixture', accessToken: 'fixture-access-before', refreshToken: 'fixture-refresh-before' });
  const pending = f.api.launch();
  assert.equal(f.api.cancelRuntime().ok, true);
  const result = await pending;
  assert.equal(result.cancelled, true);
  refresh.resolve({ name: 'Fixture', accessToken: 'late-refreshed-access', refreshToken: 'late-refreshed-refresh' });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(f.api.readSession().accessToken, 'fixture-access-before');
  assert.equal(f.children.length, 0);
  assert.equal(f.api.center().snapshot().job.status, 'cancelled');
});

test('a cancelled file check holds its lock until workers finish and is never mistaken for a game session', async t => {
  const done = deferred();
  let signal;
  const f = await launcher(t, { minecraft: { verifyInstallation: options => { signal = options.signal; return done.promise; } } });
  const check = f.api.verifyFiles({ repair: false });
  assert.equal(f.api.cancelRuntime().ok, true);
  assert.equal(signal.aborted, true);
  assert.equal((await f.api.launch()).ok, false);
  done.resolve({ checked: 1, total: 1, repaired: 0, remaining: 0, unverified: 0, issues: [] });
  await check;
  assert.equal(f.api.center().snapshot().history.sessions, 0);
  assert.equal((await f.api.launch()).ok, true);
});

test('GAME_STARTED records a single session and the real game exit code survives the Java wrapper', async t => {
  const f = await launcher(t);
  await f.api.launch();
  assert.equal(f.api.center().snapshot().history.sessions, 0);
  const child = f.children[0];
  child.stdout.write('[MixClient] GAME_STARTED\n[MixClient] GAME_STARTED\n');
  assert.equal(f.api.center().snapshot().history.sessions, 1);
  child.stdout.write('[MixClient] GAME_EXIT_CODE=-805306369\n');
  child.emit('close', 1);
  await new Promise(resolve => setTimeout(resolve, 20));
  assert.equal(f.api.center().snapshot().history.recents[0].exitCode, -805306369);
  assert.equal(f.messages.filter(message => message.channel === 'game:exit').at(-1).payload, -805306369);
});

test('the Electron launch path tails only newly written game logs and redacts its session token', async t => {
  const f = await launcher(t);
  const log = path.join(f.work, 'logs', 'latest.log');
  fs.mkdirSync(path.dirname(log));
  fs.writeFileSync(log, 'old-session-do-not-show\n');
  f.api.saveSession({ name: 'Fixture', uuid: 'fixture', accessToken: 'fixture-token-must-not-leak', refreshToken: 'fixture-refresh-must-not-leak' });
  await f.api.launch();
  fs.appendFileSync(log, '[ERROR] Mixin apply failed. accessToken=fixture-token-must-not-leak\n');
  f.children[0].emit('close', 1);
  const deadline = Date.now() + 3000;
  while (Date.now() < deadline && !f.messages.some(message => message.channel === 'game:exit')) {
    await new Promise(resolve => setTimeout(resolve, 10));
  }
  assert.ok(f.messages.some(message => message.channel === 'game:exit'), 'game finalization must complete');
  const job = f.api.center().snapshot().job;
  assert.equal(job.diagnosis.kind, 'mods');
  const serialized = JSON.stringify(job);
  assert.equal(serialized.includes('old-session-do-not-show'), false);
  assert.equal(serialized.includes('fixture-token-must-not-leak'), false);
  assert.ok(job.logs.some(line => line.source === 'game'));
});

test('a late initial runtime snapshot cannot replace a newer completed job or erase its buffered logs', async () => {
  let stateEvent;
  let logEvent;
  const initial = deferred();
  const api = Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'].map(name => [name, () => () => {}]));
  const f = await renderer({ ...api, state: () => initial.promise, runtime: {
    onState(callback) { stateEvent = callback; return () => {}; },
    onLogs(callback) { logEvent = callback; return () => {}; }
  } });
  f.effects[2](); /* state-load effect: color-mode and badge-refresh effects run first */
  const job = { id: 'fixture', kind: 'launch', status: 'running', label: 'Running', logs: [], steps: [] };
  const history = { sessions: 1, playtimeMs: 0, recents: [] };
  stateEvent({ revision: 3, job, history });
  logEvent({ jobId: 'fixture', lines: [{ id: 1, text: 'latest log', level: 'info', at: 1 }] });
  stateEvent({ revision: 4, job: { ...job, status: 'complete', label: 'Closed', logs: undefined }, history });
  initial.resolve({ state: {}, runtime: { revision: 1, job: { ...job, status: 'preparing' }, history } });
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(f.states[9], false);
  const runtime = f.states.find(value => value && typeof value === 'object' && value.revision === 4);
  assert.equal(runtime.job.status, 'complete');
  assert.equal(runtime.job.logs[0].text, 'latest log');
});

test('per-profile runtime and isolated game folder reach Java stdin without moving shared files', async t => {
  const f = await launcher(t);
  f.api.writeState({ profiles: [{ name: 'Default', instance: 'isolated', runtime: { ramMb: 3072, width: 1280, height: 720, fullscreen: true, loader: 'forge' } }] });
  assert.equal((await f.api.launch()).ok, true);
  const config = JSON.parse(f.children[0].stdin.read().toString());
  assert.equal(config.ramMb, 3072);
  assert.equal(config.width, 1280);
  assert.equal(config.height, 720);
  assert.equal(config.fullscreen, true);
  assert.equal(config.isolated, true);
  assert.equal(config.optifine, false);
  assert.equal(config.forge, true);
  assert.ok(config.gameDir.startsWith(path.join(f.work, 'instances')));
});

test('a profile saved on the retired Fabric loader launches through Forge instead', async t => {
  const f = await launcher(t);
  /* The game jar is spawned through the Forge launcher jar, not a KnotClient, and
     the job is stamped as Forge so the Launch Center cannot claim Fabric. */
  f.api.writeState({ loader: 'fabric', ramMb: 3072 });
  const result = await f.api.launch();
  assert.equal(result.ok, true);
  assert.equal(f.api.center().snapshot().job.loader, 'forge');
});

test('an explicit unavailable profile Java is reported instead of silently falling back to JAVA_HOME', async t => {
  const custom = 'C:\\missing-fixture\\java.exe';
  let probed;
  const f = await launcher(t, { java: { inspectJava: async executable => { probed = executable; throw new Error('Java executable not found or unavailable'); } } });
  f.api.writeState({ profiles: [{ name: 'Default', runtime: { javaPath: custom } }] });
  const result = await f.api.launch();
  assert.equal(probed, custom);
  assert.equal(result.ok, false);
  assert.match(result.message, /Java executable/);
  assert.equal(f.children.length, 0);
});

test('a declared duplicate ID stops Forge before downloads or Java spawn and returns a report', async t => {
  let installs = 0;
  const record = { id: 'same', version: '1', minecraft: '1.8.9', dependencies: [] };
  const f = await launcher(t, { dialog: { showMessageBox: async () => ({ response: 0 }) }, minecraft: { ensureInstalled: async () => { installs++; } }, mods: { list: () => ({ dir: 'fixture', mods: [
    { file: 'one.jar', name: 'one.jar', enabled: true, metadataStatus: 'parsed', records: [record] },
    { file: 'two.jar', name: 'two.jar', enabled: true, metadataStatus: 'parsed', records: [record] }
  ] }) } });
  const result = await f.api.launch({ loader: 'forge' });
  assert.equal(result.ok, false);
  assert.equal(result.compatibility.errors, 1);
  assert.equal(installs, 0);
  assert.equal(f.children.length, 0);
  assert.equal(f.api.center().snapshot().job.diagnosis.kind, 'mods');
});

test('metadata conflicts can be explicitly overridden without treating that as a hash-lock acknowledgement', async t => {
  const record = { id: 'same', version: '1', minecraft: '1.8.9', dependencies: [] };
  const f = await launcher(t, { dialog: { showMessageBox: async () => ({ response: 1 }) }, mods: { list: () => ({ dir: 'fixture', mods: [
    { file: 'one.jar', name: 'one.jar', enabled: true, metadataStatus: 'parsed', records: [record] },
    { file: 'two.jar', name: 'two.jar', enabled: true, metadataStatus: 'parsed', records: [record] }
  ] }) } });
  assert.equal((await f.api.launch({ loader: 'forge' })).ok, true);
  assert.ok(f.api.center().snapshot().job.logs.some(line => /explicit confirmation/.test(line.text)));
});

test('backup IPC creates a pre-change snapshot and refuses overlapping launch until the data lock releases', async t => {
  const f = await launcher(t);
  const result = await f.handlers.get('app:save')(null, { ramMb: 3072 });
  assert.equal(result.ramMb, 3072);
  const inventory = f.handlers.get('backups:list')();
  assert.equal(inventory.backups.length, 1);
  const id = inventory.backups[0].id;
  const restored = await f.handlers.get('backups:restore')(null, id);
  assert.equal(restored.state.ramMb, 2048);
  assert.equal(restored.backups.some(entry => /recovery snapshot/.test(entry.reason)), true);
  await f.api.launch();
  await assert.rejects(f.handlers.get('backups:create')(), /Close Minecraft/);
  await assert.rejects(f.handlers.get('profiles:change')(null, { operation: 'create', name: 'No' }), /Close Minecraft/);
});

test('profiles:save rejects overwriting a profile in a different game folder and preserves order within the same folder', async t => {
  const f = await launcher(t, {
    mods: {
      list: dir => {
        const modsDir = path.join(dir, 'mods');
        if (!fs.existsSync(modsDir)) return { dir: modsDir, mods: [] };
        const files = fs.readdirSync(modsDir).filter(name => name.endsWith('.jar'));
        return { dir: modsDir, mods: files.map(name => ({ name, file: name, enabled: true })) };
      }
    }
  });
  fs.mkdirSync(path.join(f.work, 'game/mods'), { recursive: true });
  fs.writeFileSync(path.join(f.work, 'game/mods/shared.jar'), 'shared-jar');
  const base = f.api.readState().profiles[0];
  await f.handlers.get('profiles:change')(null, { operation: 'create', name: 'SharedTwo', instance: 'shared' });
  await f.handlers.get('profiles:change')(null, { operation: 'create', name: 'IsoPack', instance: 'isolated' });
  const beforeIso = f.api.readState().profiles.find(p => p.name === 'IsoPack');
  await assert.rejects(
    f.handlers.get('profiles:save')(null, { name: 'IsoPack', note: 'Should not clobber' }),
    /different game folder/
  );
  const afterIso = f.api.readState().profiles.find(p => p.name === 'IsoPack');
  assert.deepEqual(afterIso.mods, beforeIso.mods);

  const saved = await f.handlers.get('profiles:save')(null, { name: base.name, note: 'Updated note' });
  assert.equal(saved.state.profiles[0].name, base.name, 'updating an existing profile must keep its position');
  assert.equal(saved.state.profiles[0].note, 'Updated note');
});

test('portable manual launcher updates still apply client updates when parts is both', async t => {
  let appliedParts = [];
  const f = await launcher(t, {
    app: { isPackaged: true, getVersion: () => '1.9.19' },
    portable: { configurePortable: () => ({ enabled: true }) },
    updater: {
      localVersion: () => '1.8.12',
      check: async () => ({
        version: '1.8.13',
        sequence: 10,
        changelog: 'Portable fix',
        files: [{ path: 'MixClient.jar', url: 'https://fixture.invalid/MixClient.jar', sha256: 'a'.repeat(64), size: 1 }],
        launcher: { version: '1.9.20', mode: 'installer', files: [], installer: { url: 'https://fixture.invalid/setup.exe', sha256: 'b'.repeat(64), size: 1 }, runtime: { electron: '34.0.0' } }
      }),
      apply: async () => { appliedParts.push('game'); }
    }
  });
  f.api.writeState({ updateUrl: 'https://fixture.invalid/update.json' });
  const result = await f.api.applyUpdate({ parts: 'both' });
  assert.equal(result.ok, true);
  assert.deepEqual(appliedParts, ['game']);
  assert.equal(result.launcher?.manual, true);
  assert.equal(f.messages.filter(m => m.channel === 'update:status').at(-1).payload.phase, 'launcher-manual');
});

test('app:state reports the latest ASAR updateAttempt even after pending.json is cleared', async t => {
  const f = await launcher(t, {
    launcherUpdate: { pending: () => null, lastAttempt: () => ({ version: '1.9.20', phase: 'failed', attemptedAt: 200, message: 'asar lock' }) },
    installerUpdate: { pending: () => null, lastAttempt: () => ({ version: '1.9.19', phase: 'confirmed', attemptedAt: 100 }) }
  });
  const state = f.handlers.get('app:state')();
  assert.equal(state.updateAttempt.version, '1.9.20');
  assert.equal(state.updateAttempt.message, 'asar lock');
});

test('renderer addSkin ignores cancel, reports errors, and selects result.added on success', async () => {
  const existing = { id: 'old-skin', name: 'old.png', url: 'data:old', variant: 'classic' };
  const added = { id: 'new-skin', name: 'new.png', url: 'data:new', variant: 'slim' };
  let response = { ok: false, skins: [existing] };
  const f = await renderer({ addSkin: async () => response }, 'wardrobe');
  const onAddSkin = f.props('lazy').onAdd;
  // Cancel must not report success or select an old skin.
  await onAddSkin();
  assert.equal(f.states[8].tone, 'idle');
  assert.equal(f.states[15], 'account');
  // Error must report error message and not select an old skin.
  response = { ok: false, message: 'Skin must be 64x64 PNG.', skins: [existing] };
  await onAddSkin();
  assert.equal(f.states[8].tone, 'error');
  assert.equal(f.states[8].text, 'Skin must be 64x64 PNG.');
  assert.equal(f.states[15], 'account');
  // Success selects result.added.
  response = { ok: true, added, skins: [existing, added] };
  await onAddSkin();
  assert.equal(f.states[8].tone, 'ok');
  assert.match(f.states[8].text, /Slim/);
  assert.equal(f.states[15], 'new-skin');
});

test('Launch Center retry on a failed update job uses installUpdate guard instead of bypassing locks', async () => {
  const pending = deferred();
  let applies = 0;
  let stateEvent;
  const subs = Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'].map(name => [name, () => () => {}]));
  const f = await renderer({
    ...subs,
    state: async () => ({ state: {}, runtime: { revision: 1, job: { id: 'u1', kind: 'update', status: 'failed', label: 'Failed', logs: [] }, history: { sessions: 0, playtimeMs: 0, recents: [] } } }),
    applyUpdate: () => { applies++; return pending.promise; },
    runtime: { onState(cb) { stateEvent = cb; return () => {}; }, onLogs: () => () => {} }
  }, 'launch-center');
  f.effects[2](); /* state-load effect: color-mode and badge-refresh effects run first */
  stateEvent({ revision: 2, job: { id: 'u1', kind: 'update', status: 'failed', label: 'Failed', logs: [] }, history: { sessions: 0, playtimeMs: 0, recents: [] } });
  const onAction = f.props('./views/LaunchCenterView.tsx').onAction;
  onAction('retry');
  onAction('retry');
  await new Promise(resolve => setTimeout(resolve, 10));
  assert.equal(applies, 1, 'update retry must honor updatePending guard');
  pending.resolve({ ok: true, message: 'Updated' });
});

test('auth.loginWindow enforces OAuth state, hardens BrowserWindow, and closes the window on loadURL failure', async () => {
  const auth = await import('../../launcher-desktop/electron/auth.js');
  let capturedOptions;
  let openHandler;
  let loadedUrl;
  let closed = false;
  let loadError = null;
  class FakeBrowserWindow extends EventEmitter {
    constructor(options) {
      super();
      capturedOptions = options;
      this.webContents = { setWindowOpenHandler(fn) { openHandler = fn; } };
    }
    isDestroyed() { return closed; }
    close() { closed = true; this.emit('closed'); }
    async loadURL(url) {
      loadedUrl = new URL(url);
      if (loadError) throw loadError;
      const redirect = loadedUrl.searchParams.get('redirect_uri');
      const state = loadedUrl.searchParams.get('state');
      // Mismatched state must get HTTP 400 and must NOT settle the login.
      const bad = await fetch(`${redirect}?code=hijack&state=wrong-state`);
      assert.equal(bad.status, 400);
      // Matching state with an OAuth error settles cleanly with that error.
      const good = await fetch(`${redirect}?error=access_denied&state=${encodeURIComponent(state)}`);
      assert.equal(good.status, 200);
    }
  }
  await assert.rejects(auth.loginWindow('fixture-client-id', { BrowserWindow: FakeBrowserWindow }), /access_denied/);
  assert.equal(capturedOptions.webPreferences.sandbox, true);
  assert.deepEqual(openHandler(), { action: 'deny' });
  assert.ok(loadedUrl.searchParams.get('state'), 'authorize URL must include OAuth state');
  assert.equal(closed, true);

  // loadURL network failure must close the BrowserWindow instead of leaving it orphaned.
  closed = false;
  loadError = new Error('ERR_INTERNET_DISCONNECTED');
  await assert.rejects(auth.loginWindow('fixture-client-id', { BrowserWindow: FakeBrowserWindow }), /ERR_INTERNET_DISCONNECTED/);
  assert.equal(closed, true, 'BrowserWindow must be closed when loadURL fails');
});

test('app:open-url only allows clean HTTPS URLs without credentials', async t => {
  const opened = [];
  const f = await launcher(t, { shell: { openExternal: url => { opened.push(url); return true; } } });
  const openUrl = f.handlers.get('app:open-url');
  assert.equal(openUrl(null, 'http://insecure.example'), null);
  assert.equal(openUrl(null, 'file:///C:/Windows/win.ini'), null);
  assert.equal(openUrl(null, 'https://user:pass@example.com'), null);
  assert.equal(openUrl(null, 'not a url'), null);
  assert.equal(openUrl(null, 'https://example.com/path'), true);
  assert.deepEqual(opened, ['https://example.com/path']);
});

test('mods:add-files installs dropped JAR paths safely and rejects empty drops', async t => {
  const addedPaths = [];
  const f = await launcher(t, { mods: { add: paths => { addedPaths.push(...paths); return { ok: true, added: ['dropped.jar'], skipped: [], mods: [] }; } } });
  assert.equal((await f.handlers.get('mods:add-files')(null, [])).canceled, true);
  const res = await f.handlers.get('mods:add-files')(null, ['C:\\fixture\\dropped.jar', '']);
  assert.equal(res.ok, true);
  assert.deepEqual(addedPaths, ['C:\\fixture\\dropped.jar']);
});

test('launch always passes whitelisted accentTheme in stdin JSON (accent sync has no toggle)', async t => {
  const f = await launcher(t);
  f.api.writeState({ accentTheme: 'cobalt', syncThemeInGame: true });
  const first = await f.api.launch({});
  assert.equal(first.ok, true);
  const stdin1 = JSON.parse(f.children[0].stdin.read().toString('utf8'));
  assert.equal(stdin1.accentTheme, 'cobalt');
  f.children[0].emit('close', 0);
  await new Promise(resolve => setTimeout(resolve, 10));

  /* A saved-off syncThemeInGame from an older build is normalized back on:
     there is no settings toggle anymore, so it cannot suppress the accent. */
  f.api.writeState({ accentTheme: 'emerald', syncThemeInGame: false });
  const second = await f.api.launch({});
  assert.equal(second.ok, true);
  const stdin2 = JSON.parse(f.children[1].stdin.read().toString('utf8'));
  assert.equal(stdin2.accentTheme, 'emerald');
  f.children[1].emit('close', 0);
  await new Promise(resolve => setTimeout(resolve, 10));
});

test('mods:modrinth-install runs under mutateData and forwards only projectId/versionId', async t => {
  const calls = [];
  const f = await launcher(t, {
    modrinth: {
      installMod: async payload => {
        calls.push(payload);
        return { ok: true, installed: 'Patcher.jar', mods: [], dir: f.work };
      }
    }
  });
  const res = await f.handlers.get('mods:modrinth-install')(null, { projectId: 'patcher189', versionId: 'v1', url: 'https://evil.example/a.jar' });
  assert.equal(res.ok, true);
  assert.equal(calls.length, 1);
  assert.equal(calls[0].projectId, 'patcher189');
  assert.equal(calls[0].versionId, 'v1');
  assert.equal('url' in calls[0], false, 'renderer-supplied download URLs must never be forwarded');
});

test('ui:navigate IPC event from System Tray switches the active renderer page', async () => {
  let navHandler;
  const subs = Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'].map(name => [name, () => () => {}]));
  const f = await renderer({
    ...subs,
    state: async () => ({ state: {} }),
    onNavigate(cb) { navHandler = cb; return () => {}; }
  }, 'home');
  f.effects[2](); /* state-load effect: color-mode and badge-refresh effects run first */
  assert.equal(typeof navHandler, 'function');
  navHandler('launch-center');
  assert.equal(f.states[0], 'launch-center');
  navHandler('invalid-page');
  assert.equal(f.states[0], 'launch-center', 'unknown page names must be ignored');
});
