import { ArrowRight, Check, ChevronRight, Clock3, Cpu, FolderOpen, Layers, LoaderCircle, Play, Settings2, ShieldCheck, Square, Terminal, TriangleAlert, User } from 'lucide-react';
import { formatBytes, type RuntimeState } from '../ui/LaunchCenterPanel';
import { VERSIONS } from '../data/versions';

type Profile = {
  id?: string;
  name: string;
  note?: string;
  mods?: string[];
  instance?: string;
};

type Props = {
  account: { name: string; uuid?: string; mode?: string } | null;
  profileName: string;
  profiles: Profile[];
  version?: string;
  ramMb: number;
  launching: boolean;
  busy: boolean;
  status: string;
  statusTone: string;
  info: { clientVersion?: string; version?: string; jarExists?: boolean };
  runtime: RuntimeState;
  onLaunch: () => void;
  onOpenAccounts: () => void;
  onVersion: (id: string) => void;
  onOpenVersions: () => void;
  onOpenCenter: () => void;
  onOpenSettings: () => void;
  onOpenGame: () => void;
  onCancel: () => void;
  onAction: (action: string) => void;
};

/* One in-game plate sits behind the whole view. The version strip below the
   hero uses each build's own screenshot, so the cards double as a preview of
   the world that build ships. */
const ARTWORK = './assets/hero/home.jpg';


function playtime(ms: number) {
  const minutes = Math.floor(ms / 60000);
  if (minutes < 1) return 'Less than a minute played';
  return minutes < 60 ? `${minutes} min played` : `${Math.floor(minutes / 60)}h ${minutes % 60}m played`;
}

