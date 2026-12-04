import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { statusFixture } from './fixtures/status-server.mjs';

export async function testServerSuite({ window, work, root, secret }) {
  const call = (method, ...args) => window.webContents.executeJavaScript(`window.mixclient.${method}(...${JSON.stringify(args)})`);
  const f = await statusFixture();
  try {
    const state = (await call('state')).state;
    const defaultProfile = state.profiles.find(profile => profile.name === 'Default');
    let list = await call('servers.change', { operation: 'save', name: 'Loopback QA', address: f.address, profileId: defaultProfile.id });
    const entry = list.favorites[0];
    assert.equal((await call('servers.status', { id: entry.id })).players.online, 7);
    await call('profiles.change', { operation: 'rename', id: defaultProfile.id, name: 'Quick Connect QA' });
    const before = (await call('runtime.state')).history.sessions;
    const result = await window.webContents.executeJavaScript(`(async () => {
      const exited = new Promise(resolve => { const off = window.mixclient.onExit(code => { off(); resolve(code); }); });
      const launched = await window.mixclient.servers.connect({ id: ${JSON.stringify(entry.id)} });
      if (!launched.ok) throw new Error(launched.message);
      return { exit: await exited, runtime: await window.mixclient.runtime.state() };
    })()`);
    assert.equal(result.exit, 7);
    assert.equal(result.runtime.history.sessions, before + 1);
    assert.equal(result.runtime.job.server, f.address);
    assert.equal(result.runtime.job.profile, 'Quick Connect QA');
    assert.equal(result.runtime.history.recents[0].server, f.address);
    const saved = fs.readFileSync(path.join(work, 'userdata/servers.json'), 'utf8');
    assert.equal(saved.includes(secret), false);
    assert.equal((await call('servers.connect', { address: 'https://invalid.example' })).ok, false);
    list = await call('servers.change', { operation: 'remove', id: entry.id });
    assert.equal(list.favorites.length, 0);
    await call('profiles.change', { operation: 'rename', id: defaultProfile.id, name: 'Default' });
    const output = path.join(root, 'build/qa/servers');
    fs.mkdirSync(output, { recursive: true });
    fs.writeFileSync(path.join(output, 'electron-suite.json'), JSON.stringify({ passed: true, actualElectronPreloadBackend: true,
      checks: ['real loopback status and pong', 'favorite CRUD and stable profile link across rename', 'Java launch/exit/history through Quick Connect', 'invalid address rejection', 'no token in favorite storage'], runtime: result.runtime }, null, 2));
    console.log('ELECTRON SERVER SUITE OK: real status/pong, favorite CRUD, stable profile link and Quick Connect Java IPC/history');
  } finally { await f.close(); }
}
