import { useState } from 'react';
import {
  Check,
  Cpu,
  Download,
  FolderOpen,
  HardDrive,
  Info,
  LogOut,
  Monitor,
  Moon,
  Palette,
  RefreshCw,
  Sliders,
  ShieldCheck,
  Sun,
  User
} from 'lucide-react';
import SubTabs from '../ui/SubTabs.jsx';
import ToggleSwitch from '../ui/ToggleSwitch.jsx';
import UpdatePanel, { type UpdateState, type UpdateProgress } from '../ui/UpdatePanel';

/* Settings: sub-tabs on top, two columns of cards below. Each row is an icon,
   a label with an optional hint, and a control on the right. */

type State = {
  ramMb: number;
  width?: number;
  height?: number;
  fullscreen?: boolean;
  javaPath: string;
  closeOnLaunch: boolean;
  autoUpdate: boolean;
  autoUpdateLauncher?: boolean;
  checkUpdatesBeforePlay?: boolean;
  accentTheme?: string;
  colorMode?: string;
  syncThemeInGame?: boolean;
  msClientId: string;
  updateUrl: string;
  activeProfile: string;
  profiles: { name: string }[];
};

type Props = {
  state: State;
  account: { name: string; uuid?: string } | null;
  info: { version: string; clientVersion: string; distDir: string; pendingLauncher?: string | null;
    pendingLauncherKind?: string | null; updateUrl?: string; updateConfigured?: boolean; launcherPackaged?: boolean;
    credentialStorage?: { persistent: boolean; message: string } };
  update: (patch: Partial<State>) => void;
  onSignIn: () => void;
  onSignOut: () => void;
  onCheckUpdate: () => void;
  onInstallUpdate?: () => void;
  onRestartUpdate?: () => void;
  updateStatus?: UpdateState;
  updateProgress?: UpdateProgress;
  updating?: boolean;
  onOpenDir: (target: string) => void;
  status: string;
  busy?: boolean;
  initialTab?: string;
};

const TABS = [
  { id: 'general', label: 'General' },
  { id: 'minecraft', label: 'Minecraft' },
  { id: 'storage', label: 'Storage' },
  { id: 'cloud', label: 'Cloud' },
  { id: 'account', label: 'Account' },
  { id: 'about', label: 'About' }
];

/* The two shells the accent themes have twins for in tailwind.css. */
const COLOR_MODES = [
  { id: 'light', label: 'Light', Icon: Sun },
  { id: 'dark', label: 'Dark', Icon: Moon }
];

const ACCENT_THEMES = [
  { id: 'silver', label: 'Silver Ice', swatch: '#d2dde8', glow: 'rgba(126,148,170,0.45)' },
  { id: 'cobalt', label: 'Cobalt Pulse', swatch: '#7db1ff', glow: 'rgba(59,130,246,0.45)' },
  { id: 'emerald', label: 'Emerald Mint', swatch: '#6ee7b7', glow: 'rgba(16,185,129,0.45)' },
  { id: 'amethyst', label: 'Amethyst', swatch: '#c4b5fd', glow: 'rgba(139,92,246,0.45)' },
  { id: 'crimson', label: 'Crimson', swatch: '#fda4af', glow: 'rgba(244,63,94,0.45)' },
  { id: 'amber', label: 'Solar Amber', swatch: '#fcd34d', glow: 'rgba(245,158,11,0.45)' }
];

function Row({
  Icon,
  label,
  hint,
  children
}: {
  Icon: typeof Cpu;
  label: string;
  hint?: string;
  children?: React.ReactNode;
}) {
  return (
    <div className="flex items-center gap-3 border-t border-line-soft px-4 py-3 first:border-t-0">
      <Icon size={18} strokeWidth={1.5} className="flex-none text-ink-3" />
      <div className="flex min-w-0 flex-1 flex-col">
        <span className="text-[13px] font-medium text-ink">{label}</span>
        {hint ? <small className="text-[11.5px] leading-snug text-ink-3">{hint}</small> : null}
      </div>
      {children}
    </div>
  );
}

