import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createProfileService, validateProfileDocument } from '../../launcher-desktop/electron/profile-service.js';
import { profileRecord, profileGameDir, effectiveRuntime } from '../../launcher-desktop/electron/profiles.js';

function fixture(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const root = fs.mkdtempSync(path.join(parent, 'mix-profile-service-'));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const sharedGame = path.join(root, 'game');
  fs.mkdirSync(path.join(sharedGame, 'mixclient/profile'), { recursive: true });
  fs.mkdirSync(path.join(sharedGame, 'mods'));
  fs.writeFileSync(path.join(sharedGame, 'mods/example.jar'), 'fixture-jar');
  fs.writeFileSync(path.join(sharedGame, 'mixclient/profile/Default.json'), '{"Appearance":{},"Mods":{}}');
  fs.writeFileSync(path.join(sharedGame, 'mixclient/Account.json'), '{"token":"do-not-copy"}');
  fs.writeFileSync(path.join(sharedGame, 'options.txt'), 'keybind-fixture');
  fs.mkdirSync(path.join(sharedGame, 'saves'));
  fs.writeFileSync(path.join(sharedGame, 'saves/world.dat'), 'world-fixture');
  let state = { activeProfile: 'Default', ramMb: 2048, loader: 'forge', profiles: [profileRecord({ name: 'Default' })] };
  let fail = false;
  const service = createProfileService({ dataDir: root, sharedGame, readState: () => state,
    commitState: next => { if (fail) throw new Error('injected metadata failure'); state = next; return state; },
    listMods: dir => ({ dir: path.join(dir, 'mods'), mods: fs.existsSync(path.join(dir, 'mods/example.jar'))
      ? [{ file: 'example.jar', name: 'example.jar', version: '1', enabled: true }] : [] }) });
  return { root, sharedGame, service, state: () => state, fail: () => { fail = true; } };
}

test('runtime overrides are partial, inherit current defaults, and validate ranges', () => {
  const profile = profileRecord({ name: 'PvP', runtime: { ramMb: 4096, fullscreen: true } });
  assert.equal(effectiveRuntime({ ramMb: 2048, width: 1280 }, profile).ramMb, 4096);
  assert.equal(effectiveRuntime({ width: 1280 }, profile).width, 1280);
  assert.equal(effectiveRuntime({ width: 1920 }, profile).width, 1920);
  assert.throws(() => profileRecord({ name: 'Bad', runtime: { width: -1 } }), /width/);
  assert.throws(() => profileRecord({ name: 'Bad', runtime: { javaPath: 'java\n-jar evil' } }), /Java/);
});

test('isolated duplicate copies selected local mods/HUD/options without worlds, accounts or moving originals', async t => {
  const f = fixture(t);
  const source = f.state().profiles[0];
  await f.service.change({ operation: 'duplicate', id: source.id, name: 'Separate', instance: 'isolated' });
  const profile = f.state().profiles.find(profile => profile.name === 'Separate');
  const game = profileGameDir(f.root, f.sharedGame, profile);
  assert.equal(fs.readFileSync(path.join(game, 'mods/example.jar'), 'utf8'), 'fixture-jar');
  assert.equal(fs.readFileSync(path.join(game, 'options.txt'), 'utf8'), 'keybind-fixture');
  assert.equal(fs.existsSync(path.join(game, 'mixclient/Account.json')), false);
  assert.equal(fs.existsSync(path.join(game, 'saves')), false);
  assert.equal(fs.existsSync(path.join(game, '.migrated')), true);
  assert.equal(fs.readFileSync(path.join(f.sharedGame, 'saves/world.dat'), 'utf8'), 'world-fixture');
  assert.equal(f.state().activeProfile, 'Default');
  assert.equal(profile.modLocks[0].sha256.length, 64);
});

test('profile rename keeps stable IDs and rolls HUD files back if metadata commit fails', async t => {
  const f = fixture(t);
  const id = f.state().profiles[0].id;
  await f.service.change({ operation: 'rename', id, name: 'Renamed' });
  assert.equal(f.state().profiles[0].id, id);
  assert.equal(f.state().activeProfile, 'Renamed');
  assert.equal(fs.existsSync(path.join(f.sharedGame, 'mixclient/profile/Renamed.json')), true);
  f.fail();
  await assert.rejects(f.service.change({ operation: 'rename', id, name: 'Failed' }), /metadata failure/);
  assert.equal(fs.existsSync(path.join(f.sharedGame, 'mixclient/profile/Failed.json')), false);
  assert.equal(fs.existsSync(path.join(f.sharedGame, 'mixclient/profile/Renamed.json')), true);
});

test('profile export/import is whitelisted, drops Java paths, generates fresh identity and never overwrites shared options', async t => {
  const f = fixture(t);
  const id = f.state().profiles[0].id;
  await f.service.change({ operation: 'edit', id, runtime: { ramMb: 4096, javaPath: 'C:\\private\\java.exe' } });
  const document = await f.service.exportProfile(id);
  assert.equal(JSON.stringify(document).includes('do-not-copy'), false);
  assert.equal(document.profile.runtime.javaPath, undefined);
  document.profile.runtime.javaPath = 'C:\\injected\\program.exe';
  document.config.options['options.txt'] = 'overwrite-attempt';
  await f.service.change({ operation: 'import', document, name: 'Imported', instance: 'shared' });
  const imported = f.state().profiles.find(profile => profile.name === 'Imported');
  assert.notEqual(imported.id, id);
  assert.equal(imported.runtime.javaPath, undefined);
  assert.equal(imported.runtime.ramMb, 4096);
  assert.equal(fs.readFileSync(path.join(f.sharedGame, 'options.txt'), 'utf8'), 'keybind-fixture');
  document.config.hud = '{"Refresh Token":"injected"}';
  assert.throws(() => validateProfileDocument(document), /HUD profile contents/);
});

test('duplicate names, orphan HUD collisions, invalid mod paths and instance IDs are refused', async t => {
  const f = fixture(t);
  await assert.rejects(f.service.change({ operation: 'create', name: 'default' }), /already exists/);
  fs.writeFileSync(path.join(f.sharedGame, 'mixclient/profile/Orphan.json'), '{}');
  await assert.rejects(f.service.change({ operation: 'create', name: 'Orphan' }), /already uses/);
  assert.throws(() => profileRecord({ name: 'Bad', mods: ['../escape.jar'] }), /mod file/);
  assert.throws(() => profileGameDir(f.root, f.sharedGame, { instance: 'isolated', id: '../escape' }), /identifier/);
});
