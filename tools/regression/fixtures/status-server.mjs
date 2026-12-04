import net from 'node:net';
import { packet, readVarInt, varInt } from '../../../launcher-desktop/electron/server-status.js';

/** Real loopback Minecraft status/pong protocol, plus bounded malformed cases. */
export async function statusFixture({ mode = 'normal', protocol = 47, description = { text: '§aLocal ', extra: [{ text: 'QA server' }] } } = {}) {
  const clients = new Set();
  const handshakes = [];
  const server = net.createServer(socket => {
    clients.add(socket);
    socket.once('close', () => clients.delete(socket));
    socket.on('error', () => {});
    let input = Buffer.alloc(0);
    let step = 0;
    socket.on('data', data => {
      input = Buffer.concat([input, data]);
      try {
        while (input.length) {
          const size = readVarInt(input);
          if (!size || input.length < size.bytes + size.value) break;
          const body = input.subarray(size.bytes, size.bytes + size.value);
          input = input.subarray(size.bytes + size.value);
          if (step++ === 0) { handshakes.push(Buffer.from(body)); continue; }
          if (step === 2) {
            if (mode === 'timeout') continue;
            if (mode === 'oversized') { socket.write(varInt(1000000)); continue; }
            if (mode === 'bad-varint') { socket.write(Buffer.from([255, 255, 255, 255, 255])); continue; }
            if (mode === 'truncated') { socket.end(Buffer.from([12, 0])); continue; }
            const json = Buffer.from(mode === 'invalid-json' ? '{broken' : JSON.stringify({ description,
              version: { name: 'Minecraft 1.8.9', protocol }, players: { online: 7, max: 40 }, favicon: 'ignored-by-launcher' }));
            const response = packet(Buffer.concat([varInt(0), varInt(json.length), json]));
            // Deliberately split length/id/JSON across TCP chunks.
            socket.write(response.subarray(0, 2));
            setImmediate(() => { if (!socket.destroyed) socket.write(response.subarray(2)); });
          } else {
            if (mode === 'no-pong') { socket.end(); continue; }
            const pong = Buffer.from(body);
            if (mode === 'bad-pong') pong[pong.length - 1] ^= 255;
            socket.end(packet(pong));
          }
        }
      } catch { socket.destroy(); }
    });
  });
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve));
  const port = server.address().port;
  return { port, address: `127.0.0.1:${port}`, handshakes, close: () => new Promise(resolve => {
    for (const client of clients) client.destroy();
    server.close(resolve);
  }) };
}
