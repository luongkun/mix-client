import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { inspectCompatibility, modLocks, versionMatches } from '../../launcher-desktop/electron/mod-compatibility.js';
import * as mods from '../../launcher-desktop/electron/mods.js';
import { readZipEntry } from '../../launcher-desktop/electron/minecraft.js';
import { zip } from './fixtures/zip.mjs';

function fixture(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const root = fs.mkdtempSync(path.join(parent, 'mix-compatibility-'));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const dir = path.join(root, 'mods');
  fs.mkdirSync(dir);
  const jar = (name, records) => fs.writeFileSync(path.join(dir, name), zip({ 'mcmod.info': JSON.stringify(records) }));
  return { root, dir, jar, inventory: () => mods.list(root) };
}

test('version matching supports exact, wildcard, inclusive/exclusive and union Maven ranges conservatively', () => {
  for (const [version, spec, matches] of [
    ['1.8.9', '1.8.9', true], ['1.8.9', '1.12.2', false], ['1.8.9', '1.8.x', true],
    ['1.8.9', '[1.8,1.9)', true], ['1.9', '[1.8,1.9)', false], ['1.8.9', '(,1.8.9]', true],
    ['1.8.9', '[1.7.10],[1.8.9]', true], ['1.8.9', '[1.7.10]', false],
    ['11.15.1.2318', '[11.15.1.2000,)', true], ['1.8.9', '${mcversion}', null],
    ['1.0-beta', '[1,2)', null], ['1.8.9', '>=1.8', null]
  ]) assert.equal(versionMatches(version, spec), matches, `${version} ${spec}`);
});

test('real JAR metadata detects duplicate IDs and ignores disabled copies', async t => {
  const f = fixture(t);
  f.jar('one.jar', [{ modid: 'same', name: 'One', version: '1', mcversion: '1.8.9' }]);
  f.jar('two.jar', [{ modid: 'same', name: 'Two', version: '2', mcversion: '1.8.9' }]);
  let report = await inspectCompatibility(f.inventory());
  assert.equal(report.issues.filter(issue => issue.kind === 'duplicate').length, 1);
  mods.setEnabled('two.jar', false, f.root);
  report = await inspectCompatibility(f.inventory());
  assert.equal(report.errors, 0);
  assert.equal(report.checked, 1);
});

test('required dependencies, dependency ranges, Minecraft versions and multiple records are checked', async t => {
  const f = fixture(t);
  f.jar('pack.jar', { modList: [
    { modid: 'one', version: '1', mcversion: '1.12.2', requiredMods: ['missing@[1,)'] },
    { modid: 'two', version: '1', mcversion: '1.8.9', dependencies: 'required-after:forge@[99,);after:optional' }
  ] });
  const inventory = f.inventory();
  assert.equal(inventory.mods[0].records.length, 2);
  const report = await inspectCompatibility(inventory);
  for (const kind of ['minecraft', 'dependency', 'dependency-version']) assert.ok(report.issues.some(issue => issue.kind === kind));
  assert.equal(report.issues.some(issue => issue.message.includes('requires optional')), false);
});

test('missing or malformed metadata is reported as incomplete, never advertised as fully compatible', async t => {
  const f = fixture(t);
  fs.writeFileSync(path.join(f.dir, 'broken.jar'), 'not-a-zip');
  fs.writeFileSync(path.join(f.dir, 'manifest.jar'), zip({ 'META-INF/MANIFEST.MF': 'Implementation-Title: Fixture\n' }));
  const report = await inspectCompatibility(f.inventory());
  assert.equal(report.errors, 0);
  assert.equal(report.unknown, 2);
  assert.equal(report.warnings, 2);
  assert.match(report.limitation, /annotations/);
});

test('SHA-256 locks detect equal-sized modifications under an unchanged name even after timestamps are reset', async t => {
  const f = fixture(t);
  f.jar('one.jar', [{ modid: 'one', version: '1', mcversion: '1.8.9' }]);
  const locks = await modLocks(f.inventory());
  const file = path.join(f.dir, 'one.jar');
  const stat = fs.statSync(file);
  const bytes = fs.readFileSync(file);
  bytes[10] ^= 1;
  fs.writeFileSync(file, bytes);
  fs.utimesSync(file, stat.atime, stat.mtime);
  const report = await inspectCompatibility(f.inventory(), { locks });
  assert.ok(report.issues.some(issue => issue.kind === 'changed-lock'));
});

test('metadata inflate limits reject ZIP bombs and malformed central directories', t => {
  const f = fixture(t);
  const file = path.join(f.dir, 'large.jar');
  fs.writeFileSync(file, zip({ 'mcmod.info': ' '.repeat(600 * 1024) }, { deflate: true }));
  assert.throws(() => readZipEntry(file, 'mcmod.info', { maxBytes: 512 * 1024 }), /size limit/);
  const report = f.inventory();
  assert.equal(report.mods[0].metadataStatus, 'error');
  assert.match(report.mods[0].metadataError, /size limit/);
});

test('a Fabric-only JAR is reported as not loadable under Forge instead of silently passing', async t => {
  const f = fixture(t);
  fs.writeFileSync(path.join(f.dir, 'fabric-only.jar'), zip({
    'fabric.mod.json': JSON.stringify({ id: 'fabriconly', version: '1.0.0', depends: { minecraft: '1.8.9' } })
  }));
  const report = await inspectCompatibility(f.inventory(), { loader: 'forge' });
  assert.ok(report.issues.some(issue => issue.kind === 'loader' && issue.severity === 'warning' && /will not load under Forge/.test(issue.message)));
});
