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
  t.after(() => fs.rmSync(work, { recursive: true, force: true }));
  const dist = path.join(work, 'dist');
  fs.mkdirSync(dist);
  fs.writeFileSync(path.join(dist, 'MixClient-Launcher.jar'), 'fixture');
  const children = [];
  let spawnFailure = false;
  const spawn = () => {
    const child = new EventEmitter();
    child.exitCode = null;
    child.signalCode = null;
    child.stdin = new PassThrough();
    child.stdout = new PassThrough();
    child.stderr = new PassThrough();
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
      on() {}
    },
    BrowserWindow: class {},
    dialog: {},
    ipcMain: { handle() {} },
    safeStorage: {
      isEncryptionAvailable: () => true,
      encryptString: value => Buffer.from(`encrypted:${value}`),
      decryptString: value => {
        assert.ok(value.toString().startsWith('encrypted:'));
        return value.toString().slice('encrypted:'.length);
      }
    },
    shell: {}
  };
  const context = vm.createContext({
    console, Buffer, setTimeout, clearTimeout, AbortController, URL,
    process: { ...process, env: { ...process.env, MIXCLIENT_DIST: dist } }
  });
  const source = fs.readFileSync(mainFile, 'utf8')
    + '\nexport { launch, readState, saveSession, readSession, beginLogin, cancelLogin, signOut };';
  const api = await sourceModule(mainFile, source, context, {
    electron,
    'node:child_process': { spawn },
    './auth.js': { ensureSession: async value => value, ...overrides.auth },
    './forge.js': { ensure: async () => {}, FORGE_VERSION: 'fixture', ...overrides.forge },
    './minecraft.js': { ensureInstalled: async () => {}, ...overrides.minecraft },
    './mods.js': { ensureOptiFine: () => null, list: () => ({ mods: [], dir: work }) },
    './launcher-update.js': {},
    './skins.js': {},
    './update.js': {}
  });
  return { api, work, children, failSpawn(value) { spawnFailure = value; } };
}

test('Play refuses a second launch while downloads are in flight', async t => {
  const install = deferred();
  let installs = 0;
  const fixture = await launcher(t, { minecraft: { ensureInstalled: () => {
    installs++;
    return install.promise;
  } } });
  const first = fixture.api.launch({ loader: 'optifine' });
  const second = await fixture.api.launch({ loader: 'optifine' });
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

test('legacy OptiFine settings are not overwritten by the new Forge default', async t => {
  const fixture = await launcher(t);
  const file = path.join(fixture.work, 'launcher.json');
  fs.writeFileSync(file, JSON.stringify({ forge: false, optifine: true }));
  assert.equal(fixture.api.readState().loader, 'optifine');
  assert.equal(JSON.parse(fs.readFileSync(file)).loader, 'optifine');
  fs.writeFileSync(file, JSON.stringify({ ramMb: 3072 }));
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
  assert.equal(JSON.parse(Buffer.from(stored.sealed, 'base64').toString().slice(10)).refreshToken,
    'rotated-refresh');
});

test('failed Microsoft refresh never falls through to an offline launch', async t => {
  const fixture = await launcher(t, { auth: { ensureSession: async () => {
    throw new Error('Refresh token rejected');
  } } });
  fixture.api.saveSession({
    name: 'Fixture', uuid: 'fixture-uuid', accessToken: 'expired', refreshToken: 'invalid-refresh'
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

async function renderer(api) {
  const file = path.join(root, 'launcher-desktop/src/App.jsx');
  const { code } = await transform(fs.readFileSync(file, 'utf8'), { loader: 'jsx', jsx: 'automatic' });
  const states = [];
  const effects = [];
  let index = 0;
  const element = (type, props) => ({ type, props });
  const context = vm.createContext({ window: { mixclient: api } });
  const imports = [...fs.readFileSync(file, 'utf8').matchAll(/import \w+ from '([^']+)';/g)];
  const components = Object.fromEntries(imports.map(match => [match[1], { default: match[1] }]));
  const module = await sourceModule(file, code, context, {
    ...components,
    react: {
      lazy: () => 'lazy', Suspense: 'suspense', useEffect: effect => { effects.push(effect); },
      useRef: value => ({ current: value }),
      useState: initial => {
        const slot = index++;
        states[slot] = slot === 1 ? { activeProfile: 'Default', ramMb: 2048, loader: 'forge' } : initial;
        return [states[slot], value => { states[slot] = typeof value === 'function' ? value(states[slot]) : value; }];
      }
    },
    'react/jsx-runtime': { jsx: element, jsxs: element }
  });
  const tree = module.default();
  function find(node) {
    if (!node || typeof node !== 'object') return null;
    if (Array.isArray(node)) return node.map(find).find(Boolean);
    if (node.type === './views/HomeView.tsx') return node;
    return find(node.props?.children);
  }
  return { launch: find(tree).props.onLaunch, states, effects };
}

test('renderer leaves the loading screen and reports an initial state IPC failure', async () => {
  const subscriptions = Object.fromEntries([
    'onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'
  ].map(name => [name, () => () => {}]));
  const fixture = await renderer({
    ...subscriptions,
    state: async () => { throw new Error('State unavailable'); }
  });
  fixture.effects[0]();
  await new Promise(resolve => setImmediate(resolve));
  assert.ok(fixture.states[1]);
  assert.equal(fixture.states[1].loader, 'forge');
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
