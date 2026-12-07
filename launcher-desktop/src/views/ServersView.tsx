import { useRef, useState } from 'react';
import { ArrowUpRight, Check, Pencil, Plus, RefreshCw, Server, Star, Trash2, X, Zap } from 'lucide-react';

export type FavoriteServer = { id: string; name: string; address: string; profileId: string | null };
export type ServerList = { favorites: FavoriteServer[]; defaultId: string | null };
export type ServerStatus = {
  address: string;
  online?: boolean;
  checking?: boolean;
  pingMs?: number | null;
  motd?: string;
  version?: string;
  protocol?: number | null;
  players?: { online: number | null; max: number | null };
  favicon?: string | null;
  message?: string;
  checkedAt?: number;
};

type Props = {
  servers: ServerList;
  statuses: Record<string, ServerStatus>;
  profiles: { id: string; name: string }[];
  busy: boolean;
  account: boolean;
  notice?: string;
  onAccounts: () => void;
  onChange: (payload: any) => Promise<boolean>;
  onCheck: (entry: FavoriteServer) => Promise<void>;
  onRefresh: () => Promise<void>;
  onConnect: (payload: { id?: string; address?: string; profileId?: string }) => Promise<any>;
};

const button =
  'inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-elevated px-3 py-2 text-[12px] font-medium text-ink transition hover:border-white/15 hover:bg-hover active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-40';
const field =
  'h-10 w-full min-w-0 rounded-control border border-line bg-canvas/85 px-3 text-[12.5px] text-ink shadow-[inset_0_2px_6px_var(--field-inset)] transition focus:border-accent/60 disabled:opacity-50';
const primary = `${button} border-transparent bg-accent font-semibold text-[#09090b] hover:brightness-105`;
const empty = { id: '', name: '', address: '', profileId: '' };

function PingBars({ status }: { status?: ServerStatus }) {
  const online = Boolean(status?.online);
  const ping = status?.pingMs;
  const level = !online ? 0 : ping == null ? 2 : ping < 60 ? 4 : ping < 120 ? 3 : ping < 200 ? 2 : 1;
  const color = !online
    ? 'bg-white/15'
    : level >= 4
      ? 'bg-emerald-400'
      : level === 3
        ? 'bg-emerald-300'
        : level === 2
          ? 'bg-amber-300'
          : 'bg-rose-400';

  return (
    <span aria-hidden="true" className="inline-flex h-3.5 items-end gap-[2px]">
      {[4, 7, 10, 13].map((height, index) => (
        <span
          key={height}
          style={{ height }}
          className={`w-[3px] rounded-full transition-colors ${index < level ? color : 'bg-white/15'}`}
        />
      ))}
    </span>
  );
}

