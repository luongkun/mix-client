import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

export default async function run(page, ui) {
  const output = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../../build/qa/launch-center');
  fs.mkdirSync(output, { recursive: true });
  await page.addInitScript(() => {
    const listeners = {};
    const offs = name => callback => { listeners[name] = callback; return () => {}; };
    let state = { ramMb: 3072, javaPath: 'java', closeOnLaunch: false, activeProfile: 'PvP', version: '1.8.9', loader: 'forge',
      profiles: [{ name: 'Default', note: 'Default settings' }, { name: 'PvP', note: 'Local PvP profile with your HUD settings.' }], autoUpdate: false, updateUrl: '', msClientId: 'fixture' };
    let runtime = { revision: 1, job: null, history: { sessions: 3, playtimeMs: 5460000, lastPlayedAt: Date.now() - 86400000,
      recents: [{ id: 'recent-fixture', profile: 'PvP', loader: 'forge', account: 'Fixture', startedAt: Date.now() - 86400000, durationMs: 2460000, status: 'complete' }] }, lastCheck: null };
    let resolveJob;
    const emit = () => { runtime.revision++; listeners.state?.(structuredClone(runtime)); };
    const steps = ['account', 'java', 'client', 'libraries', 'assets', 'forge', 'launch'];
    const job = kind => ({ id: kind + '-fixture', kind, profile: 'PvP', loader: 'forge', status: 'preparing',
      phase: 'libraries', label: kind === 'launch' ? 'Downloading fixture-library.jar' : 'Verifying managed game files',
      startedAt: Date.now(), cancellable: true, logs: [], steps: steps.map((key, index) => ({ key, state: index < 3 ? 'complete' : index === 3 ? 'active' : 'pending' })),
      progress: { bytes: 1048576, totalBytes: 4194304, rate: 1048576 } });
    const mods = { dir: 'fixture/mods', mods: [] };
    window.mixclient = {
      state: async () => ({ state, account: { name: 'Fixture', mode: 'offline' }, mods, version: '1.9.18', clientVersion: '1.8.12',
        javaRuntime: { version: '1.8.0_fixture', arch: 'amd64' }, runtime: structuredClone(runtime) }),
      save: async patch => { state = { ...state, ...patch }; return state; },
      accountSkin: async () => null, localSkins: async () => [], accounts: { list: async () => ({ accounts: [] }) },
      mods: { list: async () => mods }, openDir: () => {}, window() {},
      launch: async () => {
        runtime.job = job('launch');
        emit();
        setTimeout(() => {
          runtime.job.logs = [
            { id: 1, at: Date.now(), level: 'info', source: 'game', text: '[INFO] Fixture game preparing' },
            { id: 2, at: Date.now(), level: 'error', source: 'game', text: '[ERROR] Mixin apply failed for fixture-render-mod.jar' }
          ];
          listeners.logs?.({ jobId: runtime.job.id, lines: structuredClone(runtime.job.logs) });
          runtime.job = { ...runtime.job, status: 'failed', cancellable: false, progress: null,
            label: 'Minecraft exited with code 1.', diagnosis: { title: 'A mod could not load',
              detail: 'Check that your mods target Minecraft 1.8.9 and the selected loader.', action: 'mods', exitCode: 1, evidence: [] } };
          emit();
          listeners.onExit?.(1);
        }, 500);
        return { ok: true, message: 'Fixture launch' };
      },
      runtime: {
        state: async () => structuredClone(runtime), onState: offs('state'), onLogs: offs('logs'),
        verify: async repair => {
          document.documentElement.dataset.qaRepair = String(repair);
          runtime.job = job(repair ? 'repair' : 'verify');
          emit();
          if (repair) {
            runtime.job = { ...runtime.job, status: 'complete', label: 'Repair completed: 240 files checked.', cancellable: false,
              progress: null, report: { checked: 240, repaired: 2, remaining: 0, unverified: 3, issues: [{ path: 'libraries/fixture.jar', reason: '', fixed: true, repairable: true }] } };
            emit();
            return { ok: true, message: runtime.job.label };
          }
          return new Promise(resolve => { resolveJob = resolve; });
        },
        cancel: async () => {
          runtime.job = { ...runtime.job, status: 'cancelled', label: 'File check cancelled.', cancellable: false, progress: null };
          emit(); resolveJob?.({ ok: false, cancelled: true, message: 'File check cancelled.' });
          return { ok: true };
        },
        export: async () => { document.documentElement.dataset.qaExported = 'true'; return { ok: true, message: 'Diagnostics exported locally.' }; }
      },
      ...Object.fromEntries(['onExit', 'onAuthCode', 'onAuthDone', 'onAuthError', 'onProgress', 'onUpdateStatus', 'onStorageStatus'].map(name => [name, offs(name)]))
    };
  });
  await page.reload();
  await page.getByRole('heading', { name: 'Ready, Fixture' }).waitFor();
  const home = await ui.snapshot({ full: true });
  assert.equal(/Notch|Jeb_|Dinnerbone|48,213|1\.8\.0 is out|2d ago/.test(home), false);
  assert.match(home, /Recent sessions/);
  await page.screenshot({ path: path.join(output, 'home.png') });

  await page.getByRole('button', { name: 'Play Mix Client', exact: true }).click();
  await page.getByRole('button', { name: 'Preparing…', exact: true }).waitFor();
  await page.getByRole('button', { name: 'Open details', exact: true }).click();
  await page.getByRole('heading', { name: 'A mod could not load', exact: true }).waitFor();
  const log = page.getByRole('log', { name: 'Game log output' });
  assert.match(await log.innerText(), /Mixin apply failed/);
  await page.getByRole('combobox', { name: 'Log level' }).selectOption('error');
  assert.equal((await log.innerText()).includes('Fixture game preparing'), false);
  await page.getByRole('textbox', { name: 'Search game logs' }).fill('no-such-fixture-line');
  await log.getByText('No log lines match these filters.').waitFor();
  await page.getByRole('textbox', { name: 'Search game logs' }).fill('Mixin');
  await page.getByRole('button', { name: 'Export diagnostics', exact: true }).click();
  assert.equal(await page.locator('html').getAttribute('data-qa-exported'), 'true');
  await page.screenshot({ path: path.join(output, 'crash-diagnosis.png') });

  await page.getByRole('button', { name: 'Verify files', exact: true }).click();
  await page.getByRole('button', { name: 'Cancel operation', exact: true }).waitFor();
  assert.equal(await page.getByRole('button', { name: 'Repair files', exact: true }).isDisabled(), true);
  await page.getByRole('button', { name: 'Cancel operation', exact: true }).click();
  await page.getByRole('status').filter({ hasText: 'File check cancelled.' }).waitFor();
  await page.getByRole('button', { name: 'Repair files', exact: true }).click();
  await page.getByText('2 repaired', { exact: true }).waitFor();
  assert.equal(await page.locator('html').getAttribute('data-qa-repair'), 'true');
  await page.getByText(/3 legacy files have no published checksum/).waitFor();
  await page.screenshot({ path: path.join(output, 'repair-report.png') });
  const layouts = [];
  for (const [width, height] of [[980, 620], [784, 496]]) {
    await page.setViewportSize({ width, height });
    await page.getByRole('navigation').getByRole('button', { name: 'Home', exact: true }).click();
    const play = page.getByRole('button', { name: 'Play Mix Client', exact: true });
    await play.scrollIntoViewIfNeeded();
    const bounds = await play.boundingBox();
    assert.ok(bounds && bounds.x >= 0 && bounds.x + bounds.width <= width + 1);
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth > innerWidth), false);
    await page.screenshot({ path: path.join(output, `home-${width}.png`) });
    await page.getByRole('navigation').getByRole('button', { name: 'Launch Center', exact: true }).click();
    const repair = page.getByRole('button', { name: 'Repair files', exact: true });
    await repair.scrollIntoViewIfNeeded();
    const repairBounds = await repair.boundingBox();
    assert.ok(repairBounds && repairBounds.x + repairBounds.width <= width + 1);
    await page.screenshot({ path: path.join(output, `center-${width}.png`) });
    layouts.push({ width, height, noHorizontalOverflow: true, playAndRepairReachable: true });
  }
  return { passed: true, checks: ['real-data home without demo friends/servers/news', 'launch progress', 'crash diagnosis',
    'log filter and search', 'local diagnostics export', 'verification cancellation', 'repair results and legacy checksum caveat'], layouts, output };
}
