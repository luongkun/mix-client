import fs from 'node:fs';
import { fileDigest } from './downloads.js';
import { localFile } from './safe-files.js';

const knownVersion = value => typeof value === 'string' && /^\d+(?:\.\d+)*$/.test(value.trim());
function compare(a, b) {
  if (!knownVersion(a) || !knownVersion(b)) return null;
  const left = a.trim().split('.').map(Number);
  const right = b.trim().split('.').map(Number);
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    const diff = (left[i] ?? 0) - (right[i] ?? 0);
    if (diff) return Math.sign(diff);
  }
  return 0;
}

/** Conservative subset of Maven version specifications. Unknown never means incompatible. */
export function versionMatches(version, raw) {
  if (typeof raw !== 'string' || !raw.trim() || /^(?:\*|any)$/i.test(raw)) return true;
  const spec = raw.trim();
  if (!knownVersion(version)) return null;
  if (knownVersion(spec)) return compare(version, spec) === 0;
  if (/^\d+(?:\.\d+)*\.(?:x|\*)$/i.test(spec)) return version.startsWith(spec.slice(0, -1));
  const ranges = [...spec.matchAll(/([\[(])([^\[\]()]*)([\])])/g)];
  if (!ranges.length || spec.replace(/([\[(])([^\[\]()]*)([\])])/g, '').replace(/[,\s]/g, '')) return null;
  let unknown = false;
  for (const match of ranges) {
    const [lower, upper, ...extra] = match[2].split(',').map(value => value.trim());
    if (extra.length) return null;
    if (upper === undefined) {
      if (match[1] !== '[' || match[3] !== ']' || !knownVersion(lower)) return null;
      if (compare(version, lower) === 0) return true;
      continue;
    }
    const a = lower ? compare(version, lower) : 1;
    const b = upper ? compare(version, upper) : -1;
    if (a === null || b === null) { unknown = true; continue; }
    if ((a > 0 || a === 0 && match[1] === '[') && (b < 0 || b === 0 && match[3] === ']')) return true;
  }
  return unknown ? null : false;
}

export function dependencies(entry) {
  const result = [];
  for (const [field, required] of [['requiredMods', true], ['dependencies', false]]) {
    const value = entry[field];
    const items = Array.isArray(value) ? value : typeof value === 'string' ? value.split(';') : [];
    for (const raw of items.slice(0, 100)) {
      if (typeof raw !== 'string') continue;
      const text = raw.trim();
      const match = /^(?:(required-after|required-before|after|before):)?([A-Za-z0-9_][A-Za-z0-9_.-]*)(?:@(.+))?$/.exec(text);
      if (!match) { result.push({ id: '', raw: text.slice(0, 200), unknown: true }); continue; }
      result.push({ id: match[2].toLowerCase(), range: match[3] ?? '',
        required: required || Boolean(match[1]?.startsWith('required-')), raw: text.slice(0, 200) });
    }
  }
  return result;
}

export async function modLocks(inventory) {
  const result = [];
  if (inventory.error) throw new Error(inventory.error);
  for (const mod of inventory.mods.filter(mod => mod.enabled)) result.push({ name: mod.name,
    version: mod.version ?? '', sha256: await fileDigest(localFile(inventory.dir, mod.file), 'sha256') });
  return result;
}

