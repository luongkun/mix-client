import { useEffect, useRef, useState } from 'react';
import { AlertCircle, CheckCircle2, Download, LoaderCircle, RefreshCw, ShieldCheck } from 'lucide-react';
import type { UpdateProgress, UpdateState } from './UpdatePanel';

type Props = { open: boolean; status: UpdateState; progress: UpdateProgress | null; current?: string;
  pending?: string | null; onClose: () => void; onRetry: () => void; onRestart: () => void; onLogs: () => void };
const formatBytes = (value = 0) => value >= 1048576 ? `${(value / 1048576).toFixed(1)} MB` : `${Math.round(value / 1024)} KB`;

export default function UpdateDialog({ open, status, progress, current, pending, onClose, onRetry, onRestart, onLogs }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [now, setNow] = useState(Date.now());
  const error = ['error', 'launcher-retry', 'launcher-manual', 'offline'].includes(status.phase);
  const deferred = ['restart-deferred', 'deferred'].includes(status.phase);
  const restarting = ['launcher-countdown', 'launcher-restarting', 'launcher-installing'].includes(status.phase);
  const complete = status.phase === 'done';
  const ready = status.phase === 'launcher-ready';
  const active = !error && !deferred && !complete && !ready;
  const fraction = progress?.totalBytes ? (progress.bytes ?? 0) / progress.totalBytes
    : progress?.total ? (progress.done ?? 0) / progress.total : null;
  const percent = fraction === null ? null : Math.round(Math.max(0, Math.min(1, fraction)) * 100);
  const seconds = Math.max(0, Math.ceil(((status.restartAt ?? 0) - now) / 1000));
  useEffect(() => {
    const node = dialog.current;
    if (open && node && !node.open) node.showModal();
    if (!open && node?.open) node.close();
  }, [open]);
  useEffect(() => {
    if (!open || !status.restartAt) return;
    setNow(Date.now());
    const timer = setInterval(() => setNow(Date.now()), 200);
    return () => clearInterval(timer);
  }, [open, status.restartAt]);
  const Icon = error ? AlertCircle : complete ? CheckCircle2 : restarting ? RefreshCw : Download;
  const title = error ? 'Update needs attention' : deferred ? 'Update ready — waiting for Minecraft'
    : complete ? 'Client update complete' : ready ? 'Launcher update ready' : restarting ? 'Finishing launcher update' : 'Updating Mix Client';
  const label = status.phase === 'launcher-countdown' ? `Restarting automatically in ${seconds} seconds`
    : status.phase === 'launcher-restarting' ? 'Closing and reopening the updated launcher…'
    : ready ? 'Download complete and verified'
    : progress?.stage === 'verifying' ? 'Verifying downloaded package…'
    : progress?.label || (status.phase === 'launcher-downloading' ? 'Downloading launcher package' : 'Preparing verified update');
  const button = 'inline-flex min-h-10 items-center justify-center gap-2 rounded-[10px] border border-line bg-elevated px-4 text-[12px] font-medium text-ink hover:bg-hover focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent';
  return <dialog ref={dialog} aria-labelledby="update-dialog-title" aria-describedby="update-dialog-description"
    onCancel={event => { event.preventDefault(); if (!active) onClose(); }}
    className="fixed inset-0 m-auto max-h-[calc(100vh-32px)] w-[min(520px,calc(100vw-32px))] overflow-auto rounded-2xl border border-line bg-canvas p-0 text-ink shadow-2xl backdrop:bg-black/70">
    <div className="space-y-5 p-6">
      <header className="flex items-start gap-3">
        <div className={`rounded-xl border border-line bg-canvas p-3 ${error ? 'text-amber-300' : 'text-accent'}`}><Icon size={22} aria-hidden="true" /></div>
        <div className="min-w-0 flex-1"><p className="mb-1 text-[10px] font-semibold uppercase tracking-[0.16em] text-ink-3">Automatic update</p>
          <h2 id="update-dialog-title" className="text-[18px] font-semibold leading-snug">{title}</h2>
          {current || status.version ? <p className="mt-1 text-[12px] text-ink-2">{current ?? 'Installed version'} <span aria-hidden="true">→</span> {status.version ?? pending ?? 'New release'}</p> : null}
        </div>
      </header>
      <p id="update-dialog-description" className="text-[12px] leading-relaxed text-ink-2">{status.message || (restarting
        ? 'The download is verified. This window will close and the updated launcher will open automatically.'
        : deferred ? 'Your game will not be interrupted. The launcher restarts automatically after Minecraft closes.'
        : ready ? 'The update is downloaded. Automatic updates restart the launcher when it is idle; otherwise use Restart now.'
        : 'Keep the launcher open. It will restart automatically after the package is downloaded and verified.')}</p>
      {!error && !deferred ? <div className="space-y-3 rounded-xl border border-line bg-canvas p-4">
        <div className="flex items-start justify-between gap-3 text-[12px]"><span role="status" aria-live="polite" className="min-w-0 leading-relaxed">{label}</span>
          {!restarting && percent !== null ? <span className="flex-none font-semibold tabular-nums text-accent">{percent}%</span> : null}</div>
        {restarting || complete || ready ? <div className="h-2 rounded-full bg-accent" /> : <div role="progressbar" aria-label="Automatic update download"
          aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent ?? undefined} className="h-2 overflow-hidden rounded-full bg-hover">
          {percent !== null ? <div className="h-full rounded-full bg-accent transition-[width] motion-reduce:transition-none" style={{ width: `${percent}%` }} />
            : <div className="h-full w-1/3 rounded-full bg-accent/70" />}
        </div>}
        {!restarting && progress?.totalBytes ? <p className="text-[11px] tabular-nums text-ink-3">{formatBytes(progress.bytes)} / {formatBytes(progress.totalBytes)}{progress.rate ? ` · ${formatBytes(progress.rate)}/s` : ''}</p> : null}
      </div> : null}
      {status.changelog ? <details className="text-[12px] text-ink-2"><summary className="cursor-pointer text-ink">What changed</summary><p className="mt-2 max-h-28 overflow-auto whitespace-pre-wrap break-words leading-relaxed">{status.changelog}</p></details> : null}
      <footer className="flex flex-wrap items-center justify-between gap-3 border-t border-line pt-4">
        <span className="inline-flex items-center gap-1.5 text-[10.5px] text-ink-3"><ShieldCheck size={14} aria-hidden="true" />Signed release · SHA-256 verification</span>
        <div className="flex flex-wrap gap-2">
          {error ? <><button className={button} onClick={onLogs}>Open logs</button><button className={button} onClick={onRetry}>{pending ? 'Retry restart' : 'Retry update'}</button></> : null}
          {status.phase === 'launcher-countdown' || ready ? <button className={button} onClick={onRestart}>Restart now</button> : null}
          {!active ? <button className={button} onClick={onClose}>Close</button> : <span className="inline-flex items-center gap-2 text-[11px] text-ink-2"><LoaderCircle size={14} className="animate-spin motion-reduce:animate-none" aria-hidden="true" />{restarting ? 'Restarting' : 'Downloading'}</span>}
        </div>
      </footer>
    </div>
  </dialog>;
}
