import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';
import * as cosmetics from '../../launcher-desktop/electron/cosmetics.js';

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const PNG_1PX = Buffer.from('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8DwHwAFAAH/q842iQAAAABJRU5ErkJggg==', 'base64');

function work(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-cosmetics-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  return dir;
}

test('cape and wing catalogs mirror the in-game enums', () => {
  assert.equal(cosmetics.BUILTIN_CAPES.length, 28);
  assert.equal(new Set(cosmetics.BUILTIN_CAPES.map((cape) => cape.name)).size, 28);
  assert.ok(cosmetics.BUILTIN_CAPES.some((cape) => cape.name === 'Minecon 2015'));
  assert.ok(cosmetics.BUILTIN_CAPES.some((cape) => cape.name === 'United Kingdom'));
  assert.equal(cosmetics.WINGS.length, 25);
  assert.equal(new Set(cosmetics.WINGS.map((wing) => wing.id)).size, 25);
  assert.ok(cosmetics.WINGS.some((wing) => wing.id === 'butterfly_wings_10' && wing.name === 'Butterfly X'));
  assert.ok(cosmetics.WINGS.some((wing) => wing.id === 'dragon_wings'));
});

test('cape equip round-trips through cape.txt and rejects unknown names', t => {
  const gameDir = work(t);
  assert.equal(cosmetics.readCape(gameDir, null).cape, 'None');
  const equipped = cosmetics.setCape(gameDir, null, 'Minecon 2015');
  assert.equal(equipped.cape, 'Minecon 2015');
  assert.equal(fs.readFileSync(path.join(gameDir, 'mixclient', 'cape.txt'), 'utf8'), 'Minecon 2015');
  assert.equal(cosmetics.setCape(gameDir, null, 'None').cape, 'None');
  assert.throws(() => cosmetics.setCape(gameDir, null, 'Definitely Not A Cape'), /Unknown cape/);
  assert.throws(() => cosmetics.setCape(gameDir, null, ''), /Unknown cape/);
  /* a stale cape.txt naming a removed cape reads back as None, like CapeManager */
  fs.mkdirSync(path.join(gameDir, 'mixclient'), { recursive: true });
  fs.writeFileSync(path.join(gameDir, 'mixclient', 'cape.txt'), 'Removed Cape 9000');
  assert.equal(cosmetics.readCape(gameDir, null).cape, 'None');
});

test('custom capes are discovered from custom-cape/, builtin names win shadowing', t => {
  const gameDir = work(t);
  const dir = path.join(gameDir, 'mixclient', 'custom-cape');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, 'My Cape.png'), PNG_1PX);
  fs.writeFileSync(path.join(dir, 'notes.txt'), 'not an image');
  fs.writeFileSync(path.join(dir, 'Crimson.png'), PNG_1PX);
  const { capes } = cosmetics.readCape(gameDir, null);
  const custom = capes.filter((cape) => cape.custom);
  assert.deepEqual(custom.map((cape) => cape.name), ['My Cape']);
  assert.match(custom[0].thumb, /^data:image\/png;base64,/);
  assert.equal(cosmetics.setCape(gameDir, null, 'My Cape').cape, 'My Cape');
});

test('wings equip round-trips through wardrobe.json and preserves other slots', t => {
  const gameDir = work(t);
  const file = path.join(gameDir, 'mixclient', 'wardrobe.json');
  fs.mkdirSync(path.dirname(file), { recursive: true });
  fs.writeFileSync(file, JSON.stringify({ HAT: 'sombrero', WINGS: 'volt_wings', CUSTOM_WEAPON: 'asura_sword' }));
  assert.equal(cosmetics.readWings(gameDir).wingsEquipped, 'volt_wings');

  assert.equal(cosmetics.setWings(gameDir, null, null).wingsEquipped, null);
  let saved = JSON.parse(fs.readFileSync(file, 'utf8'));
  assert.deepEqual(Object.keys(saved).sort(), ['CUSTOM_WEAPON', 'HAT']);

  assert.equal(cosmetics.setWings(gameDir, null, 'asura_wings').wingsEquipped, 'asura_wings');
  saved = JSON.parse(fs.readFileSync(file, 'utf8'));
  assert.equal(saved.WINGS, 'asura_wings');
  assert.equal(saved.CUSTOM_WEAPON, 'asura_sword');

  assert.throws(() => cosmetics.setWings(gameDir, null, 'paper_plane'), /Unknown wings/);
  fs.writeFileSync(file, JSON.stringify({ WINGS: 'bogus_wings' }));
  assert.equal(cosmetics.readWings(gameDir).wingsEquipped, null);
  fs.writeFileSync(file, '{not json');
  assert.equal(cosmetics.readWings(gameDir).wingsEquipped, null);
});

test('cape thumbnails and textures come out of the built client jar', t => {
  const jar = path.join(root, 'build', 'dist', 'MixClient.jar');
  if (!fs.existsSync(jar)) {
    t.skip('build/dist/MixClient.jar not built in this checkout');
    return;
  }
  const gameDir = work(t);
  const capes = cosmetics.capeCatalog(gameDir, jar);
  const minecon = capes.find((cape) => cape.name === 'Minecon 2015');
  assert.ok(minecon);
  assert.match(minecon.thumb, /^data:image\/png;base64,/);
  assert.match(minecon.texture, /^data:image\/png;base64,/);
  const missing = capes.filter((cape) => !cape.thumb).map((cape) => cape.name);
  assert.deepEqual(missing, [], `capes without thumbnails: ${missing.join(', ')}`);
  const animated = capes.find((cape) => cape.name === 'Crimson Flame');
  assert.equal(animated.frames.length, 16);
  assert.equal(animated.frameMs, 75);
  assert.ok(animated.frames.every((frame) => frame.startsWith('data:image/png;base64,')));
  const wings = cosmetics.wingsCatalog(jar);
  assert.equal(wings.length, 25);
  const seraph = wings.find((wing) => wing.id === 'rk_angel_wings');
  assert.match(seraph.texture, /^data:image\/png;base64,/);
  assert.equal(seraph.flap, 9);
  assert.equal(seraph.axis, 'y');
  const dragon = wings.find((wing) => wing.id === 'dragon_wings');
  assert.equal(dragon.kind, 'dragon');
  assert.match(dragon.texture, /^data:image\/png;base64,/);
  assert.equal(dragon.flap, 12);
  const asura = wings.find((wing) => wing.id === 'asura_wings');
  assert.equal(asura.kind, 'model');
  assert.match(asura.texture, /^data:image\/png;base64,/);
  assert.ok(JSON.parse(asura.model).elements.length > 10);
});
