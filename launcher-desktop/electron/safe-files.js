import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';

export function assertRelativePath(relative) {
  if (typeof relative !== 'string' || !relative || relative.includes('\\') || relative.includes(':')
      || relative.split('/').some(part => !part || part === '.' || part === '..' || /[\x00-\x1f<>"|?*]/.test(part)
        || /[. ]$/.test(part) || /^(con|prn|aux|nul|com[1-9]|lpt[1-9])(?:\.|$)/i.test(part))) {
    throw new Error('Invalid managed file path.');
  }
  return relative;
}

export function localFile(root, relative) {
  assertRelativePath(relative);
  const base = path.resolve(root);
  const file = path.resolve(base, ...relative.split('/'));
  const tail = path.relative(base, file);
  if (!tail || tail.startsWith('..') || path.isAbsolute(tail)) throw new Error('File escapes its managed folder.');
  // Reject junctions/symlinks in existing parents, including the managed root.
  let cursor = file;
  while (true) {
    try { if (fs.lstatSync(cursor).isSymbolicLink()) throw new Error('Linked files and folders are not supported here.'); }
    catch (error) { if (error.code !== 'ENOENT') throw error; }
    const parent = path.dirname(cursor);
    if (parent === cursor) break;
    cursor = parent;
  }
  return file;
}

export function readBounded(file, maxBytes) {
  const stat = fs.lstatSync(file);
  if (!stat.isFile() || stat.isSymbolicLink() || stat.size > maxBytes) throw new Error('File is linked, invalid or exceeds the size limit.');
  const bytes = fs.readFileSync(file);
  if (bytes.length > maxBytes) throw new Error('File exceeds the size limit.');
  return bytes;
}

export function atomicBytes(file, bytes) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const temp = file + '.' + crypto.randomUUID() + '.tmp';
  try { fs.writeFileSync(temp, bytes, { mode: 0o600 }); fs.renameSync(temp, file); }
  finally { fs.rmSync(temp, { force: true }); }
}

/** Restore all touched files if a later file or metadata commit fails. */
export function replaceFiles(root, changes, commit = () => {}) {
  const previous = [];
  try {
    for (const { path: relative, bytes } of changes) {
      const target = localFile(root, relative);
      const before = fs.existsSync(target) ? readBounded(target, 16 * 1024 * 1024) : null;
      previous.push({ target, before });
      if (bytes === null) fs.rmSync(target, { force: true });
      else atomicBytes(target, bytes);
    }
    return commit();
  } catch (error) {
    const failures = [];
    for (const { target, before } of previous.reverse()) {
      try { before === null ? fs.rmSync(target, { force: true }) : atomicBytes(target, before); }
      catch { failures.push(path.basename(target)); }
    }
    throw new Error(`${error.message}${failures.length ? ` Rollback incomplete (${failures.join(', ')}); use the pre-restore backup.` : ''}`);
  }
}
