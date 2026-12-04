import assert from 'node:assert/strict';
import test from 'node:test';
import { createUpdateSession } from '../../launcher-desktop/electron/update-session.js';

const flush = () => new Promise(resolve => setImmediate(resolve));
function fixture(overrides = {}) {
  let clock = 100000;
  let serial = 0;
  let busy = false;
  let staged = null;
  let checks = 0;
  const timers = new Map();
  const intervals = new Map();
  const notices = [];
  const restarts = [];
  const session = createUpdateSession({
    now: () => clock, pending: () => staged, canRestart: () => true, busy: () => busy,
    check: async () => { checks++; }, restart: async options => { restarts.push(options); return { ok: true }; },
    notify: event => notices.push(event),
    timeout: (fn, delay) => { const id = { id: ++serial, unref() {} }; timers.set(id, { fn, at: clock + delay }); return id; },
    clear: id => timers.delete(id),
    interval: fn => { const id = { id: ++serial, unref() {} }; intervals.set(id, fn); return id; },
    clearEvery: id => intervals.delete(id), ...overrides
  });
  return { session, timers, intervals, notices, restarts, get checks() { return checks; },
    busy(value) { busy = value; }, stage(value = { kind: 'asar', version: '1.9.21', files: [{ sha256: 'a' }] }) { staged = value; },
    advance(ms) { clock += ms; }, async fire() { const item = [...timers.entries()][0]; assert.ok(item, 'expected a scheduled restart'); timers.delete(item[0]); await item[1].fn(); } };
}

test('startup handshake checks once, then focus and polling detect releases while the window stays open', async () => {
  const f = fixture();
  f.session.ready(); await flush();
  assert.equal(f.checks, 1);
  f.session.focus(); await flush(); assert.equal(f.checks, 1);
  f.advance(16000); f.session.focus(); await flush(); assert.equal(f.checks, 2);
  f.advance(60000); [...f.intervals.values()][0](); await flush(); assert.equal(f.checks, 3);
  f.session.dispose(); assert.equal(f.intervals.size, 0);
});

test('a verified pending launcher shows a countdown and restarts without a click', async () => {
  const f = fixture(); f.stage();
  f.session.ready(); await flush();
  assert.equal(f.notices.at(-1).phase, 'launcher-countdown');
  assert.equal(f.timers.size, 1);
  await f.fire(); assert.deepEqual(f.restarts, [{ automatic: true }]); f.session.dispose();
});

test('Minecraft or maintenance postpones automatic restart until its lock is released', async () => {
  const f = fixture(); f.stage(); f.busy(true);
  f.session.ready(); await flush();
  assert.equal(f.notices.at(-1).phase, 'restart-deferred'); assert.equal(f.timers.size, 0);
  f.busy(false); f.session.queueRestart(); assert.equal(f.timers.size, 1);
  await f.fire(); assert.equal(f.restarts.length, 1); f.session.dispose();
});

test('a late game lock at countdown expiry never interrupts Minecraft', async () => {
  const f = fixture(); f.stage(); f.session.ready(); await flush(); f.busy(true);
  await f.fire(); assert.equal(f.restarts.length, 0); assert.equal(f.notices.at(-1).phase, 'restart-deferred'); f.session.dispose();
});

test('failed restart is visible and is not retried in a polling loop', async () => {
  const f = fixture({ restart: async () => ({ ok: false, message: 'Fixture file is locked' }) });
  f.stage(); f.session.ready(); await flush(); await f.fire();
  assert.equal(f.notices.at(-1).phase, 'error'); assert.match(f.notices.at(-1).message, /locked/);
  f.session.queueRestart(); assert.equal(f.timers.size, 0); f.session.dispose();
});

test('an attempted installer and a user-disabled updater never restart automatically', async () => {
  const f = fixture(); f.stage({ kind: 'installer', version: '1.9.21', attempted: true }); f.session.ready(); await flush();
  assert.equal(f.timers.size, 0); f.session.dispose();
  const disabled = fixture({ canRestart: () => false }); disabled.stage(); disabled.session.ready(); await flush();
  assert.equal(disabled.timers.size, 0); disabled.session.dispose();
});

test('renderer reload cancels restart and its next handshake restores the pending countdown', async () => {
  const f = fixture(); f.stage(); f.session.ready(); await flush(); f.session.pause();
  assert.equal(f.timers.size, 0); f.session.ready(); await flush(); assert.equal(f.timers.size, 1); f.session.dispose();
});

test('disabling automatic updates during the countdown releases the update lock visibly', async () => {
  let enabled = true;
  const f = fixture({ canRestart: () => enabled });
  f.stage(); f.session.ready(); await flush(); enabled = false;
  await f.fire();
  assert.equal(f.restarts.length, 0);
  assert.equal(f.notices.at(-1).phase, 'launcher-ready');
  assert.equal(f.notices.at(-1).automatic, false);
  f.session.dispose();
});

test('a thrown poll check reports failure without an unhandled rejection and can check again', async () => {
  let calls = 0;
  const f = fixture({ check: async () => { calls++; if (calls === 1) throw new Error('Fixture check failed'); } });
  f.session.ready(); await flush();
  assert.match(f.notices.at(-1).message, /Fixture check failed/);
  f.advance(60000); f.session.focus(); await flush();
  assert.equal(calls, 2); f.session.dispose();
});

test('replacing the staged package cancels its old countdown instead of leaving it stuck', async () => {
  const f = fixture(); f.stage(); f.session.ready(); await flush();
  f.stage({ kind: 'asar', version: '1.9.22', files: [{ sha256: 'b' }] });
  f.session.queueRestart();
  assert.equal(f.timers.size, 1);
  assert.equal(f.notices.at(-1).version, '1.9.22');
  await f.fire(); assert.equal(f.restarts.length, 1); f.session.dispose();
});
