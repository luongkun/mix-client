import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { Readable, Transform } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { setTimeout as delay } from 'node:timers/promises';

const USER_AGENT = 'MixClient/1.0';

export function validateDownloadUrl(value) {
  const url = new URL(value);
  if ((url.protocol !== 'https:' && !(url.protocol === 'http:' && url.hostname === '127.0.0.1'))
      || url.username || url.password) throw new Error('Downloads require HTTPS.');
  return url;
}

function httpError(status) {
  return Object.assign(new Error(`Download returned HTTP ${status}.`), { status });
}

function retryable(error) {
  if (['ENOSPC', 'EACCES', 'EPERM', 'EROFS', 'EISDIR'].includes(error?.code)) return false;
  if (error?.status) return [408, 429].includes(error.status) || error.status >= 500;
  return error?.code === 'INTEGRITY' || ['AbortError', 'TimeoutError', 'TypeError'].includes(error?.name)
    || /ECONN|ETIMEDOUT|terminated|fetch failed|premature close/i.test(String(error?.message ?? error));
}

export async function fileDigest(file, algorithm = 'sha1', signal) {
  signal?.throwIfAborted();
  const hash = crypto.createHash(algorithm);
  for await (const chunk of fs.createReadStream(file)) {
    signal?.throwIfAborted();
    hash.update(chunk);
  }
  return hash.digest('hex');
}

export async function fileMatches(file, { sha1, sha256, sha512, size = 0, signal } = {}) {
  signal?.throwIfAborted();
  let stat;
  try { stat = await fs.promises.stat(file); } catch (error) {
    if (error.code === 'ENOENT') return false;
    throw error;
  }
  const algorithm = sha512 ? 'sha512' : sha256 ? 'sha256' : 'sha1';
  const expected = sha512 || sha256 || sha1;
  if (!stat.isFile() || (!stat.size && !expected) || (size > 0 && stat.size !== size)) return false;
  return !expected || await fileDigest(file, algorithm, signal) === expected.toLowerCase();
}

export async function fetchBytes(url, { signal, sha1, maxBytes = 20 * 1024 * 1024, timeoutMs = 30000, attempts = 3 } = {}) {
  validateDownloadUrl(url);
  for (let attempt = 1; ; attempt++) {
    signal?.throwIfAborted();
    const requestSignal = AbortSignal.any([...(signal ? [signal] : []), AbortSignal.timeout(timeoutMs)]);
    try {
      const response = await fetch(url, { headers: { 'User-Agent': USER_AGENT, 'Accept-Encoding': 'identity' }, signal: requestSignal });
      if (!response.ok) {
        await response.body?.cancel();
        throw httpError(response.status);
      }
      validateDownloadUrl(response.url);
      const chunks = [];
      let size = 0;
      for await (const chunk of Readable.fromWeb(response.body)) {
        size += chunk.length;
        if (size > maxBytes) throw new Error('Metadata exceeds the permitted size.');
        chunks.push(chunk);
      }
      const bytes = Buffer.concat(chunks);
      if (sha1 && crypto.createHash('sha1').update(bytes).digest('hex') !== sha1.toLowerCase()) {
        throw Object.assign(new Error('Metadata checksum mismatch.'), { code: 'INTEGRITY' });
      }
      return bytes;
    } catch (error) {
      signal?.throwIfAborted();
      if (attempt >= attempts || !retryable(error)) throw error;
      await delay(300 * attempt, undefined, { signal });
    }
  }
}

export async function fetchJson(url, options) {
  return JSON.parse((await fetchBytes(url, options)).toString('utf8'));
}

