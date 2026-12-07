import {
  Activity,
  ArrowRight,
  Clock3,
  Cpu,
  FolderOpen,
  Layers,
  LoaderCircle,
  Package,
  Play,
  Server,
  Settings2,
  Shirt,
  Sparkles,
  Terminal,
  User,
  Zap
} from 'lucide-react';
import Skin3D from '../ui/Skin3D.jsx';
import LaunchCenterPanel, { type RuntimeState } from '../ui/LaunchCenterPanel';

type Props = {
  account: { name: string; uuid?: string; mode?: string } | null;
  skin: string | null;
  localSkins?: { url?: string }[];
  slim?: boolean;
  profileName: string;
  profiles: { name: string; note?: string }[];
  version?: string;
  ramMb: number;
  loader: string;
  launching: boolean;
  busy: boolean;
  status: string;
  statusTone: string;
  info: {
    clientVersion?: string;
    version?: string;
    javaRuntime?: { version: string; arch: string } | null;
    jarExists?: boolean;
  };
  runtime: RuntimeState;
  onLaunch: () => void;
  onOpenAccounts: () => void;
  onOpenWardrobe: () => void;
  onSelectProfile: (name: string) => void;
  onOpenCenter: () => void;
  onOpenSettings: () => void;
  onVerify: () => void;
  onRepair: () => void;
  onCancel: () => void;
  onExport: () => void;
  onOpenLogs: () => void;
  onOpenGame: () => void;
  onAction: (action: string) => void;
  quickServer?: { id: string; name: string; address: string; profileId: string | null };
  onServers: () => void;
  onQuickConnect: (id: string) => void;
};

function duration(ms: number) {
  const minutes = Math.floor(ms / 60000);
  return minutes < 1 ? 'Less than a minute' : minutes < 60 ? `${minutes} min` : `${Math.floor(minutes / 60)}h ${minutes % 60}m`;
}

function playedAt(at: number) {
  const date = new Date(at);
  return date.toDateString() === new Date().toDateString()
    ? `Today, ${date.toLocaleTimeString('en-GB', { hour: '2-digit', minute: '2-digit' })}`
    : date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short' });
}

const secondary =
  'inline-flex min-h-9 items-center justify-center gap-2 rounded-control border border-line bg-elevated px-3 py-2 text-[12px] font-medium text-ink transition duration-150 hover:border-white/15 hover:bg-hover active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-40';

