import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export default async function run(page, ui) {
  const output = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../build/qa/servers');
  fs.mkdirSync(output, { recursive: true });
  try {
  await page.addInitScript(() => {
    const qa = window.__serverQa = { state: { ramMb: 2048, loader: 'forge', activeProfile: 'Default',
      profiles: [{ id: 'profile-default', name: 'Default' }, { id: 'profile-isolated', name: 'Isolated PvP', instance: 'isolated' }] },
      servers: { favorites: [], defaultId: null }, connections: [], statuses: 0 };
    const mark = () => { document.documentElement.dataset.qaServerStatusCount = String(qa.statuses); document.documentElement.dataset.qaServerConnections = JSON.stringify(qa.connections); };
    let serial = 1;
    let onExit;
    const result = () => structuredClone(qa.servers);
    window.mixclient = {
      state: async () => ({ state: structuredClone(qa.state), account: { name: 'ServerQA', mode: 'offline' }, version: '1.9.18', clientVersion: '1.8.12' }),
      save: async patch => { Object.assign(qa.state, patch); return structuredClone(qa.state); },
      accounts: { list: async () => ({ accounts: [] }) }, accountSkin: async () => null, localSkins: async () => [], window() {},
      servers: {
        list: async () => result(),
        change: async payload => {
          if (payload.operation === 'save') {
            if (payload.address.includes('://')) throw new Error('Enter a server hostname or IP, not a URL.');
            if (qa.servers.favorites.some(entry => entry.id !== payload.id && entry.address === payload.address)) throw new Error('That address is already in your favorites.');
            const entry = { ...payload, id: payload.id || 'server-' + serial++, profileId: payload.profileId || null };
            if (payload.id) qa.servers.favorites = qa.servers.favorites.map(previous => previous.id === payload.id ? entry : previous);
            else qa.servers.favorites.push(entry);
            qa.servers.defaultId ??= entry.id;
          } else if (payload.operation === 'default') qa.servers.defaultId = payload.id;
          else if (payload.operation === 'remove') { qa.servers.favorites = qa.servers.favorites.filter(entry => entry.id !== payload.id); qa.servers.defaultId = qa.servers.favorites[0]?.id ?? null; }
          return result();
        },
        status: async payload => {
          qa.statuses++;
          mark();
          const entry = qa.servers.favorites.find(entry => entry.id === payload.id);
          return { address: entry.address, online: entry.name !== 'Unavailable QA', pingMs: 24, version: 'Minecraft 1.8.9', protocol: 47,
            players: { online: 7, max: 40 }, motd: '<img src=x onerror=alert(1)> Local QA\nSecond line', checkedAt: Date.now(), message: 'Server refused the connection.' };
        },
        connect: async payload => {
          qa.connections.push(payload);
          mark();
          const entry = qa.servers.favorites.find(entry => entry.id === payload.id);
          const profileId = entry?.profileId || payload.profileId;
          if (profileId) qa.state.activeProfile = qa.state.profiles.find(profile => profile.id === profileId).name;
          setTimeout(() => onExit?.(0), 25);
          return { ok: true };
        }
      },
      onExit: callback => { onExit = callback; return () => {}; },
      ...Object.fromEntries(['onAuthCode', 'onAuthDone', 'onAuthError', 'onUpdateStatus'].map(name => [name, () => () => {}]))
    };
  });
  await page.reload();
  await page.getByRole('heading', { name: 'Ready, ServerQA' }).waitFor();
  const nav = page.getByRole('navigation', { name: 'Main navigation' });
  await nav.getByRole('button', { name: 'Servers', exact: true }).click();
  await page.getByRole('heading', { name: 'No favorite servers yet' }).waitFor();
  assert.equal(await page.evaluate(() => Number(document.documentElement.dataset.qaServerStatusCount || 0)), 0, 'no unsolicited network status probes');
  await page.getByRole('textbox', { name: 'Server name', exact: true }).fill('Local QA');
  await page.getByRole('textbox', { name: 'Server address', exact: true }).fill('https://not-an-address.example');
  await page.getByRole('button', { name: 'Add favorite', exact: true }).click();
  await page.getByRole('alert').filter({ hasText: 'not a URL' }).waitFor();
  assert.equal(await page.getByRole('textbox', { name: 'Server name', exact: true }).inputValue(), 'Local QA');
  assert.equal(await page.getByRole('alert').evaluate(node => node === document.activeElement), true);
  await page.getByRole('textbox', { name: 'Server address', exact: true }).fill('127.0.0.1:25566');
  await page.getByRole('combobox', { name: 'Linked profile', exact: true }).selectOption('profile-isolated');
  await page.getByRole('button', { name: 'Add favorite', exact: true }).click();
  await page.getByRole('heading', { name: 'Local QA', exact: true }).waitFor();
  await page.getByRole('button', { name: 'Check status of Local QA', exact: true }).click();
  await page.getByText('Online · 24 ms', { exact: true }).waitFor();
  assert.equal(await page.getByText('7 / 40 players', { exact: true }).count(), 1);
  assert.equal(await page.locator('img[src="x"]').count(), 0);
  await page.getByText('<img src=x onerror=alert(1)> Local QA', { exact: false }).waitFor();
  await page.getByRole('button', { name: 'Edit Local QA', exact: true }).click();
  await page.getByRole('textbox', { name: 'Server name', exact: true }).fill('PvP QA');
  await page.getByRole('button', { name: 'Save favorite', exact: true }).click();
  await page.getByRole('heading', { name: 'PvP QA', exact: true }).waitFor();
  await page.getByRole('textbox', { name: 'Server name', exact: true }).fill('Unavailable QA');
  await page.getByRole('textbox', { name: 'Server address', exact: true }).fill('127.0.0.1:25567');
  await page.getByRole('button', { name: 'Add favorite', exact: true }).click();
  await page.getByRole('button', { name: 'Refresh status', exact: true }).click();
  await page.getByText('Server refused the connection.', { exact: true }).waitFor();
  await page.getByRole('button', { name: 'Use PvP QA for Quick Connect', exact: true }).click();
  assert.equal(await page.getByRole('button', { name: 'Use PvP QA for Quick Connect' }).getAttribute('aria-pressed'), 'true');
  await page.screenshot({ path: path.join(output, 'favorites.png') });
  await nav.getByRole('button', { name: 'Home', exact: true }).click();
  await page.getByRole('region', { name: 'Home Quick Connect' }).getByRole('button', { name: 'Connect to PvP QA' }).click();
  await page.waitForFunction(() => JSON.parse(document.documentElement.dataset.qaServerConnections || '[]').length === 1);
  await page.waitForFunction(() => document.querySelector('select[aria-label="Active profile"]')?.value === 'Isolated PvP');
  assert.equal(await page.evaluate(() => JSON.parse(document.documentElement.dataset.qaServerConnections)[0].id), 'server-1');
  await nav.getByRole('button', { name: 'Servers', exact: true }).click();
  await page.getByRole('textbox', { name: 'Direct server address', exact: true }).fill('[::1]:25568');
  await page.getByRole('combobox', { name: 'Direct connect profile', exact: true }).selectOption('profile-default');
  await page.getByRole('button', { name: 'Direct connect', exact: true }).click();
  await page.waitForFunction(() => JSON.parse(document.documentElement.dataset.qaServerConnections || '[]').length === 2);
  assert.equal(await page.evaluate(() => JSON.parse(document.documentElement.dataset.qaServerConnections)[1].address), '[::1]:25568');
  await page.getByRole('button', { name: 'Remove Unavailable QA', exact: true }).click();
  await page.getByRole('button', { name: 'Cancel', exact: true }).click();
  assert.equal(await page.getByRole('heading', { name: 'Unavailable QA', exact: true }).count(), 1);
  await page.getByRole('button', { name: 'Remove Unavailable QA', exact: true }).click();
  await page.getByRole('button', { name: 'Remove favorite', exact: true }).click();
  await page.getByRole('heading', { name: 'Unavailable QA', exact: true }).waitFor({ state: 'hidden' });
  const layouts = [];
  for (const [width, height] of [[980, 620], [784, 496]]) {
    await page.setViewportSize({ width, height });
    const add = page.getByRole('button', { name: 'Add favorite', exact: true });
    await add.scrollIntoViewIfNeeded();
    const box = await add.boundingBox();
    assert.ok(box && box.x >= 0 && box.x + box.width <= width + 1);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    await page.screenshot({ path: path.join(output, `servers-${width}.png`) });
    layouts.push({ width, height, noHorizontalOverflow: true, controlsReachable: true });
  }
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.getByRole('textbox', { name: 'Server name', exact: true }).focus();
  await page.keyboard.press('Tab');
  assert.equal(await page.getByRole('textbox', { name: 'Server address', exact: true }).evaluate(node => node === document.activeElement), true);
  const snapshot = await ui.snapshot({ full: true });
  assert.match(snapshot, /Direct connect/);
  return { passed: true, checks: ['empty state without unsolicited pings', 'validation preserves input and focuses error', 'favorite create/edit/default/remove with cancel',
    'online/unavailable state with plain-text hostile MOTD', 'linked-profile Home Quick Connect', 'IPv6 direct connect', 'keyboard navigation and reduced motion'], layouts, output };
  } catch (error) {
    await page.screenshot({ path: path.join(output, 'failure.png') });
    fs.writeFileSync(path.join(output, 'failure-snapshot.txt'), await ui.snapshot({ full: true }));
    throw error;
  }
}
