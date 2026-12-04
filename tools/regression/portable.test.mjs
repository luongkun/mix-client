import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { configurePortable } from '../../launcher-desktop/electron/portable.js';

function fixture(t) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-portable-'));
  t.after(() => fs.rmSync(dir, { recursive: true, force: true }));
  const paths = {};
  const app = { isPackaged: true, setPath(key, value) { paths[key] = value; } };
  return { dir, paths, app, executable: path.join(dir, 'MixClient.exe') };
}
test('only an explicit packaged portable sidecar changes storage paths', t => {
  const f = fixture(t);
  const env = { APPDATA: 'original-appdata' };
  assert.equal(configurePortable({ ...f, env }), null);
  fs.writeFileSync(path.join(f.dir, 'portable.json'), JSON.stringify({ format: 'mixclient-portable', version: 1, dataDir: 'data' }));
  const result = configurePortable({ ...f, env });
  assert.equal(result.root, path.join(f.dir, 'data'));
  assert.equal(f.paths.userData, path.join(f.dir, 'data/launcher'));
  assert.equal(f.paths.sessionData, path.join(f.dir, 'data/launcher/chromium'));
  assert.equal(env.APPDATA, 'original-appdata');
  assert.equal(env.MIXCLIENT_DATA_HOME, result.root);
});
test('portable storage never accepts a path outside the executable folder or a junction', t => {
  const f = fixture(t);
  fs.writeFileSync(path.join(f.dir, 'portable.json'), JSON.stringify({ format: 'mixclient-portable', version: 1, dataDir: '../escape' }));
  assert.throws(() => configurePortable({ ...f, env: {} }), /Unsupported/);
  fs.writeFileSync(path.join(f.dir, 'portable.json'), JSON.stringify({ format: 'mixclient-portable', version: 1, dataDir: 'data' }));
  fs.mkdirSync(path.join(f.dir, 'outside'));
  fs.symlinkSync(path.join(f.dir, 'outside'), path.join(f.dir, 'data'), process.platform === 'win32' ? 'junction' : 'dir');
  assert.throws(() => configurePortable({ ...f, env: {} }), /Linked/);
});
test('source builds do not consume a portable marker', t => {
  const f = fixture(t);
  fs.writeFileSync(path.join(f.dir, 'portable.json'), 'invalid');
  assert.equal(configurePortable({ ...f, app: { ...f.app, isPackaged: false }, env: {} }), null);
});
