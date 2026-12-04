/* Modrinth v2 integration for Minecraft 1.8.9 Forge mods.
   All network calls run in the main process, filtered to 1.8.9 + Forge, and
   downloads are verified against Modrinth's published SHA-512 / SHA-1 hashes
   before touching the profile's mods folder. */

import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { downloadFile, fetchJson, fileDigest, validateDownloadUrl } from './downloads.js';
import * as mods from './mods.js';
import { modFileName } from './profiles.js';
import { localFile } from './safe-files.js';

export const DEFAULT_API_BASE = 'https://api.modrinth.com/v2';
export const MC_VERSION = '1.8.9';
export const LOADER = 'forge';

function normalizeLoader(loader) {
  return loader === 'fabric' ? 'fabric' : 'forge';
}

function modrinthLoadersFor(loader) {
  return normalizeLoader(loader) === 'fabric' ? ['fabric', 'ornithe'] : ['forge'];
}

const ALLOWED_SORTS = new Set(['relevance', 'downloads', 'updated']);
const ID_PATTERN = /^[A-Za-z0-9_-]{2,64}$/;
const SHA1_PATTERN = /^[a-f0-9]{40}$/i;
const SHA512_PATTERN = /^[a-f0-9]{128}$/i;

function normalizeBase(apiBase) {
  const base = String(apiBase || DEFAULT_API_BASE).replace(/\/+$/, '');
  validateDownloadUrl(base);
  return base;
}

function validateId(value, label) {
  if (typeof value !== 'string' || !ID_PATTERN.test(value)) {
    throw new Error(`Invalid Modrinth ${label}.`);
  }
  return value;
}

export function safeIconUrl(value) {
  if (typeof value !== 'string' || !value.trim()) return '';
  try {
    const parsed = new URL(value.trim());
    if (parsed.protocol === 'https:' && !parsed.username && !parsed.password) {
      return parsed.toString();
    }
  } catch {
    return '';
  }
  return '';
}

function clampInt(value, fallback, min, max) {
  const parsed = Number.parseInt(value, 10);
  if (!Number.isFinite(parsed)) return fallback;
  return Math.max(min, Math.min(max, parsed));
}

function isZipJar(filePath) {
  const handle = fs.openSync(filePath, 'r');
  try {
    const header = Buffer.alloc(4);
    const bytes = fs.readSync(handle, header, 0, 4, 0);
    return bytes === 4 && header[0] === 0x50 && header[1] === 0x4b && (header[2] === 0x03 || header[2] === 0x05) && (header[3] === 0x04 || header[3] === 0x06);
  } finally {
    fs.closeSync(handle);
  }
}

function freeModName(dir, name) {
  const ext = path.extname(name);
  const stem = name.slice(0, name.length - ext.length);
  let candidate = name;
  let index = 2;
  while (fs.existsSync(path.join(dir, candidate)) || fs.existsSync(path.join(dir, `${candidate}.disabled`))) {
    candidate = `${stem} (${index})${ext}`;
    index += 1;
  }
  return candidate;
}

export async function searchMods(query = '', {
  limit = 12,
  offset = 0,
  sort = 'relevance',
  loader = LOADER,
  signal,
  apiBase = DEFAULT_API_BASE
} = {}) {
  const base = normalizeBase(apiBase);
  const cleanedQuery = String(query ?? '').trim().slice(0, 120);
  const safeLimit = clampInt(limit, 12, 1, 24);
  const safeOffset = clampInt(offset, 0, 0, 400);
  const safeSort = ALLOWED_SORTS.has(sort) ? sort : 'relevance';
  const loaderCategories = modrinthLoadersFor(loader).map(entry => `categories:${entry}`);

  const url = new URL(`${base}/search`);
  url.searchParams.set('facets', JSON.stringify([
    [`versions:${MC_VERSION}`],
    loaderCategories,
    ['project_type:mod']
  ]));
  url.searchParams.set('index', safeSort);
  url.searchParams.set('limit', String(safeLimit));
  url.searchParams.set('offset', String(safeOffset));
  if (cleanedQuery) {
    url.searchParams.set('query', cleanedQuery);
  }

  const data = await fetchJson(url.toString(), { signal, maxBytes: 4 * 1024 * 1024 });
  const rawHits = Array.isArray(data?.hits) ? data.hits : [];
  const hits = rawHits
    .filter(hit => hit && typeof hit === 'object' && ID_PATTERN.test(String(hit.project_id ?? '')))
    .map(hit => ({
      id: String(hit.project_id),
      slug: String(hit.slug ?? '').slice(0, 80),
      title: String(hit.title ?? hit.slug ?? 'Untitled mod').slice(0, 120),
      description: String(hit.description ?? '').slice(0, 320),
      author: String(hit.author ?? 'Unknown').slice(0, 80),
      iconUrl: safeIconUrl(hit.icon_url),
      downloads: Number.isFinite(Number(hit.downloads)) ? Number(hit.downloads) : 0,
      categories: Array.isArray(hit.categories)
        ? hit.categories.filter(entry => typeof entry === 'string').slice(0, 6)
        : [],
      dateModified: typeof hit.date_modified === 'string' ? hit.date_modified : '',
      pageUrl: hit.slug ? `https://modrinth.com/mod/${encodeURIComponent(String(hit.slug))}` : ''
    }));

  return {
    ok: true,
    hits,
    totalHits: Number.isFinite(Number(data?.total_hits)) ? Number(data.total_hits) : hits.length,
    offset: Number.isFinite(Number(data?.offset)) ? Number(data.offset) : safeOffset,
    limit: Number.isFinite(Number(data?.limit)) ? Number(data.limit) : safeLimit
  };
}