export async function inspectCompatibility(inventory, { loader = 'forge', minecraft = '1.8.9', forge = '11.15.1.2318', locks = [] } = {}) {
  const issues = [];
  const enabled = inventory.mods.filter(mod => mod.enabled);
  const isFabric = loader === 'fabric';
  const records = isFabric
    ? new Map([
      ['minecraft', [{ version: minecraft }]],
      ['fabricloader', [{ version: '0.20.1' }]],
      ['java', [{ version: '25' }]],
      ['astatine', [{ version: '0.1.0' }]],
      ['pylon', [{ version: '0.3.0' }]],
      ['fabric-language-kotlin', [{ version: '1.14.2' }]],
      ['ornithe-standard-libraries', [{ version: '0.23.1' }]],
      ['osl', [{ version: '0.23.1' }]],
      ['osl-core', [{ version: '0.23.1' }]],
      ['osl-lifecycle-events', [{ version: '0.23.1' }]],
      ['osl-resource-loader', [{ version: '0.23.1' }]],
      ['osl-keybinds', [{ version: '0.23.1' }]],
      ['osl-networking', [{ version: '0.23.1' }]],
      ['osl-entrypoints', [{ version: '0.23.1' }]]
    ])
    : new Map([['minecraft', [{ version: minecraft }]], ['forge', [{ version: forge }]], ['fml', [{ version: forge }]]]);
  let unknown = 0;
  const add = (kind, severity, files, message) => { if (issues.length < 200) issues.push({ kind, severity, files, message }); };
  if (inventory.error) add('folder', 'error', [], inventory.error);
  for (const mod of enabled) {
    if (isFabric && mod.modLoader === 'forge') {
      add('loader', 'warning', [mod.file], `${mod.name}: looks like a Forge mod (mcmod.info, no fabric.mod.json) and will be ignored by Fabric.`);
    } else if (!isFabric && mod.modLoader === 'fabric') {
      add('loader', 'warning', [mod.file], `${mod.name}: looks like a Fabric mod (fabric.mod.json) and will not load under Forge.`);
    }
    if (mod.metadataStatus !== 'parsed') {
      unknown++;
      add('metadata', 'warning', [mod.file], mod.metadataStatus === 'error'
        ? `${mod.name}: metadata could not be read (${mod.metadataError ?? 'unsupported archive'}).`
        : `${mod.name}: no usable ${isFabric ? 'fabric.mod.json' : 'mcmod.info'}; annotation/coremod dependencies cannot be checked.`);
    }
    for (const record of mod.records ?? []) {
      if (record.id) records.set(record.id, [...(records.get(record.id) ?? []), { ...record, file: mod.file }]);
      if (!record.minecraft) { unknown++; continue; }
      const matches = versionMatches(minecraft, record.minecraft);
      if (matches === false) add('minecraft', 'error', [mod.file], `${mod.name} declares Minecraft ${record.minecraft}, not ${minecraft}.`);
      else if (matches === null) { unknown++; add('version-unknown', 'warning', [mod.file], `${mod.name}: unsupported Minecraft version expression ${record.minecraft}.`); }
    }
  }
  for (const [id, copies] of records) {
    const files = [...new Set(copies.map(copy => copy.file).filter(Boolean))];
    if (files.length > 1) add('duplicate', 'error', files, `Duplicate mod ID "${id}" appears in ${files.join(', ')}.`);
  }
  for (const mod of enabled) for (const record of mod.records ?? []) for (const dep of record.dependencies ?? []) {
    if (dep.unknown) { unknown++; add('dependency-unknown', 'warning', [mod.file], `${mod.name}: dependency expression could not be interpreted: ${dep.raw}`); continue; }
    const found = records.get(dep.id);
    if (!found?.length) {
      if (dep.required) add('dependency', 'error', [mod.file], `${mod.name} requires ${dep.id}${dep.range ? ` ${dep.range}` : ''}, but it is not enabled.`);
      continue;
    }
    const matches = found.map(target => versionMatches(target.version, dep.range));
    if (matches.every(value => value === false)) add('dependency-version', dep.required ? 'error' : 'warning', [mod.file], `${mod.name} declares ${dep.id} ${dep.range}; enabled version is ${found.map(target => target.version || 'unknown').join(', ')}.`);
    else if (!matches.includes(true)) { unknown++; add('dependency-unknown', 'warning', [mod.file], `${mod.name}: ${dep.id} version could not be checked against ${dep.range}.`); }
  }
  for (const lock of locks) {
    const mod = inventory.mods.find(mod => mod.name.toLowerCase() === lock.name.toLowerCase());
    if (!mod) { add('missing-lock', 'error', [lock.name], `Saved mod is missing: ${lock.name}. Re-add it or save a new mod set.`); continue; }
    const file = localFile(inventory.dir, mod.file);
    if (!fs.existsSync(file) || await fileDigest(file, 'sha256') !== lock.sha256) add('changed-lock', 'error', [mod.file], `${lock.name} differs from its saved SHA-256. Restore the original JAR or explicitly save the current mod set.`);
  }
  return { at: Date.now(), loader, checked: enabled.length, unknown, issues,
    errors: issues.filter(issue => issue.severity === 'error').length, warnings: issues.filter(issue => issue.severity === 'warning').length,
    limitation: 'Metadata-only checks cannot prove compatibility. Dependencies declared only in Java annotations, coremods, mixins or runtime code may be missed.' };
}
