/** Polling and restart timing live in main, not in a mounted React screen. */
export function createUpdateSession({ check, pending, canRestart, busy, restart, notify,
  now = Date.now, countdownMs = 5000, pollMs = 60000,
  timeout = setTimeout, clear = clearTimeout, interval = setInterval, clearEvery = clearInterval }) {
  let ready = false;
  let checking = false;
  let poll;
  let timer;
  let scheduled;
  let lastCheck = -Infinity;
  let failedKey;
  let deferredKey;
  const key = value => JSON.stringify([value.kind, value.version, value.sha256, value.files?.map(file => file.sha256)]);
  function cancelRestart(announce = false) {
    if (timer) clear(timer);
    timer = null;
    const previous = scheduled;
    scheduled = null;
    if (announce && previous) notify({ phase: 'launcher-ready', version: previous.version, kind: previous.kind,
      automatic: false, message: 'The update is retained. Restart when you are ready.' });
  }
  function queueRestart() {
    const staged = pending();
    if (!ready) return;
    if (!staged || !canRestart() || staged.attempted || failedKey === key(staged)) {
      cancelRestart(true);
      return;
    }
    if (timer && key(scheduled) !== key(staged)) cancelRestart();
    if (busy()) {
      cancelRestart();
      if (deferredKey !== key(staged)) notify({ phase: 'restart-deferred', version: staged.version, kind: staged.kind,
        automatic: true, message: 'The launcher will restart automatically after Minecraft and current tasks finish.' });
      deferredKey = key(staged);
      return;
    }
    if (timer) return;
    deferredKey = null;
    scheduled = staged;
    notify({ phase: 'launcher-countdown', version: staged.version, kind: staged.kind, automatic: true,
      restartAt: now() + countdownMs, message: 'Download verified. The launcher will restart automatically.' });
    timer = timeout(async () => {
      timer = null;
      if (!ready) return;
      if (!canRestart()) { cancelRestart(true); return; }
      if (busy()) { queueRestart(); return; }
      const current = pending();
      if (!current || key(current) !== key(staged) || current.attempted) { cancelRestart(true); return; }
      scheduled = null;
      try {
        const result = await restart({ automatic: true });
        if (!result?.ok) throw new Error(result?.message || 'Could not restart the launcher.');
      } catch (error) {
        failedKey = key(staged);
        notify({ phase: 'error', version: staged.version, automatic: true, message: error.message });
      }
    }, countdownMs);
    timer?.unref?.();
  }
  async function requestCheck({ force = false } = {}) {
    if (!ready || checking || (!force && now() - lastCheck < 15000)) return;
    checking = true;
    lastCheck = now();
    try { await check(); }
    catch (error) { notify({ phase: 'error', automatic: true, message: String(error?.message ?? error) }); }
    finally { checking = false; queueRestart(); }
  }
  return {
    ready() {
      ready = true;
      if (!poll) { poll = interval(() => { void requestCheck(); }, pollMs); poll?.unref?.(); }
      void requestCheck();
      queueRestart();
    },
    focus() { void requestCheck(); },
    queueRestart,
    cancelRestart,
    pause() { ready = false; cancelRestart(); },
    dispose() { ready = false; cancelRestart(); if (poll) clearEvery(poll); poll = null; }
  };
}
