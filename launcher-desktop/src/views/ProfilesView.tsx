import { useState } from 'react';
import { Copy, Download, FolderPlus, FolderOpen, Layers, Save, Upload } from 'lucide-react';

type Profile = { id: string; name: string; note?: string; instance?: string; mods?: string[]; runtime?: Record<string, any> };
type Props = { profiles: Profile[]; active: string; defaults: Record<string, any>; busy: boolean;
  error?: string; onSelect: (name: string) => Promise<any>; onAction: (action: string, payload: any) => Promise<any> };
const button = 'inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-elevated px-3 py-2 text-[12px] font-medium text-ink transition hover:bg-hover disabled:cursor-not-allowed disabled:opacity-40';
const field = 'h-10 w-full rounded-control border border-line bg-canvas px-3 text-[12.5px] text-ink disabled:opacity-50';
const FIELDS = [
  { key: 'ramMb', label: 'Memory (MB)', type: 'number', min: 1024, max: 32768 },
  { key: 'javaPath', label: 'Java executable', type: 'text' },
  { key: 'width', label: 'Window width', type: 'number', min: 640, max: 7680 },
  { key: 'height', label: 'Window height', type: 'number', min: 480, max: 4320 },
  { key: 'fullscreen', label: 'Fullscreen', type: 'boolean' },
  { key: 'loader', label: 'Loader', type: 'loader' }
];

export default function ProfilesView(props: Props) {
  const [message, setMessage] = useState('Runtime fields inherit launcher defaults unless explicitly overridden.');
  const [pending, setPending] = useState(false);
  const profile = props.profiles.find(profile => profile.name === props.active) ?? props.profiles[0];
  async function run(action: string, payload: any) {
    setPending(true);
    try {
      const result = await props.onAction(action, payload);
      if (result?.canceled) { setMessage('Operation cancelled.'); return false; }
      setMessage(result?.message ?? 'Profile saved. A pre-change recovery point is available in Backup & Restore.');
      return true;
    } catch (error: any) { setMessage(error?.message ?? String(error)); return false; }
    finally { setPending(false); }
  }
  const busy = props.busy || pending;
  return <div className="h-full overflow-auto pb-6 pr-6">
    <div className="grid items-start gap-5 min-[1080px]:grid-cols-[250px_minmax(0,1fr)]">
      <section className="min-w-0 overflow-hidden rounded-card border border-line bg-surface">
        <h2 className="flex items-center gap-2 border-b border-line-soft px-5 py-4 text-[14px] font-semibold text-ink"><Layers size={17} aria-hidden="true" />Your profiles</h2>
        <ul className="max-h-72 overflow-auto divide-y divide-line-soft">{props.profiles.map(entry => <li key={entry.id ?? entry.name} className="flex items-center"><button type="button" disabled={busy} aria-pressed={entry.name === props.active} onClick={async () => { try { await props.onSelect(entry.name); } catch (error: any) { setMessage(error.message); } }} className={`min-w-0 flex-1 px-5 py-3 text-left disabled:opacity-40 ${entry.name === props.active ? 'bg-accent-soft' : 'hover:bg-hover'}`}><span className="block break-words text-[13px] font-medium text-ink">{entry.name}</span><span className="mt-1 block text-[11px] text-ink-3">{entry.instance === 'isolated' ? 'Isolated instance' : 'Shared game folder'} · {entry.mods?.length ?? 'Current'} mods</span></button><button type="button" disabled={busy} aria-label={`Open mods folder for ${entry.name}`} title="Add missing JARs here before selecting an imported profile" onClick={() => run('openFolder', entry.id)} className="mr-2 grid h-9 w-9 flex-none place-items-center rounded-control text-ink-3 hover:bg-hover hover:text-ink disabled:opacity-40"><FolderOpen size={15} aria-hidden="true" /></button></li>)}</ul>
        <div className="border-t border-line-soft p-4"><p className="text-[11.5px] leading-relaxed text-ink-3">Shared profiles keep the existing worlds/mod folder. Isolated instances get a new folder; no account, world or config is moved automatically.</p></div>
      </section>
      <div className="flex min-w-0 flex-col gap-5">
        <ProfileEditor key={profile.id ?? profile.name} profile={profile} defaults={props.defaults} busy={busy} run={run} />
        <ProfileCreate busy={busy} run={run} profile={profile} />
        <p role="status" className={`rounded-control border border-line bg-surface px-4 py-3 text-[12px] leading-relaxed ${props.error ? 'text-red-300' : 'text-accent-text'}`}>{props.error ?? message}</p>
      </div>
    </div>
  </div>;
}

