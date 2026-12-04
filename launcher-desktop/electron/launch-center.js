import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { createRedactor, diagnose } from './diagnostics.js';

const ACTIVE = new Set(['preparing', 'running']);
const STEPS = ['account', 'java', 'client', 'libraries', 'assets', 'forge', 'launch'];

export function createLaunchCenter({ file, notify = () => {}, now = Date.now, onWarning = () => {} }) {
  const redactor = createRedactor();
  let job = null;
  let sequence = 0;
  let revision = 0;
  let pending = [];
  let timer;
  let data = { version: 1, entries: [], totals: { sessions: 0, playtimeMs: 0 }, lastCheck: null };
  try {
    const stored = JSON.parse(fs.readFileSync(file, 'utf8'));
    if (stored.version === 1 && Array.isArray(stored.entries)) {
      data = { ...data, ...stored, entries: stored.entries.slice(0, 40), totals: { ...data.totals, ...stored.totals } };
      data.entries = data.entries.map(entry => entry.endedAt ? entry : { ...entry, status: 'interrupted', endedAt: entry.startedAt, durationMs: 0 });
    }
  } catch { /* first run, or unavailable history; game launch still works */ }

  function persist() {
    const temp = file + '.tmp';
    try {
      fs.mkdirSync(path.dirname(file), { recursive: true });
      fs.writeFileSync(temp, JSON.stringify(data, null, 2), 'utf8');
      fs.renameSync(temp, file);
    } catch (error) {
      onWarning('Could not save local play history: ' + error.code);
    } finally {
      try { fs.rmSync(temp, { force: true }); } catch { /* not fatal */ }
    }
  }

  function history() {
    return { ...data.totals, lastPlayedAt: data.entries[0]?.startedAt ?? null, recents: data.entries };
  }

  function snapshot(includeLogs = true) {
    return JSON.parse(JSON.stringify({ revision, job: job ? { ...job, logs: includeLogs ? job.logs : undefined } : null,
      history: history(), lastCheck: data.lastCheck }));
  }

  function flush() {
    clearTimeout(timer);
    timer = null;
    if (pending.length && job) notify('runtime:logs', { jobId: job.id, lines: pending });
    pending = [];
  }

  function emit() { revision++; notify('runtime:state', snapshot(false)); }
  function isCurrent(id) { return job?.id === id; }
  function busy() { return Boolean(job && ACTIVE.has(job.status)); }

  function start(kind, metadata = {}) {
    if (busy()) throw new Error('Another launch or file check is already in progress.');
    flush();
    sequence = 0;
    const id = crypto.randomUUID();
    job = { id, kind, status: 'preparing', phase: kind === 'launch' ? 'account' : 'client',
      label: kind === 'launch' ? 'Preparing Minecraft' : kind === 'repair' ? 'Repairing game files' : kind === 'update' ? 'Preparing a signed update' : 'Verifying game files',
      startedAt: now(), endedAt: null, cancellable: kind !== 'update', logs: [], diagnosis: null, report: null, progress: null,
      profile: String(metadata.profile ?? 'Default').slice(0, 64),
      server: metadata.server ? String(metadata.server).slice(0, 300) : null,
      loader: metadata.loader === 'fabric' ? 'fabric' : 'forge',
      steps: STEPS.map(key => ({ key, state: 'pending' })) };
    revision++;
    notify('runtime:state', snapshot());
    return id;
  }

  function phase(id, key, label, progress = null) {
    if (!isCurrent(id) || !busy()) return;
    if (job.phase !== key) {
      const previous = job.steps.find(step => step.key === job.phase);
      if (previous?.state === 'active') previous.state = 'complete';
    }
    const step = job.steps.find(step => step.key === key);
    if (step) step.state = 'active';
    Object.assign(job, { phase: key, label: redactor.redact(label), progress });
    emit();
  }

  function log(id, value, source = 'launcher') {
    if (!isCurrent(id)) return;
    const text = redactor.redact(String(value).slice(0, 12000)).slice(0, 8192);
    if (!text.trim()) return;
    const level = /\b(?:ERROR|FATAL)\b|(?:Exception|Error)(?::|\s|$)|^\s*(?:at |Caused by:|Suppressed:)/i.test(text) ? 'error'
      : /\bWARN(?:ING)?\b/i.test(text) ? 'warn' : 'info';
    const line = { id: ++sequence, at: now(), source, level, text };
    job.logs.push(line);
    job.logs = job.logs.slice(-500);
    pending.push(line);
    pending = pending.slice(-500);
    if (!timer) {
      timer = setTimeout(flush, 100);
      timer.unref?.();
    }
  }

  function running(id, metadata = {}) {
    if (!isCurrent(id) || job.status !== 'preparing') return;
    job.status = 'running';
    job.phase = 'launch';
    job.label = 'Minecraft process is running';
    job.cancellable = false;
    job.progress = null;
    job.steps = job.steps.map(step => ({ ...step, state: 'complete' }));
    data.entries.unshift({ id, profile: job.profile, server: job.server, loader: job.loader, startedAt: now(), endedAt: null,
      status: 'running', durationMs: 0, exitCode: null,
      account: /^[A-Za-z0-9_]{3,16}$/.test(metadata.account ?? '') ? metadata.account : 'Player' });
    data.entries = data.entries.slice(0, 40);
    data.totals.sessions++;
    persist();
    emit();
  }

  function finish(id, { exitCode = 0, message = '', cancelled = false, report = null } = {}) {
    if (!isCurrent(id) || !busy()) return;
    flush();
    job.endedAt = now();
    job.cancellable = false;
    job.report = report;
    job.status = cancelled ? 'cancelled' : exitCode !== 0 || (report?.remaining ?? 0) > 0 ? 'failed' : 'complete';
    job.label = cancelled ? 'Operation cancelled' : message || (job.kind === 'launch' ? 'Minecraft closed normally'
      : report?.remaining ? 'Some files need attention' : job.kind === 'repair' ? 'Repair completed' : 'Verification completed');
    job.label = redactor.redact(job.label);
    job.progress = null;
    if (job.status === 'failed') job.diagnosis = diagnose(job.logs, exitCode, redactor.redact(message || job.label));
    job.steps = job.steps.map(step => ({ ...step, state: step.state === 'active'
      ? job.status === 'failed' ? 'failed' : cancelled ? 'pending' : 'complete' : step.state }));
    const entry = data.entries.find(entry => entry.id === id && !entry.endedAt);
    if (entry) {
      entry.endedAt = now();
      entry.durationMs = Math.max(0, Math.min(7 * 86400000, entry.endedAt - entry.startedAt));
      entry.exitCode = exitCode;
      entry.status = job.status === 'complete' ? 'complete' : 'failed';
      data.totals.playtimeMs += entry.durationMs;
    }
    if (report) data.lastCheck = { at: now(), loader: job.loader, kind: job.kind,
      checked: report.checked, repaired: report.repaired, remaining: report.remaining, unverified: report.unverified };
    persist();
    emit();
  }

  function setCancellable(id, value) {
    if (isCurrent(id)) { job.cancellable = Boolean(value); emit(); }
  }

  function secret(value) { redactor.add(value); }
  function redact(value) { return redactor.redact(value); }
  function exportReport(metadata = {}) {
    const report = { format: 'mixclient-diagnostics', version: 1, generatedAt: new Date(now()).toISOString(),
      clientVersion: String(metadata.clientVersion ?? 'unknown'), launcherVersion: String(metadata.launcherVersion ?? 'unknown'),
      platform: process.platform, arch: process.arch, runtime: snapshot(),
      java: metadata.java ? { version: metadata.java.version, arch: metadata.java.arch } : null };
    return JSON.parse(redactor.redact(JSON.stringify(report)));
  }

  return { start, phase, log, running, finish, snapshot, busy, isCurrent, setCancellable, secret, redact, exportReport, flush };
}
