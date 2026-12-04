import { setTimeout as delay } from 'node:timers/promises';

export async function connectPage(port, timeoutMs = 30000) {
  const deadline = Date.now() + timeoutMs;
  let target;
  while (Date.now() < deadline) {
    try { target = (await (await fetch(`http://127.0.0.1:${port}/json/list`)).json())
      .find(page => page.type === 'page' && !page.url.startsWith('devtools:')); } catch { /* app starting */ }
    if (target?.webSocketDebuggerUrl) break;
    await delay(100);
  }
  if (!target?.webSocketDebuggerUrl) throw new Error('Packaged renderer did not expose its loopback QA debugging target.');
  const socket = new WebSocket(target.webSocketDebuggerUrl);
  await new Promise((resolve, reject) => { socket.addEventListener('open', resolve, { once: true }); socket.addEventListener('error', reject, { once: true }); });
  let serial = 0;
  const pending = new Map();
  const errors = [];
  socket.addEventListener('message', event => {
    const message = JSON.parse(event.data);
    if (message.method === 'Runtime.exceptionThrown') errors.push(message.params.exceptionDetails.text);
    const item = pending.get(message.id);
    if (!item) return;
    pending.delete(message.id);
    clearTimeout(item.timer);
    message.error ? item.reject(new Error(message.error.message)) : item.resolve(message.result);
  });
  socket.addEventListener('close', () => {
    for (const item of pending.values()) { clearTimeout(item.timer); item.reject(new Error('QA debugging connection closed.')); }
    pending.clear();
  });
  const call = (method, params = {}, timeout = 30000) => new Promise((resolve, reject) => {
    const id = ++serial;
    const timer = setTimeout(() => { pending.delete(id); reject(new Error(`CDP timeout: ${method}`)); }, timeout);
    pending.set(id, { resolve, reject, timer });
    socket.send(JSON.stringify({ id, method, params }));
  });
  const evaluate = async (expression, timeout = 30000) => {
    const result = await call('Runtime.evaluate', { expression, awaitPromise: true, returnByValue: true }, timeout);
    if (result.exceptionDetails) throw new Error(result.exceptionDetails.exception?.description ?? result.exceptionDetails.text);
    return result.result?.value;
  };
  await call('Runtime.enable');
  while (Date.now() < deadline && !await evaluate('Boolean(window.mixclient && document.readyState === "complete")')) await delay(100);
  if (!await evaluate('Boolean(window.mixclient)')) throw new Error('Packaged preload bridge did not load.');
  return { call, evaluate, errors, close: () => socket.close() };
}