/** A final path is published only after the complete body and checksum agree. */
export async function downloadFile(url, target, {
  sha1, sha256, sha512, size = 0, signal, onProgress = () => {}, timeoutMs = 60000, attempts = 3, force = false
} = {}) {
  validateDownloadUrl(url);
  if (!force && await fileMatches(target, { sha1, sha256, sha512, size, signal })) return false;
  await fs.promises.mkdir(path.dirname(target), { recursive: true });
  const partial = target + '.mixpart';
  const marker = partial + '.json';
  const expected = sha512 || sha256 || sha1;
  const identity = crypto.createHash('sha256').update(`${url}\0${expected ?? ''}\0${size}`).digest('hex');
  const clearPartial = async () => {
    await fs.promises.rm(partial, { force: true });
    await fs.promises.rm(marker, { force: true });
  };
  let previous;
  try { previous = JSON.parse(await fs.promises.readFile(marker, 'utf8')); } catch { /* fresh transfer */ }
  if (!expected || previous?.identity !== identity) await clearPartial();
  await fs.promises.writeFile(marker, JSON.stringify({ identity }), 'utf8');

  for (let attempt = 1; ; attempt++) {
    signal?.throwIfAborted();
    let offset = 0;
    try { offset = (await fs.promises.stat(partial)).size; } catch { /* no partial */ }
    if (!expected || (size > 0 && offset > size)) {
      await fs.promises.rm(partial, { force: true });
      offset = 0;
    }
    if (offset > 0 && size > 0 && offset === size && await fileMatches(partial, { sha1, sha256, sha512, size, signal })) {
      await fs.promises.rename(partial, target);
      await fs.promises.rm(marker, { force: true });
      return true;
    }
    const stall = new AbortController();
    let stallTimer;
    const armStall = () => {
      clearTimeout(stallTimer);
      stallTimer = setTimeout(() => {
        stall.abort(Object.assign(new Error(`Download stalled for ${timeoutMs} ms.`), { name: 'TimeoutError' }));
      }, timeoutMs);
      stallTimer.unref?.();
    };
    const requestSignal = AbortSignal.any([...(signal ? [signal] : []), stall.signal]);
    const started = Date.now();
    armStall();
    try {
      const headers = { 'User-Agent': USER_AGENT, 'Accept-Encoding': 'identity' };
      if (offset) headers.Range = `bytes=${offset}-`;
      const response = await fetch(url, { headers, signal: requestSignal });
      armStall();
      if (response.status === 416 && offset) {
        await response.body?.cancel();
        await clearPartial();
        throw Object.assign(new Error('The saved partial no longer matches the server.'), { code: 'INTEGRITY' });
      }
      if (!response.ok) {
        await response.body?.cancel();
        throw httpError(response.status);
      }
      validateDownloadUrl(response.url);
      let total = Number(size) || 0;
      if (response.status === 206) {
        const range = /^bytes (\d+)-(\d+)\/(\d+)$/.exec(response.headers.get('content-range') ?? '');
        if (!offset || !range || Number(range[1]) !== offset || (total && Number(range[3]) !== total)) {
          await response.body?.cancel();
          await clearPartial();
          throw Object.assign(new Error('The server returned an invalid download range.'), { code: 'INTEGRITY' });
        }
        total ||= Number(range[3]);
      } else {
        offset = 0; // A server ignoring Range must replace, not append to, the partial.
        if (!response.headers.get('content-encoding')) total ||= Number(response.headers.get('content-length')) || 0;
      }
      let current = offset;
      let lastReport = 0;
      const report = (stage, force = false) => {
        const now = Date.now();
        if (!force && now - lastReport < 120) return;
        lastReport = now;
        onProgress({ stage, current, total, attempt,
          rate: Math.round((current - offset) / Math.max(0.1, (now - started) / 1000)), file: path.basename(target) });
      };
      report('downloading', true);
      const meter = new Transform({ transform(chunk, _encoding, done) {
        armStall();
        current += chunk.length;
        if (total && current > total) return done(Object.assign(new Error('Download size exceeds its manifest.'), { code: 'INTEGRITY' }));
        report('downloading');
        done(null, chunk);
      } });
      await pipeline(Readable.fromWeb(response.body), meter,
        fs.createWriteStream(partial, { flags: offset ? 'a' : 'w' }), { signal: requestSignal });
      clearTimeout(stallTimer);
      report('verifying', true);
      if ((total && current !== total) || !await fileMatches(partial, { sha1, sha256, sha512, size: total, signal })) {
        await clearPartial();
        throw Object.assign(new Error(`Checksum or size mismatch for ${path.basename(target)}.`), { code: 'INTEGRITY' });
      }
      await fs.promises.rename(partial, target);
      await fs.promises.rm(marker, { force: true });
      report('complete', true);
      return true;
    } catch (error) {
      clearTimeout(stallTimer);
      signal?.throwIfAborted();
      const failure = stall.signal.aborted && stall.signal.reason ? stall.signal.reason : error;
      if (attempt >= attempts || !retryable(failure)) throw failure;
      onProgress({ stage: 'retrying', attempt, current: 0, total: size, rate: 0, file: path.basename(target) });
      await delay(300 * attempt, undefined, { signal });
    } finally {
      clearTimeout(stallTimer);
    }
  }
}
