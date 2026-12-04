import { lazy, Suspense, useEffect, useRef, useState } from 'react';
import TopBar from './ui/TopBar.tsx';
import Sidebar from './ui/Sidebar.tsx';
import HomeView from './views/HomeView.tsx';
import ModsView from './views/ModsView.tsx';
import AccountsView from './views/AccountsView.tsx';
import VersionsView from './views/VersionsView.tsx';
import SettingsView from './views/SettingsView.tsx';
import LaunchCenterView from './views/LaunchCenterView.tsx';
import BackupsView from './views/BackupsView.tsx';
import ProfilesView from './views/ProfilesView.tsx';
import ServersView from './views/ServersView.tsx';
import UpdateDialog from './ui/UpdateDialog.tsx';
import Toast from './ui/Toast.tsx';

const WardrobeView = lazy(() => import('./views/WardrobeView.tsx'));

/* App shell: top bar + floating sidebar + the current view. All launcher state
   and IPC lives here; the views only receive props. */

const api = window.mixclient;

const FALLBACK_STATE = {
  ramMb: 2048,
  javaPath: 'java',
  closeOnLaunch: false,
  /* one loader per launch, picked in Versions; OptiFine ships inside the build */
  loader: 'forge',
  activeProfile: 'Default',
  username: 'Player',
  msClientId: '9b19dce6-ef75-4294-8640-00ad95dd7e35',
  updateUrl: '',
  autoUpdate: true,
  autoUpdateLauncher: true,
  checkUpdatesBeforePlay: true,
  accentTheme: 'silver',
  syncThemeInGame: true,
  /* a fresh install carries exactly one profile; the player's settings are
     saved into it as they change them */
  profiles: [{ name: 'Default', note: 'Balanced settings, every visual module available.' }]
};

const TITLES = {
  home: 'Home',
  mods: 'Modpack Builder',
  wardrobe: 'Wardrobe',
  versions: 'Versions',
  account: 'Accounts',
  settings: 'Settings',
  'launch-center': 'Launch Center',
  backups: 'Backup & Restore',
  profiles: 'Profiles',
  servers: 'Servers'
};

const EMPTY_RUNTIME = { revision: -1, job: null, history: { sessions: 0, playtimeMs: 0, lastPlayedAt: null, recents: [] }, lastCheck: null };