function normalizeVersionFile(file) {
  if (!file || typeof file !== 'object') return null;
  if (typeof file.filename !== 'string' || !/\.jar$/i.test(file.filename)) return null;
  try {
    const filename = modFileName(path.basename(file.filename));
    validateDownloadUrl(file.url);
    const sha512 = SHA512_PATTERN.test(file.hashes?.sha512 ?? '') ? file.hashes.sha512.toLowerCase() : '';
    const sha1 = SHA1_PATTERN.test(file.hashes?.sha1 ?? '') ? file.hashes.sha1.toLowerCase() : '';
    if (!sha512 && !sha1) return null;
    const size = Number.isInteger(file.size) && file.size > 0 ? file.size : 0;
    return { filename, url: String(file.url), sha512, sha1, size, primary: Boolean(file.primary) };
  } catch {
    return null;
  }
}

export async function projectVersions(projectId, { loader = LOADER, signal, apiBase = DEFAULT_API_BASE } = {}) {
  const base = normalizeBase(apiBase);
  const safeId = validateId(projectId, 'project ID');
  const url = new URL(`${base}/project/${encodeURIComponent(safeId)}/version`);
  url.searchParams.set('game_versions', JSON.stringify([MC_VERSION]));
  url.searchParams.set('loaders', JSON.stringify(modrinthLoadersFor(loader)));

  const data = await fetchJson(url.toString(), { signal, maxBytes: 4 * 1024 * 1024 });
  if (!Array.isArray(data)) return [];

  const versions = [];
  for (const entry of data) {
    if (!entry || typeof entry !== 'object' || !ID_PATTERN.test(String(entry.id ?? ''))) continue;
    const rawFiles = Array.isArray(entry.files) ? entry.files : [];
    const jarFiles = rawFiles.map(normalizeVersionFile).filter(Boolean);
    const primary = jarFiles.find(file => file.primary) ?? jarFiles[0];
    if (!primary) continue;

    const dependencies = Array.isArray(entry.dependencies)
      ? entry.dependencies
        .filter(dep => dep && typeof dep === 'object' && ID_PATTERN.test(String(dep.project_id ?? '')))
        .map(dep => ({
          projectId: String(dep.project_id),
          versionId: ID_PATTERN.test(String(dep.version_id ?? '')) ? String(dep.version_id) : null,
          type: typeof dep.dependency_type === 'string' ? dep.dependency_type : 'optional'
        }))
      : [];

    versions.push({
      id: String(entry.id),
      name: String(entry.name ?? entry.version_number ?? entry.id).slice(0, 120),
      versionNumber: String(entry.version_number ?? '').slice(0, 64),
      versionType: typeof entry.version_type === 'string' ? entry.version_type : 'release',
      datePublished: typeof entry.date_published === 'string' ? entry.date_published : '',
      downloads: Number.isFinite(Number(entry.downloads)) ? Number(entry.downloads) : 0,
      file: primary,
      dependencies
    });
  }
  return versions;
}

