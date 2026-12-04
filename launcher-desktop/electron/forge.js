/* Forge 1.8.9 installation.

   Copying a mod into `mods/` only does something when the game actually runs
   FML, and FML is not part of the client build: it has to be installed the
   same way the official launcher does it — a version profile plus the
   libraries it names.

   The Forge installer jar carries both the profile (`install_profile.json`
   → `versionInfo`) and the universal jar, so a single 4 MB download is enough
   to build a complete, standalone install under `.minecraft`. */

import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { fileMatches } from './downloads.js';
import {
  dataDir,
  download,
  librariesDir,
  mavenPath,
  minecraftDir,
  readZipEntry,
  versionMeta
} from './minecraft.js';

/* pinned to the same build the client compiles against (build.gradle) */
export const FORGE_VERSION = '1.8.9-11.15.1.2318-1.8.9';
export const FORGE_ID = `1.8.9-forge${FORGE_VERSION}`;
const MAVEN = 'https://maven.minecraftforge.net/';
const INSTALLER_URL = `${MAVEN}net/minecraftforge/forge/${FORGE_VERSION}/forge-${FORGE_VERSION}-installer.jar`;
/* Official Maven sidecar for this exact legacy build, pinned with the version. */
const INSTALLER_SHA1 = 'ec0293ff0776b8831f2ed90511bab76e635dda0c';
const UNIVERSAL_ENTRY = `forge-${FORGE_VERSION}-universal.jar`;
/* the profile names the forge artifact without a classifier, but the file on
   disk is the universal jar; the merged profile below says so explicitly */
const FORGE_LIBRARY = `net.minecraftforge:forge:${FORGE_VERSION}:universal`;

/* Legacy Forge 1.8.9 metadata omits SHA-1 checksums on these frozen Maven artifacts.
   Pinning their verified SHA-1 and byte size lets ensure() and verify() hash-check
   every Forge 1.8.9 library instead of leaving them unverified. */
export const PINNED_LIBRARIES = Object.freeze({
  [FORGE_LIBRARY]: { sha1: 'beda619c465af293e63952dd573c137c17c0a4cd', size: 3805686 },
  'net.minecraft:launchwrapper:1.12': { sha1: '111e7bea9c968cdb3d06ef4632bf7ff0824d0f36', size: 32999 },
  'org.ow2.asm:asm-all:5.0.3': { sha1: '4333508b8dd8ee72aa4e39afa713b3a74579b773', size: 241639 },
  'com.typesafe.akka:akka-actor_2.11:2.3.3': { sha1: 'ed62e9fc709ca0f2ff1a3220daa8b70a2870078e', size: 2514991 },
  'com.typesafe:config:1.2.1': { sha1: 'f771f71fdae3df231bcd54d5ca2d57f0bf93f467', size: 219554 },
  'org.scala-lang:scala-actors-migration_2.11:1.1.0': { sha1: 'dfa8bc42b181d5b9f1a5dd147f8ae308b893eb6f', size: 58018 },
  'org.scala-lang:scala-compiler:2.11.1': { sha1: '56ea2e6c025e0821f28d73ca271218b8dd04926a', size: 13449765 },
  'org.scala-lang.plugins:scala-continuations-library_2.11:1.0.2': { sha1: '0e517c53a7e9acd6b1668c5a35eccbaa3bab9aac', size: 25365 },
  'org.scala-lang.plugins:scala-continuations-plugin_2.11.1:1.0.2': { sha1: 'f361a3283452c57fa30c1ee69448995de23c60f7', size: 206575 },
  'org.scala-lang:scala-library:2.11.1': { sha1: '0e11da23da3eabab9f4777b9220e60d44c1aab6a', size: 5538130 },
  'org.scala-lang:scala-parser-combinators_2.11:1.0.1': { sha1: 'f05d7345bf5a58924f2837c6c1f4d73a938e1ff0', size: 419701 },
  'org.scala-lang:scala-reflect:2.11.1': { sha1: '6580347e61cc7f8e802941e7fde40fa83b8badeb', size: 4372892 },
  'org.scala-lang:scala-swing_2.11:1.0.1': { sha1: 'b1cdd92bd47b1e1837139c1c53020e86bb9112ae', size: 726500 },
  'org.scala-lang:scala-xml_2.11:1.0.2': { sha1: '7a80ec00aec122fba7cd4e0d4cdd87ff7e4cb6d0', size: 648679 },
  'lzma:lzma:0.0.1': { sha1: '521616dc7487b42bef0e803bd2fa3faf668101d7', size: 5762 },
  'java3d:vecmath:1.5.2': { sha1: '79846ba34cbd89e2422d74d53752f993dcc2ccaf', size: 318956 },
  'net.sf.trove4j:trove4j:3.0.3': { sha1: '42ccaf4761f0dfdfa805c9e340d99a755907e2dd', size: 2523218 }
});

