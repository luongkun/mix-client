import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import vm from 'node:vm';
import { profileName, normalizeProfiles } from '../../launcher-desktop/electron/profiles.js';
import * as profiles from '../../launcher-desktop/electron/profiles.js';
import * as safeFiles from '../../launcher-desktop/electron/safe-files.js';
import * as compatibility from '../../launcher-desktop/electron/mod-compatibility.js';

test('profile names accept Unicode and normalize the default', () => {
  assert.equal(profileName('  Hồ sơ PvP  '), 'Hồ sơ PvP');
  assert.equal(profileName('default'), 'Default');
  assert.equal(profileName(), 'Default');
});

test('profile names reject path traversal, Windows device names and invalid file characters', () => {
  for (const name of ['', '../outside', '..', 'a/b', 'a\\b', 'C:outside', 'CON', 'nul.txt', 'x.', 'x\0y', 'a'.repeat(65)]) {
    assert.throws(() => profileName(name));
  }
});

test('normalization preserves old named profiles and deduplicates case-insensitively', () => {
  const result = normalizeProfiles({ activeProfile: 'pvp', profiles: [{ name: 'Default' }, { name: 'PvP' }, { name: 'pvp' }, { name: '../outside' }] });
  assert.deepEqual(result.profiles.map(entry => entry.name), ['Default', 'PvP']);
  assert.equal(result.activeProfile, 'PvP');
});

async function mods(t) {
  const root = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(root, { recursive: true });
  const dir = fs.mkdtempSync(path.join(root, 'mix-mod-profile-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  fs.mkdirSync(path.join(dir, 'game', 'mods'), { recursive: true });
  const context = vm.createContext({ console, Buffer, Date });
  const file = new URL('../../launcher-desktop/electron/mods.js', import.meta.url);
  const module = new vm.SourceTextModule(fs.readFileSync(file, 'utf8'), { context });
  await module.link(async specifier => {
    const exports = specifier === './minecraft.js'
      ? { gameDir: () => path.join(dir, 'game'), dataDir: () => dir, readZipEntry: () => null }
      : specifier === './profiles.js' ? profiles : specifier === './safe-files.js' ? safeFiles
        : specifier === './mod-compatibility.js' ? compatibility : await import(specifier);
    return new vm.SyntheticModule(Object.keys(exports), function () {
      for (const [name, value] of Object.entries(exports)) this.setExport(name, value);
    }, { context });
  });
  await module.evaluate();
  return { api: module.namespace, dir: path.join(dir, 'game', 'mods') };
}

test('mod profiles restore enabled/disabled states without deleting jars', async t => {
  const f = await mods(t);
  fs.writeFileSync(path.join(f.dir, 'one.jar'), 'fixture-one');
  fs.writeFileSync(path.join(f.dir, 'two.jar.disabled'), 'fixture-two');
  f.api.applySelection(['two.jar']);
  assert.deepEqual(fs.readdirSync(f.dir).sort(), ['one.jar.disabled', 'two.jar']);
  f.api.applySelection(['one.jar']);
  assert.deepEqual(fs.readdirSync(f.dir).sort(), ['one.jar', 'two.jar.disabled']);
});

test('missing mod files fail before changing any existing mod', async t => {
  const f = await mods(t);
  fs.writeFileSync(path.join(f.dir, 'one.jar'), 'fixture-one');
  assert.throws(() => f.api.applySelection(['missing.jar']), /missing mods/);
  assert.deepEqual(fs.readdirSync(f.dir), ['one.jar']);
  assert.throws(() => f.api.applySelection(['../outside.jar']), /invalid mod/);
});

test('a failed mod rename rolls back the mods already switched', async t => {
  const f = await mods(t);
  fs.writeFileSync(path.join(f.dir, 'a.jar'), 'fixture-a');
  fs.writeFileSync(path.join(f.dir, 'z.jar'), 'fixture-z');
  fs.mkdirSync(path.join(f.dir, 'z.jar.disabled'));
  assert.throws(() => f.api.applySelection([]), /already exists/);
  assert.equal(fs.readFileSync(path.join(f.dir, 'a.jar'), 'utf8'), 'fixture-a');
  assert.equal(fs.existsSync(path.join(f.dir, 'a.jar.disabled')), false);
});

test('Forge does not reinstall a bundled OptiFine jar that the profile disabled', async t => {
  const f = await mods(t);
  const dist = path.join(path.dirname(f.dir), 'fixture-dist');
  fs.mkdirSync(path.join(dist, 'optifine'), { recursive: true });
  const name = 'OptiFine_1.8.9_HD_U_M5.jar';
  fs.writeFileSync(path.join(dist, 'optifine', name), 'bundled-fixture');
  fs.writeFileSync(path.join(f.dir, name + '.disabled'), 'existing-fixture');
  assert.equal(f.api.ensureOptiFine(dist), null);
  assert.equal(fs.existsSync(path.join(f.dir, name)), false);
  f.api.applySelection([name]);
  assert.equal(f.api.ensureOptiFine(dist), path.join(f.dir, name));
  assert.equal(fs.readFileSync(path.join(f.dir, name), 'utf8'), 'existing-fixture');
});