export default function ServersView(props: Props) {
  const [draft, setDraft] = useState(empty);
  const [direct, setDirect] = useState('');
  const [directProfile, setDirectProfile] = useState('');
  const [error, setError] = useState('');
  const [removeId, setRemoveId] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const addressInput = useRef<HTMLInputElement>(null);
  const errorRef = useRef<HTMLParagraphElement>(null);
  const form = useRef<HTMLElement>(null);

  function invalid(message: string) {
    setError(message);
    requestAnimationFrame(() => errorRef.current?.focus());
  }

  async function save(event: React.FormEvent) {
    event.preventDefault();
    setError('');
    try {
      if (await props.onChange({ operation: 'save', ...draft, id: draft.id || undefined })) setDraft(empty);
    } catch (err: any) {
      invalid(err.message ?? String(err));
    }
  }

  async function action(payload: any) {
    try {
      setError('');
      await props.onChange(payload);
      setRemoveId(null);
    } catch (err: any) {
      invalid(err.message ?? String(err));
    }
  }

  function edit(entry: FavoriteServer) {
    setError('');
    setDraft({ ...entry, profileId: entry.profileId ?? '' });
    form.current?.scrollIntoView({ block: 'nearest' });
    requestAnimationFrame(() => addressInput.current?.focus());
  }

  return (
    <div className="h-full overflow-auto pb-6 pr-6">
      <section className="rounded-card border border-line bg-surface p-5">
        <div className="flex flex-wrap items-start justify-between gap-4">
          <div>
            <p className="text-[10px] font-semibold uppercase tracking-[0.18em] text-accent-text">Multiplayer, one step away</p>
            <h2 className="mt-2 text-[20px] font-semibold text-ink">Your servers</h2>
            <p className="mt-2 max-w-xl text-[12px] leading-relaxed text-ink-3">
              Save favorites, check their live status and launch with the right profile. No accounts or worlds are copied.
            </p>
          </div>
          <button
            type="button"
            disabled={refreshing || !props.servers.favorites.length}
            className={button}
            onClick={async () => {
              setRefreshing(true);
              try {
                await props.onRefresh();
              } finally {
                setRefreshing(false);
              }
            }}
          >
            <RefreshCw size={14} className={refreshing ? 'animate-spin motion-reduce:animate-none' : ''} aria-hidden="true" />
            {refreshing ? 'Checking servers…' : 'Refresh status'}
          </button>
        </div>
        <form
          onSubmit={(event) => {
            event.preventDefault();
            props.account ? props.onConnect({ address: direct, profileId: directProfile }) : props.onAccounts();
          }}
          className="mt-5 grid items-end gap-3 border-t border-line-soft pt-5 min-[1000px]:grid-cols-[minmax(0,1fr)_190px_auto]"
        >
          <label className="min-w-0">
            <span className="mb-2 block text-[12px] text-ink-2">Direct server address</span>
            <input
              required
              maxLength={300}
              value={direct}
              onChange={(event) => setDirect(event.target.value)}
              placeholder="play.example.net or [IPv6]:25565"
              disabled={props.busy}
              className={field}
            />
          </label>
          <label className="min-w-0">
            <span className="mb-2 block text-[12px] text-ink-2">Direct connect profile</span>
            <select
              value={directProfile}
              onChange={(event) => setDirectProfile(event.target.value)}
              disabled={props.busy}
              className={field}
            >
              <option value="">Use active profile</option>
              {props.profiles.map((profile) => (
                <option value={profile.id} key={profile.id}>
                  {profile.name}
                </option>
              ))}
            </select>
          </label>
          <button type="submit" disabled={props.busy || !direct.trim()} className={`${primary} h-10`}>
            <Zap size={14} aria-hidden="true" />
            {props.account ? 'Direct connect' : 'Choose account'}
          </button>
        </form>
        <p className="mt-3 text-[11px] leading-relaxed text-ink-3">
          Status checks send only a Minecraft status request, never a login. Checks are cached for 15 seconds. A server being online does not guarantee access or mod compatibility.
        </p>
        {props.notice ? (
          <p role="status" className="mt-3 break-words text-[12px] text-accent-text">
            {props.notice}
          </p>
        ) : null}
      </section>

      <div className="mt-5 grid items-start gap-5 min-[1180px]:grid-cols-[minmax(0,1fr)_300px]">
        <section className="min-w-0 overflow-hidden rounded-card border border-line bg-surface">
          <header className="flex items-center gap-2 border-b border-line-soft px-5 py-4 text-[13px] font-semibold text-ink">
            <Star size={15} className="text-accent-text" aria-hidden="true" />
            <h2>Favorites</h2>
            <span className="ml-auto text-[11px] font-normal tabular-nums text-ink-3">
              {props.servers.favorites.length} / 100 saved
            </span>
          </header>
          {!props.servers.favorites.length ? (
            <div className="px-6 py-10">
              <span className="grid h-12 w-12 place-items-center rounded-2xl border border-line bg-elevated text-accent-text">
                <Server size={22} aria-hidden="true" />
              </span>
              <h3 className="mt-4 text-[14px] font-medium text-ink">No favorite servers yet</h3>
              <p className="mt-2 text-[12px] leading-relaxed text-ink-3">
                Add an address below, or connect once using Direct connect. The starred favorite becomes your Home Quick Connect target.
              </p>
            </div>
          ) : (
            <ul className="divide-y divide-line-soft">
              {props.servers.favorites.map((entry) => {
                const status = props.statuses[entry.id]?.address === entry.address ? props.statuses[entry.id] : undefined;
                const profile = props.profiles.find((p) => p.id === entry.profileId);
                const linkedMissing = Boolean(entry.profileId && !profile);
                const isDefault = props.servers.defaultId === entry.id;
                return (
                  <li key={entry.id} className="px-5 py-5 transition hover:bg-white/[0.02]">
                    <div className="flex items-start gap-3.5">
                      {status?.favicon ? (
                        <img
                          src={status.favicon}
                          alt=""
                          width={44}
                          height={44}
                          className="h-11 w-11 flex-none rounded-control border border-line bg-canvas object-cover [image-rendering:pixelated]"
                        />
                      ) : (
                        <span className="grid h-11 w-11 flex-none place-items-center rounded-control border border-line bg-elevated text-accent-text">
                          <Server size={18} aria-hidden="true" />
                        </span>
                      )}
                      <div className="min-w-0 flex-1">
                        <h3 className="break-words text-[14.5px] font-semibold text-ink">{entry.name}</h3>
                        <p className="mt-0.5 break-all font-mono text-[11px] text-ink-3">{entry.address}</p>
                      </div>
                      <button
                        type="button"
                        aria-label={`Use ${entry.name} for Quick Connect`}
                        aria-pressed={isDefault}
                        disabled={props.busy}
                        onClick={() => action({ operation: 'default', id: entry.id })}
                        className={`${button} flex-none px-2.5 ${isDefault ? 'border-accent/40 bg-accent-soft text-accent' : ''}`}
                      >
                        <Star size={15} fill={isDefault ? 'currentColor' : 'none'} aria-hidden="true" />
                      </button>
                    </div>

                    <div className="mt-3.5 flex flex-wrap items-center gap-x-4 gap-y-2 text-[11.5px]">
                      <span
                        className={`inline-flex items-center gap-2 font-medium ${
                          status?.online
                            ? status.pingMs != null && status.pingMs >= 180
                              ? 'text-rose-300'
                              : status.pingMs != null && status.pingMs >= 120
                                ? 'text-amber-300'
                                : 'text-emerald-300'
                            : 'text-ink-3'
                        }`}
                      >
                        <PingBars status={status} />
                        {status?.checking
                          ? 'Checking…'
                          : !status
                            ? 'Not checked'
                            : status.online
                              ? `Online · ${status.pingMs == null ? 'No pong' : status.pingMs + ' ms'}`
                              : 'Unavailable'}
                      </span>
                      {status?.online ? (
                        <span className="rounded-md border border-line bg-canvas/50 px-2 py-0.5 tabular-nums text-ink-2">
                          {status.players?.online ?? '?'} / {status.players?.max ?? '?'} players
                        </span>
                      ) : null}
                      <span className={linkedMissing ? 'text-rose-300' : 'text-ink-3'}>
                        {linkedMissing
                          ? 'Linked profile missing — edit this server'
                          : profile
                            ? `Profile: ${profile.name}`
                            : 'Uses active profile'}
                      </span>
                    </div>

                    {status?.online ? (
                      <>
                        <p className="mt-2.5 whitespace-pre-line break-words text-[12px] leading-relaxed text-ink-2">
                          {status.motd || 'No server description'}
                        </p>
                        <p className="mt-1.5 break-words text-[10.5px] text-ink-3">
                          {status.version || 'Version not reported'}
                          {status.protocol != null && status.protocol !== 47
                            ? ` · Reports protocol ${status.protocol}; native 1.8.9 is 47`
                            : ''}
                        </p>
                      </>
                    ) : status?.message ? (
                      <p className="mt-2 text-[11px] text-ink-3">{status.message}</p>
                    ) : null}
                    {status?.checkedAt ? (
                      <p className="mt-1.5 text-[10px] text-ink-3/80">
                        Checked at {new Date(status.checkedAt).toLocaleTimeString()} · refresh to check again
                      </p>
                    ) : null}

                    <div className="mt-4 flex flex-wrap gap-2">
                      <button
                        type="button"
                        className={primary}
                        disabled={props.busy || linkedMissing}
                        onClick={() => (props.account ? props.onConnect({ id: entry.id }) : props.onAccounts())}
                      >
                        <ArrowUpRight size={14} aria-hidden="true" />
                        {props.account ? `Connect to ${entry.name}` : 'Choose account'}
                      </button>
                      <button
                        type="button"
                        className={button}
                        disabled={status?.checking}
                        aria-label={`Check status of ${entry.name}`}
                        onClick={() => props.onCheck(entry)}
                      >
                        <RefreshCw size={13} className={status?.checking ? 'animate-spin motion-reduce:animate-none' : ''} aria-hidden="true" />
                        Check
                      </button>
                      <button
                        type="button"
                        className={button}
                        disabled={props.busy}
                        aria-label={`Edit ${entry.name}`}
                        onClick={() => edit(entry)}
                      >
                        <Pencil size={13} aria-hidden="true" />
                        Edit
                      </button>
                      <button
                        type="button"
                        className={`${button} px-2.5 hover:text-rose-300`}
                        disabled={props.busy}
                        aria-label={`Remove ${entry.name}`}
                        onClick={() => setRemoveId(entry.id)}
                      >
                        <Trash2 size={13} aria-hidden="true" />
                      </button>
                    </div>
                    {removeId === entry.id ? (
                      <div className="mt-3 flex flex-wrap items-center gap-2 rounded-control border border-line bg-canvas p-3">
                        <p className="mr-auto text-[12px] text-ink-2">Remove this favorite? Game files are untouched.</p>
                        <button
                          type="button"
                          className={button}
                          disabled={props.busy}
                          onClick={() => action({ operation: 'remove', id: entry.id })}
                        >
                          Remove favorite
                        </button>
                        <button type="button" className={button} onClick={() => setRemoveId(null)}>
                          Cancel
                        </button>
                      </div>
                    ) : null}
                  </li>
                );
              })}
            </ul>
          )}
        </section>

        <section ref={form} className="min-w-0 rounded-card border border-line bg-surface p-5">
          <h2 className="text-[14px] font-semibold text-ink">{draft.id ? 'Edit favorite' : 'Add a favorite'}</h2>
          <form onSubmit={save} className="mt-4 space-y-4">
            <label className="block">
              <span className="mb-2 block text-[12px] text-ink-2">Server name</span>
              <input
                required
                maxLength={64}
                disabled={props.busy}
                value={draft.name}
                onChange={(event) => setDraft({ ...draft, name: event.target.value })}
                className={field}
                placeholder="My survival server"
              />
            </label>
            <label className="block">
              <span className="mb-2 block text-[12px] text-ink-2">Server address</span>
              <input
                ref={addressInput}
                required
                maxLength={300}
                disabled={props.busy}
                value={draft.address}
                onChange={(event) => setDraft({ ...draft, address: event.target.value })}
                className={field}
                placeholder="play.example.net:25565"
              />
            </label>
            <label className="block">
              <span className="mb-2 block text-[12px] text-ink-2">Linked profile</span>
              <select
                disabled={props.busy}
                value={draft.profileId}
                onChange={(event) => setDraft({ ...draft, profileId: event.target.value })}
                className={field}
              >
                <option value="">Use active profile</option>
                {props.profiles.map((profile) => (
                  <option value={profile.id} key={profile.id}>
                    {profile.name}
                  </option>
                ))}
              </select>
            </label>
            <p className="text-[11px] leading-relaxed text-ink-3">
              Connecting switches to the linked profile through the normal backup/mod checks. Its Java, RAM, HUD and isolated game folder apply.
            </p>
            {error ? (
              <p
                role="alert"
                ref={errorRef}
                tabIndex={-1}
                className="break-words rounded-control border border-rose-400/30 bg-rose-400/5 p-3 text-[12px] text-rose-300"
              >
                {error}
              </p>
            ) : null}
            <div className="flex flex-wrap gap-2">
              <button type="submit" disabled={props.busy} className={button}>
                {draft.id ? <Check size={14} aria-hidden="true" /> : <Plus size={14} aria-hidden="true" />}
                {draft.id ? 'Save favorite' : 'Add favorite'}
              </button>
              {draft.id ? (
                <button
                  type="button"
                  disabled={props.busy}
                  onClick={() => {
                    setDraft(empty);
                    setError('');
                  }}
                  className={button}
                >
                  <X size={14} aria-hidden="true" />
                  Cancel edit
                </button>
              ) : null}
            </div>
          </form>
        </section>
      </div>
    </div>
  );
}