export const profileDir = () => path.join(minecraftDir(), 'versions', FORGE_ID);
export const profileFile = () => path.join(profileDir(), `${FORGE_ID}.json`);
export const universalFile = () => path.join(librariesDir(), mavenPath(FORGE_LIBRARY));
const cacheDir = () => path.join(dataDir(), 'cache');

export function status() {
  const profile = profileFile();
  const universal = universalFile();
  return {
    version: FORGE_VERSION,
    id: FORGE_ID,
    dir: profileDir(),
    profile: fs.existsSync(profile) ? profile : null,
    universal: fs.existsSync(universal) ? universal : null,
    installed: fs.existsSync(profile) && fs.statSync(profile).size > 0
      && fs.existsSync(universal) && fs.statSync(universal).size > 0
  };
}

/* Forge adds no natives of its own, so the vanilla set extracted by
   ensureInstalled() is the whole story; only the plain libraries matter. */
function mergeLibraries(vanilla, forgeInfo) {
  const byName = new Map();
  for (const library of vanilla.libraries ?? []) {
    byName.set(library.name, { ...library });
  }
  for (const library of forgeInfo.libraries ?? []) {
    if (library.clientreq === false) {
      continue;
    }
    const base = byName.get(library.name) ?? {};
    const merged = { ...base, ...library };
    /* Forge leaves the url out for the artifacts vanilla already ships
       (launchwrapper, asm-all, lzma, trove4j): keep the Mojang download info */
    if (!merged.url && base.url) {
      merged.url = base.url;
    }
    if (!merged.downloads && base.downloads) {
      merged.downloads = base.downloads;
    }
    if (library.name.startsWith('net.minecraftforge:forge:')) {
      merged.name = FORGE_LIBRARY;
    }
    byName.set(library.name, merged);
  }
  return [...byName.values()];
}