function Card({ title, children }: { title: string; children: React.ReactNode }) {
  return (
    <section className="overflow-hidden rounded-card border border-line bg-surface">
      <header className="px-4 py-3">
        <h3 className="text-[12px] font-semibold uppercase tracking-[0.12em] text-ink-3">{title}</h3>
      </header>
      {children}
    </section>
  );
}

export default function SettingsView({ state, account, info, update, onSignIn, onSignOut, onCheckUpdate, onInstallUpdate = () => {}, onRestartUpdate = () => {},
  updateStatus, updateProgress, updating = false, onOpenDir, status, busy = false, initialTab = 'general' }: Props) {
  const [tab, setTab] = useState(initialTab);

  const field =
    'h-9 rounded-[10px] border border-line bg-canvas px-3 text-[12.5px] text-ink outline-none placeholder:text-placeholder focus:border-accent/60';

  return (
    <div className="flex h-full min-h-0 flex-col gap-4 pb-6 pr-6">
      <div className="flex-none">
        <SubTabs tabs={TABS} active={tab} onChange={setTab} />
      </div>

      {/* The window can be as narrow as 980 device pixels, which is ~784 CSS
          pixels at 125% Windows scaling: two columns of rows with a control on
          the right stop fitting long before that. One column until there is
          room for two. */}
      <div className="grid min-h-0 flex-1 auto-rows-max grid-cols-1 content-start gap-4 overflow-auto pr-1 min-[1000px]:grid-cols-2 min-[1000px]:gap-6">
        {tab === 'general' ? (
          <>
            <div className="flex flex-col gap-4">
              <Card title="Launcher">
                <Row Icon={Monitor} label="Close launcher when the game starts" hint="Hides the window while you play and restores it when Minecraft closes.">
                  <ToggleSwitch
                    checked={state.closeOnLaunch}
                    onChange={(value) => update({ closeOnLaunch: value })}
                    label="Close launcher when the game starts"
                  />
                </Row>
                <Row Icon={Sliders} label="Default profile" hint="Restores saved mod choices and in-game HUD settings.">
                  <select
                    aria-label="Default profile"
                    disabled={busy}
                    value={state.activeProfile}
                    onChange={(event) => update({ activeProfile: event.target.value })}
                    className={`${field} disabled:opacity-50`}
                  >
                    {state.profiles.map((profile) => (
                      <option key={profile.name} value={profile.name}>
                        {profile.name}
                      </option>
                    ))}
                  </select>
                </Row>
              </Card>

              <Card title="Appearance">
                <Row Icon={Sun} label="Color mode" hint="Light or dark shell. Each accent theme carries a darker twin so light surfaces stay readable.">
                  <div className="flex flex-none items-center gap-1 rounded-[10px] border border-line bg-canvas/60 p-1">
                    {COLOR_MODES.map(({ id, label, Icon: ModeIcon }) => {
                      const on = (state.colorMode || 'light') === id;
                      return (
                        <button
                          key={id}
                          type="button"
                          disabled={busy}
                          aria-pressed={on}
                          onClick={() => update({ colorMode: id })}
                          className={`inline-flex h-7 items-center gap-1.5 rounded-[7px] px-2.5 text-[12px] font-medium transition active:scale-[0.98] disabled:opacity-50 ${
                            on
                              ? 'bg-accent-soft text-ink ring-1 ring-inset ring-accent/45'
                              : 'text-ink-3 hover:text-ink'
                          }`}
                        >
                          <ModeIcon size={13} strokeWidth={1.9} />
                          {label}
                        </button>
                      );
                    })}
                  </div>
                </Row>
                <Row Icon={Palette} label="Accent theme" hint="Tints ambient lighting, active highlights and primary buttons across the launcher." />
                <div className="grid grid-cols-2 gap-2 px-4 pb-4 min-[520px]:grid-cols-3">
                  {ACCENT_THEMES.map((theme) => {
                    const active = (state.accentTheme || 'silver') === theme.id;
                    return (
                      <button
                        key={theme.id}
                        type="button"
                        disabled={busy}
                        aria-pressed={active}
                        onClick={() => update({ accentTheme: theme.id })}
                        className={`flex items-center gap-2.5 rounded-control border px-3 py-2.5 text-left text-[12px] font-medium transition active:scale-[0.98] disabled:opacity-50 ${
                          active
                            ? 'border-accent/50 bg-accent-soft text-ink'
                            : 'border-line bg-canvas/55 text-ink-2 hover:border-white/15 hover:bg-elevated hover:text-ink'
                        }`}
                      >
                        <span
                          aria-hidden="true"
                          className="grid h-4 w-4 flex-none place-items-center rounded-full"
                          style={{ backgroundColor: theme.swatch, boxShadow: active ? `0 0 12px ${theme.glow}` : undefined }}
                        >
                          {active ? <Check size={10} strokeWidth={3} className="text-[#09090b]" /> : null}
                        </span>
                        <span className="truncate">{theme.label}</span>
                      </button>
                    );
                  })}
                </div>
                <Row
                  Icon={Palette}
                  label="Sync accent theme with in-game MixUI"
                  hint="Applies your selected launcher accent color inside Minecraft when Mix Client starts."
                >
                  <ToggleSwitch
                    checked={state.syncThemeInGame !== false}
                    disabled={busy}
                    onChange={(value) => update({ syncThemeInGame: value })}
                    label="Sync accent theme with in-game MixUI"
                  />
                </Row>
              </Card>
            </div>

            <Card title="Updates">
              <Row Icon={RefreshCw} label="Automatically update client" hint="Downloads verified client updates when the launcher starts.">
                <ToggleSwitch
                  checked={state.autoUpdate}
                  disabled={busy}
                  onChange={(value) => update({ autoUpdate: value })}
                  label="Automatically update client"
                />
              </Row>
              <Row Icon={Download} label="Automatically update launcher" hint="Stages app updates or the full installer; applies after you close the launcher.">
                <ToggleSwitch checked={state.autoUpdateLauncher !== false} disabled={busy} onChange={value => update({ autoUpdateLauncher: value })} label="Automatically update launcher" />
              </Row>
              <Row Icon={ShieldCheck} label="Check again before Play" hint="Refreshes the release list and repairs managed client files before starting Minecraft.">
                <ToggleSwitch checked={state.checkUpdatesBeforePlay !== false} disabled={busy} onChange={value => update({ checkUpdatesBeforePlay: value })} label="Check again before Play" />
              </Row>
              <UpdatePanel status={updateStatus} progress={updateProgress} launcherVersion={info.version} clientVersion={info.clientVersion}
                pending={info.pendingLauncher} pendingKind={info.pendingLauncherKind} configured={info.updateConfigured ?? true} source={info.updateUrl}
                packaged={info.launcherPackaged} working={updating} busy={busy} onCheck={onCheckUpdate} onInstall={onInstallUpdate} onRestart={onRestartUpdate}
                onOpenLogs={() => onOpenDir('updates')} />
              <p role="status" className="break-words px-4 pb-4 text-[11.5px] leading-relaxed text-ink-2">{status}</p>
            </Card>
          </>
        ) : null}

        {tab === 'minecraft' ? (
          <>
            <Card title="Launcher defaults — profiles may override">
              <Row Icon={Cpu} label="Memory" hint={`${state.ramMb} MB allocated to the game`}>
                <input
                  aria-label="Default game memory"
                  type="range"
                  min={1024}
                  max={8192}
                  step={256}
                  value={state.ramMb}
                  onChange={(event) => update({ ramMb: Number(event.target.value) })}
                  className="h-1 w-40 cursor-pointer appearance-none rounded-full bg-hover accent-accent"
                />
              </Row>
              <Row Icon={HardDrive} label="Java executable" hint="Path or command used to start the game.">
                <input
                  aria-label="Default Java executable"
                  value={state.javaPath}
                  onChange={(event) => update({ javaPath: event.target.value })}
                  className={`${field} w-full max-w-[14rem]`}
                />
              </Row>
              <Row Icon={Monitor} label="Window size" hint="Used by profiles that inherit the launcher defaults.">
                <div className="flex min-w-0 flex-wrap gap-2"><input aria-label="Default window width" type="number" min={640} max={7680} value={state.width ?? 1600} onChange={event => update({ width: Number(event.target.value) })} className={`${field} w-24`} /><input aria-label="Default window height" type="number" min={480} max={4320} value={state.height ?? 900} onChange={event => update({ height: Number(event.target.value) })} className={`${field} w-24`} /></div>
              </Row>
              <Row Icon={Monitor} label="Fullscreen" hint="Profiles can override this setting independently."><ToggleSwitch checked={state.fullscreen ?? false} onChange={value => update({ fullscreen: value })} label="Default fullscreen" /></Row>
            </Card>

          </>
        ) : null}

        {tab === 'storage' ? (
          <>
            <Card title="Folders">
              <Row Icon={FolderOpen} label="Game folder" hint="Saves, configs and screenshots.">
                <button
                  type="button"
                  onClick={() => onOpenDir('game')}
                  className="h-9 rounded-[10px] bg-elevated px-3 text-[12.5px] font-medium text-ink hover:bg-hover"
                >
                  Open
                </button>
              </Row>
              <Row Icon={FolderOpen} label="Mods folder" hint="Where Forge loads mods from.">
                <button
                  type="button"
                  onClick={() => onOpenDir('mods')}
                  className="h-9 rounded-[10px] bg-elevated px-3 text-[12.5px] font-medium text-ink hover:bg-hover"
                >
                  Open
                </button>
              </Row>
              <Row Icon={FolderOpen} label="Logs" hint="Latest game and launcher logs.">
                <button
                  type="button"
                  onClick={() => onOpenDir('logs')}
                  className="h-9 rounded-[10px] bg-elevated px-3 text-[12.5px] font-medium text-ink hover:bg-hover"
                >
                  Open
                </button>
              </Row>
            </Card>
          </>
        ) : null}

        {tab === 'cloud' ? (
          <>
            <Card title="Cloud">
              <Row Icon={Download} label="Update manifest" hint="Where launcher and client builds come from.">
                <input
                  value={state.updateUrl}
                  onChange={(event) => update({ updateUrl: event.target.value })}
                  placeholder="https://…/update.json"
                  className={`${field} w-full max-w-[16rem]`}
                />
              </Row>
              <Row Icon={Info} label="Pending launcher" hint={info.pendingLauncher ?? 'Nothing staged'}>
                <button
                  type="button"
                  onClick={onCheckUpdate}
                  className="h-9 rounded-[10px] bg-elevated px-3 text-[12.5px] font-medium text-ink hover:bg-hover"
                >
                  Refresh
                </button>
              </Row>
            </Card>
          </>
        ) : null}

        {tab === 'account' ? (
          <>
            <Card title="Account">
              <Row Icon={ShieldCheck} label="Session storage"
                hint={info.credentialStorage?.message ?? 'Sign-ins are protected by the OS credential store.'} />
              <Row Icon={User} label={account ? account.name : 'Not signed in'} hint={account?.uuid ?? 'Offline session'}>
                {account ? (
                  <button
                    type="button"
                    onClick={onSignOut}
                    className="inline-flex h-9 items-center gap-2 rounded-[10px] bg-elevated px-3 text-[12.5px] font-medium text-ink hover:bg-hover"
                  >
                    <LogOut size={14} strokeWidth={1.8} />
                    Sign out
                  </button>
                ) : (
                  <button
                    type="button"
                    onClick={onSignIn}
                    className="h-9 rounded-[10px] bg-accent px-3.5 text-[12.5px] font-semibold text-[#0b0b0c] hover:bg-[#e2eaf2]"
                  >
                    Sign in
                  </button>
                )}
              </Row>
              <Row Icon={User} label="Microsoft client ID" hint="Pre-filled for everyone. Only change it if you use your own Azure app.">
                <input
                  value={state.msClientId}
                  onChange={(event) => update({ msClientId: event.target.value })}
                  placeholder="optional"
                  className={`${field} w-full max-w-[16rem]`}
                />
              </Row>
            </Card>
          </>
        ) : null}

        {tab === 'about' ? (
          <>
            <Card title="About">
              <Row Icon={Info} label="Launcher" hint={info.distDir}>
                <span className="text-[12.5px] font-medium text-ink-2">v{info.version}</span>
              </Row>
              <Row Icon={Info} label="Client build" hint="Minecraft 1.8.9 · Forge 11.15.1.2318">
                <span className="text-[12.5px] font-medium text-ink-2">{info.clientVersion}</span>
              </Row>
            </Card>
          </>
        ) : null}
      </div>
    </div>
  );
}
