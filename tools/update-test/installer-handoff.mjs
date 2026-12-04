/* Exercises the real Windows helper after its Electron parent exits.
   The only EXE it runs is a tiny fixture compiled here; no real install is touched. */
import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { createRequire } from 'node:module';
import { spawnSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';

const file = fileURLToPath(import.meta.url);
const root = path.resolve(path.dirname(file), '../..');

if (process.platform !== 'win32') {
  console.log('INSTALLER HANDOFF SKIPPED: Windows-only fixture.');
} else if (process.versions.electron) {
  const { app } = await import('electron');
  const work = process.env.MIX_UPDATER_QA;
  app.setPath('userData', path.join(work, 'electron-data'));
  app.disableHardwareAcceleration();
  app.whenReady().then(async () => { try {
    const updater = await import('../../launcher-desktop/electron/installer-update.js');
    const result = await updater.applyOnQuit({ workDir: work, exe: process.execPath, relaunch: false });
    fs.writeFileSync(path.join(work, 'electron-result.json'), JSON.stringify(result));
    app.exit(result.ok ? 0 : 1);
  } catch (error) { console.error(error.stack); app.exit(1); } });
} else {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const work = fs.mkdtempSync(path.join(parent, 'mix-electron-update-'));
  const output = path.join(root, 'build/qa/updates');
  fs.mkdirSync(output, { recursive: true });
  let completed = false;
  try {
    const source = path.join(work, 'Fixture.cs');
    const fixture = path.join(work, 'Fixture.exe');
    fs.writeFileSync(source, 'using System; using System.IO; using System.Reflection; class Program { static int Main(string[] args) { File.WriteAllText(Assembly.GetExecutingAssembly().Location + ".ran", Environment.CommandLine); return 0; } }');
    const compiled = spawnSync(path.join(process.env.SystemRoot, 'Microsoft.NET/Framework64/v4.0.30319/csc.exe'),
      ['/nologo', '/target:exe', `/out:${fixture}`, source], { encoding: 'utf8', timeout: 15000 });
    assert.equal(compiled.status, 0, compiled.error?.message || compiled.stderr || compiled.stdout);
    const bytes = fs.readFileSync(fixture);
    const sha256 = crypto.createHash('sha256').update(bytes).digest('hex');
    const staged = path.join(work, 'installers', sha256 + '.exe');
    fs.mkdirSync(path.dirname(staged));
    fs.copyFileSync(fixture, staged);
    fs.writeFileSync(path.join(work, 'installer-pending.json'), JSON.stringify({ version: '999.0.0', sha256, size: bytes.length, file: staged, kind: 'installer' }));
    const electron = createRequire(path.join(root, 'launcher-desktop/package.json'))('electron');
    const env = { ...process.env, MIX_UPDATER_QA: work };
    delete env.ELECTRON_RUN_AS_NODE;
    const result = spawnSync(electron, [file], { env, encoding: 'utf8', timeout: 25000 });
    assert.equal(result.status, 0, result.error?.message || result.stderr || result.stdout);
    const { lastAttempt } = await import('../../launcher-desktop/electron/installer-update.js');
    const deadline = Date.now() + 15000;
    let attempt;
    while (Date.now() < deadline) {
      attempt = lastAttempt(work);
      if (['installed', 'failed'].includes(attempt?.phase)) break;
      await new Promise(resolve => setTimeout(resolve, 100));
    }
    assert.equal(attempt?.phase, 'installed', fs.readFileSync(path.join(work, 'apply-installer.log'), 'utf8'));
    assert.ok(fs.readFileSync(staged + '.ran', 'utf8').includes('--updated'));
    fs.writeFileSync(path.join(output, 'electron-installer-handoff.json'), JSON.stringify({ passed: true,
      installer: 'locally compiled inert fixture', realInstallerExecuted: false, electronParentExited: true,
      helperSurvivedParentExit: true, attempt }, null, 2));
    completed = true;
    console.log('ELECTRON INSTALLER HANDOFF OK: real Electron exit, surviving PowerShell helper, hash-verified inert fixture, completion ledger.');
  } finally {
    if (completed) await fs.promises.rm(work, { recursive: true, force: true, maxRetries: 20, retryDelay: 100 });
    else console.error(`Failed fixture evidence retained at ${work}`);
  }
}
