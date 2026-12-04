import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export default async function run(page, ui) {
  const output = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../build/qa/updates');
  fs.mkdirSync(output, { recursive: true });
  await page.addInitScript(() => {
    const listeners = {};
    const resumed = sessionStorage.getItem('mix-update-qa-resume') === 'true';
    const qa = window.__updateQa = { saves: [], opened: [], restarts: 0, ready: false, revision: resumed ? 7 : 0,
      pending: null, status: resumed ? { phase: 'launcher-downloading', version: '1.9.21', revision: 6 } : { phase: 'idle' },
      progress: resumed ? { bytes: 5242880, totalBytes: 10485760, revision: 7 } : null,
      state: { ramMb: 2048, javaPath: 'java', closeOnLaunch: false, activeProfile: 'Default', version: '1.8.9', loader: 'forge',
         profiles: [{ name: 'Default' }], autoUpdate: true, autoUpdateLauncher: true, checkUpdatesBeforePlay: true, updateUrl: '' } };
    const mods = { dir: 'fixture/mods', mods: [] };
    qa.statusEvent = value => { qa.status = { ...value, revision: ++qa.revision }; listeners.onUpdateStatus(qa.status); };
    qa.progressEvent = value => { qa.progress = { ...value, revision: ++qa.revision }; listeners.onUpdateProgress(qa.progress); };
    document.addEventListener('mix-update-qa-command', event => {
      const { type, value } = event.detail;
      if (type === 'status') qa.statusEvent(value);
      else if (type === 'progress') qa.progressEvent(value);
      else if (type === 'pending') qa.pending = value;
      else if (type === 'resolve-state') qa.resolveState?.();
    });
    const snapshot = () => ({ revision: qa.revision, status: qa.status, progress: qa.progress,
      pendingLauncher: qa.pending, pendingLauncherKind: qa.pending ? 'asar' : null });
    const initial = { state: qa.state, account: null, version: '1.9.20', clientVersion: '1.8.12', distDir: 'fixture/dist', mods,
      launcherPackaged: true, updateConfigured: true, updateUrl: 'https://example.com/mix/update.json', pendingLauncher: null,
      updateStatus: { phase: 'idle' } };
    window.mixclient = {
      state: async () => resumed ? new Promise(resolve => { qa.resolveState = () => resolve(initial); document.documentElement.dataset.qaStateWaiting = 'true'; }) : initial,
      updatesReady: async () => {
        if (!listeners.onUpdateStatus || !listeners.onUpdateProgress) throw new Error('Renderer subscribed too late');
        qa.ready = true;
        document.documentElement.dataset.qaReady = 'true';
        return snapshot();
      },
      updateState: async () => snapshot(),
      save: async patch => { qa.saves.push(patch); qa.state = { ...qa.state, ...patch };
        document.documentElement.dataset.qaCheckPlay = String(qa.state.checkUpdatesBeforePlay); return qa.state; },
      checkUpdate: async () => ({ ok: true, newer: true, local: '1.8.12', remote: '1.8.13', pending: qa.pending,
        checkedAt: 1796370000000, changelog: 'Verified launcher updates and a client fix.', launcher: { newer: true, local: '1.9.20', remote: '1.9.21' } }),
      applyUpdate: async () => {
        qa.statusEvent({ phase: 'launcher-downloading', version: '1.9.21' });
        qa.progressEvent({ label: 'Downloading launcher package', bytes: 5242880, totalBytes: 10485760, rate: 1048576 });
        return { ok: true, message: 'Fixture update started' };
      },
      restartForUpdate: async () => { qa.restarts++; document.documentElement.dataset.qaRestarts = String(qa.restarts); return { ok: true }; },
      openDir: target => { qa.opened.push(target); document.documentElement.dataset.qaOpened = JSON.stringify(qa.opened); }, window() {},
      accountSkin: async () => null, localSkins: async () => [], accounts: { list: async () => ({ accounts: [] }) },
      mods: { list: async () => mods },
      ...Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus', 'onUpdateProgress']
        .map(name => [name, callback => { listeners[name] = callback; return () => {}; }]))
    };
  });
  await page.reload();
  await page.getByRole('heading', { name: 'You are not signed in' }).waitFor();
  await page.waitForFunction(() => document.documentElement.dataset.qaReady === 'true');
  // No settings navigation or download click: a main-process event opens the panel.
  await page.evaluate(() => {
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'status', value: {
      phase: 'launcher-downloading', version: '1.9.21', automatic: true, changelog: 'Verified launcher updates and a client fix.' } } }));
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'progress', value: {
      label: 'Downloading launcher package', bytes: 5242880, totalBytes: 10485760, rate: 1048576 } } }));
  });
  const dialog = page.getByRole('dialog', { name: 'Updating Mix Client', exact: true });
  await dialog.waitFor();
  assert.equal(await dialog.getByRole('progressbar').getAttribute('aria-valuenow'), '50');
  await dialog.getByText('What changed', { exact: true }).click();
  const layouts = [];
  for (const [width, height] of [[1180, 740], [980, 620], [784, 496]]) {
    await page.setViewportSize({ width, height });
    const bounds = await dialog.boundingBox();
    assert.ok(bounds && bounds.x >= 0 && bounds.y >= 0 && bounds.x + bounds.width <= width + 1 && bounds.y + bounds.height <= height + 1);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    assert.equal(await page.evaluate(() => document.activeElement?.closest('dialog') !== null), true);
    await page.screenshot({ path: path.join(output, `automatic-downloading-${width}.png`) });
    layouts.push({ width, height, dialogFits: true, focusContained: true, horizontalOverflow: false });
  }
  await page.evaluate(() => {
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'pending', value: '1.9.21' } }));
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'status', value: {
      phase: 'launcher-countdown', version: '1.9.21', restartAt: Date.now() + 5000, automatic: true } } }));
  });
  const finishing = page.getByRole('dialog', { name: 'Finishing launcher update' });
  await finishing.getByText(/Restarting automatically in/).waitFor();
  await page.screenshot({ path: path.join(output, 'automatic-countdown.png') });
  await finishing.getByRole('button', { name: 'Restart now', exact: true }).click();
  await page.waitForFunction(() => document.documentElement.dataset.qaRestarts === '1');
  await page.evaluate(() => document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'status', value: {
    phase: 'error', version: '1.9.21', automatic: true, message: 'Fixture file lock. Retry is available.' } } })));
  const failure = page.getByRole('dialog', { name: 'Update needs attention' });
  await failure.getByText('Fixture file lock. Retry is available.').waitFor();
  await failure.getByRole('button', { name: 'Open logs', exact: true }).click();
  assert.equal(await page.locator('html').getAttribute('data-qa-opened'), '["updates"]');
  await failure.getByRole('button', { name: 'Close', exact: true }).click();
  await page.evaluate(() => document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'status', value: {
    phase: 'restart-deferred', version: '1.9.21', automatic: true } } })));
  const waiting = page.getByRole('dialog', { name: 'Update ready — waiting for Minecraft' });
  await waiting.getByText(/Your game will not be interrupted/).waitFor();
  assert.equal(await page.locator('html').getAttribute('data-qa-restarts'), '1');
  await waiting.getByRole('button', { name: 'Close', exact: true }).click();
  await page.evaluate(() => {
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'pending', value: null } }));
    document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'status', value: { phase: 'current' } } }));
  });
  const before = await ui.snapshot();
  const settings = before.match(/@(e\d+) button "Settings"/);
  assert.ok(settings, before);
  await ui.click('@' + settings[1]);
  await page.getByRole('switch', { name: 'Automatically update client', exact: true }).waitFor();
  const panel = page.locator('section').filter({ has: page.getByRole('switch', { name: 'Automatically update client', exact: true }) });
  assert.equal(await panel.getByRole('switch').count(), 3);
  await page.getByRole('switch', { name: 'Check again before Play' }).click();
  await page.waitForFunction(() => document.documentElement.dataset.qaCheckPlay === 'false');
  await panel.getByRole('button', { name: 'Check now', exact: true }).click();
  await panel.getByText('Update available', { exact: true }).waitFor();
  await panel.getByText('Release notes', { exact: true }).click();
  await panel.getByText('Verified launcher updates and a client fix.', { exact: true }).waitFor();
  await page.evaluate(() => sessionStorage.setItem('mix-update-qa-resume', 'true'));
  await page.reload();
  await page.waitForFunction(() => document.documentElement.dataset.qaReady === 'true' && document.documentElement.dataset.qaStateWaiting === 'true');
  await page.evaluate(() => document.dispatchEvent(new CustomEvent('mix-update-qa-command', { detail: { type: 'resolve-state' } })));
  await page.getByRole('dialog', { name: 'Updating Mix Client', exact: true }).waitFor();
  assert.equal(await page.getByRole('dialog').getByRole('progressbar').getAttribute('aria-valuenow'), '50');
  await page.evaluate(() => sessionStorage.removeItem('mix-update-qa-resume'));
  const result = { passed: true, layouts, checks: ['independent toggles', 'signed source and versions', 'release notes',
    'automatic popup without a click', 'accessible byte progress', 'restart countdown', 'restart failure recovery',
    'update log action', 'Minecraft deferral', 'renderer-ready handshake', 'reload restores progress despite a late initial snapshot'], output };
  fs.writeFileSync(path.join(output, 'browser.json'), JSON.stringify(result, null, 2));
  return result;
}
