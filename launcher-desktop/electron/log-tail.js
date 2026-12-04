import fs from 'node:fs';
import { StringDecoder } from 'node:string_decoder';
import path from 'node:path';

export async function readRecentCrashLogs({ gameDir, since, onLine }) {
  const candidates = [];
  for (const dir of [gameDir, path.join(gameDir, 'crash-reports')]) {
    let entries;
    try { entries = await fs.promises.readdir(dir, { withFileTypes: true }); } catch { continue; }
    for (const entry of entries) {
      if (!entry.isFile() || !/^(?:hs_err_pid\d+\.log|crash-[^/\\]+\.txt)$/.test(entry.name)) continue;
      const file = path.join(dir, entry.name);
      try {
        const stat = await fs.promises.stat(file);
        if (stat.mtimeMs >= since) candidates.push({ file, at: stat.mtimeMs });
      } catch { /* game may rotate it */ }
    }
  }
  for (const item of candidates.sort((a, b) => b.at - a.at).slice(0, 2)) {
    let handle;
    try {
      handle = await fs.promises.open(item.file, 'r');
      const bytes = Buffer.alloc(96 * 1024);
      const { bytesRead } = await handle.read(bytes, 0, bytes.length, 0);
      onLine(`[launcher] Recent crash report: ${path.basename(item.file)}`);
      for (const line of bytes.subarray(0, bytesRead).toString('utf8').split(/\r?\n/).slice(0, 250)) onLine(line);
    } finally { await handle?.close(); }
  }
}

/** Bounded asynchronous reads; no old sessions or whole-file reads on every tick. */
export function createLogTail({ file, onLine, onError = () => {}, intervalMs = 250, startAtEnd = true }) {
  let position = 0;
  let identity;
  let decoder = new StringDecoder('utf8');
  let pending = '';
  let timer;
  let reading;
  let stopped = false;
  try {
    const stat = fs.statSync(file);
    position = startAtEnd ? stat.size : 0;
    identity = `${stat.dev}:${stat.ino}:${stat.birthtimeMs}`;
  } catch { /* created by the game later */ }

  function lines(text, flush = false) {
    pending += text;
    let end;
    while ((end = pending.indexOf('\n')) >= 0) {
      onLine(pending.slice(0, end).replace(/\r$/, '').slice(0, 8192));
      pending = pending.slice(end + 1);
    }
    if (pending.length > 8192) {
      onLine(pending.slice(0, 8192) + ' [line truncated]');
      pending = '';
    }
    if (flush && pending) { onLine(pending); pending = ''; }
  }

  async function poll() {
    if (reading) return reading;
    reading = (async () => {
      let handle;
      try {
        handle = await fs.promises.open(file, 'r');
        const stat = await handle.stat();
        const nextIdentity = `${stat.dev}:${stat.ino}:${stat.birthtimeMs}`;
        if ((identity && nextIdentity !== identity) || stat.size < position) {
          position = 0;
          pending = '';
          decoder = new StringDecoder('utf8');
          onLine('[launcher] Game log was rotated or truncated.');
        }
        identity = nextIdentity;
        const count = Math.min(256 * 1024, stat.size - position);
        if (count > 0) {
          const bytes = Buffer.alloc(count);
          const { bytesRead } = await handle.read(bytes, 0, count, position);
          position += bytesRead;
          lines(decoder.write(bytes.subarray(0, bytesRead)));
        }
      } catch (error) {
        if (error.code !== 'ENOENT') onError(error);
      } finally {
        await handle?.close();
      }
    })();
    try { await reading; } finally { reading = null; }
  }

  function start() {
    if (!timer && !stopped) {
      timer = setInterval(() => { poll().catch(onError); }, intervalMs);
      timer.unref?.();
    }
    return api;
  }

  async function stop() {
    stopped = true;
    clearInterval(timer);
    timer = null;
    await poll();
    // Drain a bounded tail after exit, even if the last read was already in flight.
    for (let i = 0; i < 8; i++) {
      const before = position;
      await poll();
      if (position === before) break;
    }
    lines(decoder.end(), true);
  }

  const api = { start, poll, stop };
  return api;
}
