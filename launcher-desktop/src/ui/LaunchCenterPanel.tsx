import { useMemo, useState } from 'react';
import { ArrowUpRight, Check, Circle, Download, FileSearch, FolderOpen, LoaderCircle, Search, ShieldCheck, Square, TriangleAlert, Upload } from 'lucide-react';

export type LogLine = { id: number; at: number; source: string; level: string; text: string };
export type RuntimeState = {
  revision?: number;
  job: null | {
    id: string; kind: string; status: string; phase: string; label: string; startedAt: number;
    profile: string; server?: string | null; loader: string; cancellable: boolean; logs: LogLine[];
    steps: { key: string; state: string }[];
    progress?: { done?: number; total?: number; bytes?: number; totalBytes?: number; rate?: number; stage?: string } | null;
    diagnosis?: { title: string; detail: string; action: string; evidence: string[]; exitCode?: number | null } | null;
    report?: { checked: number; repaired: number; remaining: number; unverified: number;
      issues: { path: string; reason: string; fixed: boolean; repairable: boolean }[] } | null;
  };
  history: { sessions: number; playtimeMs: number; lastPlayedAt: number | null;
    recents: { id: string; profile: string; server?: string | null; loader: string; account: string; startedAt: number; durationMs: number; status: string; exitCode?: number | null }[] };
  lastCheck?: { at: number; remaining: number; checked: number; unverified: number; repaired: number } | null;
};

type Props = {
  runtime: RuntimeState; busy: boolean; compact?: boolean;
  onVerify: () => void; onRepair: () => void; onCancel: () => void; onExport: () => void;
  onOpenLogs: () => void; onAction: (action: string) => void; onExpand?: () => void;
  notice?: string;
};

const LABELS: Record<string, string> = { account: 'Account', java: 'Java runtime', client: 'Client files',
  libraries: 'Libraries', assets: 'Assets', forge: 'Loader', launch: 'Game process' };
const ACTIONS: Record<string, string> = { settings: 'Memory settings', java: 'Java settings', repair: 'Verify game files',
  mods: 'Review mods', accounts: 'Open Accounts', logs: 'View logs', retry: 'Try again' };
const button = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-elevated px-3 py-2 text-[12px] font-medium text-ink transition hover:bg-hover disabled:cursor-not-allowed disabled:opacity-40';

export function formatBytes(value = 0) {
  if (value >= 1024 ** 3) return `${(value / 1024 ** 3).toFixed(1)} GB`;
  if (value >= 1024 ** 2) return `${(value / 1024 ** 2).toFixed(1)} MB`;
  if (value >= 1024) return `${Math.round(value / 1024)} KB`;
  return `${Math.max(0, Math.round(value))} B`;
}

