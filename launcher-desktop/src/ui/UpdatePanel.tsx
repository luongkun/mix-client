import { AlertCircle, CheckCircle2, Download, RefreshCw, ShieldCheck } from 'lucide-react';

export type UpdateState = {
  phase: string;
  version?: string;
  kind?: string;
  message?: string;
  changelog?: string;
  checkedAt?: number;
  newer?: boolean;
  restartAt?: number;
  automatic?: boolean;
  revision?: number;
};

export type UpdateProgress = { label?: string; done?: number; total?: number; bytes?: number; totalBytes?: number; rate?: number; stage?: string };

type Props = {
  status?: UpdateState;
  progress?: UpdateProgress;
  launcherVersion?: string;
  clientVersion?: string;
  pending?: string | null;
  pendingKind?: string | null;
  configured?: boolean;
  source?: string;
  packaged?: boolean;
  working?: boolean;
  busy?: boolean;
  onCheck: () => void;
  onInstall: () => void;
  onRestart: () => void;
  onOpenLogs: () => void;
};

const bytes = (value = 0) => value >= 1048576 ? `${(value / 1048576).toFixed(1)} MB` : `${Math.round(value / 1024)} KB`;
const phases: Record<string, string> = {
  idle: 'Ready to check', checking: 'Checking signed release', current: 'Up to date', available: 'Update available',
  downloading: 'Updating client', done: 'Client update installed', 'launcher-downloading': 'Downloading launcher',
  'launcher-ready': 'Launcher update ready', 'launcher-retry': 'Launcher update needs a retry',
  'launcher-countdown': 'Restarting automatically', 'restart-deferred': 'Restart queued until Minecraft closes',
  'launcher-restarting': 'Restarting to update', 'launcher-installing': 'Installing launcher',
  'launcher-manual': 'Full package required', offline: 'Offline — keeping installed build',
  cached: 'Using a verified saved release', deferred: 'Waiting for Minecraft to close', error: 'Update could not complete'
};

export default function UpdatePanel({ status = { phase: 'idle' }, progress, launcherVersion, clientVersion,
  pending, pendingKind, configured, source, packaged, working = false, busy = false, onCheck, onInstall, onRestart, onOpenLogs }: Props) {
  const active = working || ['checking', 'downloading', 'launcher-downloading', 'launcher-countdown', 'launcher-restarting', 'launcher-installing'].includes(status.phase);
  const warning = ['error', 'launcher-retry', 'launcher-manual'].includes(status.phase);
  const Icon = warning ? AlertCircle : pending ? Download : status.phase === 'current' ? CheckCircle2 : ShieldCheck;
  const fraction = progress?.totalBytes ? (progress.bytes ?? 0) / progress.totalBytes
    : progress?.total ? (progress.done ?? 0) / progress.total : null;
  const button = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-[10px] border border-line bg-elevated px-3 text-[12px] font-medium text-ink hover:bg-hover focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent disabled:cursor-default disabled:opacity-50';
  const title = status.phase === 'idle' && pending ? `Launcher ${pending} ready` : phases[status.phase] ?? status.phase;
  return (
    <div className="space-y-4 border-t border-line-soft px-4 py-4">
      <div className="flex items-start gap-3" role="status" aria-live="polite" aria-atomic="true">
        <Icon size={18} aria-hidden="true" className={`mt-0.5 flex-none ${warning ? 'text-amber-300' : 'text-accent'}`} />
        <div className="min-w-0 flex-1">
          <p className="text-[13px] font-medium text-ink">{title}</p>
          <p className="mt-1 break-words text-[11.5px] leading-relaxed text-ink-2">
            {status.message || (pending ? `Launcher ${pending} is verified and staged. ${pendingKind === 'installer' ? 'The full installer updates Electron, Java and launcher files after this window closes.' : 'App files install when you close the launcher.'}`
              : 'Release signatures and file checksums are verified before installation.')}
          </p>
        </div>
      </div>
      <dl className="grid grid-cols-2 gap-3 rounded-[10px] bg-canvas p-3 text-[11.5px]">
        <div><dt className="text-ink-3">Client</dt><dd className="mt-1 font-medium text-ink">{clientVersion ?? 'Unknown'}</dd></div>
        <div><dt className="text-ink-3">Launcher</dt><dd className="mt-1 font-medium text-ink">{launcherVersion ?? 'Development'}</dd></div>
      </dl>
      {active && progress ? <div className="space-y-2">
        <div className="flex flex-wrap justify-between gap-1 text-[11px] text-ink-2"><span>{progress.label ?? 'Preparing update'}</span>
          {progress.totalBytes ? <span>{bytes(progress.bytes)} / {bytes(progress.totalBytes)}{progress.rate ? ` · ${bytes(progress.rate)}/s` : ''}</span> : null}</div>
        <div role="progressbar" aria-label="Update download" aria-valuemin={0} aria-valuemax={100}
          aria-valuenow={fraction === null ? undefined : Math.round(Math.max(0, Math.min(1, fraction)) * 100)} className="h-1.5 overflow-hidden rounded-full bg-hover">
          <div className="h-full rounded-full bg-accent transition-[width] motion-reduce:transition-none" style={{ width: `${fraction === null ? 25 : Math.max(0, Math.min(1, fraction)) * 100}%` }} />
        </div>
      </div> : null}
      {status.changelog ? <details className="text-[11.5px] text-ink-2"><summary className="cursor-pointer text-ink">Release notes</summary>
        <p className="mt-2 max-h-36 overflow-auto whitespace-pre-wrap break-words leading-relaxed">{status.changelog}</p></details> : null}
      <div className="flex flex-wrap gap-2">
        <button type="button" className={button} disabled={active || busy || !configured} onClick={onCheck}><RefreshCw size={14} aria-hidden="true" />Check now</button>
        {status.phase === 'available' && status.newer ? <button type="button" className={button + ' border-accent/50'} disabled={active || busy} onClick={onInstall}><Download size={14} aria-hidden="true" />Download update</button> : null}
        {pending ? <button type="button" className={button + ' border-accent/50'} disabled={active || busy} onClick={onRestart}>Restart &amp; update</button> : null}
        {warning ? <button type="button" className={button} onClick={onOpenLogs}>Open update logs</button> : null}
      </div>
      <div className="space-y-1 text-[10.5px] leading-relaxed text-ink-3">
        <p className="break-all">{source ? `Source: ${source}` : 'No update source is configured for this build.'}</p>
        {!packaged ? <p>Development checkout: client updates work with a configured feed; launcher replacement is disabled.</p> : null}
        {status.checkedAt ? <p>Last verified: {new Date(status.checkedAt).toLocaleString()}</p> : null}
      </div>
    </div>
  );
}
