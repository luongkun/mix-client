import { useEffect, useState } from 'react';
import { Archive, History, Plus, RefreshCw, RotateCcw, ShieldCheck } from 'lucide-react';

type Props = { profile: { id?: string; name: string; instance?: string }; busy: boolean;
  onAction: (action: string, id?: string) => Promise<any> };
const button = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-elevated px-3 py-2 text-[12px] font-medium text-ink transition hover:bg-hover disabled:cursor-not-allowed disabled:opacity-40';
const size = (n: number) => n < 1024 * 1024 ? `${Math.round(n / 1024)} KB` : `${(n / 1024 / 1024).toFixed(1)} MB`;

export default function BackupsView({ profile, busy, onAction }: Props) {
  const [inventory, setInventory] = useState<any>({ backups: [], bytes: 0, keep: 5, maxBytes: 160 * 1024 * 1024 });
  const [message, setMessage] = useState('Loading local snapshots…');
  const [pending, setPending] = useState(false);
  async function run(action: string, id?: string) {
    setPending(true);
    try {
      const result = await onAction(action, id);
      if (result?.canceled) { setMessage('Restore cancelled. No files were changed.'); return; }
      if (result?.backups) setInventory(result);
      setMessage(action === 'create' ? 'Snapshot created. Your settings now have a recovery point.' : action === 'restore' ? 'Snapshot restored. A pre-restore recovery point was saved.' : 'Local snapshots refreshed.');
    } catch (error: any) { setMessage(error?.message ?? String(error)); }
    finally { setPending(false); }
  }
  useEffect(() => { run('list'); }, []);
  return <div className="h-full overflow-auto pb-6 pr-6">
    <section className="overflow-hidden rounded-card border border-line bg-surface">
      <header className="flex flex-wrap items-start justify-between gap-4 border-b border-line-soft p-5">
        <div><h2 className="flex items-center gap-2 text-[16px] font-semibold text-ink"><Archive size={19} aria-hidden="true" />Backup & Restore</h2><p className="mt-2 text-[12px] text-ink-3">Recovery points for {profile.name} and your local launcher settings.</p></div>
        <div className="flex flex-wrap gap-2"><button className={button} disabled={busy || pending} onClick={() => run('list')}><RefreshCw size={14} aria-hidden="true" />Refresh</button><button className={button} disabled={busy || pending} onClick={() => run('create')}><Plus size={14} aria-hidden="true" />Create snapshot</button></div>
      </header>
      <div className="grid gap-3 p-5 min-[1050px]:grid-cols-3">
        <div className="rounded-control border border-line bg-canvas/40 p-3"><p className="text-[12px] font-medium text-ink">What is saved</p><p className="mt-1 text-[11.5px] leading-relaxed text-ink-3">HUD profile, keybind/video options, runtime overrides and enabled mod names/versions/SHA-256 hashes.</p></div>
        <div className="rounded-control border border-line bg-canvas/40 p-3"><p className="text-[12px] font-medium text-ink">What stays untouched</p><p className="mt-1 text-[11.5px] leading-relaxed text-ink-3">Accounts, tokens, worlds, chat logs and mod JAR contents are never included. Keep a separate copy of worlds and original mod downloads.</p></div>
        <div className="rounded-control border border-line bg-canvas/40 p-3"><p className="text-[12px] font-medium text-ink">Bounded local storage</p><p className="mt-1 text-[11.5px] leading-relaxed text-ink-3">Latest {inventory.keep} snapshots · {size(inventory.bytes)} / {size(inventory.maxBytes)}. A pre-change snapshot is kept per editing burst.</p></div>
      </div>
      <p role="status" className="px-5 pb-4 text-[12px] leading-relaxed text-accent-text">{message}</p>
      <ul className="divide-y divide-line-soft border-t border-line-soft">
        {inventory.backups.map((entry: any) => <li key={entry.id} className="flex flex-wrap items-center gap-3 px-5 py-4">
          <span className="grid h-10 w-10 place-items-center rounded-control border border-line bg-elevated text-accent-text"><History size={17} aria-hidden="true" /></span>
          <div className="min-w-0 flex-1"><p className="break-words text-[13px] font-medium text-ink">{entry.profile ?? 'Damaged snapshot'} <span className="font-normal text-ink-3">· {entry.instance ?? 'unknown'}</span></p><p className="mt-1 break-words text-[11.5px] text-ink-3">{entry.at ? new Date(entry.at).toLocaleString() : ''} · {entry.reason}</p><p className="mt-1 text-[11px] text-ink-3">{entry.files ?? 0} settings files · {entry.mods ?? 0} enabled mods · {size(entry.size)}</p></div>
          <button className={button} disabled={busy || pending || entry.damaged || entry.profileId !== profile.id || entry.instance !== (profile.instance ?? 'shared')} onClick={() => run('restore', entry.id)} title="Restore requires the original profile/storage mode and exact mod JARs"><RotateCcw size={14} aria-hidden="true" />Restore</button>
        </li>)}
        {!inventory.backups.length ? <li className="px-6 py-10"><ShieldCheck size={24} className="mb-3 text-accent-text" aria-hidden="true" /><h3 className="text-[14px] font-medium text-ink">No recovery points yet</h3><p className="mt-2 text-[12px] leading-relaxed text-ink-3">Create one now, or the launcher will save one before your next settings/profile/mod change. No old snapshots are invented.</p></li> : null}
      </ul>
    </section>
  </div>;
}
