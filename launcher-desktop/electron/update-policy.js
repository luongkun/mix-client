import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { readBounded } from './safe-files.js';

const measured = new Map();
const digest = file => crypto.createHash('sha256').update(fs.readFileSync(file)).digest('hex');
function inventory(dir, prefix = '') {
  return fs.readdirSync(dir, { withFileTypes: true }).sort((a, b) => a.name.localeCompare(b.name)).flatMap(entry => {
    if (entry.isSymbolicLink()) throw new Error('Linked runtime file.');
    const relative = prefix + entry.name;
    if (entry.isDirectory()) return inventory(path.join(dir, entry.name), relative + '/');
    if (!entry.isFile()) throw new Error('Invalid runtime file.');
    return [{ path: relative, sha256: digest(path.join(dir, entry.name)) }];
  });
}

export function runtimeIdentity(resources, electronVersion = process.versions.electron) {
  let identity = {};
  try { identity = JSON.parse(readBounded(path.join(resources, 'update-runtime.json'), 4096)); }
  catch {
    // Old releases lack a receipt. Measure their real bundled files rather than
    // downloading a full installer solely to add metadata for an identical runtime.
    if (!measured.has(resources)) {
      const actual = {};
      try { actual.bridgeSha256 = digest(path.join(resources, 'dist/MixClient-Launcher.jar')); } catch { /* unknown */ }
      try { actual.jreSha256 = crypto.createHash('sha256').update(JSON.stringify(inventory(path.join(resources, 'jre')))).digest('hex'); } catch { /* unknown */ }
      measured.set(resources, actual);
    }
    identity = measured.get(resources);
  }
  return { ...identity, ...(electronVersion ? { electron: electronVersion } : {}) };
}

/** A portable folder must never be silently converted into an installed app. */
export function launcherDelivery(launcher, { packaged, portable, platform = process.platform, runtime = {}, canReplace = true } = {}) {
  if (!launcher || !packaged) return { kind: 'none', message: 'Launcher updates require a packaged application.' };
  const compatible = !launcher.runtime || Object.entries(launcher.runtime).every(([key, value]) => runtime[key] === value);
  const installer = Boolean(launcher.installer) && platform === 'win32' && !portable;
  if (installer && (launcher.mode === 'installer' || !compatible || !launcher.files.length)) return { kind: 'installer' };
  if (compatible && launcher.files.length && canReplace) return { kind: 'asar' };
  if (platform === 'linux' && !canReplace) {
    return { kind: 'manual', message: 'Install the newer Linux package manually; this installation folder is read-only.' };
  }
  return { kind: 'manual', message: portable
    ? 'This release changes the bundled runtime. Download a new portable folder; your current portable data has not been changed.'
    : 'This release needs a full installer for its bundled runtime. Download the new installer to update the launcher.' };
}

export function installedRuntime(resources) {
  return resources && fs.existsSync(resources) ? runtimeIdentity(resources) : {};
}