function remoteFor(library) {
  const artifact = library.downloads?.artifact;
  const pinned = PINNED_LIBRARIES[library.name];
  if (artifact?.url) {
    return { url: artifact.url, sha1: artifact.sha1 ?? pinned?.sha1, size: artifact.size ?? pinned?.size };
  }
  const base = (library.url ?? 'https://libraries.minecraft.net/')
    .replace(/^http:\/\/files\.minecraftforge\.net\/maven\//, MAVEN).replace(/^http:/, 'https:');
  const relative = mavenPath(library.name).split(path.sep).join('/');
  return { url: `${base.replace(/\/?$/, '/')}${relative}`, sha1: pinned?.sha1, size: pinned?.size };
}

/* Same file layout a normal launcher expects, so an existing Forge profile
   (or a second launcher) keeps working with what we write. */
export async function ensure({ onProgress = () => {}, signal, force = false } = {}) {
  const before = status();
  if (before.installed && !force) {
    return { ...before, changed: false };
  }

  onProgress({ phase: 'forge', done: 0, total: 1, label: 'Downloading the Forge installer…' });
  const installer = path.join(cacheDir(), `forge-${FORGE_VERSION}-installer.jar`);
  const transfer = value => onProgress({ phase: 'forge', stage: value.stage, bytes: value.current,
    totalBytes: value.total, rate: value.rate, label: `${value.stage === 'verifying' ? 'Verifying' : 'Downloading'} ${value.file}` });
  await download(INSTALLER_URL, installer, { signal, sha1: INSTALLER_SHA1, onProgress: transfer });

  const profileEntry = readZipEntry(installer, 'install_profile.json');
  if (!profileEntry) {
    throw new Error('The Forge installer has no install_profile.json.');
  }
  const info = JSON.parse(profileEntry.toString('utf8')).versionInfo;
  if (!info?.libraries) {
    throw new Error('The Forge installer profile has no libraries.');
  }

  const universal = readZipEntry(installer, UNIVERSAL_ENTRY);
  if (!universal) {
    throw new Error(`The Forge installer has no ${UNIVERSAL_ENTRY}.`);
  }
  const universalPath = universalFile();
  fs.mkdirSync(path.dirname(universalPath), { recursive: true });
  const writeAtomic = (target, bytes) => {
    const temp = target + '.mixforge';
    fs.writeFileSync(temp, bytes);
    fs.renameSync(temp, target);
  };
  writeAtomic(universalPath, universal);
  /* the unclassified name is what the raw profile points at */
  writeAtomic(path.join(path.dirname(universalPath), `forge-${FORGE_VERSION}.jar`), universal);

  const vanilla = await versionMeta(signal);
  const libraries = mergeLibraries(vanilla, info);
  const forgeLibrary = libraries.find(library => library.name === FORGE_LIBRARY);
  if (forgeLibrary) forgeLibrary.downloads = { artifact: { url: `${MAVEN}net/minecraftforge/forge/${FORGE_VERSION}/${UNIVERSAL_ENTRY}`,
    sha1: crypto.createHash('sha1').update(universal).digest('hex'), size: universal.length } };
  const installable = libraries.filter((library) => !library.natives);
  let done = 0;
  for (const library of installable) {
    if (signal?.aborted) {
      throw new Error('Download cancelled.');
    }
    const target = path.join(librariesDir(), mavenPath(library.name));
    const remote = remoteFor(library);
    if (!library.downloads?.artifact && remote.sha1) {
      library.downloads = { artifact: { url: remote.url, sha1: remote.sha1, ...(remote.size ? { size: remote.size } : {}) } };
    }
    if (force || !fs.existsSync(target) || fs.statSync(target).size === 0) {
      await download(remote.url, target, { sha1: remote.sha1, size: remote.size ?? library.downloads?.artifact?.size,
        signal, onProgress: transfer, force: force && !remote.sha1 });
    }
    done += 1;
    if (done % 4 === 0 || done === installable.length) {
      onProgress({
        phase: 'forge',
        done,
        total: installable.length,
        label: `Forge libraries ${done}/${installable.length}`
      });
    }
  }

  const profile = {
    id: FORGE_ID,
    time: info.time,
    releaseTime: info.releaseTime,
    type: 'release',
    mainClass: info.mainClass ?? 'net.minecraft.launchwrapper.Launch',
    minecraftArguments: info.minecraftArguments,
    minimumLauncherVersion: info.minimumLauncherVersion ?? 14,
    inheritsFrom: '1.8.9',
    jar: '1.8.9',
    assets: info.assets ?? vanilla.assets,
    assetIndex: vanilla.assetIndex,
    libraries
  };
  fs.mkdirSync(profileDir(), { recursive: true });
  writeAtomic(profileFile(), JSON.stringify(profile, null, 2));
  onProgress({ phase: 'forge', done: 1, total: 1, label: 'Forge ready' });

  return { ...status(), changed: true };
}

export async function verify({ repair = false, onProgress = () => {}, signal } = {}) {
  const previous = repair ? await verify({ repair: false, onProgress, signal }) : null;
  if (repair) await ensure({ force: true, signal, onProgress });
  const report = { scope: 'Forge files', checked: 0, total: 0, repaired: 0, remaining: 0, unverified: 0, issues: [] };
  let profile;
  try { profile = JSON.parse(await fs.promises.readFile(profileFile(), 'utf8')); } catch {
    report.remaining = 1;
    report.issues.push({ path: 'Forge/version.json', reason: 'Forge profile is missing or unreadable.', repairable: true, fixed: false });
    return report;
  }
  if (!Array.isArray(profile.libraries) || !profile.libraries.some(library => library.name === FORGE_LIBRARY)) {
    report.remaining = 1;
    report.issues.push({ path: 'Forge/version.json', reason: 'Forge profile contains no Forge runtime library.', repairable: true, fixed: false });
    return report;
  }
  const libraries = (profile.libraries ?? []).filter(library => !library.natives);
  report.total = libraries.length;
  for (const library of libraries) {
    signal?.throwIfAborted();
    const target = path.join(librariesDir(), mavenPath(library.name));
    const artifact = library.downloads?.artifact;
    const pinned = PINNED_LIBRARIES[library.name];
    const sha1 = artifact?.sha1 ?? pinned?.sha1;
    const size = artifact?.size ?? pinned?.size;
    const matches = await fileMatches(target, { sha1, size, signal });
    report.checked++;
    if (!sha1) report.unverified++;
    if (!matches) {
      report.remaining++;
      if (report.issues.length < 100) report.issues.push({ path: `Forge/${library.name}`,
        reason: 'Missing file or checksum/size mismatch.', repairable: true, fixed: false });
    }
    if (report.checked % 4 === 0 || report.checked === report.total) onProgress({ phase: 'forge', stage: 'verifying',
      done: report.checked, total: report.total, label: `Verified ${report.checked}/${report.total} Forge libraries` });
  }
  if (previous) {
    const remaining = new Set(report.issues.map(issue => issue.path));
    report.repaired = Math.max(0, previous.remaining - report.remaining);
    report.issues = [...previous.issues.map(issue => ({ ...issue, fixed: !remaining.has(issue.path) })),
      ...report.issues.filter(issue => !previous.issues.some(before => before.path === issue.path))].slice(0, 100);
    report.refreshed = true;
  }
  return report;
}
