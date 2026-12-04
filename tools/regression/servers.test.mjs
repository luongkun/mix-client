import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createServerStore } from '../../launcher-desktop/electron/servers.js';
import { createStatusService, motdText, parseServerAddress, queryServer, readVarInt } from '../../launcher-desktop/electron/server-status.js';
import { statusFixture } from './fixtures/status-server.mjs';

const profile = { id: '00000000-0000-4000-8000-000000000001', name: 'SkyBlock' };
function fixture(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-servers-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const file = path.join(dir, 'servers.json');
  const profiles = [{ ...profile }];
  return { dir, file, profiles, store: createServerStore({ file, profiles: () => profiles }) };
}
test('addresses normalize DNS, IDNs, IPv4, IPv6 and non-default ports', () => {
  assert.equal(parseServerAddress(' Play.Example.NET.:25565 ').address, 'play.example.net');
  assert.equal(parseServerAddress('café.example').host, 'xn--caf-dma.example');
  assert.equal(parseServerAddress('127.0.0.1:25566').port, 25566);
  assert.equal(parseServerAddress('[::1]:25566').address, '[::1]:25566');
  assert.equal(parseServerAddress('::1').host, '::1');
  assert.equal(parseServerAddress('host', 1234).address, 'host:1234');
  for (const invalid of ['', 'https://example.com', 'host/path', 'user@host', 'host:0', 'host:65536', 'host:1.5',
    'a b', 'host\n--arg', '-host', 'a..b', '[not-ipv6]:22', 'a'.repeat(64) + '.net']) {
    assert.throws(() => parseServerAddress(invalid), undefined, invalid);
  }
  assert.throws(() => parseServerAddress('host:1234', 25565), /disagree/);
  assert.throws(() => parseServerAddress('host', '25565'), /whole number/);
});
test('favorites persist atomically, bind stable profile IDs, preserve links on rename and rotate Quick Connect default', t => {
  const f = fixture(t);
  let list = f.store.change({ operation: 'save', name: 'First', address: 'PLAY.EXAMPLE.NET:25565', profileId: profile.id });
  const first = list.favorites[0];
  assert.equal(list.defaultId, first.id);
  assert.equal(first.address, 'play.example.net');
  f.profiles[0].name = 'Renamed';
  assert.equal(f.store.connection({ id: first.id }).profile, 'Renamed');
  assert.equal(f.store.connection({ address: '[::1]:25566' }).server, '::1');
  list = f.store.change({ operation: 'save', name: 'Second', address: 'localhost:1234' });
  const second = list.favorites[1];
  assert.equal(f.store.change({ operation: 'default', id: second.id }).defaultId, second.id);
  list = f.store.change({ operation: 'remove', id: second.id });
  assert.equal(list.defaultId, first.id);
  assert.equal(createServerStore({ file: f.file, profiles: () => f.profiles }).list().favorites.length, 1);
  assert.throws(() => f.store.change({ operation: 'save', name: 'Duplicate', address: first.address }), /already/);
  assert.throws(() => f.store.change({ operation: 'save', name: 'Missing', address: 'localhost', profileId: 'missing' }), /profile/);
  f.profiles.length = 0;
  assert.throws(() => f.store.connection({ id: first.id }), /linked profile/);
  assert.throws(() => f.store.connection({ id: 'missing' }), /no longer/);
});
test('corrupt or linked server storage is rejected without overwriting it', t => {
  const f = fixture(t);
  fs.writeFileSync(f.file, 'broken-json');
  assert.throws(() => f.store.change({ operation: 'save', name: 'One', address: 'localhost' }), /not replaced/);
  assert.equal(fs.readFileSync(f.file, 'utf8'), 'broken-json');
  fs.renameSync(f.file, path.join(f.dir, 'original.json'));
  const real = path.join(f.dir, 'real');
  const linked = path.join(f.dir, 'linked');
  fs.mkdirSync(real);
  fs.symlinkSync(real, linked, process.platform === 'win32' ? 'junction' : 'dir');
  const redirected = createServerStore({ file: path.join(linked, 'servers.json'), profiles: () => f.profiles });
  assert.throws(() => redirected.list(), /Linked/);
});
test('migrated legacy profile IDs survive server storage reload', t => {
  const f = fixture(t);
  f.profiles[0].id = 'legacy-0123456789abcdef01234567';
  const list = f.store.change({ operation: 'save', name: 'Legacy link', address: 'localhost', profileId: f.profiles[0].id });
  assert.equal(f.store.list().favorites[0].profileId, f.profiles[0].id);
  assert.equal(f.store.connection({ id: list.favorites[0].id }).profile, profile.name);
});
test('a real fragmented Minecraft status and verified pong returns MOTD, players, version and RTT, never favicon HTML', async t => {
  const f = await statusFixture(); t.after(f.close);
  const result = await queryServer(f.address);
  assert.equal(result.online, true);
  assert.equal(result.motd, 'Local QA server');
  assert.equal(result.players.online, 7);
  assert.equal(result.protocol, 47);
  assert.equal(typeof result.pingMs, 'number');
  assert.equal('favicon' in result, false);
  assert.equal(f.handshakes[0][1], 47);
});
for (const mode of ['oversized', 'bad-varint', 'truncated', 'invalid-json', 'bad-pong', 'timeout']) {
  test(`status ${mode} fails boundedly without leaving a socket open`, async t => {
    const f = await statusFixture({ mode }); t.after(f.close);
    await assert.rejects(queryServer(f.address, { timeoutMs: 100 }));
  });
}
test('status can report online without fabricating ping when no pong is returned', async t => {
  const f = await statusFixture({ mode: 'no-pong' }); t.after(f.close);
  assert.equal((await queryServer(f.address)).pingMs, null);
});
test('DNS SRV changes only the endpoint; handshake keeps the player-supplied host', async t => {
  const f = await statusFixture(); t.after(f.close);
  let name;
  const result = await queryServer('qa.example', { resolveSrv: async query => { name = query; return [{ name: '127.0.0.1', port: f.port, priority: 0, weight: 1 }]; } });
  assert.equal(name, '_minecraft._tcp.qa.example');
  assert.equal(result.address, 'qa.example');
  assert.ok(f.handshakes[0].includes(Buffer.from('qa.example')));
  const controller = new AbortController(); controller.abort(new Error('cancel fixture'));
  await assert.rejects(queryServer(f.address, { signal: controller.signal }), /cancel fixture/);
});
test('coalescing, cache TTL, concurrency and queue limits bound renderer-driven pings', async () => {
  let active = 0, peak = 0, calls = 0, time = 0;
  const release = [];
  const service = createStatusService({ now: () => time, concurrency: 2, query: address => {
    active++; peak = Math.max(peak, active); calls++;
    return new Promise(resolve => release.push(() => { active--; resolve({ online: true, address }); }));
  } });
  const one = service.check('one.example');
  const same = service.check('one.example');
  assert.equal(one, same);
  const two = service.check('two.example');
  const three = service.check('three.example');
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(calls, 2);
  release.shift()();
  await one;
  await new Promise(resolve => setImmediate(resolve));
  assert.equal(calls, 3);
  assert.equal(peak, 2);
  release.splice(0).forEach(run => run());
  await Promise.all([two, three]);
  assert.equal((await service.check('one.example')).cached, true);
  time = 16000;
  const again = service.check('one.example');
  await new Promise(resolve => setImmediate(resolve));
  release.shift()(); await again;
  const blocked = createStatusService({ query: async () => new Promise(() => {}) });
  for (let i = 0; i < 36; i++) blocked.check(`host${i}.example`);
  await assert.rejects(blocked.check('overflow.example'), /queued/);
});
test('chat description and packet readers limit malformed/recursive target content', () => {
  const recursive = { text: 'Hello' }; recursive.extra = [recursive];
  assert.ok(motdText(recursive).length < 100);
  assert.equal(motdText('§aHello\x00'), 'Hello');
  assert.equal(readVarInt(Buffer.from([128])), null);
  assert.throws(() => readVarInt(Buffer.from([255, 255, 255, 255, 255])));
});
test('serverFavicon accepts strict PNG base64 icons and rejects SVG, HTML or oversized data URLs', async () => {
  const { serverFavicon } = await import('../../launcher-desktop/electron/server-status.js');
  const valid = 'data:image/png;base64,iVBORw0KGgo=\n';
  assert.equal(serverFavicon(valid), 'data:image/png;base64,iVBORw0KGgo=');
  assert.equal(serverFavicon('data:image/svg+xml;base64,PHN2Zz4='), null);
  assert.equal(serverFavicon('javascript:alert(1)'), null);
  assert.equal(serverFavicon('data:image/png;base64,' + 'A'.repeat(100000)), null);
});