export default function HomeView({
  account,
  skin,
  localSkins = [],
  slim = false,
  profileName,
  profiles = [],
  version = '1.8.9',
  ramMb,
  loader,
  launching,
  busy,
  status,
  statusTone,
  info,
  runtime,
  onLaunch,
  onOpenAccounts,
  onOpenWardrobe,
  onSelectProfile,
  onOpenCenter,
  onOpenSettings,
  onVerify,
  onRepair,
  onCancel,
  onExport,
  onOpenLogs,
  onOpenGame,
  onAction,
  quickServer,
  onServers,
  onQuickConnect
}: Props) {
  const previewSkin = skin ?? localSkins[0]?.url ?? null;
  const history = runtime.history;
  const selected = profiles.find((profile) => profile.name === profileName);
  const checking = runtime.job?.status === 'preparing';
  const running = runtime.job?.status === 'running';
  const health = runtime.lastCheck;

  return (
    <div className="h-full overflow-auto pb-6 pr-6">
      <div className="grid min-w-0 grid-cols-1 items-start gap-5 min-[1150px]:grid-cols-[minmax(0,1.62fr)_minmax(330px,1fr)]">
        <div className="flex min-w-0 flex-col gap-5">
          <section
            aria-label="Current game profile"
            className="relative overflow-hidden rounded-card border border-line bg-surface"
          >
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-0"
              style={{
                background:
                  'radial-gradient(460px circle at 88% 20%, rgba(var(--glow-rgb), 0.24), transparent 64%), radial-gradient(360px circle at 14% 0%, rgba(var(--accent-rgb), 0.11), transparent 58%)'
              }}
            />
            <div
              aria-hidden="true"
              className="pointer-events-none absolute inset-x-0 top-0 h-px bg-gradient-to-r from-transparent via-white/25 to-transparent"
            />
            <div className="relative flex min-h-72 flex-col justify-between p-6 min-[1150px]:min-h-[336px]">
              <div className="flex items-start justify-between gap-4">
                <div className="min-w-0 flex-1">
                  <div className="inline-flex items-center gap-1.5 rounded-full border border-accent/25 bg-accent-soft px-2.5 py-1 text-[10px] font-semibold uppercase tracking-[0.18em] text-accent-text">
                    <Sparkles size={11} aria-hidden="true" />
                    Your next session
                  </div>
                  <h2 className="mt-3.5 font-display text-[29px] font-bold leading-tight tracking-tight text-ink">
                    {account ? `Ready, ${account.name}` : 'You are not signed in'}
                  </h2>
                  <p className="mt-2 max-w-md text-[12.5px] leading-relaxed text-ink-3">
                    {account
                      ? 'Your profile, your settings. Pick up where you left off.'
                      : 'Choose a saved Microsoft or offline account to start playing. Your worlds and settings stay on this device.'}
                  </p>
                  <div className="mt-5 flex flex-wrap gap-2 text-[11px] font-medium text-ink-2">
                    <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-canvas/55 px-2.5 py-1">
                      <Package size={12} className="text-accent-text" aria-hidden="true" />
                      Minecraft {version}
                    </span>
                    <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-canvas/55 px-2.5 py-1">
                      <Layers size={12} className="text-accent-text" aria-hidden="true" />
                      {loader === 'fabric' ? 'Fabric · Argentum/OpenGL' : 'Forge'}
                    </span>
                    <span className="inline-flex items-center gap-1.5 rounded-lg border border-line bg-canvas/55 px-2.5 py-1 tabular-nums">
                      <Cpu size={12} className="text-accent-text" aria-hidden="true" />
                      {ramMb} MB
                    </span>
                  </div>
                </div>

                <div className="relative hidden h-52 w-36 flex-none items-center justify-center min-[620px]:flex">
                  <div
                    aria-hidden="true"
                    className="pointer-events-none absolute bottom-2 h-8 w-28 rounded-full blur-md"
                    style={{ background: 'radial-gradient(closest-side, rgba(var(--glow-rgb), 0.35), transparent 78%)' }}
                  />
                  {previewSkin ? (
                    <Skin3D skin={previewSkin} slim={slim} width={136} height={212} zoom={0.78} />
                  ) : (
                    <button
                      type="button"
                      onClick={onOpenWardrobe}
                      title="Open Wardrobe"
                      className="grid h-28 w-28 place-items-center rounded-3xl border border-white/12 bg-white/[0.03] shadow-[inset_0_1px_0_rgba(255,255,255,0.08)] transition hover:border-accent/35 hover:bg-white/[0.05]"
                    >
                      <img src="./assets/mix-logo.svg" alt="" className="h-14 w-14 opacity-85" />
                    </button>
                  )}
                </div>
              </div>

              <div className="mt-5 flex flex-wrap items-end justify-between gap-4">
                <label className="flex min-w-0 flex-1 flex-col gap-1.5">
                  <span className="text-[10px] font-semibold uppercase tracking-[0.14em] text-ink-3">Active profile</span>
                  <select
                    aria-label="Active profile"
                    disabled={busy}
                    value={profileName}
                    onChange={(event) => onSelectProfile(event.target.value)}
                    className="h-11 w-full max-w-64 rounded-control border border-line bg-canvas/75 px-3 text-[13px] font-medium text-ink shadow-[inset_0_2px_6px_rgba(0,0,0,0.45)] transition hover:border-white/20 disabled:opacity-50"
                  >
                    {profiles.map((profile) => (
                      <option key={profile.name} value={profile.name}>
                        {profile.name}
                      </option>
                    ))}
                  </select>
                </label>

                <button
                  type="button"
                  onClick={account ? onLaunch : onOpenAccounts}
                  disabled={account ? busy : false}
                  className={`play-cta inline-flex h-11 min-w-44 items-center justify-center gap-2 rounded-control px-6 text-[13.5px] font-semibold transition duration-150 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-55 ${
                    running
                      ? 'bg-emerald-300 text-[#071510]'
                      : 'bg-accent text-[#09090b] hover:brightness-105'
                  }`}
                >
                  {account ? (
                    launching || checking ? (
                      <LoaderCircle size={15} className="animate-spin motion-reduce:animate-none" aria-hidden="true" />
                    ) : (
                      <Play size={15} fill="currentColor" aria-hidden="true" />
                    )
                  ) : (
                    <User size={15} aria-hidden="true" />
                  )}
                  {account ? (running ? 'Minecraft is running' : launching || checking ? 'Preparing…' : 'Play Mix Client') : 'Choose account'}
                </button>
              </div>
              <p className={`mt-3 text-[11.5px] leading-relaxed ${statusTone === 'error' ? 'text-rose-300' : 'text-ink-3'}`}>
                {status}
              </p>
            </div>

            <div className="relative grid grid-cols-3 divide-x divide-line-soft border-t border-line-soft bg-canvas/40 px-2 py-4">
              <div className="px-4">
                <p className="flex items-center gap-1.5 text-[10px] font-medium uppercase tracking-wider text-ink-3">
                  <Package size={11} className="text-accent-text" aria-hidden="true" />
                  Client build
                </p>
                <p className="mt-1.5 text-[14px] font-semibold tabular-nums text-ink">
                  {info.clientVersion && info.clientVersion !== 'unknown' ? info.clientVersion : 'Not built'}
                </p>
              </div>
              <div className="px-4">
                <p className="flex items-center gap-1.5 text-[10px] font-medium uppercase tracking-wider text-ink-3">
                  <Activity size={11} className="text-accent-text" aria-hidden="true" />
                  Sessions
                </p>
                <p className="mt-1.5 text-[14px] font-semibold tabular-nums text-ink">{history.sessions}</p>
              </div>
              <div className="px-4">
                <p className="flex items-center gap-1.5 text-[10px] font-medium uppercase tracking-wider text-ink-3">
                  <Clock3 size={11} className="text-accent-text" aria-hidden="true" />
                  Recorded time
                </p>
                <p className="mt-1.5 text-[14px] font-semibold text-ink">
                  {history.playtimeMs ? duration(history.playtimeMs) : 'Not played yet'}
                </p>
              </div>
            </div>
          </section>

          <section className="overflow-hidden rounded-card border border-line bg-surface">
            <header className="flex items-center justify-between gap-3 border-b border-line-soft px-5 py-4">
              <div className="flex items-center gap-2 text-[13px] font-semibold text-ink">
                <Clock3 size={15} className="text-accent-text" aria-hidden="true" />
                <h2>Recent sessions</h2>
              </div>
              <span className="text-[10.5px] text-ink-3">Saved on this device</span>
            </header>
            {history.recents.length ? (
              <ul className="divide-y divide-line-soft">
                {history.recents.slice(0, 5).map((entry) => {
                  const profile = profiles.find((p) => p.name.toLowerCase() === entry.profile.toLowerCase());
                  return (
                    <li key={entry.id} className="flex items-center gap-3 px-5 py-3.5 transition hover:bg-white/[0.02]">
                      <span className="grid h-9 w-9 flex-none place-items-center rounded-control border border-line bg-elevated text-accent-text">
                        <Layers size={16} aria-hidden="true" />
                      </span>
                      <div className="min-w-0 flex-1">
                        <p className="truncate text-[12.5px] font-medium text-ink">{entry.profile}</p>
                        <p className="mt-0.5 text-[11px] text-ink-3">
                          {playedAt(entry.startedAt)} · {entry.loader === 'fabric' ? 'Fabric · Argentum/OpenGL' : 'Forge'} ·{' '}
                          {entry.status === 'running'
                            ? 'Running'
                            : entry.status === 'failed'
                              ? `Exit ${entry.exitCode ?? 'error'}`
                              : entry.status === 'interrupted'
                                ? 'Session interrupted'
                                : duration(entry.durationMs)}
                        </p>
                      </div>
                      {entry.server ? (
                        <span className="hidden max-w-40 truncate rounded-md border border-line bg-canvas/50 px-2 py-0.5 font-mono text-[10.5px] text-accent-text min-[1150px]:inline" title={entry.server}>
                          {entry.server}
                        </span>
                      ) : null}
                      <button
                        type="button"
                        disabled={busy || !profile}
                        onClick={() => profile && onSelectProfile(profile.name)}
                        aria-label={`Select profile ${entry.profile}`}
                        className={`${secondary} flex-none px-2.5`}
                        title={profile ? 'Select this profile' : 'This profile no longer exists'}
                      >
                        <ArrowRight size={14} aria-hidden="true" />
                      </button>
                    </li>
                  );
                })}
              </ul>
            ) : (
              <div className="px-6 py-7">
                <p className="text-[13px] font-medium text-ink-2">Your first session starts here.</p>
                <p className="mt-1.5 text-[12px] leading-relaxed text-ink-3">
                  Play history appears only after Minecraft actually starts. Pressing Play or a failed download does not count as a session.
                </p>
              </div>
            )}
          </section>
        </div>

        <div className="flex min-w-0 flex-col gap-5">
          <LaunchCenterPanel
            compact
            runtime={runtime}
            busy={busy}
            onVerify={onVerify}
            onRepair={onRepair}
            onCancel={onCancel}
            onExport={onExport}
            onOpenLogs={onOpenLogs}
            onAction={onAction}
            onExpand={onOpenCenter}
          />
          <section aria-label="Home Quick Connect" className="relative overflow-hidden rounded-card border border-line bg-surface p-5">
            <div className="flex items-center gap-2 text-[13px] font-semibold text-ink">
              <Server size={15} className="text-accent-text" aria-hidden="true" />
              <h2>Quick Connect</h2>
            </div>
            <p className="mt-3 break-words text-[13.5px] font-medium text-ink">{quickServer?.name ?? 'Keep your next server close'}</p>
            <p className="mt-1 break-all font-mono text-[11px] leading-relaxed text-ink-3">
              {quickServer?.address ?? 'Star a favorite in Servers to connect from Home.'}
            </p>
            <div className="mt-4 flex flex-wrap gap-2">
              {quickServer ? (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => (account ? onQuickConnect(quickServer.id) : onOpenAccounts())}
                  className="inline-flex min-h-9 items-center justify-center gap-2 rounded-control bg-accent px-3.5 py-2 text-[12px] font-semibold text-[#09090b] transition hover:brightness-105 active:scale-[0.98] disabled:cursor-not-allowed disabled:opacity-40"
                >
                  <Zap size={13} aria-hidden="true" />
                  {account ? `Connect to ${quickServer.name}` : 'Choose account'}
                </button>
              ) : null}
              <button type="button" className={secondary} onClick={onServers}>
                {quickServer ? 'Manage servers' : 'Add a server'}
                <ArrowRight size={13} aria-hidden="true" />
              </button>
            </div>
          </section>
          <section aria-label="Installation details" className="rounded-card border border-line bg-surface p-5">
            <h2 className="text-[13px] font-semibold text-ink">On this device</h2>
            <dl className="mt-4 space-y-3 text-[12px]">
              <div className="flex justify-between gap-3">
                <dt className="flex items-center gap-2 text-ink-3">
                  <Cpu size={13} aria-hidden="true" />
                  Java runtime
                </dt>
                <dd className="text-right text-ink-2">
                  {info.javaRuntime ? `${info.javaRuntime.version} · ${info.javaRuntime.arch}` : 'Checked before launch'}
                </dd>
              </div>
              <div className="flex justify-between gap-3">
                <dt className="text-ink-3">Game files</dt>
                <dd className="text-right text-ink-2">
                  {health
                    ? health.remaining
                      ? `${health.remaining} need attention`
                      : health.unverified
                        ? 'Checked · legacy hashes unavailable'
                        : 'Verified'
                    : 'Not verified yet'}
                </dd>
              </div>
              <div className="flex justify-between gap-3">
                <dt className="text-ink-3">Launcher</dt>
                <dd className="tabular-nums text-ink-2">{info.version ?? 'Development'}</dd>
              </div>
            </dl>
            {selected?.note ? (
              <p className="mt-4 border-t border-line-soft pt-3 text-[11.5px] leading-relaxed text-ink-3">{selected.note}</p>
            ) : null}
            <div className="mt-4 grid grid-cols-2 gap-2">
              <button type="button" className={secondary} onClick={onOpenGame}>
                <FolderOpen size={13} aria-hidden="true" />
                Game folder
              </button>
              <button type="button" className={secondary} onClick={onOpenSettings}>
                <Settings2 size={13} aria-hidden="true" />
                Settings
              </button>
              <button type="button" className={secondary} onClick={onOpenCenter}>
                <Terminal size={13} aria-hidden="true" />
                Game logs
              </button>
              <button type="button" className={secondary} onClick={onOpenWardrobe}>
                <Shirt size={13} aria-hidden="true" />
                Wardrobe
              </button>
            </div>
          </section>
        </div>
      </div>
    </div>
  );
}
