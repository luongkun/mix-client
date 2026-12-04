import assert from 'node:assert/strict';
import crypto from 'node:crypto';
import fs from 'node:fs';
import http from 'node:http';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { downloadFile, fileMatches, fetchJson, validateDownloadUrl } from '../../launcher-desktop/electron/downloads.js';

const content = Buffer.from('Mix Client verified download fixture\n'.repeat(4096));
const sha1 = value => crypto.createHash('sha1').update(value).digest('hex');

async function fixture(t, responder) {
  const parent = path.join(os.tmpdir(), 'opencode');
  fs.mkdirSync(parent, { recursive: true });
  const dir = fs.mkdtempSync(path.join(parent, 'mix-download-'));
  const server = http.createServer(responder);
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  t.after(async () => {
    server.closeAllConnections();
    await new Promise(resolve => server.close(resolve));
    fs.rmSync(dir, { recursive: true, force: true });
  });
  return { target: path.join(dir, 'fixture.jar'), base: `http://127.0.0.1:${server.address().port}`, dir };
}

test('downloads are verified, committed atomically, cached and report byte progress', async t => {
  let hits = 0;
  const f = await fixture(t, (_req, res) => { hits++; res.writeHead(200, { 'content-length': content.length }); res.end(content); });
  const progress = [];
  assert.equal(await downloadFile(f.base + '/file', f.target, { sha1: sha1(content), size: content.length, onProgress: value => progress.push(value) }), true);
  assert.deepEqual(fs.readFileSync(f.target), content);
  assert.equal(await downloadFile(f.base + '/file', f.target, { sha1: sha1(content), size: content.length }), false);
  assert.equal(hits, 1);
  assert.ok(progress.some(value => value.stage === 'verifying'));
  assert.equal(progress.at(-1).current, content.length);
  assert.equal(fs.existsSync(f.target + '.mixpart'), false);
});

test('corrupt downloads never replace the previous file', async t => {
  const f = await fixture(t, (_req, res) => res.end('corrupt'));
  fs.writeFileSync(f.target, 'previous-client');
  await assert.rejects(downloadFile(f.base + '/bad', f.target, { sha1: sha1(content), attempts: 1 }), /mismatch/);
  assert.equal(fs.readFileSync(f.target, 'utf8'), 'previous-client');
});

test('transient HTTP failures retry but 404 does not retry', async t => {
  let transient = 0;
  let missing = 0;
  const f = await fixture(t, (req, res) => {
    if (req.url === '/missing') { missing++; res.writeHead(404).end(); }
    else if (++transient < 3) res.writeHead(503).end();
    else res.end(content);
  });
  await downloadFile(f.base + '/retry', f.target, { sha1: sha1(content) });
  assert.equal(transient, 3);
  await assert.rejects(downloadFile(f.base + '/missing', f.target + '.missing', { sha1: sha1(content) }), /HTTP 404/);
  assert.equal(missing, 1);
});

test('a matching partial download resumes with Range and the final full checksum is checked', async t => {
  let range;
  const f = await fixture(t, (req, res) => {
    range = req.headers.range;
    const start = Number(/bytes=(\d+)-/.exec(range ?? '')?.[1] ?? 0);
    res.writeHead(start ? 206 : 200, { 'content-length': content.length - start,
      ...(start ? { 'content-range': `bytes ${start}-${content.length - 1}/${content.length}` } : {}) });
    res.end(content.subarray(start));
  });
  const url = f.base + '/range';
  const hash = sha1(content);
  const identity = crypto.createHash('sha256').update(`${url}\0${hash}\0${content.length}`).digest('hex');
  fs.writeFileSync(f.target + '.mixpart', content.subarray(0, 1000));
  fs.writeFileSync(f.target + '.mixpart.json', JSON.stringify({ identity }));
  await downloadFile(url, f.target, { sha1: hash, size: content.length });
  assert.equal(range, 'bytes=1000-');
  assert.deepEqual(fs.readFileSync(f.target), content);
});

test('a server ignoring Range restarts the partial instead of appending the full body', async t => {
  const f = await fixture(t, (_req, res) => res.end(content));
  const url = f.base + '/ignore-range';
  const hash = sha1(content);
  const identity = crypto.createHash('sha256').update(`${url}\0${hash}\0${content.length}`).digest('hex');
  fs.writeFileSync(f.target + '.mixpart', content.subarray(0, 1000));
  fs.writeFileSync(f.target + '.mixpart.json', JSON.stringify({ identity }));
  await downloadFile(url, f.target, { sha1: hash, size: content.length });
  assert.deepEqual(fs.readFileSync(f.target), content);
});