function ProfileEditor({ profile, defaults, busy, run }: any) {
  const [runtime, setRuntime] = useState({ ...profile.runtime });
  const [note, setNote] = useState(profile.note ?? '');
  const [name, setName] = useState(profile.name);
  const fallback = { ramMb: 2048, javaPath: 'java', width: 1600, height: 900, fullscreen: false, loader: 'forge', ...defaults };
  return <section className="rounded-card border border-line bg-surface p-5">
    <h2 className="text-[15px] font-semibold text-ink">{profile.name}</h2>
    <p className="mt-2 text-[11.5px] leading-relaxed text-ink-3">{profile.instance === 'isolated' ? 'Separate worlds, options, configs, HUD and mod JARs. Libraries/assets stay shared.' : 'Separate Mix HUD; Minecraft keybind/video options, worlds and mod files remain shared.'}</p>
    <form className="mt-5" onSubmit={async event => { event.preventDefault(); await run('change', { operation: 'edit', id: profile.id, runtime, note }); }}>
      <div className="grid gap-4 min-[900px]:grid-cols-2">{FIELDS.map(item => {
        const override = Object.hasOwn(runtime, item.key);
        const value = override ? runtime[item.key] : fallback[item.key];
        const id = `runtime-${item.key}`;
        return <div key={item.key} className="min-w-0 rounded-control border border-line bg-canvas/30 p-3">
          <div className="mb-2 flex flex-wrap items-center justify-between gap-2"><label htmlFor={id} className="text-[12px] font-medium text-ink">{item.label}</label><label className="flex cursor-pointer items-center gap-1.5 text-[10.5px] text-ink-3"><input type="checkbox" aria-label={`Override ${item.label}`} disabled={busy} checked={override} onChange={event => setRuntime((previous: any) => { const next = { ...previous }; if (event.target.checked) next[item.key] = fallback[item.key]; else delete next[item.key]; return next; })} className="accent-accent" />Override</label></div>
          {item.type === 'boolean' || item.type === 'loader' ? <select id={id} disabled={busy || !override} value={String(value)} onChange={event => setRuntime((previous: any) => ({ ...previous, [item.key]: item.type === 'boolean' ? event.target.value === 'true' : event.target.value }))} className={field}>{(item.type === 'boolean' ? [['false', 'Windowed'], ['true', 'Fullscreen']] : [['forge', 'Forge'], ['fabric', 'Fabric · Argentum/OpenGL']]).map(([value, text]) => <option key={value} value={value}>{text}</option>)}</select>
            : <input id={id} type={item.type} min={item.min} max={item.max} required disabled={busy || !override} value={value} onChange={event => setRuntime((previous: any) => ({ ...previous, [item.key]: item.type === 'number' ? Number(event.target.value) : event.target.value }))} className={field} />}
          <p className="mt-1.5 text-[10.5px] text-ink-3">{override ? 'Saved for this profile only' : 'Inherited from launcher defaults'}</p>
        </div>;
      })}</div>
      <label className="mt-4 block"><span className="mb-2 block text-[12px] text-ink-2">Profile summary</span><textarea rows={2} maxLength={512} value={note} onChange={event => setNote(event.target.value)} disabled={busy} className={`${field} h-auto py-2`} /></label>
      <button type="submit" disabled={busy} className={`${button} mt-3`}><Save size={14} aria-hidden="true" />Save profile settings</button>
    </form>
    <form onSubmit={async event => { event.preventDefault(); await run('change', { operation: 'rename', id: profile.id, name }); }} className="mt-5 flex flex-wrap items-end gap-2 border-t border-line-soft pt-4"><label className="min-w-0 flex-1"><span className="mb-2 block text-[12px] text-ink-2">Profile name</span><input aria-label="Rename profile" maxLength={64} required value={name} onChange={event => setName(event.target.value)} disabled={busy} className={field} /></label><button className={button} disabled={busy || name === profile.name}>Rename</button></form>
    <div className="mt-4 flex flex-wrap gap-2"><button className={button} disabled={busy} onClick={() => run('export', profile.id)}><Upload size={14} aria-hidden="true" />Export profile</button></div>
    <p className="mt-2 text-[11px] leading-relaxed text-ink-3">Export includes HUD/options and mod hashes, not JARs, worlds, accounts or the Java executable path.</p>
  </section>;
}

function ProfileCreate({ busy, run, profile }: any) {
  const [name, setName] = useState('');
  const [instance, setInstance] = useState('shared');
  return <section className="rounded-card border border-line bg-surface p-5"><h2 className="text-[14px] font-semibold text-ink">Create, duplicate or import</h2>
    <div className="mt-4 grid gap-3 min-[900px]:grid-cols-2"><label><span className="mb-2 block text-[12px] text-ink-2">New profile name</span><input aria-label="New profile name" maxLength={64} value={name} onChange={event => setName(event.target.value)} disabled={busy} className={field} placeholder="e.g. SkyBlock" /></label><label><span className="mb-2 block text-[12px] text-ink-2">Storage for the new profile</span><select aria-label="New profile storage" value={instance} onChange={event => setInstance(event.target.value)} disabled={busy} className={field}><option value="shared">Shared game folder</option><option value="isolated">New isolated instance</option></select></label></div>
    <div className="mt-4 flex flex-wrap gap-2"><button className={button} disabled={busy || !name.trim()} onClick={() => run('change', { operation: 'create', name, instance })}><FolderPlus size={14} aria-hidden="true" />Create empty</button><button className={button} disabled={busy || !name.trim()} onClick={() => run('change', { operation: 'duplicate', id: profile.id, name, instance })}><Copy size={14} aria-hidden="true" />Duplicate current</button><button className={button} disabled={busy} onClick={() => run('import', { name: name.trim() || undefined, instance })}><Download size={14} aria-hidden="true" />Import profile</button></div>
    <p className="mt-3 text-[11.5px] leading-relaxed text-ink-3">Duplicate copies HUD and, for a new isolated instance, options plus the selected local mod JARs. It never copies worlds or accounts. Import never downloads JARs or replaces shared video/keybind options. Use the folder button beside an imported profile to supply matching JARs before selecting it. Existing profiles are not moved.</p>
  </section>;
}
