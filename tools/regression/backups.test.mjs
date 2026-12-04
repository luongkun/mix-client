import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createBackupStore } from '../../launcher-desktop/electron/backups.js';
import { profileRecord } from '../../launcher-desktop/electron/profiles.js';

function fixture(t, options = {}) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const root = fs.mkdtempSync(path.join(parent, 'mix-backup-'));
  t.after(() => fs.rmSync(root, { recursive: true, force: true }));
  const gameDir = path.join(root, 'game');
  fs.mkdirSync(path.join(gameDir, 'mixclient/profile'), { recursive: true });
  fs.mkdirSync(path.join(gameDir, 'mods'));
  fs.writeFileSync(path.join(gameDir, 'options.txt'), 'key_key.attack:-100\n');
  fs.writeFileSync(path.join(gameDir, 'mixclient/profile/Default.json'), '{"Appearance":{},"Mods":{"fps":true}}');
  fs.writeFileSync(path.join(gameDir, 'mixclient/Account.json'), '{"Refresh Token":"never-copy-fixture"}');
  fs.mkdirSync(path.join(gameDir, 'saves'));
  fs.writeFileSync(path.join(gameDir, 'saves/world.dat'), 'never-copy-world');
  fs.writeFileSync(path.join(gameDir, 'mods/mod.jar'), 'fixture-mod');
  const context = { gameDir, profile: profileRecord({ name: 'Default' }), defaults: {}, mods: {
    dir: path.join(gameDir, 'mods'), mods: [{ name: 'mod.jar', file: 'mod.jar', enabled: true, version: '1' }] } };
  const dir = path.join(root, 'backups');
  return { root, dir, gameDir, context, store: createBackupStore({ dir, ...options }) };
}

test('snapshot allowlist excludes credentials/worlds/JAR contents and records SHA-256 mod inventory', async t => {
  const f = fixture(t);
  const { id } = await f.store.create(f.context);
  const backup = f.store.read(id);
  assert.equal(backup.profile.modLocks[0].sha256.length, 64);
  const json = fs.readFileSync(path.join(f.dir, id + '.json'), 'utf8');
  for (const secret of ['never-copy-fixture', 'never-copy-world', 'fixture-mod', 'Account.json']) assert.equal(json.includes(secret), false);
  assert.equal(backup.files.length, 3);
});

test('restore round-trips HUD/keybinds and restores all touched files after a failed metadata commit', async t => {
  const f = fixture(t);
  const { id } = await f.store.create(f.context);
  fs.writeFileSync(path.join(f.gameDir, 'options.txt'), 'changed');
  const plan = f.store.prepare(id, f.context);
  assert.throws(() => f.store.restore(plan, f.context, () => { throw new Error('disk metadata failure'); }), /disk metadata failure/);
  assert.equal(fs.readFileSync(path.join(f.gameDir, 'options.txt'), 'utf8'), 'changed');
  f.store.restore(plan, f.context, () => {});
  assert.match(fs.readFileSync(path.join(f.gameDir, 'options.txt'), 'utf8'), /key_key/);
  assert.equal(fs.readFileSync(path.join(f.gameDir, 'saves/world.dat'), 'utf8'), 'never-copy-world');
});

test('backup retention keeps five newest complete snapshots and editing bursts coalesce', async t => {
  let time = 0;
  const f = fixture(t, { now: () => ++time });
  for (let i = 0; i < 7; i++) await f.store.create(f.context);
  assert.equal(f.store.list().backups.length, 5);
  const a = await f.store.create(f.context, 'before changes', { automatic: true });
  const b = await f.store.create(f.context, 'before changes', { automatic: true });
  assert.equal(a.id, b.id);
  assert.equal(f.store.list().backups.length, 5);
});

test('tampering, cross-profile restore, traversal and linked files fail before mutation', async t => {
  const f = fixture(t);
  const { id } = await f.store.create(f.context);
  assert.throws(() => f.store.prepare(id, { ...f.context, profile: profileRecord({ name: 'Other' }) }), /original profile/);
  assert.throws(() => f.store.read('../outside'), /identifier/);
  const backup = f.store.read(id);
  backup.files[0].data = Buffer.from('tampered').toString('base64');
  fs.writeFileSync(path.join(f.dir, id + '.json'), JSON.stringify(backup));
  assert.throws(() => f.store.prepare(id, f.context), /checksum/);
  backup.files[0].path = '../accounts.json';
  fs.writeFileSync(path.join(f.dir, id + '.json'), JSON.stringify(backup));
  assert.throws(() => f.store.prepare(id, f.context), /scope/);
});

test('junctions cannot redirect a snapshot outside its managed game folder', async t => {
  const f = fixture(t);
  const link = path.join(f.root, 'linked-game');
  fs.symlinkSync(f.gameDir, link, process.platform === 'win32' ? 'junction' : 'dir');
  await assert.rejects(f.store.create({ ...f.context, gameDir: link }), /Linked files/);
  assert.equal(f.store.list().backups.length, 0);
});

test('a size limit refuses an oversized snapshot without deleting the previous good backup', async t => {
  const f = fixture(t, { maxBytes: 12000 });
  const a = await f.store.create(f.context);
  fs.writeFileSync(path.join(f.gameDir, 'options.txt'), 'x'.repeat(15000));
  await assert.rejects(f.store.create(f.context), /size limit/);
  assert.ok(f.store.read(a.id));
});

test('backup summary cache invalidates when a file changes on disk and never bypasses read/prepare checks', async t => {
  const f = fixture(t);
  const { id } = await f.store.create(f.context, 'Initial');
  const first = f.store.list();
  const second = f.store.list();
  assert.deepEqual(second.backups, first.backups);
  // Corrupt the snapshot on disk with a different length/mtime: list() detects damage, prepare() rejects.
  const file = path.join(f.dir, id + '.json');
  fs.writeFileSync(file, '{"corrupted":true}');
  const after = f.store.list();
  assert.equal(after.backups[0].damaged, true);
  assert.throws(() => f.store.prepare(id, f.context), /Unsupported|damaged/);
});
