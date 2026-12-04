import net from 'node:net';
import { resolveSrv as dnsSrv } from 'node:dns/promises';
import { domainToASCII } from 'node:url';
import crypto from 'node:crypto';
import { performance } from 'node:perf_hooks';

const MAX_PACKET = 65536;
export function parseServerAddress(input, portOverride) {
  if (typeof input !== 'string' || !input.trim() || input.length > 300 || /[\s\x00-\x1f\x7f/@?#\\]/.test(input.trim())) {
    throw new Error('Enter a server hostname or IP, optionally with :port. Do not include a URL or path.');
  }
  let host = input.trim();
  let port = 25565;
  let embeddedPort;
  if (host.startsWith('[')) {
    const match = /^\[([^\]]+)\](?::(\d+))?$/.exec(host);
    if (!match || net.isIP(match[1]) !== 6) throw new Error('Use [IPv6]:port for an IPv6 address with a port.');
    host = match[1];
    embeddedPort = match[2];
  } else if (net.isIP(host) !== 6 && host.includes(':')) {
    const match = /^([^:]+):(\d+)$/.exec(host);
    if (!match) throw new Error('The server port must be a whole number from 1 to 65535.');
    host = match[1];
    embeddedPort = match[2];
  }
  if (!net.isIP(host)) {
    host = domainToASCII(host.replace(/\.$/, '')).toLowerCase();
    if (!host || host.length > 253 || host.split('.').some(label => !/^[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?$/i.test(label))) {
      throw new Error('The server hostname is invalid.');
    }
  } else host = host.toLowerCase();
  if (embeddedPort !== undefined) port = Number(embeddedPort);
  if (portOverride !== undefined) {
    if (typeof portOverride !== 'number' || !Number.isInteger(portOverride)) throw new Error('The server port must be a whole number from 1 to 65535.');
    if (embeddedPort !== undefined && Number(embeddedPort) !== portOverride) throw new Error('The server address and port disagree.');
    port = portOverride;
  }
  if (!Number.isInteger(port) || port < 1 || port > 65535) throw new Error('The server port must be a whole number from 1 to 65535.');
  const address = `${net.isIP(host) === 6 ? `[${host}]` : host}${port === 25565 ? '' : ':' + port}`;
  return { host, port, address, srv: !net.isIP(host) && port === 25565 };
}

export function varInt(value) {
  const bytes = [];
  do { let part = value & 127; value >>>= 7; if (value) part |= 128; bytes.push(part); } while (value);
  return Buffer.from(bytes);
}
export function readVarInt(buffer, offset = 0) {
  let value = 0;
  for (let index = 0; index < 5; index++) {
    if (offset + index >= buffer.length) return null;
    const byte = buffer[offset + index];
    if (index === 4 && (byte & 0xf0)) throw new Error('Invalid server packet length.');
    value += (byte & 127) * 2 ** (7 * index);
    if (!(byte & 128)) return { value, bytes: index + 1 };
  }
  throw new Error('Invalid server VarInt.');
}
export const packet = body => Buffer.concat([varInt(body.length), body]);
const text = value => { const bytes = Buffer.from(value, 'utf8'); return Buffer.concat([varInt(bytes.length), bytes]); };

export function motdText(component) {
  let remaining = 1024;
  let nodes = 256;
  function visit(value, depth = 0) {
    if (depth > 8 || remaining <= 0 || --nodes < 0) return '';
    if (typeof value === 'string') { const part = value.slice(0, remaining); remaining -= part.length; return part; }
    if (Array.isArray(value)) return value.slice(0, 64).map(item => visit(item, depth + 1)).join('');
    if (!value || typeof value !== 'object') return '';
    return visit(value.text ?? value.translate ?? '', depth + 1) + visit(value.extra ?? [], depth + 1);
  }
  return visit(component).replace(/§[0-9a-fk-or]/gi, '').replace(/[\x00-\x08\x0b-\x1f\x7f]/g, '').slice(0, 512);
}
const count = value => Number.isInteger(value) && value >= 0 && value <= 10000000 ? value : null;
export function serverFavicon(value) {
  if (typeof value !== 'string') return null;
  const compact = value.replace(/[\r\n\s]+/g, '');
  return /^data:image\/png;base64,[A-Za-z0-9+/=]{1,90000}$/.test(compact) ? compact : null;
}

/** Minecraft Java status handshake + a verified pong; no login/session data. */
export function queryServer(input, { timeoutMs = 3500, resolveSrv = dnsSrv, signal } = {}) {
  const target = parseServerAddress(input);
  return new Promise((resolve, reject) => {
    let socket;
    let settled = false;
    let buffered = Buffer.alloc(0);
    let status;
    let pingStarted;
    const nonce = crypto.randomBytes(8);
    const finish = (error, pingMs = null) => {
      if (settled) return;
      settled = true;
      clearTimeout(timer);
      signal?.removeEventListener('abort', abort);
      socket?.destroy();
      if (error) reject(error);
      else resolve({ ...status, online: true, pingMs, address: target.address, checkedAt: Date.now() });
    };
    const abort = () => finish(signal.reason ?? new Error('Status check cancelled.'));
    const timer = setTimeout(() => status ? finish(null) : finish(new Error('Server status timed out.')), timeoutMs);
    if (signal?.aborted) { abort(); return; }
    signal?.addEventListener('abort', abort, { once: true });
    (async () => {
      let endpoint = { host: target.host, port: target.port };
      if (target.srv) {
        try {
          const records = (await resolveSrv(`_minecraft._tcp.${target.host}`)).filter(record =>
            typeof record.name === 'string' && Number.isInteger(record.port) && record.port > 0 && record.port <= 65535);
          records.sort((a, b) => a.priority - b.priority || b.weight - a.weight);
          if (records[0]) endpoint = { host: parseServerAddress(records[0].name).host, port: records[0].port };
        } catch { /* No usable SRV record: Minecraft falls back to the original host. */ }
      }
      if (settled) return;
      socket = net.createConnection(endpoint);
      socket.setNoDelay(true);
      socket.once('connect', () => {
        const port = Buffer.alloc(2); port.writeUInt16BE(target.port);
        socket.write(Buffer.concat([packet(Buffer.concat([varInt(0), varInt(47), text(target.host), port, varInt(1)])), packet(varInt(0))]));
      });
      socket.on('data', chunk => {
        try {
          if (buffered.length + chunk.length > MAX_PACKET + 32) throw new Error('Server status response is too large.');
          buffered = Buffer.concat([buffered, chunk]);
          while (buffered.length && !settled) {
            const length = readVarInt(buffered);
            if (!length) break;
            if (length.value < 1 || length.value > MAX_PACKET) throw new Error('Server packet is too large or empty.');
            if (buffered.length < length.bytes + length.value) break;
            const body = buffered.subarray(length.bytes, length.bytes + length.value);
            buffered = buffered.subarray(length.bytes + length.value);
            const id = readVarInt(body);
            if (!id) throw new Error('Invalid server packet.');
            if (!status) {
              if (id.value !== 0) throw new Error('Unexpected server status packet.');
              const size = readVarInt(body, id.bytes);
              if (!size || size.value !== body.length - id.bytes - size.bytes) throw new Error('Invalid server status JSON length.');
              const response = JSON.parse(body.subarray(id.bytes + size.bytes).toString('utf8'));
              if (!response || typeof response !== 'object' || Array.isArray(response)) throw new Error('Invalid server status JSON.');
              const favicon = serverFavicon(response.favicon);
              status = { motd: motdText(response.description), version: motdText(response.version?.name).slice(0, 80),
                protocol: count(response.version?.protocol), players: { online: count(response.players?.online), max: count(response.players?.max) },
                ...(favicon ? { favicon } : {}) };
              pingStarted = performance.now();
              socket.write(packet(Buffer.concat([varInt(1), nonce])));
            } else {
              if (id.value !== 1 || body.length !== id.bytes + 8 || !body.subarray(id.bytes).equals(nonce)) throw new Error('Invalid server pong.');
              finish(null, Math.max(0, Math.round(performance.now() - pingStarted)));
            }
          }
        } catch (error) { finish(error); }
      });
      socket.once('error', error => finish(new Error(error.code === 'ENOTFOUND' ? 'Server hostname was not found.'
        : error.code === 'ECONNREFUSED' ? 'Server refused the connection.' : 'Server status connection failed.')));
      socket.once('end', () => status ? finish(null) : finish(new Error('Server closed before returning its status.')));
      socket.once('close', () => { if (!settled) finish(new Error('Server status connection closed.')); });
    })().catch(finish);
  });
}

/** Coalesced, bounded checks. A renderer cannot open unlimited status sockets. */
export function createStatusService({ query = queryServer, now = Date.now, ttlMs = 15000, concurrency = 4 } = {}) {
  const cache = new Map();
  const pending = new Map();
  const queue = [];
  let active = 0;
  function pump() {
    while (active < concurrency && queue.length) {
      active++;
      const { target, resolve } = queue.shift();
      Promise.resolve().then(() => query(target)).catch(error => ({ online: false, address: target, checkedAt: now(), message: String(error.message).slice(0, 180) }))
        .then(result => { cache.set(target, { at: now(), result }); if (cache.size > 200) cache.delete(cache.keys().next().value); resolve(result); })
        .finally(() => { pending.delete(target); active--; pump(); });
    }
  }
  function check(address) {
    const target = parseServerAddress(address).address;
    if (pending.has(target)) return pending.get(target);
    const previous = cache.get(target);
    if (previous && now() - previous.at < ttlMs) return Promise.resolve({ ...previous.result, cached: true });
    if (queue.length >= 32) return Promise.reject(new Error('Too many server checks are queued. Try again shortly.'));
    const promise = new Promise(resolve => queue.push({ target, resolve }));
    pending.set(target, promise);
    pump();
    return promise;
  }
  return { check };
}
