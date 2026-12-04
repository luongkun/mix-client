import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { zip } from './fixtures/zip.mjs';

/** Called by electron-launch-center.mjs inside its throwaway Electron profile. */
export async function testProfileSuite({ window, dialog, shell, work, root, secret }) {
  const call = (method, ...args) => window.webContents.executeJavaScript(`window.mixclient.${method}(...${JSON.stringify(args)})`);
  const game = path.join(work, 'appdata/.mixclient/game');
  fs.mkdirSync(path.join(game, 'mixclient/profile'), { recursive: true });
  fs.mkdirSync(path.join(game, 'saves'), { recursive: true });
  fs.writeFileSync(path.join(game, 'options.txt'), 'key_key.attack:-100\n');
  fs.writeFileSync(path.join(game, 'mixclient/profile/Default.json'), '{"Appearance":{},"Mods":{"fps":{}}}');
  fs.writeFileSync(path.join(game, 'mixclient/Account.json'), '{"Refresh Token":"do-not-copy-account"}');
  fs.writeFileSync(path.join(game, 'saves/world.dat'), 'do-not-copy-world');
  const jar = zip({ 'mcmod.info': JSON.stringify([{ modid: 'suite', name: 'Suite', version: '1.0', mcversion: '1.8.9' }]) });
  fs.writeFileSync(path.join(game, 'mods/suite.jar'), jar);
  const activeTokenFile = path.join(work, 'userdata/session.bin');
  const tokenHash = crypto.createHash('sha256').update(fs.readFileSync(activeTokenFile)).digest('hex');
  await call('saveProfile', { name: 'Default', note: 'E2E source profile' });
  const source = (await call('state')).state.profiles.find(profile => profile.name === 'Default');
  const backup = await call('backups.create');
  assert.ok(backup.id);
  await call('profiles.change', { operation: 'edit', id: source.id, runtime: { ramMb: 4096 } });
  fs.writeFileSync(path.join(game, 'options.txt'), 'modified-options');
  const original = { showMessageBox: dialog.showMessageBox, showSaveDialog: dialog.showSaveDialog, showOpenDialog: dialog.showOpenDialog };
  const originalOpenPath = shell.openPath;
  try {
    dialog.showMessageBox = async () => ({ response: 0 });
    assert.equal((await call('backups.restore', backup.id)).canceled, true);
    assert.equal(fs.readFileSync(path.join(game, 'options.txt'), 'utf8'), 'modified-options');
    dialog.showMessageBox = async () => ({ response: 1 });
    const restored = await call('backups.restore', backup.id);
    assert.equal(restored.state.profiles.find(profile => profile.id === source.id).runtime.ramMb, undefined);
    assert.match(fs.readFileSync(path.join(game, 'options.txt'), 'utf8'), /key_key/);
    assert.ok(restored.backups.some(entry => /recovery snapshot/.test(entry.reason)));
    assert.equal(fs.readFileSync(path.join(game, 'saves/world.dat'), 'utf8'), 'do-not-copy-world');
    const duplicated = await call('profiles.change', { operation: 'duplicate', id: source.id, name: 'Isolated Suite', instance: 'isolated' });
    const isolated = duplicated.state.profiles.find(profile => profile.name === 'Isolated Suite');
    const isolatedGame = path.join(work, 'appdata/.mixclient/instances', isolated.id, 'game');
    assert.deepEqual(fs.readFileSync(path.join(isolatedGame, 'mods/suite.jar')), jar);
    assert.equal(fs.existsSync(path.join(isolatedGame, 'saves')), false);
    assert.equal(fs.existsSync(path.join(isolatedGame, 'mixclient/Account.json')), false);
    await call('save', { activeProfile: isolated.name });
    await call('profiles.change', { operation: 'edit', id: isolated.id, runtime: { ramMb: 3072, width: 1280, height: 720, fullscreen: true, loader: 'forge' } });
    const renamed = await call('profiles.change', { operation: 'rename', id: isolated.id, name: 'Renamed Suite' });
    assert.equal(renamed.state.activeProfile, 'Renamed Suite');
    assert.equal(fs.existsSync(path.join(isolatedGame, 'mixclient/profile/Renamed Suite.json')), true);
    const exportedPath = path.join(work, 'exported-profile.json');
    dialog.showSaveDialog = async () => ({ filePath: exportedPath, canceled: false });
    assert.equal((await call('profiles.export', isolated.id)).ok, true);
    const exported = JSON.parse(fs.readFileSync(exportedPath, 'utf8'));
    assert.equal(exported.profile.runtime.fullscreen, true);
    assert.equal(exported.profile.runtime.ramMb, 3072);
    assert.equal(exported.profile.modLocks[0].sha256.length, 64);
    assert.equal(JSON.stringify(exported).includes(secret), false);
    assert.equal(JSON.stringify(exported).includes('do-not-copy-account'), false);
    assert.equal(exported.profile.runtime.javaPath, undefined);
    dialog.showOpenDialog = async () => ({ canceled: false, filePaths: [exportedPath] });
    const imported = await call('profiles.import', { name: 'Imported Suite', instance: 'isolated' });
    assert.ok(imported.state.profiles.some(profile => profile.name === 'Imported Suite' && profile.id !== isolated.id));
    assert.equal(imported.state.activeProfile, 'Renamed Suite');
    const importedProfile = imported.state.profiles.find(profile => profile.name === 'Imported Suite');
    let opened;
    shell.openPath = async dir => { opened = dir; return ''; };
    assert.equal((await call('profiles.openFolder', importedProfile.id)).ok, true);
    assert.equal(opened, path.join(work, 'appdata/.mixclient/instances', importedProfile.id, 'game/mods'));
    await assert.rejects(call('save', { activeProfile: 'Imported Suite' }), /missing mods/);
    assert.equal((await call('state')).state.activeProfile, 'Renamed Suite');
    let report = await call('mods.check');
    assert.equal(report.compatibility.errors, 0);
    const changed = Buffer.from(jar);
    changed[10] ^= 1;
    fs.writeFileSync(path.join(isolatedGame, 'mods/suite.jar'), changed);
    report = await call('mods.check');
    assert.ok(report.compatibility.issues.some(issue => issue.kind === 'changed-lock'));
    const refused = await call('launch', { profile: 'Renamed Suite' });
    assert.equal(refused.ok, false);
    assert.ok(refused.compatibility.issues.some(issue => issue.kind === 'changed-lock'));
    await call('saveProfile', { name: 'Renamed Suite', note: 'Explicitly acknowledged changed JAR' });
    assert.equal((await call('mods.check')).compatibility.errors, 0);
    fs.writeFileSync(path.join(isolatedGame, 'mods/duplicate.jar'), jar);
    report = await call('mods.check');
    assert.ok(report.compatibility.issues.some(issue => issue.kind === 'duplicate'));
    await call('profiles.change', { operation: 'edit', id: isolated.id, runtime: { loader: 'forge' } });
    // Include both files in the saved set so the Forge preflight sees the duplicate too.
    await call('saveProfile', { name: 'Renamed Suite', note: 'Duplicate ID fixture' });
    dialog.showMessageBox = async () => ({ response: 0 });
    const duplicateRefused = await call('launch', { profile: 'Renamed Suite' });
    assert.equal(duplicateRefused.ok, false);
    assert.ok(duplicateRefused.compatibility.issues.some(issue => issue.kind === 'duplicate'));
    assert.equal(crypto.createHash('sha256').update(fs.readFileSync(activeTokenFile)).digest('hex'), tokenHash);
    for (const name of fs.readdirSync(path.join(work, 'userdata/backups'))) {
      const text = fs.readFileSync(path.join(work, 'userdata/backups', name), 'utf8');
      assert.equal(text.includes(secret) || text.includes('do-not-copy-account') || text.includes('do-not-copy-world'), false);
    }
    const result = { passed: true, actualElectronAndPreload: true, nativeDialogs: 'stubbed to temporary paths and explicit cancel/confirm responses',
      checks: ['snapshot/restore/cancel/recovery point', 'world/account/token preservation', 'isolated mod/HUD/options duplicate',
        'runtime overrides and stable-ID rename', 'export/import without credentials/Java path', 'inactive imported mod-folder access and missing-mod refusal', 'SHA-256 drift and explicit re-lock',
        'Forge duplicate-ID preflight before download/spawn'], report: report.compatibility };
    const output = path.join(root, 'build/qa/profiles-backups');
    fs.mkdirSync(output, { recursive: true });
    fs.writeFileSync(path.join(output, 'electron-suite.json'), JSON.stringify(result, null, 2));
    console.log('ELECTRON PROFILE SUITE OK: backups/restore, isolated duplicate, runtime/rename, export/import, compatibility and hash-lock preflight');
    return result;
  } finally { Object.assign(dialog, original); shell.openPath = originalOpenPath; }
}