export default function App() {
  const [page, setPage] = useState('home');
  const [state, setState] = useState(null);
  const [account, setAccount] = useState(null);
  const [accounts, setAccounts] = useState([]);
  const [skinCache, setSkinCache] = useState({});
  const [selectedAccountId, setSelectedAccountId] = useState(null);
  const [info, setInfo] = useState({ distDir: '', version: '1.0.0', clientVersion: 'unknown', pendingLauncher: null });
  const [mods, setMods] = useState({ dir: '', mods: [] });
  const [status, setStatus] = useState({ tone: 'idle', text: 'Ready when you are' });
  const [launching, setLaunching] = useState(false);
  const launchPending = useRef(false);
  const preferenceRevision = useRef(0);
  const preferenceQueue = useRef(Promise.resolve());
  const profilePending = useRef(false);
  const confirmedState = useRef(FALLBACK_STATE);
  const storageNotice = useRef(null);
  const [modBusy, setModBusy] = useState(false);
  const [skin, setSkin] = useState(null);
  const [accountSlim, setAccountSlim] = useState(false);
  const [slimOverride, setSlimOverride] = useState(null);
  const [localSkins, setLocalSkins] = useState([]);
  const [selectedSkin, setSelectedSkin] = useState('account');
  const [runtime, setRuntime] = useState(EMPTY_RUNTIME);
  const runtimeRef = useRef(EMPTY_RUNTIME);
  const [fileOperation, setFileOperation] = useState(false);
  const fileOperationPending = useRef(false);
  const [settingsSection, setSettingsSection] = useState('general');
  const [servers, setServers] = useState({ favorites: [], defaultId: null });
  const [serverStatuses, setServerStatuses] = useState({});
  const [serverBusy, setServerBusy] = useState(false);
  const serverPending = useRef(false);
  const [updateState, setUpdateState] = useState({ phase: 'idle' });
  const [updateProgress, setUpdateProgress] = useState(null);
  const [updating, setUpdating] = useState(false);
  const updatePending = useRef(false);
  const [updateOpen, setUpdateOpen] = useState(false);
  const [toastOpen, setToastOpen] = useState(false);
  const updateEventSeen = useRef(false);
  const updateRevision = useRef(-1);
  const firstStatus = useRef(true);

  function revealUpdate(event) {
    if (['downloading', 'launcher-downloading', 'launcher-ready', 'launcher-countdown', 'launcher-restarting',
      'launcher-retry', 'launcher-manual', 'restart-deferred'].includes(event?.phase)) setUpdateOpen(true);
    else if (event?.phase === 'error' && event.automatic) setUpdateOpen(true);
    else if (['idle', 'current', 'cached'].includes(event?.phase)) setUpdateOpen(false);
  }

  function receiveUpdateSnapshot(snapshot) {
    if (!snapshot || Number(snapshot.revision ?? 0) < updateRevision.current) return;
    updateRevision.current = Number(snapshot.revision ?? 0);
    updateEventSeen.current = true;
    setUpdateState(snapshot.status ?? { phase: 'idle' });
    setUpdateProgress(snapshot.progress ?? null);
    setInfo(previous => ({ ...previous, pendingLauncher: snapshot.pendingLauncher ?? null, pendingLauncherKind: snapshot.pendingLauncherKind }));
    revealUpdate(snapshot.status);
  }

  function receiveRuntime(payload) {
    if (!payload || Number(payload.revision ?? 0) < Number(runtimeRef.current.revision ?? -1)) return;
    const previous = runtimeRef.current;
    const sameJob = payload.job?.id && payload.job.id === previous.job?.id;
    const merged = sameJob ? [...new Map([...(previous.job?.logs ?? []), ...(payload.job.logs ?? [])]
      .map(line => [line.id, line])).values()].sort((a, b) => a.id - b.id).slice(-500) : payload.job?.logs ?? [];
    const next = { ...EMPTY_RUNTIME, ...payload, job: payload.job ? { ...payload.job, logs: merged } : null };
    runtimeRef.current = next;
    setRuntime(next);
    if (next.job) {
      const active = ['preparing', 'running'].includes(next.job.status);
      setLaunching(next.job.kind === 'launch' && active);
      setStatus({ tone: next.job.status === 'failed' ? 'error' : active ? 'busy' : 'ok', text: next.job.label });
    }
  }

  useEffect(() => {
    if (!api) {
      setState(FALLBACK_STATE);
      return undefined;
    }
    api.state().then((payload) => {
      const loaded = { ...FALLBACK_STATE, ...payload.state };
      confirmedState.current = loaded;
      setState(loaded);
      setAccount(payload.account);
      setInfo(previous => ({ ...payload, pendingLauncher: updateEventSeen.current ? previous.pendingLauncher : payload.pendingLauncher ?? null,
        pendingLauncherKind: updateEventSeen.current ? previous.pendingLauncherKind : payload.pendingLauncherKind }));
      if (!updateEventSeen.current) {
      const restoredUpdate = payload.updateAttempt && !['confirmed', 'installed'].includes(payload.updateAttempt.phase)
        ? { phase: 'launcher-retry', version: payload.updateAttempt.version,
          message: payload.updateAttempt.message || 'The previous installer attempt did not confirm a new launcher. You can retry explicitly.' }
        : payload.updateStatus ?? { phase: 'idle' };
      setUpdateState(restoredUpdate);
      setUpdateProgress(payload.updateProgress ?? null);
      revealUpdate(restoredUpdate);
      }
      setMods(payload.mods ?? { dir: '', mods: [] });
      receiveRuntime(payload.runtime);
      storageNotice.current = payload.credentialStorage?.persistent === false ? payload.credentialStorage.message : null;
    }).catch((error) => {
      setState({ ...FALLBACK_STATE });
      setStatus({ tone: 'error', text: `Could not load launcher state: ${String(error?.message ?? error)}` });
    });

    const offs = [
      api.runtime?.onState(receiveRuntime),
      api.runtime?.onLogs((event) => {
        const previous = runtimeRef.current;
        if (previous.job?.id !== event.jobId) return;
        const logs = [...new Map([...previous.job.logs, ...event.lines].map(line => [line.id, line]))
          .values()].sort((a, b) => a.id - b.id).slice(-500);
        const next = { ...previous, job: { ...previous.job, logs } };
        runtimeRef.current = next;
        setRuntime(next);
      }),
      api.onExit((code) => {
        setLaunching(false);
        setStatus({ tone: code === 0 ? 'ok' : 'error', text: code === 0 ? 'Game closed' : `Game exited with ${code}` });
      }),
      api.onAuthCode(() => setStatus({ tone: 'busy', text: 'Waiting for Microsoft approval…' })),
      api.onAuthDone((payload) => {
        setAccount(payload);
        setStatus({ tone: 'ok', text: payload
          ? `Signed in as ${payload.name}${storageNotice.current ? ` · ${storageNotice.current}` : ''}` : 'Signed out' });
        /* the main process already wrote the account to accounts.json; re-read it
   so the new entry shows up without a restart */
        refreshAccounts();
      }),
      api.onAuthError((message) => setStatus({ tone: 'error', text: String(message) })),
      api.onStorageStatus?.((payload) => {
        storageNotice.current = payload.persistent ? null : payload.message;
        setInfo(previous => ({ ...previous, credentialStorage: payload }));
        if (!payload.persistent) setStatus({ tone: 'error', text: payload.message });
      }),
      api.onUpdateStatus((event) => {
        if (event.revision !== undefined && event.revision < updateRevision.current) return;
        updateEventSeen.current = true;
        updateRevision.current = event.revision ?? updateRevision.current + 1;
        setUpdateState(event);
        revealUpdate(event);
        if (['checking', 'downloading', 'launcher-downloading'].includes(event.phase)) setUpdateProgress(null);
        if (event.phase === 'checking') {
          setStatus({ tone: 'busy', text: 'Checking for updates…' });
        } else if (event.phase === 'downloading') {
          setStatus({ tone: 'busy', text: `Downloading client ${event.version}…` });
        } else if (event.phase === 'done' || event.phase === 'ready') {
          setStatus({ tone: 'ok', text: `Client ${event.version} downloaded` });
          setInfo(previous => ({ ...previous, clientVersion: event.version }));
        } else if (event.phase === 'current') {
          setStatus({ tone: 'ok', text: 'Mix Client is up to date' });
          setInfo(previous => ({ ...previous, pendingLauncher: null, pendingLauncherKind: null }));
        } else if (event.phase === 'offline') {
          setStatus({ tone: 'idle', text: 'Offline — using the installed build' });
        } else if (event.phase === 'deferred') {
          setStatus({ tone: 'idle', text: 'Update queued until Minecraft closes' });
        } else if (event.phase === 'launcher-downloading') {
          setStatus({ tone: 'busy', text: `Downloading launcher ${event.version}…` });
        } else if (event.phase === 'launcher-ready' || event.phase === 'launcher-retry') {
          setInfo(previous => ({ ...previous, pendingLauncher: event.version, pendingLauncherKind: event.kind }));
          setStatus({ tone: event.phase === 'launcher-retry' ? 'error' : 'ok', text: event.phase === 'launcher-retry'
            ? `Launcher ${event.version} needs an explicit retry in Settings`
            : event.message || `Launcher ${event.version} is verified and preparing to restart` });
        } else if (event.phase === 'cached') {
          setStatus({ tone: 'idle', text: 'Offline — using the last verified release list' });
        } else if (event.phase === 'launcher-manual') {
          setStatus({ tone: 'idle', text: event.message });
        } else if (event.phase === 'launcher-countdown') {
          setStatus({ tone: 'busy', text: 'Download verified — restarting the launcher automatically…' });
        } else if (event.phase === 'restart-deferred') {
          setStatus({ tone: 'idle', text: event.message });
        } else if (event.phase === 'launcher-restarting' || event.phase === 'launcher-installing') {
          setStatus({ tone: 'busy', text: 'Installing the verified launcher update…' });
        } else if (event.phase === 'error') {
          setStatus({ tone: 'error', text: `Update failed: ${event.message}` });
        }
      }),
      api.onUpdateProgress?.(progress => {
        if (progress.revision !== undefined && progress.revision < updateRevision.current) return;
        updateRevision.current = progress.revision ?? updateRevision.current;
        setUpdateProgress(progress);
      }),
      api.onNavigate?.((target) => {
        if (typeof target === 'string' && TITLES[target]) setPage(target);
      })
    ];
    api.updatesReady?.().then(receiveUpdateSnapshot).catch(error => {
      setUpdateState({ phase: 'error', message: String(error?.message ?? error) });
    });
    return () => offs.forEach((off) => off?.());
  }, []);

  useEffect(() => {
    if (!api) {
      return undefined;
    }
    refreshAccounts();
    api.servers?.list().then(setServers).catch(error => setStatus({ tone: 'error', text: String(error?.message ?? error) }));
    return undefined;
  }, [api]);

  useEffect(() => {
    if (!api) {
      return undefined;
    }
    let cancelled = false;
    if (account?.name) api
      .accountSkin(account.name)
      .then((result) => {
        if (cancelled) {
          return;
        }
        setSkin(result?.url ?? null);
        setAccountSlim(Boolean(result?.slim));
      })
      .catch(() => {});
    else {
      setSkin(null);
      setAccountSlim(false);
    }
    api
      .localSkins()
      .then((list) => {
        if (!cancelled) {
          setLocalSkins(list ?? []);
        }
      })
      .catch(() => {});
    return () => {
      cancelled = true;
    };
  }, [account?.name]);

  /* one skin lookup per account, cached by name */
  useEffect(() => {
    if (!api || accounts.length === 0) {
      return;
    }
    let cancelled = false;
    accounts.forEach((entry) => {
      if (Object.prototype.hasOwnProperty.call(skinCache, entry.name)) {
        return;
      }
      api
        .accountSkin(entry.name)
        .then((result) => {
          if (!cancelled) {
            setSkinCache((previous) => ({
              ...previous,
              [entry.name]: { url: result?.url ?? null, slim: Boolean(result?.slim) }
            }));
          }
        })
        .catch(() => {
          if (!cancelled) {
            setSkinCache((previous) => ({ ...previous, [entry.name]: { url: null, slim: false } }));
          }
        });
    });
    return () => {
      cancelled = true;
    };
  }, [accounts, api]);

  useEffect(() => {
    if (firstStatus.current) {
      firstStatus.current = false;
      return undefined;
    }
    if (!status?.text || status.text === 'Ready when you are') return undefined;
    setToastOpen(true);
    if (status.tone === 'busy') return undefined;
    const timer = setTimeout(() => setToastOpen(false), status.tone === 'error' ? 5000 : 3200);
    return () => clearTimeout(timer);
  }, [status]);

  /* Offline names have no Mojang profile, so accountSkin yields nothing. Fall
     back to the first local skin so every account still previews. */
  const fallbackSkin = localSkins[0] ?? null;
  const skinForName = (name) => {
    if (!name) return null;
    return skinCache[name]?.url ?? fallbackSkin?.url ?? null;
  };
  /* Which model to render: the one Mojang reports for the account skin, or the
     variant detected from the local skin file. */
  const slimForName = (name) => {
    if (!name) return false;
    const cached = skinCache[name];
    if (cached && cached.url) return Boolean(cached.slim);
    return fallbackSkin?.variant === 'slim';
  };

  if (!state) {
    return <div className="grid h-full place-items-center text-[13px] text-ink-3">Loading Mix Client…</div>;
  }

  /* imported skins carry the model detected from their texture; the account skin
     uses the one Mojang reports. Picking Classic/Slim by hand wins. */
  const selectedLocal = localSkins.find((entry) => entry.id === selectedSkin);
  const slim = slimOverride ?? (selectedLocal ? selectedLocal.variant === 'slim' : accountSlim);
   const busy = launching || fileOperation || serverBusy || ['preparing', 'running'].includes(runtime.job?.status)
     || ['launcher-countdown', 'launcher-restarting', 'launcher-installing'].includes(updateState.phase);

  const update = async (patch) => {
    const revision = ++preferenceRevision.current;
    setState((prev) => ({ ...prev, ...patch }));
    const operation = preferenceQueue.current.catch(() => {}).then(() =>
      api ? api.save(patch) : { ...confirmedState.current, ...patch });
    preferenceQueue.current = operation;
    try {
      const saved = await operation;
      confirmedState.current = saved;
      if (revision !== preferenceRevision.current) return;
      setState(saved);
      if (patch.activeProfile || patch.javaPath !== undefined || patch.profiles) setInfo(previous => ({ ...previous, javaRuntime: null }));
      if ((patch.activeProfile || patch.loader !== undefined) && api) {
        await refreshMods();
        if (patch.activeProfile) {
          setStatus({ tone: 'ok', text: `Selected profile ${saved.activeProfile}` });
        }
      }
    } catch (error) {
      if (revision === preferenceRevision.current) {
        setState(confirmedState.current);
        setStatus({ tone: 'error', text: `Could not save settings: ${String(error?.message ?? error)}` });
      }
    }
  };

  const saveProfile = async (name, note) => {
    if (!api || busy || modBusy || profilePending.current) return;
    profilePending.current = true;
    const revision = ++preferenceRevision.current;
    setModBusy(true);
    const operation = preferenceQueue.current.catch(() => {}).then(() => api.saveProfile({ name, note }));
    preferenceQueue.current = operation.then(result => result.state, () => undefined);
    try {
      const result = await operation;
      confirmedState.current = result.state;
      if (revision === preferenceRevision.current) setState(result.state);
      setMods(result.mods);
      setStatus({ tone: 'ok', text: `Profile ${result.state.activeProfile} saved` });
    } catch (error) {
      setStatus({ tone: 'error', text: `Could not save profile: ${String(error?.message ?? error)}` });
    } finally {
      profilePending.current = false;
      setModBusy(false);
    }
  };

  const launch = async (request = {}) => {
    if (!api || launchPending.current || launching || fileOperationPending.current || profilePending.current || modBusy || serverPending.current) {
      return;
    }
    launchPending.current = true;
    setLaunching(true);
    setStatus({ tone: 'busy', text: 'Preparing Minecraft…' });
    try {
      await preferenceQueue.current.catch(() => {});
      const configured = confirmedState.current;
      const result = request.serverConnection ? await api.servers.connect(request.serverConnection) : await api.launch({
        profile: request.profile ?? configured.activeProfile,
        ...(request.server ? { server: request.server } : {})
      });
      if (request.serverConnection) {
        const payload = await api.state();
        confirmedState.current = payload.state;
        setState(payload.state);
        setMods(payload.mods ?? { dir: '', mods: [] });
        setInfo(previous => ({ ...previous, ...payload }));
        receiveRuntime(payload.runtime);
      }
      if (!result?.ok) {
        setLaunching(false);
        setStatus({ tone: 'error', text: result?.message ?? 'Could not start the game' });
        if (result?.compatibility) {
          setMods(previous => ({ ...previous, compatibility: result.compatibility }));
          setPage('mods');
        }
      } else {
        setStatus({ tone: 'ok', text: 'Minecraft is starting' });
        if (api.state) api.state().then(payload => {
          setInfo(previous => ({ ...previous, ...payload }));
          receiveRuntime(payload.runtime);
        }).catch(() => {});
      }
    } catch (error) {
      setLaunching(false);
      setStatus({ tone: 'error', text: String(error?.message ?? error) });
    } finally {
      launchPending.current = false;
    }
  };

  async function serverAction(payload) {
    if (!api?.servers || busy || serverPending.current) return false;
    serverPending.current = true;
    setServerBusy(true);
    try {
      await preferenceQueue.current.catch(() => {});
      setServers(await api.servers.change(payload));
      setStatus({ tone: 'ok', text: payload.operation === 'remove' ? 'Favorite removed.' : payload.operation === 'default' ? 'Home Quick Connect target updated.' : 'Favorite saved.' });
      return true;
    } catch (error) {
      setStatus({ tone: 'error', text: String(error?.message ?? error) });
      throw error;
    } finally { serverPending.current = false; setServerBusy(false); }
  }

  async function checkServer(entry) {
    if (!api?.servers) return;
    setServerStatuses(previous => ({ ...previous, [entry.id]: { address: entry.address, checking: true } }));
    try {
      const result = await api.servers.status({ id: entry.id });
      setServerStatuses(previous => ({ ...previous, [entry.id]: result }));
    } catch (error) {
      setServerStatuses(previous => ({ ...previous, [entry.id]: { address: entry.address, online: false, message: String(error?.message ?? error) } }));
    }
  }

  async function refreshServers() {
    const pending = [...servers.favorites];
    await Promise.all(Array.from({ length: Math.min(4, pending.length) }, async () => {
      while (pending.length) await checkServer(pending.shift());
    }));
  }

  const signIn = async () => {
    if (!api) {
      return;
    }
    setStatus({ tone: 'busy', text: 'Opening Microsoft sign-in…' });
    const result = await api.beginLogin();
    if (!result?.ok) {
      setStatus({ tone: 'error', text: result?.message ?? 'Sign-in failed' });
    }
  };

  async function refreshAccounts() {
    const payload = await api?.accounts?.list();
    if (payload) {
      setAccounts(payload.accounts ?? []);
      setSelectedAccountId(payload.selectedId ?? null);
    }
  };

  async function addOfflineAccount(username) {
    const result = await api?.accounts?.addOffline(username);
    if (result?.ok) {
      await refreshAccounts();
      setAccount({ name: username.trim(), mode: 'offline' });
      setStatus({ tone: 'ok', text: `Selected ${username.trim()}` });
    }
    return result ?? { ok: false, message: 'Launcher bridge unavailable' };
  };

  async function selectAccount(id) {
    const result = await api?.accounts?.select(id);
    if (result?.ok === false) {
      setStatus({ tone: 'error', text: result.message ?? 'Could not select account' });
      return;
    }
    if (result?.ok) {
      await refreshAccounts();
      const picked = result.accounts?.find((entry) => entry.id === id);
      if (picked) {
        setAccount({ name: picked.name, uuid: picked.uuid, mode: picked.type });
      }
    }
  };

  async function removeAccount(id) {
    const result = await api?.accounts?.remove(id);
    if (result?.ok) {
      await refreshAccounts();
    }
  };

  const signOut = async () => {
    await api?.signOut();
    setAccount(null);
    setStatus({ tone: 'idle', text: 'Signed out' });
  };

  const refreshMods = async () => {
    const payload = await api?.mods.list();
    setMods(payload ?? { dir: '', mods: [] });
  };

  const runModAction = async (action, successMessage) => {
    setModBusy(true);
    try {
      const result = await action();
      if (result?.canceled) {
        return;
      }
      if (Array.isArray(result?.mods)) {
        setMods((previous) => ({ ...result, dir: result.dir ?? previous.dir, mods: result.mods }));
      } else {
        await refreshMods();
      }
      if (result?.ok === false) {
        const skipped = result.skipped?.length ? ` (${result.skipped.slice(0, 2).join(', ')})` : '';
        setStatus({ tone: 'error', text: `${result.message ?? 'Mod operation failed.'}${skipped}` });
        return;
      }
      setStatus({ tone: 'ok', text: typeof successMessage === 'function' ? successMessage(result) : successMessage });
    } catch (error) {
      setStatus({ tone: 'error', text: `Mod operation failed: ${String(error?.message ?? error)}` });
    } finally {
      setModBusy(false);
    }
  };

  const addMods = async () => {
    if (!api) return;
    await runModAction(() => api.mods.add(), (result) => {
      const added = result?.added?.length ?? 0;
      const skipped = result?.skipped?.length ?? 0;
      return `Added ${added} mod${added === 1 ? '' : 's'}${skipped ? `; skipped ${skipped}` : ''}`;
    });
  };

  const addModFiles = async (paths) => {
    if (!api?.mods?.addFiles || !paths?.length) return;
    await runModAction(() => api.mods.addFiles(paths), (result) => {
      const added = result?.added?.length ?? 0;
      const skipped = result?.skipped?.length ?? 0;
      return `Added ${added} mod${added === 1 ? '' : 's'}${skipped ? `; skipped ${skipped}` : ''}`;
    });
  };

  const toggleMod = async (file) => {
    const entry = mods.mods.find((mod) => mod.file === file);
    if (!entry || !api) {
      return;
    }
    await runModAction(
      () => api.mods.toggle(file, !entry.enabled),
      `${entry.enabled ? 'Disabled' : 'Enabled'} ${entry.title || entry.name}`
    );
  };

  const removeMod = async (file) => {
    if (!api) {
      return;
    }
    const entry = mods.mods.find((mod) => mod.file === file);
    await runModAction(() => api.mods.remove(file), `Moved ${entry?.title || entry?.name || file} to trash`);
  };

  const searchModrinth = async (payload) => {
    if (!api?.mods?.searchModrinth) {
      return { ok: false, hits: [], totalHits: 0, message: 'Modrinth bridge unavailable.' };
    }
    return api.mods.searchModrinth(payload);
  };

  const installModrinth = async (payload) => {
    if (!api?.mods?.installModrinth) {
      return { ok: false, message: 'Modrinth bridge unavailable.' };
    }
    let captured = null;
    await runModAction(async () => {
      captured = await api.mods.installModrinth(payload);
      return captured;
    }, (result) => {
      if (result?.alreadyInstalled) {
        return `${result.installed} is already installed`;
      }
      const deps = result?.requiredDependencies?.length ?? 0;
      return `Installed ${result?.installed ?? 'mod'} from Modrinth${deps ? ` · ${deps} required ${deps === 1 ? 'dependency' : 'dependencies'}` : ''}`;
    });
    return captured;
  };

  const addSkin = async () => {
    const result = await api?.addSkin();
    if (result?.skins) {
      setLocalSkins(result.skins);
    }
    if (!result?.ok) {
      if (result?.message) {
        setStatus({ tone: 'error', text: result.message });
      }
      return;
    }
    const added = result.added ?? result.skins?.[result.skins.length - 1];
    if (added) {
      setSelectedSkin(added.id);
      setSlimOverride(null);
      setStatus({
        tone: 'ok',
        text: `Skin added — detected ${added.variant === 'slim' ? 'Slim' : 'Classic'} model`
      });
    }
  };

  const checkUpdate = async () => {
    if (updatePending.current || busy) return;
    updatePending.current = true;
    setUpdating(true);
    setUpdateState({ phase: 'checking' });
    setStatus({ tone: 'busy', text: 'Checking for updates…' });
    try {
      const result = await api?.checkUpdate();
      if (!result?.ok) throw new Error(result?.message ?? 'Launcher bridge unavailable');
      setInfo(previous => ({ ...previous, pendingLauncher: result.pending, clientVersion: result.local }));
      setUpdateState({ phase: result.newer || result.launcher?.newer ? 'available' : 'current', newer: result.newer || result.launcher?.newer,
        changelog: result.changelog, checkedAt: result.checkedAt });
      setStatus({ tone: 'ok', text: result.newer || result.launcher?.newer
        ? `Update available: client ${result.remote}, launcher ${result.launcher?.remote ?? result.launcher?.local}`
        : 'Mix Client is up to date' });
    } catch (error) {
      setUpdateState({ phase: 'error', message: String(error?.message ?? error) });
      setStatus({ tone: 'error', text: String(error?.message ?? error) });
    } finally { updatePending.current = false; setUpdating(false); }
  };

  const installUpdate = async () => {
    if (updatePending.current || busy) return;
    updatePending.current = true;
    setUpdating(true);
    try {
      await preferenceQueue.current.catch(() => {});
      const result = await api?.applyUpdate({ parts: 'both' });
      if (!result?.ok) throw new Error(result?.message ?? 'Launcher bridge unavailable');
      const payload = await api.state();
      setInfo(previous => ({ ...previous, ...payload }));
      if (payload.updateStatus) setUpdateState(payload.updateStatus);
      receiveRuntime(payload.runtime);
      setStatus({ tone: 'ok', text: result.message });
    } catch (error) {
      setUpdateState({ phase: 'error', message: String(error?.message ?? error) });
      setStatus({ tone: 'error', text: String(error?.message ?? error) });
    } finally { updatePending.current = false; setUpdating(false); }
  };

  const restartUpdate = async () => {
    if (updatePending.current || (busy && updateState.phase !== 'launcher-countdown')) return;
    updatePending.current = true;
    setUpdating(true);
    try {
      const result = await api?.restartForUpdate();
      if (!result?.ok) throw new Error(result?.message ?? 'Launcher bridge unavailable');
      setUpdateState({ phase: 'launcher-restarting', version: info.pendingLauncher });
    } catch (error) {
      setUpdateState({ phase: 'error', message: String(error?.message ?? error) });
      setStatus({ tone: 'error', text: String(error?.message ?? error) });
    } finally { updatePending.current = false; setUpdating(false); }
  };

  const openDir = (target) => api?.openDir(target);

  const backupAction = async (action, id) => {
    if (!api?.backups) throw new Error('Launcher backup bridge unavailable.');
    if (action === 'list') return api.backups.list();
    if (profilePending.current || launchPending.current || fileOperationPending.current || busy || modBusy) throw new Error('Wait for the current operation to finish.');
    profilePending.current = true;
    setModBusy(true);
    try {
      await preferenceQueue.current.catch(() => {});
      const result = await api.backups[action](id);
      if (result?.state) {
        confirmedState.current = result.state;
        setState(result.state);
        setInfo(previous => ({ ...previous, javaRuntime: null }));
        setMods(result.mods);
      }
      if (result?.ok) setStatus({ tone: 'ok', text: action === 'restore' ? 'Snapshot restored' : 'Snapshot created' });
      return result;
    } finally { profilePending.current = false; setModBusy(false); }
  };

  const profileAction = async (action, payload) => {
    if (!api?.profiles) throw new Error('Launcher profile bridge unavailable.');
    if (busy || modBusy || profilePending.current || launchPending.current) throw new Error('Wait for the current operation to finish.');
    profilePending.current = true;
    setModBusy(true);
    const revision = ++preferenceRevision.current;
    try {
      await preferenceQueue.current.catch(() => {});
      const result = await api.profiles[action](payload);
      if (result?.state) {
        confirmedState.current = result.state;
        if (revision === preferenceRevision.current) setState(result.state);
        setInfo(previous => ({ ...previous, javaRuntime: null }));
        setMods(result.mods);
      }
      if (result?.ok) setStatus({ tone: 'ok', text: result.message ?? 'Profile operation completed' });
      return result;
    } finally { profilePending.current = false; setModBusy(false); }
  };

  const activeProfile = state.profiles?.find(profile => profile.name === state.activeProfile);
  const effective = { ramMb: state.ramMb, loader: state.loader, ...activeProfile?.runtime };

  const runFileCheck = async (repair) => {
    if (!api?.runtime || fileOperationPending.current || busy) return;
    fileOperationPending.current = true;
    setFileOperation(true);
    setPage('launch-center');
    try {
      await preferenceQueue.current.catch(() => {});
      const result = await api.runtime.verify(repair);
      if (result?.install) setInfo(previous => ({ ...previous, install: result.install }));
      setStatus({ tone: result?.ok ? 'ok' : result?.cancelled ? 'idle' : 'error', text: result?.message ?? 'File check did not complete' });
      receiveRuntime(await api.runtime.state());
    } catch (error) {
      setStatus({ tone: 'error', text: `Could not check game files: ${String(error?.message ?? error)}` });
    } finally {
      fileOperationPending.current = false;
      setFileOperation(false);
    }
  };

  const cancelRuntime = async () => {
    try {
      const result = await api?.runtime?.cancel();
      if (!result?.ok) throw new Error(result?.message ?? 'Launcher bridge unavailable');
    } catch (error) { setStatus({ tone: 'error', text: String(error?.message ?? error) }); }
  };

  const exportDiagnostics = async () => {
    try {
      const result = await api?.runtime?.export();
      if (!result?.cancelled) setStatus({ tone: result?.ok ? 'ok' : 'error', text: result?.message ?? 'Could not export diagnostics' });
    } catch (error) { setStatus({ tone: 'error', text: String(error?.message ?? error) }); }
  };

  const runtimeAction = (action) => {
    if (action === 'java' || action === 'settings') { setSettingsSection('minecraft'); setPage('settings'); }
    else if (action === 'accounts') setPage('account');
    else if (action === 'mods') setPage('mods');
    else if (action === 'repair') runFileCheck(false);
    else if (action === 'retry') {
      const job = runtimeRef.current.job ?? runtime.job;
      if (job?.kind === 'launch') launch(job.server ? { server: job.server, profile: job.profile } : {});
      else if (job?.kind === 'update') {
        void installUpdate();
      } else runFileCheck(job?.kind === 'repair');
    }
    else setPage('launch-center');
  };

  const centerProps = { runtime, busy, notice: status.text, onVerify: () => runFileCheck(false), onRepair: () => runFileCheck(true),
    onCancel: cancelRuntime, onExport: exportDiagnostics, onOpenLogs: () => openDir('logs'), onAction: runtimeAction };

  return (
    <div data-theme={state.accentTheme || 'silver'} className="app-shell flex h-full flex-col">
      <UpdateDialog open={updateOpen} status={updateState} progress={updateProgress} current={updateState.kind === 'client' ? info.clientVersion : info.version}
        pending={info.pendingLauncher} onClose={() => setUpdateOpen(false)} onRetry={info.pendingLauncher ? restartUpdate : installUpdate}
        onRestart={restartUpdate} onLogs={() => openDir('updates')} />
      <TopBar
        title={TITLES[page] ?? 'Home'}
        account={account}
        skin={skin ?? skinForName(account?.name)}
        onMinimize={() => api?.window('minimize')}
        onMaximize={() => api?.window('maximize')}
        onClose={() => api?.window('close')}
        onQuickLaunch={account ? launch : () => setPage('account')}
        onCreate={() => setPage('mods')}
        onSettings={() => setPage('settings')}
        onOpenAccounts={() => setPage('account')}
      />

      {info.pendingLauncher ? <div className="mx-6 mb-2 flex flex-wrap items-center justify-between gap-2 rounded-xl border border-accent/30 bg-surface px-4 py-2 text-[12px] text-ink">
        <span>Launcher {info.pendingLauncher} is ready{updateState.phase === 'launcher-retry' ? ' — previous attempt needs a retry'
          : state.autoUpdateLauncher === false ? ' — restart when you are ready' : ' — the launcher will restart automatically'}.</span>
        <div className="flex gap-3"><button type="button" className="text-ink-2 hover:text-ink" onClick={() => setUpdateOpen(true)}>Update details</button>
          <button type="button" className="font-medium text-accent disabled:opacity-50" disabled={busy || updating || updateState.phase === 'launcher-restarting'} onClick={restartUpdate}>Restart &amp; update</button></div>
      </div> : null}

      <div className="flex min-h-0 flex-1">
        <Sidebar page={page} onNavigate={setPage} />

        <main className="ml-4 min-h-0 flex-1 pt-2">
          <div key={page} className="page-enter h-full min-h-0">
          {page === 'home' ? (
            <HomeView
              account={account}
              skin={skin}
              localSkins={localSkins}
              slim={slim}
              profileName={state.activeProfile}
              profiles={state.profiles}
              version={state.version ?? '1.8.9'}
              ramMb={effective.ramMb}
              launching={launching}
              loader={effective.loader ?? 'forge'}
              info={info}
              {...centerProps}
              status={status.text}
              statusTone={status.tone}
              onLaunch={launch}
              onOpenAccounts={() => setPage('account')}
              onOpenWardrobe={() => setPage('wardrobe')}
              onSelectProfile={name => name !== state.activeProfile && update({ activeProfile: name })}
              onOpenCenter={() => setPage('launch-center')}
              onOpenGame={() => openDir('game')}
              onOpenSettings={() => setPage('settings')}
              quickServer={servers.favorites.find(entry => entry.id === servers.defaultId)}
              onServers={() => setPage('servers')}
              onQuickConnect={id => launch({ serverConnection: { id } })}
            />
          ) : null}

          {page === 'mods' ? (
            <ModsView
              mods={mods}
              busy={modBusy || busy}
              onAdd={addMods}
              onAddFiles={addModFiles}
              filePathFor={(file) => api?.filePath?.(file) ?? ''}
              onToggle={toggleMod}
              onRemove={removeMod}
              onCheck={() => runModAction(() => api.mods.check(), 'Compatibility scan complete. Review declared conflicts and metadata limitations below.')}
              onSearchModrinth={searchModrinth}
              onInstallModrinth={installModrinth}
              onOpenUrl={(url) => api?.openUrl?.(url)}
              onUseAsProfile={saveProfile}
              profileName={state.activeProfile}
              version={state.version ?? '1.8.9'}
              loader={effective.loader ?? 'forge'}
              status={status.text}
              statusTone={status.tone}
            />
          ) : null}

          {page === 'versions' ? (
            <VersionsView
              version={state.version ?? '1.8.9'}
              branch={state.branch ?? 'RELEASE 1.8.0'}
              loader={state.loader ?? 'forge'}
              launching={busy}
              onVersion={(id) => update({ version: id })}
              onBranch={(branchName) => update({ branch: branchName })}
              onLoader={(kind) => update({ loader: kind })}
              onLaunch={launch}
            />
          ) : null}

          {page === 'account' ? (
            <AccountsView
              accounts={accounts}
              selectedId={selectedAccountId}
              skinFor={(name) => skinForName(name)}
              slimFor={(name) => slimForName(name)}
              busy={busy}
              onAddOffline={addOfflineAccount}
              onAddMicrosoft={signIn}
              onSelect={selectAccount}
              onRemove={removeAccount}
            />
          ) : null}

          {page === 'wardrobe' ? (
            <Suspense fallback={<div className="grid h-full place-items-center text-sm text-ink-3">Loading wardrobe…</div>}>
              <WardrobeView
                skin={skin}
                slim={slim}
                localSkins={localSkins}
                selected={selectedSkin}
                onSelect={(id) => {
                  setSelectedSkin(id);
                  setSlimOverride(null);
                }}
                onVariant={(variant) => setSlimOverride(variant === 'slim')}
                onAdd={addSkin}
              />
            </Suspense>
          ) : null}

          {page === 'settings' ? (
            <SettingsView
              key={settingsSection}
              initialTab={settingsSection}
              state={state}
              account={account}
              info={info}
              update={update}
              onSignIn={signIn}
              onSignOut={signOut}
              onCheckUpdate={checkUpdate}
              onInstallUpdate={installUpdate}
              onRestartUpdate={restartUpdate}
              updateStatus={updateState}
              updateProgress={updateProgress}
              updating={updating}
              onOpenDir={openDir}
              status={status.text}
              busy={busy || modBusy}
            />
          ) : null}
          {page === 'launch-center' ? <LaunchCenterView {...centerProps} /> : null}
          {page === 'backups' ? <BackupsView profile={state.profiles.find(profile => profile.name === state.activeProfile)} busy={busy || modBusy} onAction={backupAction} /> : null}
          {page === 'profiles' ? <ProfilesView profiles={state.profiles} active={state.activeProfile} defaults={state} busy={busy || modBusy} error={status.tone === 'error' ? status.text : undefined} onSelect={name => update({ activeProfile: name })} onAction={profileAction} /> : null}
          {page === 'servers' ? <ServersView servers={servers} statuses={serverStatuses} profiles={state.profiles} busy={busy || modBusy} account={Boolean(account)} notice={status.text} onAccounts={() => setPage('account')} onChange={serverAction} onCheck={checkServer} onRefresh={refreshServers} onConnect={payload => launch({ serverConnection: payload })} /> : null}
          </div>
        </main>
      </div>
      <Toast open={toastOpen} tone={status.tone} text={status.text} onDismiss={() => setToastOpen(false)} />
    </div>
  );
}
