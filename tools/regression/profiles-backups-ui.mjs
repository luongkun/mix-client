import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export default async function run(page, ui) {
  const output = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../build/qa/profiles-backups');
  fs.mkdirSync(output, { recursive: true });
  await page.addInitScript(() => {
    let serial = 1;
    const id = () => `00000000-0000-4000-8000-${String(serial++).padStart(12, '0')}`;
    const listeners = {};
    const qa = window.__profileQa = { state: { ramMb: 2048, width: 1600, height: 900, javaPath: 'java', fullscreen: false,
      loader: 'forge', activeProfile: 'Default', profiles: [{ id: id(), name: 'Default', note: '', instance: 'shared', runtime: {} }], autoUpdate: false },
      snapshots: [], exported: false, imported: false, savedHashes: false };
    let inventory = { dir: 'fixture/game/mods', mods: [
      { file: 'one.jar', name: 'one.jar', title: 'Example One', enabled: true, version: '1.0', metadataStatus: 'parsed', records: [{ id: 'example' }] },
      { file: 'two.jar', name: 'two.jar', title: 'Example Two', enabled: true, version: '2.0', metadataStatus: 'parsed', records: [{ id: 'example' }] }
    ] };
    const profile = () => qa.state.profiles.find(profile => profile.name === qa.state.activeProfile);
    const response = () => ({ ok: true, state: structuredClone(qa.state), mods: structuredClone(inventory) });
    const backups = () => ({ backups: structuredClone(qa.snapshots), bytes: qa.snapshots.length * 2048, keep: 5, maxBytes: 160 * 1024 * 1024 });
    const snapshot = reason => {
      const current = profile();
      const item = { id: id(), profileId: current.id, profile: current.name, instance: current.instance,
        at: Date.now(), reason, size: 2048, files: 2, mods: 2, state: structuredClone(qa.state) };
      qa.snapshots.unshift(item);
      return item;
    };
    window.mixclient = {
      state: async () => ({ ...response(), account: null, version: '1.9.18', clientVersion: '1.8.12' }),
      save: async patch => { qa.state = { ...qa.state, ...patch }; return structuredClone(qa.state); },
      accounts: { list: async () => ({ accounts: [] }) }, accountSkin: async () => null, localSkins: async () => [], window() {}, openDir() {},
      saveProfile: async ({ name, note }) => {
        const current = profile();
        current.note = note;
        current.mods = inventory.mods.filter(mod => mod.enabled).map(mod => mod.name);
        qa.savedHashes = true;
        document.documentElement.dataset.qaHashes = 'true';
        return response();
      },
      backups: {
        list: async () => backups(), create: async () => { snapshot('Manual snapshot'); return { ok: true, ...backups() }; },
        restore: async backupId => {
          const item = qa.snapshots.find(item => item.id === backupId);
          snapshot('Before restore — recovery snapshot');
          qa.state = structuredClone(item.state);
          return { ...response(), ...backups() };
        }
      },
      profiles: {
        openFolder: async profileId => { document.documentElement.dataset.qaOpenedProfile = profileId; return { ok: true, message: 'Opened the imported profile mod folder.' }; },
        change: async payload => {
          const current = qa.state.profiles.find(profile => profile.id === payload.id);
          if (payload.operation === 'edit') { Object.assign(current, { runtime: payload.runtime, note: payload.note });
            document.documentElement.dataset.qaMemory = String(current.runtime.ramMb);
            document.documentElement.dataset.qaFullscreen = String(current.runtime.fullscreen);
          }
          if (payload.operation === 'rename') { if (qa.state.activeProfile === current.name) qa.state.activeProfile = payload.name; current.name = payload.name; }
          if (payload.operation === 'duplicate' || payload.operation === 'create') qa.state.profiles.push({ ...(payload.operation === 'duplicate' ? structuredClone(current) : { runtime: {} }),
            id: id(), name: payload.name, instance: payload.instance, mods: [] });
          return response();
        },
        export: async () => { qa.exported = true; document.documentElement.dataset.qaExported = 'true'; return { ok: true, message: 'Profile exported without accounts or JARs.' }; },
        import: async payload => { qa.imported = true; qa.state.profiles.push({ id: id(), name: payload.name || 'Imported', instance: payload.instance, runtime: {}, mods: [] }); return response(); }
      },
      mods: {
        list: async () => structuredClone(inventory),
        toggle: async (file, enabled) => { inventory.mods.find(mod => mod.file === file).enabled = enabled; return { ok: true }; },
        check: async () => ({ ...structuredClone(inventory), ok: true, compatibility: {
          checked: inventory.mods.filter(mod => mod.enabled).length, errors: inventory.mods.every(mod => mod.enabled) ? 1 : 0,
          warnings: 0, unknown: 0, issues: inventory.mods.every(mod => mod.enabled) ? [{ kind: 'duplicate', severity: 'error', files: ['one.jar', 'two.jar'], message: 'Duplicate mod ID "example" appears in one.jar, two.jar.' }] : [],
          limitation: 'Metadata-only checks cannot prove compatibility. Dependencies declared only in Java annotations, coremods, mixins or runtime code may be missed.'
        } })
      },
      ...Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onUpdateStatus', 'onStorageStatus'].map(name => [name, callback => { listeners[name] = callback; return () => {}; }]))
    };
  });
  await page.reload();
  await page.getByRole('heading', { name: 'You are not signed in' }).waitFor();
  const nav = page.getByRole('navigation', { name: 'Main navigation' });
  await nav.getByRole('button', { name: 'Backup & Restore', exact: true }).click();
  await page.getByRole('heading', { name: 'No recovery points yet' }).waitFor();
  await page.getByRole('button', { name: 'Create snapshot', exact: true }).click();
  await page.getByRole('status').filter({ hasText: 'Snapshot created.' }).waitFor();
  assert.equal(await page.getByRole('button', { name: 'Restore', exact: true }).isEnabled(), true);
  await page.screenshot({ path: path.join(output, 'backups.png') });

  await nav.getByRole('button', { name: 'Profiles', exact: true }).click();
  await page.getByRole('checkbox', { name: 'Override Memory (MB)' }).check();
  await page.getByRole('spinbutton', { name: 'Memory (MB)', exact: true }).fill('4096');
  await page.getByRole('checkbox', { name: 'Override Fullscreen' }).check();
  await page.getByRole('combobox', { name: 'Fullscreen', exact: true }).selectOption('true');
  await page.getByRole('button', { name: 'Save profile settings', exact: true }).click();
  await page.waitForFunction(() => document.documentElement.dataset.qaMemory === '4096');
  assert.equal(await page.locator('html').getAttribute('data-qa-fullscreen'), 'true');
  await page.getByRole('textbox', { name: 'New profile name', exact: true }).fill('Isolated QA');
  await page.getByRole('combobox', { name: 'New profile storage', exact: true }).selectOption('isolated');
  await page.getByRole('button', { name: 'Duplicate current', exact: true }).click();
  await page.getByRole('button', { name: /^Isolated QA Isolated instance/ }).click();
  await page.getByRole('heading', { name: 'Isolated QA', exact: true }).waitFor();
  await page.getByRole('textbox', { name: 'Rename profile', exact: true }).fill('QA Renamed');
  await page.getByRole('button', { name: 'Rename', exact: true }).click();
  await page.getByRole('heading', { name: 'QA Renamed', exact: true }).waitFor();
  await page.getByRole('button', { name: 'Export profile', exact: true }).click();
  await page.waitForFunction(() => document.documentElement.dataset.qaExported === 'true');
  await page.getByRole('textbox', { name: 'New profile name', exact: true }).fill('Imported QA');
  await page.getByRole('combobox', { name: 'New profile storage', exact: true }).selectOption('shared');
  await page.getByRole('button', { name: 'Import profile', exact: true }).click();
  await page.getByRole('button', { name: 'Open mods folder for Imported QA', exact: true }).click();
  assert.ok(await page.locator('html').getAttribute('data-qa-opened-profile'));
  await page.getByRole('button', { name: /^Imported QA Shared game folder/ }).click();
  await page.getByRole('heading', { name: 'Imported QA', exact: true }).waitFor();
  assert.equal(await page.getByRole('spinbutton', { name: 'Memory (MB)', exact: true }).isDisabled(), true);
  assert.equal(await page.getByRole('spinbutton', { name: 'Memory (MB)', exact: true }).inputValue(), '2048');
  await page.screenshot({ path: path.join(output, 'profiles.png') });

  await page.getByRole('button', { name: /^Default Shared game folder/ }).click();
  await nav.getByRole('button', { name: 'Backup & Restore', exact: true }).click();
  await page.getByRole('button', { name: 'Restore', exact: true }).click();
  await page.getByRole('status').filter({ hasText: 'Snapshot restored.' }).waitFor();
  assert.equal(await page.getByRole('button', { name: 'Restore', exact: true }).count(), 2);

  await nav.getByRole('button', { name: 'Mods', exact: true }).click();
  await page.getByRole('button', { name: 'Check compatibility', exact: true }).click();
  await page.getByRole('region', { name: 'Mod compatibility report' }).getByText(/Duplicate mod ID/).waitFor();
  await page.screenshot({ path: path.join(output, 'compatibility-conflict.png') });
  await page.getByRole('button', { name: 'Added', exact: true }).last().click();
  await page.getByRole('button', { name: 'Check compatibility', exact: true }).click();
  await page.getByRole('heading', { name: 'No declared conflicts found', exact: true }).waitFor();
  await page.getByRole('button', { name: 'Use as profile', exact: true }).click();
  await page.waitForFunction(() => document.documentElement.dataset.qaHashes === 'true');

  const layouts = [];
  for (const [width, height] of [[980, 620], [784, 496]]) {
    await page.setViewportSize({ width, height });
    await nav.getByRole('button', { name: 'Profiles', exact: true }).click();
    const save = page.getByRole('button', { name: 'Save profile settings', exact: true });
    await save.scrollIntoViewIfNeeded();
    const box = await save.boundingBox();
    assert.ok(box && box.x >= 0 && box.x + box.width <= width + 1);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    await page.screenshot({ path: path.join(output, `profiles-${width}.png`) });
    await nav.getByRole('button', { name: 'Backup & Restore', exact: true }).click();
    const restore = page.getByRole('button', { name: 'Restore', exact: true }).first();
    await restore.scrollIntoViewIfNeeded();
    const restoreBox = await restore.boundingBox();
    assert.ok(restoreBox && restoreBox.x + restoreBox.width <= width + 1);
    await page.screenshot({ path: path.join(output, `backups-${width}.png`) });
    layouts.push({ width, height, noHorizontalOverflow: true, controlsReachable: true });
  }
  const snapshot = await ui.snapshot({ full: true });
  assert.match(snapshot, /recovery snapshot/);
  return { passed: true, checks: ['backup empty state/create/restore/recovery history', 'per-profile memory/fullscreen overrides',
    'isolated duplicate and rename', 'export/import, imported mod-folder access and inherited defaults', 'compatibility conflict and corrected selection', 'explicit mod-lock save'], layouts, output };
}