async function resolveDependencyInfo(dependencies, { signal, apiBase }) {
  const required = dependencies.filter(dep => dep.type === 'required').slice(0, 6);
  if (!required.length) return [];
  const ids = [...new Set(required.map(dep => dep.projectId))];
  try {
    const base = normalizeBase(apiBase);
    const url = new URL(`${base}/projects`);
    url.searchParams.set('ids', JSON.stringify(ids));
    const projects = await fetchJson(url.toString(), { signal, maxBytes: 1024 * 1024, attempts: 1, timeoutMs: 10000 });
    const byId = new Map((Array.isArray(projects) ? projects : []).map(item => [String(item.id), item]));
    return required.map(dep => {
      const info = byId.get(dep.projectId);
      return {
        projectId: dep.projectId,
        versionId: dep.versionId,
        title: String(info?.title ?? dep.projectId).slice(0, 120),
        slug: String(info?.slug ?? '').slice(0, 80)
      };
    });
  } catch {
    return required.map(dep => ({
      projectId: dep.projectId,
      versionId: dep.versionId,
      title: dep.projectId,
      slug: ''
    }));
  }
}

export async function installMod({
  projectId,
  versionId,
  gameDir,
  loader = LOADER,
  signal,
  onProgress,
  apiBase = DEFAULT_API_BASE
} = {}) {
  const safeLoader = normalizeLoader(loader);
  const loaderLabel = safeLoader === 'fabric' ? 'Fabric' : 'Forge';
  const safeProjectId = validateId(projectId, 'project ID');
  const safeVersionId = versionId ? validateId(versionId, 'version ID') : null;

  const versions = await projectVersions(safeProjectId, { loader: safeLoader, signal, apiBase });
  if (!versions.length) {
    throw new Error(`No Minecraft ${MC_VERSION} ${loaderLabel} build is available for this mod on Modrinth.`);
  }
  const chosen = safeVersionId
    ? versions.find(entry => entry.id === safeVersionId)
    : (versions.find(entry => entry.versionType === 'release') ?? versions[0]);
  if (!chosen) {
    throw new Error(`The requested Modrinth version is not compatible with Minecraft ${MC_VERSION} ${loaderLabel}.`);
  }

  const file = chosen.file;
  const dir = mods.modsDir(gameDir, safeLoader);
  fs.mkdirSync(dir, { recursive: true });

  const preferredPath = localFile(dir, file.filename);
  const disabledPath = localFile(dir, `${file.filename}.disabled`);
  for (const existingPath of [preferredPath, disabledPath]) {
    if (fs.existsSync(existingPath)) {
      const algo = file.sha512 ? 'sha512' : 'sha1';
      const expected = file.sha512 || file.sha1;
      if (await fileDigest(existingPath, algo, signal) === expected) {
        const requiredDependencies = await resolveDependencyInfo(chosen.dependencies, { signal, apiBase });
        return {
          ok: true,
          alreadyInstalled: true,
          installed: path.basename(existingPath),
          version: { id: chosen.id, name: chosen.name, versionNumber: chosen.versionNumber },
          requiredDependencies,
          ...mods.list(gameDir, safeLoader)
        };
      }
    }
  }

  const tempPath = localFile(dir, `.modrinth-${crypto.randomUUID()}.tmp`);
  try {
    await downloadFile(file.url, tempPath, {
      sha1: file.sha1 || undefined,
      size: file.size,
      signal,
      onProgress,
      force: true
    });
    if (file.sha512) {
      const actualSha512 = await fileDigest(tempPath, 'sha512', signal);
      if (actualSha512 !== file.sha512) {
        throw Object.assign(new Error(`SHA-512 checksum mismatch for ${file.filename}.`), { code: 'INTEGRITY' });
      }
    }
    if (!isZipJar(tempPath)) {
      throw Object.assign(new Error(`Downloaded file ${file.filename} is not a valid JAR archive.`), { code: 'INTEGRITY' });
    }
    const targetName = freeModName(dir, file.filename);
    const targetPath = localFile(dir, targetName);
    fs.renameSync(tempPath, targetPath);

    const requiredDependencies = await resolveDependencyInfo(chosen.dependencies, { signal, apiBase });
    return {
      ok: true,
      alreadyInstalled: false,
      installed: targetName,
      version: { id: chosen.id, name: chosen.name, versionNumber: chosen.versionNumber },
      requiredDependencies,
      ...mods.list(gameDir, safeLoader)
    };
  } finally {
    fs.rmSync(tempPath, { force: true });
    fs.rmSync(`${tempPath}.mixpart`, { force: true });
    fs.rmSync(`${tempPath}.mixpart.json`, { force: true });
  }
}