test('cancellation stops a pending transfer without publishing an incomplete final file', async t => {
  let requested;
  const request = new Promise(resolve => { requested = resolve; });
  const f = await fixture(t, (_req, res) => {
    res.writeHead(200, { 'content-length': content.length });
    res.write(content.subarray(0, 100));
    requested();
  });
  const controller = new AbortController();
  const download = downloadFile(f.base + '/slow', f.target, { sha1: sha1(content), signal: controller.signal });
  await request;
  controller.abort();
  await assert.rejects(download, error => error.name === 'AbortError');
  assert.equal(fs.existsSync(f.target), false);
});

test('metadata limits and checksums are checked before parsing JSON', async t => {
  const body = Buffer.from('{"version":"fixture"}');
  const f = await fixture(t, (_req, res) => res.end(body));
  assert.deepEqual(await fetchJson(f.base + '/json', { sha1: sha1(body) }), { version: 'fixture' });
  await assert.rejects(fetchJson(f.base + '/json', { maxBytes: 2 }), /permitted size/);
  await assert.rejects(fetchJson(f.base + '/json', { sha1: '0'.repeat(40), attempts: 1 }), /checksum mismatch/);
});

test('legitimate empty hashed files are accepted and insecure URLs are rejected', async t => {
  const f = await fixture(t, (_req, res) => res.end());
  await downloadFile(f.base + '/empty', f.target, { sha1: sha1(Buffer.alloc(0)) });
  assert.equal(await fileMatches(f.target, { sha1: sha1(Buffer.alloc(0)) }), true);
  for (const url of ['http://example.invalid/file', 'http://127.0.0.1.example.invalid/file', 'https://name:secret@example.invalid/file']) {
    assert.throws(() => validateDownloadUrl(url), /HTTPS/);
  }
});

test('a stream interrupted after headers is resumed on retry, not published as complete', async t => {
  let hits = 0;
  const ranges = [];
  const f = await fixture(t, (req, res) => {
    hits++;
    ranges.push(req.headers.range);
    if (hits === 1) {
      res.writeHead(200, { 'content-length': content.length });
      res.write(content.subarray(0, 2048));
      setTimeout(() => res.destroy(), 40);
      return;
    }
    const start = Number(/bytes=(\d+)-/.exec(req.headers.range ?? '')?.[1] ?? 0);
    res.writeHead(start ? 206 : 200, { 'content-length': content.length - start,
      ...(start ? { 'content-range': `bytes ${start}-${content.length - 1}/${content.length}` } : {}) });
    res.end(content.subarray(start));
  });
  await downloadFile(f.base + '/body-drop', f.target, { sha1: sha1(content), size: content.length });
  assert.equal(hits, 2);
  assert.equal(ranges[1], 'bytes=2048-');
  assert.deepEqual(fs.readFileSync(f.target), content);
});

test('a mismatched Content-Range is rejected and safely restarted', async t => {
  let hits = 0;
  const f = await fixture(t, (req, res) => {
    hits++;
    if (req.headers.range) res.writeHead(206, { 'content-range': `bytes 0-${content.length - 1}/${content.length}` }).end(content);
    else res.end(content);
  });
  const url = f.base + '/wrong-range';
  const hash = sha1(content);
  fs.writeFileSync(f.target + '.mixpart', content.subarray(0, 1000));
  fs.writeFileSync(f.target + '.mixpart.json', JSON.stringify({ identity: crypto.createHash('sha256')
    .update(`${url}\0${hash}\0${content.length}`).digest('hex') }));
  await downloadFile(url, f.target, { sha1: hash, size: content.length });
  assert.equal(hits, 2);
  assert.deepEqual(fs.readFileSync(f.target), content);
});

test('active slow downloads exceeding timeoutMs complete while truly stalled transfers still time out', async t => {
  const payload = Buffer.from('chunk-data-'.repeat(40));
  const f = await fixture(t, (req, res) => {
    if (req.url === '/stalled') {
      res.writeHead(200, { 'content-length': payload.length });
      res.write(payload.subarray(0, 10));
      return;
    }
    res.writeHead(200, { 'content-length': payload.length });
    let offset = 0;
    const step = 40;
    const timer = setInterval(() => {
      if (offset >= payload.length) {
        clearInterval(timer);
        res.end();
        return;
      }
      res.write(payload.subarray(offset, offset + step));
      offset += step;
    }, 35);
    res.on('close', () => clearInterval(timer));
  });
  // Total duration (~350ms) exceeds timeoutMs (140ms), but each chunk arrives well within 140ms.
  await downloadFile(f.base + '/slow-active', f.target, { sha1: sha1(payload), size: payload.length, timeoutMs: 140, attempts: 1 });
  assert.deepEqual(fs.readFileSync(f.target), payload);
  await assert.rejects(
    downloadFile(f.base + '/stalled', f.target + '.stalled', { sha1: sha1(payload), size: payload.length, timeoutMs: 120, attempts: 1 }),
    error => error.name === 'TimeoutError' || /stalled/i.test(error.message)
  );
});