export default function HomeView({
  account, profileName, profiles = [], version = '1.8.9', ramMb, launching, busy,
  status, statusTone, info, runtime, onLaunch, onOpenAccounts, onVersion,
  onOpenVersions, onOpenCenter, onOpenSettings, onOpenGame, onCancel, onAction
}: Props) {
  const selected = profiles.find(profile => profile.name === profileName);
  const job = runtime.job;
  const preparing = job?.status === 'preparing';
  const running = job?.status === 'running';
  const failed = job?.status === 'failed';
  const progress = job?.progress;
  const total = progress?.totalBytes || progress?.total || 0;
  const current = progress?.totalBytes ? progress.bytes ?? 0 : progress?.done ?? 0;
  const percent = total > 0 ? Math.min(100, Math.max(0, Math.round(current / total * 100))) : undefined;
  const showTask = preparing || running || failed;
  const clientVersion = info.clientVersion && info.clientVersion !== 'unknown' ? info.clientVersion : null;
  const launchLabel = !account ? 'Choose account' : running ? 'Minecraft is running' : launching || preparing ? 'Preparing…' : 'Play Mix Client';

  return (
    <div className="launcher-home">
      <div className="home-artwork" aria-hidden="true"><img src={ARTWORK} alt="" draggable={false} /></div>
      <div className="home-artwork-wash" aria-hidden="true" />

      <div className="home-content">
        <section aria-label="Current game profile" className="home-hero">
          <div className="home-hero-main">
            <div className="home-eyebrow"><span className="home-edition-dot" />Minecraft Java Edition <span className="home-edition-version">{version}</span></div>
            <h1 className="home-profile-title" title={profileName}>{profileName}</h1>
            <p className="home-profile-subtitle">Mix Client <span aria-hidden="true">/</span> Forge {version}</p>
            <p className="home-profile-description">{selected?.note || 'Your game. Your settings. Make this session yours.'}</p>

            <div className="home-launch-actions">
              <button type="button" onClick={account ? onLaunch : onOpenAccounts} disabled={account ? busy : false}
                className="home-play-button play-cta bg-accent text-on-accent">
                {!account ? <User size={19} aria-hidden="true" /> : launching || preparing ? <LoaderCircle size={19} className="motion-safe:animate-spin" aria-hidden="true" /> : <Play size={19} fill="currentColor" aria-hidden="true" />}
                {launchLabel}
                {!busy && account ? <ArrowRight size={17} className="home-play-arrow" aria-hidden="true" /> : null}
              </button>
              <button type="button" onClick={onOpenSettings} title="Settings" aria-label="Settings" className="home-square-button"><Settings2 size={20} aria-hidden="true" /></button>
              <button type="button" onClick={onOpenGame} title="Open game folder" aria-label="Open game folder" className="home-square-button"><FolderOpen size={20} aria-hidden="true" /></button>
            </div>

            <div className="home-session-details">
              <span><User size={13} aria-hidden="true" />{account ? account.name : 'Choose an account to play'}</span>
              <span><Cpu size={13} aria-hidden="true" />{Number.isInteger(ramMb / 1024) ? ramMb / 1024 : (ramMb / 1024).toFixed(1)} GB memory</span>
              {clientVersion ? <span><Layers size={13} aria-hidden="true" />Client {clientVersion}</span> : null}
            </div>

            {showTask ? (
              <section aria-label="Current launch status" className={`home-task ${failed ? 'home-task-failed' : ''}`}>
                <div className="home-task-heading">
                  <span className="home-task-icon">{failed ? <TriangleAlert size={17} aria-hidden="true" /> : preparing ? <LoaderCircle size={17} className="motion-safe:animate-spin" aria-hidden="true" /> : <Check size={17} aria-hidden="true" />}</span>
                  <p role="status" aria-live="polite">{job?.label}</p>
                  <button type="button" onClick={onOpenCenter} aria-label="Open Launch Center" title="Open Launch Center"><ChevronRight size={17} aria-hidden="true" /></button>
                </div>
                {preparing ? <>
                  <div role="progressbar" aria-label="Current task progress" aria-valuemin={0} aria-valuemax={100} aria-valuenow={percent} className="home-task-progress">
                    <div className={percent === undefined ? 'home-task-indeterminate' : ''} style={percent === undefined ? undefined : { width: `${percent}%` }} />
                  </div>
                  <div className="home-task-meta"><span>{progress?.totalBytes ? `${formatBytes(current)} / ${formatBytes(total)}` : total ? `${current} / ${total} files` : 'Getting everything ready'}</span>
                    <span>{progress?.rate ? `${formatBytes(progress.rate)}/s` : percent !== undefined ? `${percent}%` : ''}</span>
                    {job?.cancellable ? <button type="button" onClick={onCancel}><Square size={10} aria-hidden="true" />Cancel operation</button> : null}
                  </div>
                </> : null}
                {failed && job?.diagnosis ? <div className="home-task-diagnosis"><p>{job.diagnosis.title}</p><button type="button" disabled={busy} onClick={() => onAction(job.diagnosis!.action)}>Review issue <ArrowRight size={12} aria-hidden="true" /></button></div> : null}
              </section>
            ) : statusTone === 'error' ? <p role="alert" className="home-status-error"><TriangleAlert size={15} aria-hidden="true" />{status}</p> : !account ? <p className="home-sign-in-hint">Microsoft and offline accounts are supported.</p> : null}
          </div>
        </section>

        <section className="home-profiles" aria-label="Game versions">
          <div className="home-section-heading">
            <div>
              <span className="home-section-kicker">Pick the build you play on</span>
              <h2>Versions <span>{VERSIONS.length}</span></h2>
            </div>
            <button type="button" onClick={onOpenVersions}>All versions <ArrowRight size={14} aria-hidden="true" /></button>
          </div>
          <div className="home-profile-strip">
            {VERSIONS.map((entry) => {
              const active = entry.id === version;
              return <button key={entry.id} type="button" aria-label={`Select ${entry.label}`} aria-pressed={active}
                disabled={!entry.available}
                onClick={() => !active && entry.available && onVersion(entry.id)}
                className={`home-profile-card ${active ? 'is-selected' : ''} ${entry.available ? '' : 'is-locked'}`}>
                <img src={entry.shot} alt="" draggable={false} loading="lazy" />
                <span className="home-profile-card-wash" />
                <span className="home-profile-card-top">
                  <span><Layers size={12} aria-hidden="true" />{entry.available ? entry.id : 'Coming soon'}</span>
                  {active ? <span className="home-selected-badge"><Check size={11} aria-hidden="true" />Selected</span> : entry.badge ? <span className="home-new-badge">{entry.badge}</span> : null}
                </span>
                <span className="home-profile-card-content">
                  <strong title={entry.label}>{entry.label}</strong>
                  <span>{entry.tagline}</span>
                </span>
              </button>;
            })}
          </div>
        </section>

        <footer className="home-footer"><span><ShieldCheck size={13} aria-hidden="true" />{clientVersion ? `Mix Client ${clientVersion}` : 'Local client build'}<span className="home-footer-divider" />{runtime.history.sessions ? `${runtime.history.sessions} ${runtime.history.sessions === 1 ? 'session' : 'sessions'}` : 'Ready for your next session'}</span>
          <span className="home-footer-right">{runtime.history.playtimeMs ? <span><Clock3 size={13} aria-hidden="true" />{playtime(runtime.history.playtimeMs)}</span> : null}<button type="button" onClick={onOpenCenter}><Terminal size={13} aria-hidden="true" />Launch Center <ArrowRight size={12} aria-hidden="true" /></button></span>
        </footer>
      </div>
    </div>
  );
}
