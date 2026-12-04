import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

/* Browser-runner script. Its IPC fixture never touches the real account store. */
export default async function run(page, ui) {
  const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
  const output = path.join(root, 'build/qa');
  fs.mkdirSync(output, { recursive: true });
  await page.addInitScript(() => {
    const listeners = {};
    const qa = window.__mixQa = { failSave: false, saves: [], profiles: [], opened: [], state: {
      ramMb: 2048, javaPath: 'java', closeOnLaunch: false, activeProfile: 'Default', version: '1.8.9', loader: 'forge',
      profiles: [{ name: 'Default' }, { name: 'PvP' }], autoUpdate: true, updateUrl: '', msClientId: 'fixture'
    } };
    const mods = { dir: 'fixture/mods', mods: [] };
    window.mixclient = {
      state: async () => ({ state: qa.state, account: null, version: '1.9.18', clientVersion: '1.8.12', distDir: 'fixture/dist', mods,
        credentialStorage: { persistent: false, message: 'OS credential protection is unavailable. New sign-ins stay in memory until the launcher closes.' } }),
      save: async patch => {
        qa.saves.push(patch);
        if (document.documentElement.dataset.qaFailSave === 'true') throw new Error('Fixture disk is read-only');
        qa.state = { ...qa.state, ...patch };
        document.documentElement.dataset.qaActiveProfile = qa.state.activeProfile;
        return qa.state;
      },
      saveProfile: async profile => {
        qa.profiles.push(profile);
        qa.state = { ...qa.state, activeProfile: profile.name,
          profiles: [...qa.state.profiles.filter(entry => entry.name !== profile.name), { ...profile, mods: [] }] };
        document.documentElement.dataset.qaProfileNote = profile.note;
        return { state: qa.state, mods };
      },
      checkUpdate: async () => ({ ok: true, newer: false, local: '1.8.12', remote: '1.8.12', launcher: { local: '1.9.18', remote: '1.9.18' } }),
      accountSkin: async () => null, localSkins: async () => [], accounts: { list: async () => ({ accounts: [] }) },
      mods: { list: async () => mods }, openDir: target => qa.opened.push(target), window() {},
      onStorageStatus: callback => { listeners.storage = callback; return () => {}; },
      ...Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus'].map(name => [name, callback => {
        listeners[name] = callback;
        return () => {};
      }]))
    };
  });
  await page.reload();
  await page.getByRole('heading', { name: 'You are not signed in' }).waitFor();
  let snapshot = await ui.snapshot();
  const settings = snapshot.match(/@(e\d+) button "Settings"/);
  assert.ok(settings, snapshot);
  await ui.click('@' + settings[1]);
  await page.getByRole('combobox', { name: 'Default profile' }).waitFor();

  await page.getByRole('combobox', { name: 'Default profile' }).selectOption('PvP');
  await page.waitForFunction(() => document.documentElement.dataset.qaActiveProfile === 'PvP');
  await page.getByRole('button', { name: 'Check now' }).click();
  await page.getByText('Mix Client is up to date', { exact: true }).waitFor();

  await page.evaluate(() => { document.documentElement.dataset.qaFailSave = 'true'; });
  await page.getByRole('combobox', { name: 'Default profile' }).selectOption('Default');
  await page.getByText('Could not save settings: Fixture disk is read-only', { exact: true }).waitFor();
  assert.equal(await page.getByRole('combobox', { name: 'Default profile' }).inputValue(), 'PvP');
  await page.evaluate(() => { document.documentElement.dataset.qaFailSave = 'false'; });
  await page.screenshot({ path: path.join(output, 'launcher-settings.png') });

  snapshot = await ui.snapshot();
  const accountTab = snapshot.match(/@(e\d+) (?:button|tab) "Account"/);
  assert.ok(accountTab, snapshot);
  // The sidebar Account button precedes the settings sub-tab; target the visible tab by role.
  const tab = page.getByRole('tab', { name: 'Account', exact: true });
  if (await tab.count()) await tab.click();
  else await page.getByRole('button', { name: 'Account', exact: true }).last().click();
  await page.getByText('Session storage', { exact: true }).waitFor();
  await page.getByText(/New sign-ins stay in memory until the launcher closes/).waitFor();
  await page.screenshot({ path: path.join(output, 'launcher-account-storage.png') });

  await page.getByRole('button', { name: 'Create profile', exact: true }).click();
  await page.getByRole('heading', { name: 'New pack', exact: true }).waitFor();
  await page.getByLabel('Pack name', { exact: true }).fill('QA Pack');
  await page.getByLabel('Summary', { exact: true }).fill('Browser fixture profile');
  await page.getByRole('button', { name: 'Use as profile', exact: true }).click();
  await page.getByRole('status').filter({ hasText: 'Profile QA Pack saved' }).waitFor();
  assert.equal(await page.locator('html').getAttribute('data-qa-profile-note'), 'Browser fixture profile');
  await page.screenshot({ path: path.join(output, 'launcher-profile.png') });

  const layouts = [];
  for (const [width, height] of [[980, 620], [784, 496]]) {
    await page.setViewportSize({ width, height });
    const save = page.getByRole('button', { name: 'Use as profile', exact: true });
    await save.scrollIntoViewIfNeeded();
    const rect = await save.boundingBox();
    assert.ok(rect && rect.x >= 0 && rect.x + rect.width <= width + 1);
    const overflow = await page.evaluate(() => document.documentElement.scrollWidth > innerWidth);
    assert.equal(overflow, false);
    const account = page.getByRole('navigation', { name: 'Main navigation' }).getByRole('button', { name: 'Account', exact: true });
    await account.scrollIntoViewIfNeeded();
    const accountRect = await account.boundingBox();
    assert.ok(accountRect && accountRect.y >= 0 && accountRect.y + accountRect.height <= height + 1);
    layouts.push({ width, height, saveButtonReachable: true, accountNavigationReachable: true, horizontalOverflow: overflow });
    await page.screenshot({ path: path.join(output, `launcher-profile-${width}.png`) });
  }
  return { passed: true, checks: ['profile selection', 'save failure rollback', 'manual update feedback', 'credential storage notice',
    'create-profile navigation', 'visible profile save feedback', 'summary persistence'], layouts, output };
}