export default function LaunchCenterPanel({ runtime, busy, compact = false, onVerify, onRepair,
  onCancel, onExport, onOpenLogs, onAction, onExpand, notice }: Props) {
  const [query, setQuery] = useState('');
  const [level, setLevel] = useState('all');
  const job = runtime.job;
  const logs = job?.logs ?? [];
  const visible = useMemo(() => logs.filter(line => (level === 'all' || line.level === level)
    && (!query.trim() || line.text.toLowerCase().includes(query.trim().toLowerCase()))).slice(-200), [logs, level, query]);
  const progress = job?.progress;
  const total = progress?.totalBytes || progress?.total || 0;
  const current = progress?.totalBytes ? progress.bytes ?? 0 : progress?.done ?? 0;
  const percent = total ? Math.max(0, Math.min(100, Math.round(current / total * 100))) : undefined;
  const failed = job?.status === 'failed';
  const active = job?.status === 'preparing' || job?.status === 'running';
  const showLogs = !compact || failed;

  return (
    <section aria-label="Launch Center" className={`flex min-h-0 min-w-0 flex-col overflow-hidden rounded-card border border-line bg-surface ${compact ? '' : 'flex-1'}`}>
      <header className="flex flex-wrap items-center justify-between gap-3 border-b border-line-soft px-5 py-4">
        <div className="flex items-center gap-2.5">
          <span className="grid h-8 w-8 place-items-center rounded-control border border-line bg-elevated text-accent-text"><ShieldCheck size={17} aria-hidden="true" /></span>
          <div><h2 className="text-[14px] font-semibold text-ink">Launch Center</h2><p className="mt-0.5 text-[11px] text-ink-3">Progress, diagnostics and game files</p></div>
        </div>
        {onExpand ? <button type="button" className="inline-flex items-center gap-1 text-[12px] text-accent-text hover:text-ink" onClick={onExpand}>Open details <ArrowUpRight size={14} aria-hidden="true" /></button> : null}
      </header>

      <div className={`flex min-h-0 flex-col gap-4 p-5 ${compact ? '' : 'overflow-auto'}`}>
        <div>
          <p role="status" aria-atomic="true" className={`flex items-start gap-2 text-[13px] leading-relaxed ${failed ? 'text-red-300' : 'text-ink'}`}>
            {failed ? <TriangleAlert className="mt-0.5 flex-none" size={15} aria-hidden="true" /> : active ? <LoaderCircle className="mt-0.5 flex-none motion-safe:animate-spin" size={15} aria-hidden="true" /> : <Check className="mt-0.5 flex-none text-accent-text" size={15} aria-hidden="true" />}
            <span>{job?.label ?? 'Ready when you are'}</span>
          </p>
          {job ? <p className="mt-1.5 text-[11.5px] text-ink-3">{job.profile} · {job.loader === 'fabric' ? 'Fabric · Argentum/OpenGL' : 'Forge'} · {job.kind === 'launch' ? 'Game session' : job.kind === 'repair' ? 'Repair' : job.kind === 'update' ? 'Signed update' : 'Verification'}</p> :
            <p className="mt-1.5 text-[11.5px] leading-relaxed text-ink-3">Checks appear here when you launch or verify. Nothing has been scanned or repaired yet in this session.</p>}
          {job?.server ? <p className="mt-1.5 break-all text-[11.5px] text-accent-text">Quick Connect: {job.server}</p> : null}
        </div>

        {job && active && job.status !== 'running' ? <>
          <ol aria-label="Launch steps" className="grid grid-cols-2 gap-x-4 gap-y-2 min-[1100px]:grid-cols-3">
            {job.steps.filter(step => job.kind === 'launch' || (job.kind === 'update' ? step.key === 'client' : !['account', 'java', 'launch'].includes(step.key))).map(step => <li key={step.key} className="flex items-center gap-2 text-[11.5px] text-ink-2">
              {step.state === 'complete' ? <Check size={13} className="text-accent-text" aria-hidden="true" /> : step.state === 'active' ? <LoaderCircle size={13} className="motion-safe:animate-spin" aria-hidden="true" /> : <Circle size={10} className="text-ink-3" aria-hidden="true" />}
              <span>{LABELS[step.key]}</span><span className="sr-only">{step.state}</span>
            </li>)}
          </ol>
          <div>
            <div role="progressbar" aria-label="Current task progress" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent}
              className="h-1.5 overflow-hidden rounded-full bg-white/10"><div className={`h-full rounded-full bg-accent ${percent === undefined ? 'w-1/4 motion-safe:animate-pulse' : ''}`} style={percent === undefined ? undefined : { width: `${percent}%` }} /></div>
            <div className="mt-2 flex flex-wrap justify-between gap-2 text-[11px] tabular-nums text-ink-3">
              <span>{progress?.totalBytes ? `${formatBytes(current)} / ${formatBytes(total)}` : total ? `${current} / ${total} files` : 'Working…'}</span>
              <span>{progress?.rate ? `${formatBytes(progress.rate)}/s` : percent === undefined ? '' : `${percent}%`}</span>
            </div>
          </div>
        </> : null}

        {job?.diagnosis ? <div className="rounded-control border border-red-300/15 bg-red-300/5 p-3.5">
          <h3 className="text-[13px] font-semibold text-ink">{job.diagnosis.title}</h3>
          <p className="mt-1 text-[12px] leading-relaxed text-ink-2">{job.diagnosis.detail}</p>
          {job.diagnosis.exitCode != null ? <p className="mt-2 text-[11px] tabular-nums text-ink-3">Game exit code: {job.diagnosis.exitCode}</p> : null}
          <button type="button" disabled={busy} className={`${button} mt-3`} onClick={() => onAction(job.diagnosis!.action)}>{ACTIONS[job.diagnosis.action] ?? 'View logs'} <ArrowUpRight size={13} aria-hidden="true" /></button>
        </div> : null}

        {job?.report ? <div className="rounded-control border border-line bg-canvas/40 p-3.5">
          <div className="flex flex-wrap gap-x-4 gap-y-1 text-[12px] tabular-nums text-ink-2"><span>{job.report.checked} checked</span><span>{job.report.repaired} repaired</span><span>{job.report.remaining} need attention</span></div>
          {job.report.unverified ? <p className="mt-2 text-[11px] leading-relaxed text-ink-3">{job.report.unverified} legacy files have no published checksum. These were checked for presence/size, not fully hash-verified.</p> : null}
          {job.report.issues.length ? <details className="mt-2 text-[11px] text-ink-2"><summary className="cursor-pointer py-1">Affected files</summary><ul className="mt-2 max-h-40 space-y-2 overflow-auto">{job.report.issues.slice(0, 40).map((issue, index) => <li key={`${issue.path}-${index}`} className="break-all"><span className="font-mono">{issue.path}</span><p className="mt-0.5 text-ink-3">{issue.fixed ? 'Repaired' : issue.reason}</p></li>)}</ul></details> : null}
        </div> : null}

        <div className="flex flex-wrap gap-2">
          <button type="button" className={button} disabled={busy} onClick={onVerify}><FileSearch size={14} aria-hidden="true" />Verify files</button>
          <button type="button" className={button} disabled={busy} onClick={onRepair}><Download size={14} aria-hidden="true" />Repair files</button>
          {job?.cancellable && active ? <button type="button" className={button} onClick={onCancel}><Square size={12} aria-hidden="true" />Cancel operation</button> : null}
          {!compact ? <>
            <button type="button" className={button} onClick={onOpenLogs}><FolderOpen size={14} aria-hidden="true" />Open logs</button>
            <button type="button" className={button} disabled={!job} onClick={onExport}><Upload size={14} aria-hidden="true" />Export diagnostics</button>
          </> : null}
        </div>
        <p className="text-[11px] leading-relaxed text-ink-3">Verify and repair cover managed Minecraft/Forge files, not personal mods, saves or configs.</p>
        {notice && notice !== job?.label ? <p className="text-[11.5px] leading-relaxed text-accent-text">{notice}</p> : null}

        {showLogs ? <div className="min-w-0 rounded-control border border-line bg-canvas/70">
          <div className="flex flex-wrap items-center gap-2 border-b border-line px-3 py-2">
            <span className="mr-auto text-[12px] font-medium text-ink">Live game log <span className="text-ink-3">· {logs.length} lines</span></span>
            <label className="relative"><Search size={12} className="pointer-events-none absolute left-2 top-2 text-ink-3" aria-hidden="true" /><input aria-label="Search game logs" value={query} onChange={event => setQuery(event.target.value)} placeholder="Search logs" className="h-7 w-36 rounded-md border border-line bg-elevated pl-7 pr-2 text-[11px] text-ink" /></label>
            <select aria-label="Log level" value={level} onChange={event => setLevel(event.target.value)} className="h-7 rounded-md border border-line bg-elevated px-2 text-[11px] text-ink"><option value="all">All levels</option><option value="error">Errors</option><option value="warn">Warnings</option><option value="info">Info</option></select>
          </div>
          <div role="log" aria-label="Game log output" aria-live="off" tabIndex={0} className={`select-text overflow-auto p-3 font-mono text-[11px] leading-relaxed ${compact ? 'max-h-48' : 'h-72 min-[1100px]:h-80'}`}>
            {visible.length ? visible.map(entry => <div key={entry.id} className={`whitespace-pre-wrap break-all ${entry.level === 'error' ? 'text-red-300' : entry.level === 'warn' ? 'text-amber-200' : 'text-ink-2'}`}><span className="text-ink-3">{new Date(entry.at).toLocaleTimeString('en-GB')} [{entry.source}] </span>{entry.text.slice(0, 2400)}</div>) : <p className="py-4 text-ink-3">{logs.length ? 'No log lines match these filters.' : 'No game log yet. Launch Minecraft to see live output here.'}</p>}
          </div>
          <p className="border-t border-line-soft px-3 py-2 text-[10px] text-ink-3">Showing up to 200 matching lines from a 500-line buffer. Tokens are filtered before logs reach this view. Exports stay local.</p>
        </div> : null}
      </div>
    </section>
  );
}
