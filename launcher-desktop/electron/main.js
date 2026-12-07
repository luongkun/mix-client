import { app, BrowserWindow, dialog, ipcMain, Menu, nativeImage, safeStorage, shell, Tray } from 'electron';
import { spawn } from 'node:child_process';
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import * as auth from './auth.js';
import * as forge from './forge.js';
import * as fabricVulkan from './fabric-vulkan.js';
import * as launcherUpdate from './launcher-update.js';
import * as installerUpdate from './installer-update.js';
import { installedRuntime, launcherDelivery } from './update-policy.js';
import { createUpdateSession } from './update-session.js';
import * as minecraft from './minecraft.js';
import * as mods from './mods.js';
import * as modrinth from './modrinth.js';
import * as skins from './skins.js';
import * as updater from './update.js';
import { createTrayController } from './tray.js';
import { normalizeProfiles, profileName, profileGameDir, effectiveRuntime, runtimeSettings } from './profiles.js';
import { createBackupStore } from './backups.js';
import { fileDigest } from './downloads.js';
import { createProfileService } from './profile-service.js';
import { atomicBytes, readBounded } from './safe-files.js';
import { inspectCompatibility, modLocks } from './mod-compatibility.js';
import { createSessionStorage } from './session-storage.js';
import { createLaunchCenter } from './launch-center.js';
import { createLogTail, readRecentCrashLogs } from './log-tail.js';
import { inspectJava } from './java-runtime.js';
import { configurePortable } from './portable.js';
import { createServerStore } from './servers.js';
import { createStatusService, parseServerAddress } from './server-status.js';

const portable = configurePortable({ app });

const here = path.dirname(fileURLToPath(import.meta.url));
const projectRoot = path.resolve(here, '..', '..');

/* Azure app registration shipped with the launcher, so Microsoft sign-in works
   for everyone without any setup. It is a public client: PKCE only, no secret. */
const DEFAULT_MS_CLIENT_ID = '9b19dce6-ef75-4294-8640-00ad95dd7e35';

const DEFAULTS = {
  ramMb: 2048,
  width: 1600,
  height: 900,
  fullscreen: false,
  javaPath: 'java',
  closeOnLaunch: false,
  activeProfile: 'Default',
  version: '1.8.9',
  branch: 'RELEASE 1.8.0',
  /* Forge is the default (runs full Mix Client + OptiFine + Forge 1.8.9 mods);
     Fabric runs Ornithe 1.8.9 + Argentum's OpenGL renderer on Java 25. */
  loader: 'forge',
  username: 'Player',
  msClientId: DEFAULT_MS_CLIENT_ID,
  updateUrl: '',
  /* every start looks for a newer client build and installs it in place */
  autoUpdate: true,
  checkUpdatesBeforePlay: true,
  /* the launcher app updates itself the same way: staged, then swapped when
     the app closes */
  autoUpdateLauncher: true,
  accentTheme: 'silver',
  syncThemeInGame: true,
  /* one profile, created fresh: the old built-in trio is gone and the player's
     settings live in launcher.json under this name */
  profiles: [{ name: 'Default', note: 'Balanced settings, every visual module available.' }]
};

const VALID_ACCENT_THEMES = new Set(['silver', 'cobalt', 'emerald', 'amethyst', 'crimson', 'amber']);

/* The manifest URL of a release is written into electron/update-config.json by
   tools/release.mjs when MIXCLIENT_UPDATE_URL is set at packaging time, so the
   player never has to type one. A packaged build reads it from that file only:
   the environment of the machine it runs on never names the update source. A
   checkout, which has no package yet, still takes it from MIXCLIENT_UPDATE_URL. */
const BAKED_CONFIG = path.join(here, 'update-config.json');

function bakedUpdateUrl() {
  if (!app.isPackaged) {
    return (process.env.MIXCLIENT_UPDATE_URL ?? '').trim();
  }
  try {
    const url = JSON.parse(fs.readFileSync(BAKED_CONFIG, 'utf8')).updateUrl;
    return typeof url === 'string' ? url.trim() : '';
  } catch {
    return '';
  }
}

let win = null;
let trayController = null;
let game = null;
let gamePreparing = false;
let sessionRevision = 0;
let loginController = null;
let autoUpdateRunning = false;
let autoUpdatePending = false;
let restarting = false;
let quittingForUpdate = false;
let updateApplying = false;
let latestUpdateStatus = { phase: 'idle' };
let latestUpdateProgress = null;
let updateRevision = 0;
let autoRestartPending = false;
let hiddenForGame = false;
let sessionStorage;
let launchCenter;
let preparationController;
let maintenanceController;
let lastJava = null;
let backupStore;
let dataOperation = false;
const serverStatus = createStatusService();
function servers() {
  return createServerStore({ file: path.join(app.getPath('userData'), 'servers.json'), profiles: () => readState().profiles });
}

const stateFile = () => path.join(app.getPath('userData'), 'launcher.json');
const sessionFile = () => path.join(app.getPath('userData'), 'session.bin');
/* staged launcher downloads live next to the state, not in the install folder:
   the install folder is read-only for a per-machine installation */
const updateWorkDir = () => path.join(app.getPath('userData'), 'update');

function pendingLauncher() {
  return installerUpdate.pending(updateWorkDir()) ?? launcherUpdate.pending(updateWorkDir());
}

function launcherAttempted(staged) {
  return (staged?.kind === 'installer' ? installerUpdate : launcherUpdate).attempted(updateWorkDir(), staged);
}

function updateNotice(event) {
  if (['checking', 'downloading', 'launcher-downloading'].includes(event.phase)) latestUpdateProgress = null;
  autoRestartPending = event.phase === 'launcher-countdown';
  latestUpdateStatus = { ...event, revision: ++updateRevision };
  send('update:status', latestUpdateStatus);
}

function updateProgress(progress) {
  latestUpdateProgress = { ...progress, revision: ++updateRevision };
  send('update:progress', latestUpdateProgress);
}

function updateSnapshot() {
  const staged = pendingLauncher();
  return { revision: updateRevision, status: latestUpdateStatus, progress: latestUpdateProgress,
    pendingLauncher: staged?.version ?? null, pendingLauncherKind: staged?.kind ?? (staged ? 'asar' : null) };
}

function delivery(update) {
  return launcherDelivery(update.launcher, { packaged: app.isPackaged, portable: Boolean(portable),
    runtime: app.isPackaged ? installedRuntime(process.resourcesPath) : {} });
}

const updateSession = createUpdateSession({
  check: () => runAutoUpdate(),
  pending: () => {
    const staged = pendingLauncher();
    return staged ? { ...staged, attempted: launcherAttempted(staged) } : null;
  },
  canRestart: () => app.isPackaged && readState().autoUpdateLauncher !== false && !restarting && !quittingForUpdate,
  busy: () => gameBusy() || autoUpdateRunning || updateApplying,
  restart: options => restartToUpdate(options),
  notify: updateNotice
});

function credentials() {
  if (!sessionStorage) {
    sessionStorage = createSessionStorage({
      file: sessionFile(),
      safeStorage,
      onWarning(message) {
        logLine(message);
        send('auth:storage', { persistent: false, message });
      }
    });
  }
  return sessionStorage;
}

function gameBusy() {
  return dataOperation || gamePreparing || Boolean(maintenanceController) || Boolean(game && game.exitCode === null && game.signalCode === null)
    || Boolean(launchCenter?.busy());
}

function center() {
  if (!launchCenter) launchCenter = createLaunchCenter({ file: path.join(app.getPath('userData'), 'play-history.json'),
    notify: send, onWarning: logLine });
  return launchCenter;
}

function selectedProfile(state = readState()) { return state.profiles.find(profile => profile.name === state.activeProfile); }
function activeGameDir(state = readState(), profile = selectedProfile(state)) {
  return profileGameDir(minecraft.dataDir(), minecraft.gameDir(), profile);
}
function backups() {
  backupStore ??= createBackupStore({ dir: path.join(app.getPath('userData'), 'backups') });
  return backupStore;
}
function backupContext(state = readState(), profile = selectedProfile(state)) {
  const gameDir = activeGameDir(state, profile);
  const loader = activeLoader(state, profile);
  return { profile, gameDir, loader, defaults: state, mods: mods.list(gameDir, loader) };
}
async function mutateData(action) {
  if (gameBusy() || autoUpdateRunning || updateApplying || restarting || quittingForUpdate || autoRestartPending) throw new Error('Close Minecraft and wait for other tasks before changing profiles, backups or mods.');
  dataOperation = true;
  try { return await action(); }
  finally {
    dataOperation = false;
    if (autoUpdatePending) setTimeout(runAutoUpdate, 1200);
    else updateSession.queueRestart();
  }
}
async function snapshotBefore(reason, profile) {
  return backups().create(backupContext(readState(), profile), reason, { automatic: true });
}
function profileService() {
  return createProfileService({ dataDir: minecraft.dataDir(), sharedGame: minecraft.gameDir(), readState,
    commitState: next => { Object.assign(next, normalizeProfiles(next)); writeJson(stateFile(), next); lastJava = null; return next; },
    listMods: dir => mods.list(dir) });
}

function runtimeLog(id, text, source = 'launcher') {
  center().log(id, text, source);
  send('game:log', center().redact(text));
}

function runtimeProgress(id, progress) {
  const phase = progress.phase === 'start' ? 'client' : progress.phase === 'natives' ? 'libraries' : progress.phase;
  center().phase(id, phase || 'client', progress.label || 'Preparing game files', progress);
  send('install:progress', progress);
}

function abortable(promise, signal) {
  signal.throwIfAborted();
  return new Promise((resolve, reject) => {
    const abort = () => reject(signal.reason);
    signal.addEventListener('abort', abort, { once: true });
    Promise.resolve(promise).then(resolve, reject).finally(() => signal.removeEventListener('abort', abort));
  });
}

function showLauncherWindow() {
  hiddenForGame = false;
  if (!win || win.isDestroyed()) {
    createWindow();
    return;
  }
  if (win.isMinimized?.()) win.restore?.();
  win.show();
  win.focus?.();
  trayController?.update();
}

function hideLauncherWindow() {
  if (win && !win.isDestroyed()) {
    win.hide();
    trayController?.update();
  }
}

function restoreWindow() {
  if (hiddenForGame) {
    hiddenForGame = false;
    if (win && !win.isDestroyed()) win.show();
  }
  trayController?.update();
}

function initTray() {
  if (trayController?.isActive()) return trayController;
  trayController = createTrayController({
    Tray,
    Menu,
    nativeImage,
    rootDir: path.resolve(here, '..'),
    onShow: () => showLauncherWindow(),
    onHide: () => hideLauncherWindow(),
    onNavigate: (target) => {
      showLauncherWindow();
      send('ui:navigate', target);
    },
    onOpenGameDir: () => {
      const dir = activeGameDir();
      fs.mkdirSync(dir, { recursive: true });
      shell.openPath?.(dir);
    },
    onQuit: () => app.quit?.(),
    isVisible: () => Boolean(win && !win.isDestroyed() && (typeof win.isVisible === 'function' ? win.isVisible() : !hiddenForGame)),
    isGameRunning: () => Boolean(game)
  });
  return trayController;
}

/* Collapse legacy standalone `optifine` / `forge-optifine` configs or old
   boolean flags into the two supported loaders: `forge` or `fabric` (Argentum/OpenGL). */
function normalizeLoader(state) {
  if (state.loader === 'forge' || state.loader === 'fabric') {
    return state.loader;
  }
  if (state.loader === 'optifine' || state.loader === 'forge-optifine') {
    return 'forge';
  }
  if (typeof state.forge === 'boolean' || typeof state.optifine === 'boolean') {
    return 'forge';
  }
  return DEFAULTS.loader;
}

function activeLoader(state = readState(), profile = selectedProfile(state)) {
  return effectiveRuntime(state, profile).loader === 'fabric' ? 'fabric' : 'forge';
}

function readState() {
  try {
    const raw = JSON.parse(fs.readFileSync(stateFile(), 'utf8'));
    const merged = { ...DEFAULTS, ...raw };
    merged.loader = normalizeLoader(raw);
    Object.assign(merged, normalizeProfiles(merged));
    /* the two loader booleans are gone from the model; do not carry them on */
    delete merged.optifine;
    delete merged.forge;
    /* A migration has to stick; a write failure must not prevent startup. */
    if (JSON.stringify(raw) !== JSON.stringify(merged)) {
      try {
        writeJson(stateFile(), merged);
      } catch {
        /* read-only user data: the normalised in-memory state still works */
      }
    }
    return merged;
  } catch {
    return { ...DEFAULTS };
  }
}

function writeState(patch) {
  const previous = readState();
  const next = { ...previous, ...patch };
  Object.assign(next, runtimeSettings(next));
  Object.assign(next, normalizeProfiles(next));
  let previousMods;
  let targetBefore;
  let targetDir;
  if (Object.hasOwn(patch, 'activeProfile')) {
    const name = profileName(patch.activeProfile);
    const selected = next.profiles.find(entry => entry.name.toLowerCase() === name.toLowerCase());
    if (!selected) throw new Error('That profile no longer exists.');
    if (selected.name !== previous.activeProfile) {
      if (gamePreparing || game || maintenanceController || autoUpdateRunning || updateApplying) throw new Error('Close Minecraft before switching profiles.');
      previousMods = mods.list(activeGameDir(previous), activeLoader(previous)).mods.filter(entry => entry.enabled).map(entry => entry.name);
      next.profiles = next.profiles.map(entry => entry.name === previous.activeProfile && !Array.isArray(entry.mods)
        ? { ...entry, mods: previousMods } : entry);
      if (Array.isArray(selected.mods)) {
        targetDir = activeGameDir(next, selected);
        const targetLoader = activeLoader(next, selected);
        targetBefore = mods.list(targetDir, targetLoader).mods.filter(entry => entry.enabled).map(entry => entry.name);
        mods.applySelection(selected.mods, targetDir, targetLoader);
      }
    }
    next.activeProfile = selected.name;
  }
  try {
    writeJson(stateFile(), next);
    if (patch.activeProfile || patch.javaPath !== undefined || patch.profiles) lastJava = null;
  } catch (error) {
    if (targetBefore) {
      try { mods.applySelection(targetBefore, targetDir, activeLoader(next)); } catch { logLine('Could not restore the destination mod selection after a settings write failure.'); }
    }
    throw error;
  }
  return next;
}

function writeJson(file, data) {
  fs.mkdirSync(path.dirname(file), { recursive: true });
  const temp = file + '.' + crypto.randomUUID() + '.tmp';
  try {
    fs.writeFileSync(temp, JSON.stringify(data, null, 2), { encoding: 'utf8', mode: 0o600 });
    fs.renameSync(temp, file);
  } finally {
    fs.rmSync(temp, { force: true });
  }
}

function saveSession(session) {
  sessionRevision++;
  credentials().writeActive(session);
}

function readSession() {
  return credentials().readActive();
}

function distDir() {
  const resources = path.join(process.resourcesPath ?? '', 'dist');
  /* installed builds keep the game files in resources/dist, so that folder
     comes first there; a checkout still resolves its build output */
  const candidates = (app.isPackaged
    ? [process.env.MIXCLIENT_DIST, resources, path.join(projectRoot, 'build', 'dist')]
    : [process.env.MIXCLIENT_DIST, path.join(projectRoot, 'build', 'dist'), resources]
  ).filter(Boolean);
  return candidates.find((dir) => fs.existsSync(path.join(dir, 'MixClient-Launcher.jar'))) ?? candidates[0];
}

function jarPath() {
  return path.join(distDir(), 'MixClient-Launcher.jar');
}

/* The installer carries its own Java 8 runtime, so Play works on a machine
   that never had a JDK. A path typed into Settings still wins. */
function bundledJavaHome() {
  const home = path.join(process.resourcesPath ?? '', 'jre');
  return fs.existsSync(path.join(home, 'bin', 'javaw.exe')) ? home : null;
}

function resolveJava(configured) {
  const custom = typeof configured === 'string' && configured.trim() !== '' && configured !== 'java'
    ? configured
    : null;
  if (custom) {
    return custom;
  }
  const bundled = bundledJavaHome();
  if (bundled) {
    return path.join(bundled, 'bin', 'javaw.exe');
  }
  const javaHome = process.env.JAVA_HOME
    ? path.join(process.env.JAVA_HOME, 'bin', 'javaw.exe')
    : null;
  if (javaHome && fs.existsSync(javaHome)) {
    return javaHome;
  }
  return custom ?? 'java';
}

function send(channel, payload) {
  if (win && !win.isDestroyed()) {
    win.webContents.send(channel, payload);
  }
}

function accountView() {
  const session = readSession();
  if (!session) {
    return null;
  }
  return {
    name: session.name,
    uuid: session.uuid,
    expiresAt: session.expiresAt ?? null,
    mode: session.offline ? 'offline' : 'microsoft'
  };
}

/** The UUID Minecraft gives an offline name: md5("OfflinePlayer:<name>"), v3. */
function offlineUuid(name) {
  const hash = crypto.createHash('md5').update(`OfflinePlayer:${name}`, 'utf8').digest();
  hash[6] = (hash[6] & 0x0f) | 0x30;
  hash[8] = (hash[8] & 0x3f) | 0x80;
  const hex = hash.toString('hex');
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}

/** Offline / crack account: a name is all the game needs. */
function loginOffline(rawName) {
  const name = String(rawName ?? '').trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) {
    return { ok: false, message: 'Use 3–16 letters, numbers or underscores.' };
  }
  const session = {
    name,
    uuid: offlineUuid(name),
    accessToken: '0',
    offline: true,
    expiresAt: null
  };
  saveSession(session);
  send('auth:done', { name: session.name, uuid: session.uuid, mode: 'offline' });
  return { ok: true, name, uuid: session.uuid };
}


/* ---------------- account store ---------------- */

function accountsFile() {
  return path.join(app.getPath('userData'), 'accounts.json');
}

function readAccounts() {
  try {
    const parsed = JSON.parse(fs.readFileSync(accountsFile(), 'utf8'));
    if (Array.isArray(parsed.accounts)) {
      let migrated = false;
      for (const entry of parsed.accounts) {
        const sealed = credentials().migrate(entry.sealed);
        if (sealed !== entry.sealed) {
          entry.sealed = sealed;
          migrated = true;
        }
      }
      const data = { accounts: parsed.accounts, selectedId: parsed.selectedId ?? null };
      if (migrated) {
        try { writeAccounts(data); } catch { logLine('Could not migrate the saved account store.'); }
      }
      return data;
    }
  } catch {
    /* first run */
  }
  return { accounts: [], selectedId: null };
}

function writeAccounts(data) {
  writeJson(accountsFile(), data);
}

/** Sessions live encrypted, one per account, so switching does not need a new sign-in. */
function sealSession(session) {
  return credentials().seal(session);
}

/* The packaged app has no console, so anything that goes wrong during sign-in is
   invisible. Mirror the important steps into userData/launcher.log (rotated at 2 MB). */
function logLine(message) {
  try {
    const file = path.join(app.getPath('userData'), 'launcher.log');
    try {
      if (fs.existsSync(file) && fs.statSync(file).size > 2 * 1024 * 1024) {
        fs.renameSync(file, file + '.1');
      }
    } catch { /* ignore rotation races */ }
    fs.appendFileSync(file, `[${new Date().toISOString()}] ${message}\n`);
  } catch {
    /* never let logging break the flow */
  }
}

function unsealSession(sealed) {
  return credentials().unseal(sealed);
}

function sessionForAccount(entry) {
  if (!entry) return null;
  return entry.type === 'offline'
    ? { name: entry.name, uuid: entry.uuid || offlineUuid(entry.name), accessToken: '0', offline: true }
    : unsealSession(entry.sealed);
}

function accountId(name, type) {
  return `${type}:${String(name).toLowerCase()}`;
}

function accountsView() {
  const data = readAccounts();
  return {
    accounts: data.accounts.map((entry) => ({
      id: entry.id,
      name: entry.name,
      uuid: entry.uuid,
      type: entry.type
    })),
    selectedId: data.selectedId ?? null
  };
}

function addOfflineAccount(rawName) {
  const name = String(rawName ?? '').trim();
  if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) {
    return { ok: false, message: 'Use 3-16 letters, numbers or underscores.' };
  }
  const data = readAccounts();
  const id = accountId(name, 'offline');
  if (!data.accounts.some((entry) => entry.id === id)) {
    data.accounts.push({
      id,
      name,
      uuid: offlineUuid(name),
      type: 'offline',
      sealed: sealSession({ name, uuid: offlineUuid(name), accessToken: '0', offline: true })
    });
  }
  data.selectedId = id;
  writeAccounts(data);
  const session = sessionForAccount(data.accounts.find((entry) => entry.id === id));
  saveSession(session);
  send('auth:done', { name: session.name, uuid: session.uuid, mode: 'offline' });
  return { ok: true, ...accountsView() };
}

function selectAccount(id) {
  const data = readAccounts();
  const entry = data.accounts.find((item) => item.id === id);
  if (!entry) {
    return { ok: false, message: 'Unknown account.' };
  }
  const session = sessionForAccount(entry);
  if (!session) {
    return { ok: false, message: 'This account session is unavailable. Sign in again.' };
  }
  data.selectedId = id;
  writeAccounts(data);
  saveSession(session);
  if (session) {
    send('auth:done', { name: session.name, uuid: session.uuid, mode: entry.type });
  }
  return { ok: true, ...accountsView() };
}

function removeAccount(id) {
  const data = readAccounts();
  const removedSelected = data.selectedId === id;
  let session = null;
  let next;
  for (const entry of data.accounts) {
    if (entry.id === id) credentials().forget(entry.sealed);
  }
  data.accounts = data.accounts.filter((entry) => entry.id !== id);
  if (removedSelected) {
    data.selectedId = data.accounts.length ? data.accounts[0].id : null;
    next = data.accounts.find((entry) => entry.id === data.selectedId);
    session = sessionForAccount(next);
    saveSession(session);
  }
  writeAccounts(data);
  if (removedSelected) {
    send('auth:done', session ? { name: session.name, uuid: session.uuid, mode: next.type } : null);
  }
  return { ok: true, ...accountsView() };
}

/* ---------------- authentication ---------------- */

async function beginLogin() {
  const state = readState();
  /* falls back to the Azure app registration bundled with the launcher, so a
     fresh install signs in without any setup */
  const clientId = state.msClientId || DEFAULT_MS_CLIENT_ID;
  if (!clientId) {
    return { ok: false, message: 'No Microsoft client ID available.' };
  }
  if (loginController) {
    loginController.abort();
  }
  loginController = new AbortController();
  const controller = loginController;

  logLine(`sign-in start: clientId=${clientId}`);

  auth
    .loginWindow(clientId, {
      BrowserWindow,
      signal: controller.signal,
      onStatus: (label) => send('auth:status', label)
    })
    .then((session) => {
      if (controller.signal.aborted || loginController !== controller) {
        return;
      }
      saveSession(session);
      logLine(`sign-in ok: name=${session.name} uuid=${session.uuid}`);
      try {
        const data = readAccounts();
        const id = accountId(session.name, 'microsoft');
        const existing = data.accounts.find((entry) => entry.id === id);
        if (existing) {
          credentials().forget(existing.sealed);
          existing.sealed = sealSession(session);
        } else {
          data.accounts.push({ id, name: session.name, uuid: session.uuid, type: 'microsoft', sealed: sealSession(session) });
        }
        data.selectedId = id;
        writeAccounts(data);
        logLine(`accounts written: ${data.accounts.map((entry) => entry.name).join(', ')}`);
      } catch (error) {
        logLine(`could not store the account: ${error?.stack ?? error}`);
      }
      send('auth:done', { name: session.name, uuid: session.uuid, mode: 'microsoft' });
    })
    .catch((error) => {
      logLine(`sign-in failed: ${error?.stack ?? error}`);
      if (!controller.signal.aborted) {
        send('auth:error', String(error.message ?? error));
      }
    })
    .finally(() => {
      if (loginController === controller) {
        loginController = null;
      }
    });

  return { ok: true, message: 'Waiting for Microsoft sign-in…' };
}

function cancelLogin() {
  if (loginController) {
    loginController.abort();
    loginController = null;
  }
  send('auth:error', 'Sign-in cancelled.');
  return { ok: true };
}

function signOut() {
  if (loginController) {
    loginController.abort();
    loginController = null;
  }
  saveSession(null);
  send('auth:done', null);
  return { ok: true };
}

/* ---------------- game ---------------- */

/* The game reads its launch configuration from stdin, so the session token is
   never written to disk. (Older builds left it in userData/launch.json.) */
const legacyLaunchFile = () => path.join(app.getPath('userData'), 'launch.json');

async function launch(options = {}) {
  let target;
  try {
    if (options.server !== undefined) target = parseServerAddress(options.server, options.port);
    if (target) options = { ...options, server: target.host, port: target.port };
  } catch (error) { return { ok: false, message: error.message }; }
  if (autoUpdateRunning || updateApplying || restarting || quittingForUpdate || autoRestartPending) {
    return { ok: false, message: 'An update is in progress. Try Play again when it finishes.' };
  }
  if (gameBusy()) {
    return { ok: false, message: 'The game is already running or being prepared.' };
  }
  gamePreparing = true;
  const controller = new AbortController();
  preparationController = controller;
  const configured = readState();
  const chosen = configured.profiles.find(profile => profile.name.toLowerCase() === String(options.profile ?? configured.activeProfile).toLowerCase());
  const id = center().start('launch', { profile: options.profile ?? configured.activeProfile,
    loader: options.loader ?? effectiveRuntime(configured, chosen).loader, server: target?.address });
  try {
    const result = await launchGame(options, { id, controller });
    if (!result.ok) center().finish(id, { exitCode: -1, message: result.message });
    return { ...result, message: center().redact(result.message) };
  } catch (error) {
    const cancelled = controller.signal.aborted;
    const message = cancelled ? 'Launch cancelled.' : center().redact(String(error?.message ?? error));
    center().finish(id, { exitCode: -1, message, cancelled });
    return { ok: false, cancelled, message };
  } finally {
    gamePreparing = false;
    if (preparationController === controller) preparationController = null;
    updateSession.queueRestart();
  }
}

async function launchGame(options, { id, controller }) {
  const signal = controller.signal;
  const jar = jarPath();
  if (!fs.existsSync(jar)) {
    return { ok: false, message: `Launcher jar not found: ${jar}` };
  }

  const state = readState();
  const name = profileName(options.profile ?? state.activeProfile);
  const profile = state.profiles.find(entry => entry.name.toLowerCase() === name.toLowerCase());
  if (!profile) throw new Error('That profile no longer exists. Choose a saved profile.');
  const runtime = { ...effectiveRuntime(state, profile), ...runtimeSettings(options, { partial: true }) };
  const gameDir = activeGameDir(state, profile);
  const ramMb = runtime.ramMb;
  if (!Number.isInteger(ramMb) || ramMb < 1024 || ramMb > 32768) {
    throw new Error('Memory must be a whole number between 1024 and 32768 MB.');
  }
  let session = readSession();
  center().secret(session?.accessToken);
  center().secret(session?.refreshToken);
  center().phase(id, 'account', session?.offline ? 'Using offline account' : session ? 'Checking account session' : 'Using local player session');
  let launchSessionRevision = sessionRevision;
  if (session && session.offline) {
    /* nothing to refresh: the token is a placeholder */
    send('auth:done', { name: session.name, uuid: session.uuid, mode: 'offline' });
  } else if (session) {
    try {
      const refreshed = await abortable(auth.ensureSession(session, state.msClientId || DEFAULT_MS_CLIENT_ID), signal);
      center().secret(refreshed?.accessToken);
      center().secret(refreshed?.refreshToken);
      if (sessionRevision !== launchSessionRevision) {
        return { ok: false, message: 'Account changed while preparing the game. Try Play again.' };
      }
      if (refreshed && (refreshed.accessToken !== session.accessToken
          || refreshed.refreshToken !== session.refreshToken)) {
        saveSession(refreshed);
        launchSessionRevision = sessionRevision;
        try {
          const data = readAccounts();
          const stored = data.accounts.find((entry) => entry?.type === 'microsoft'
            && ((refreshed.uuid && entry.uuid === refreshed.uuid)
              || entry.id === accountId(refreshed.name, 'microsoft')));
          if (stored) {
            stored.name = refreshed.name;
            stored.uuid = refreshed.uuid;
            credentials().forget(stored.sealed);
            stored.sealed = sealSession(refreshed);
            writeAccounts(data);
          }
        } catch (error) {
          logLine(`could not update the saved account: ${error?.message ?? error}`);
        }
      }
      session = refreshed;
      send('auth:done', { name: session.name, uuid: session.uuid });
    } catch (error) {
      signal.throwIfAborted();
      const message = `Session expired: ${String(error.message ?? error)}`;
      send('auth:error', message);
      return { ok: false, message };
    }
  }

  if (state.checkUpdatesBeforePlay !== false) {
    const update = await runAutoUpdate({ beforePlay: true, id, signal });
    signal.throwIfAborted();
    if (update?.restartRequired) return { ok: false, updating: true, message: 'The launcher is updating and will reopen automatically. Press Play after it restarts.' };
  }

  const loader = runtime.loader === 'fabric' ? 'fabric' : 'forge';
  const useForge = loader === 'forge';
  const useFabric = loader === 'fabric';
  let java = null;
  let fabricEnv = null;
  if (useForge) {
    java = resolveJava(runtime.javaPath);
    center().phase(id, 'java', 'Checking Java 8 x64');
    lastJava = await inspectJava(java, { signal });
    runtimeLog(id, `Java ${lastJava.version} · ${lastJava.arch}`);
    signal.throwIfAborted();
  }
  try {
    const inventory = mods.list(gameDir, loader);
    const wanted = Array.isArray(profile.mods) ? new Set(profile.mods.map(name => name.toLowerCase())) : null;
    const planned = wanted ? { ...inventory, mods: inventory.mods.map(mod => ({ ...mod, enabled: wanted.has(mod.name.toLowerCase()) })) } : inventory;
    const compatibility = await inspectCompatibility(planned, { loader, locks: profile.modLocks ?? [] });
    signal.throwIfAborted();
    const blocking = compatibility.issues.filter(issue => issue.severity === 'error'
      && ['changed-lock', 'missing-lock', 'folder'].includes(issue.kind));
    if (blocking.length) {
      runtimeLog(id, 'Mod compatibility: ' + blocking.map(issue => issue.message).slice(0, 3).join(' '));
      return { ok: false, message: 'Mod compatibility needs attention. Review the report in Mods, then fix the declared conflicts or explicitly save an updated mod set.', compatibility };
    }
    const declared = compatibility.issues.filter(issue => issue.severity === 'error' && !blocking.includes(issue));
    if (declared.length) {
      const decision = await dialog.showMessageBox(win, { type: 'warning', title: 'Review mod compatibility',
        buttons: ['Cancel launch', 'Launch anyway'], defaultId: 0, cancelId: 0,
        message: `${declared.length} conflicts declared in mod metadata`,
        detail: declared.slice(0, 8).map(issue => issue.message).join('\n') + '\n\nMetadata may be incomplete or outdated. Review these declarations before continuing.' });
      signal.throwIfAborted();
      if (decision.response !== 1) return { ok: false, canceled: true, message: 'Launch cancelled to review mod compatibility.', compatibility };
      runtimeLog(id, 'Continuing after explicit confirmation of declared mod metadata conflicts.');
    }
    if (compatibility.warnings) runtimeLog(id, `Mod scan: ${compatibility.warnings} warnings; metadata checks do not prove runtime compatibility.`);
    if (useForge && Array.isArray(profile.mods)) mods.applySelection(profile.mods, gameDir, 'forge');
    runtimeProgress(id, { phase: 'client', done: 0, total: 1, label: 'Checking Minecraft 1.8.9…' });
    await minecraft.ensureInstalled({
      distDir: distDir(),
      signal,
      onProgress: (progress) => runtimeProgress(id, progress)
    });
    signal.throwIfAborted();
    if (useForge) {
      await forge.ensure({ signal, onProgress: (progress) => runtimeProgress(id, progress) });
      signal.throwIfAborted();
      /* OptiFine is part of the Forge loader rather than a separate choice:
         FML cannot take the bundled launchwrapper profile, so the launcher
         drops the shipped jar into mods/ and Forge loads it as a mod. */
      const optifineMod = mods.ensureOptiFine(distDir(), gameDir);
      if (optifineMod) {
        runtimeLog(id, `> optifine (forge mod): ${path.basename(optifineMod)}`);
      }
    } else if (useFabric) {
      fabricEnv = await fabricVulkan.ensure({ signal, onProgress: (progress) => runtimeProgress(id, progress) });
      signal.throwIfAborted();
      lastJava = { version: fabricEnv.java.version, arch: '64-bit', executable: fabricEnv.java.executable };
      runtimeLog(id, `Java ${fabricEnv.java.version} · Fabric ${fabricEnv.loaderVersion} · Argentum/OpenGL ${fabricEnv.rendererVersion}`);
    }
  } catch (error) {
    signal.throwIfAborted();
    return { ok: false, message: String(error.message ?? error) };
  }

  if (sessionRevision !== launchSessionRevision) {
    return { ok: false, message: 'Account changed while preparing the game. Try Play again.' };
  }

  const launchConfig = {
    username: session?.name || options.username || 'Player',
    uuid: session?.uuid,
    accessToken: session?.accessToken,
    userType: session && !session.offline ? 'msa' : 'legacy',
    accountMode: session && !session.offline ? 'microsoft' : 'offline',
    ramMb,
    profile: profile.name,
    width: runtime.width,
    height: runtime.height,
    fullscreen: runtime.fullscreen,
    gameDir,
    isolated: profile.instance === 'isolated',
    optifine: false,
    forge: useForge,
    loader,
    smokeTest: false
  };
  if (state.syncThemeInGame !== false) {
    const theme = String(state.accentTheme ?? 'silver').trim().toLowerCase();
    launchConfig.accentTheme = VALID_ACCENT_THEMES.has(theme) ? theme : 'silver';
  }
  if (options.server) {
    launchConfig.server = options.server;
    launchConfig.port = options.port;
    runtimeLog(id, `> Quick Connect: ${parseServerAddress(options.server, options.port).address}`);
  }

  let spawnExecutable;
  let spawnArgs;
  let spawnCwd;
  let spawnEnv = { ...process.env };
  let writeStdinConfig = false;
  let logFilePath = path.join(minecraft.dataDir(), 'logs', 'latest.log');

  if (useFabric) {
    fs.mkdirSync(gameDir, { recursive: true });
    const fabricModsFolder = mods.modsDir(gameDir, 'fabric');
    fs.mkdirSync(fabricModsFolder, { recursive: true });
    /* The Ornithe client jar is managed separately from user Fabric mods. Without
       it, Fabric starts as a plain loader client. */
    const ornitheMod = fabricVulkan.mixclientModPath(distDir());
    const spec = fabricVulkan.buildLaunchSpec({
      javaExecutablePath: fabricEnv.java.executable,
      classpath: fabricEnv.classpath,
      nativesDirPath: fabricEnv.nativesDir,
      rendererModsDirPath: fabricEnv.rendererModsDir,
      mixclientModPath: ornitheMod ?? undefined,
      gameDir,
      modsDir: fabricModsFolder,
      username: launchConfig.username,
      uuid: launchConfig.uuid,
      accessToken: launchConfig.accessToken,
      userType: launchConfig.userType,
      profile: launchConfig.profile,
      accentTheme: launchConfig.accentTheme,
      ramMb: launchConfig.ramMb,
      width: launchConfig.width,
      height: launchConfig.height,
      fullscreen: launchConfig.fullscreen,
      server: launchConfig.server,
      port: launchConfig.port
    });
    spawnExecutable = spec.executable;
    spawnArgs = spec.args;
    spawnCwd = spec.cwd;
    logFilePath = path.join(gameDir, 'logs', 'latest.log');
    const installed = mods.list(gameDir, 'fabric');
    const enabled = installed.mods.filter((entry) => entry.enabled).length;
    runtimeLog(id, `> fabric ${fabricEnv.loaderVersion} (Argentum/OpenGL ${fabricEnv.rendererVersion}) · ${enabled}/${installed.mods.length} user mods enabled · ${installed.dir}`);
    runtimeLog(id, ornitheMod
      ? `> mixclient (ornithe): ${path.basename(ornitheMod)}`
      : '> mixclient (ornithe): not built yet — run mixclient-ornithe/gradlew dist');
    runtimeLog(id, `> account: ${launchConfig.username} (${launchConfig.accountMode})`);
  } else {
    spawnExecutable = java;
    spawnArgs = ['-Dfile.encoding=UTF-8', '-jar', jar, '--launch-stdin'];
    spawnCwd = distDir();
    writeStdinConfig = true;
    runtimeLog(id, `> ${java} ${spawnArgs.join(' ')}`);
    runtimeLog(id, `> account: ${launchConfig.username} (${launchConfig.accountMode})`);
    const installed = mods.list(gameDir, 'forge');
    const enabled = installed.mods.filter((entry) => entry.enabled).length;
    runtimeLog(id, `> forge ${forge.FORGE_VERSION} · ${enabled}/${installed.mods.length} mods enabled · ${installed.dir}`);

    /* hand the runtime down to the launcher jar so the game itself starts on the
       same Java 8, even when java is not on PATH */
    spawnEnv.MIXCLIENT_JAVA = java;
    const bundled = bundledJavaHome();
    if (bundled) {
      spawnEnv.JAVA_HOME = bundled;
      spawnEnv.MIXCLIENT_JAVA = java;
    }
  }

  signal.throwIfAborted();
  center().phase(id, 'launch', useFabric ? 'Starting Fabric (Argentum/OpenGL) process' : 'Starting the game process');
  center().setCancellable(id, false);
  const logTail = createLogTail({ file: logFilePath,
    onLine: line => runtimeLog(id, line, 'game'),
    onError: error => runtimeLog(id, `Log reader: ${error.code ?? 'unavailable'}`, 'launcher') });
  try {
    game = spawn(spawnExecutable, spawnArgs, { cwd: spawnCwd, windowsHide: useFabric, env: spawnEnv });
  } catch (error) {
    return { ok: false, message: String(error.message ?? error) };
  }
  if (writeStdinConfig) {
    /* the configuration — with the session token — goes straight into the
       launcher jar and exists nowhere else */
    game.stdin.on('error', () => {
      /* the jar exited before reading: the exit handler reports it */
    });
    game.stdin.end(JSON.stringify(launchConfig), 'utf8');
  } else {
    game.stdin?.end();
  }

  const launchedGame = game;
  let actualExitCode = null;
  let finalized = false;
  const line = (value, tag) => {
    if (game !== launchedGame || !center().isCurrent(id)) return;
    if (!tag && value === '[MixClient] GAME_STARTED') {
      center().running(id, { account: launchConfig.username });
    }
    const exit = !tag && /^\[MixClient\] GAME_EXIT_CODE=(-?\d+)$/.exec(value);
    if (exit && Number.isSafeInteger(Number(exit[1]))) actualExitCode = Number(exit[1]);
    runtimeLog(id, tag + value);
  };
  const pipe = (stream, tag) => {
    let buffer = '';
    stream.setEncoding('utf8');
    stream.on('data', (chunk) => {
      buffer += chunk;
      if (buffer.length > 128000 && !buffer.includes('\n')) buffer = buffer.slice(0, 12000) + '\n[line truncated]\n';
      const lines = buffer.split(/\r?\n/);
      buffer = lines.pop() ?? '';
      lines.forEach((value) => line(value, tag));
    });
    stream.on('end', () => { if (buffer) line(buffer, tag); buffer = ''; });
  };
  pipe(game.stdout, '');
  pipe(game.stderr, '[stderr] ');

  game.on('close', async (code) => {
    if (game !== launchedGame || finalized) {
      return;
    }
    finalized = true;
    await logTail.stop();
    const exitCode = actualExitCode ?? code ?? -1;
    if (exitCode !== 0) {
      try {
        await readRecentCrashLogs({ gameDir, since: center().snapshot(false).job.startedAt,
          onLine: value => runtimeLog(id, value, 'crash') });
      } catch (error) { runtimeLog(id, `Could not read the recent crash report: ${error.code ?? 'unavailable'}`); }
    }
    runtimeLog(id, `> game exited with code ${exitCode}`);
    center().finish(id, { exitCode, message: exitCode === 0 ? '' : `Minecraft exited with code ${exitCode}.` });
    send('game:exit', exitCode);
    game = null;
    restoreWindow();
    /* the jars are free again: install the update that was queued at start up */
    if (autoUpdatePending) {
      setTimeout(runAutoUpdate, 1200);
    } else updateSession.queueRestart();
  });
  game.on('error', (error) => {
    if (game !== launchedGame) {
      return;
    }
    finalized = true;
    runtimeLog(id, `> launch failed: ${error.message}`);
    center().finish(id, { exitCode: -1, message: error.message });
    logTail.stop().catch(() => {});
    game = null;
    send('game:exit', -1);
    restoreWindow();
    updateSession.queueRestart();
  });

  await new Promise((resolve, reject) => {
    launchedGame.once('spawn', resolve);
    launchedGame.once('error', reject);
  });
  if (useFabric) {
    center().running(id, { account: launchConfig.username });
  }
  logTail.start();

  if (state.closeOnLaunch && game === launchedGame && win && !win.isDestroyed()) {
    hiddenForGame = true;
    win.hide();
    trayController?.notifyHidden();
  } else {
    trayController?.update();
  }

  return { ok: true, message: `Launching as ${launchConfig.username}` };
}

function cancelRuntime() {
  const job = center().snapshot(false).job;
  if (!job?.cancellable || !(preparationController ?? maintenanceController)) return { ok: false, message: 'There is no cancellable preparation or file check.' };
  (preparationController ?? maintenanceController)?.abort(new DOMException('Operation cancelled.', 'AbortError'));
  return { ok: true };
}

async function verifyFiles({ repair = false } = {}) {
  if (gameBusy() || autoUpdateRunning || updateApplying) return { ok: false, message: 'Close Minecraft and wait for updates before checking files.' };
  const controller = new AbortController();
  maintenanceController = controller;
  const state = readState();
  const id = center().start(repair ? 'repair' : 'verify', { profile: state.activeProfile, loader: effectiveRuntime(state, selectedProfile(state)).loader });
  try {
    const options = { distDir: distDir(), repair, signal: controller.signal, onProgress: value => runtimeProgress(id, value) };
    const report = await minecraft.verifyInstallation(options);
    controller.signal.throwIfAborted();
    const currentLoader = activeLoader(state);
    if (currentLoader === 'forge') {
      const forgeReport = await forge.verify(options);
      controller.signal.throwIfAborted();
      for (const key of ['checked', 'total', 'repaired', 'remaining', 'unverified']) report[key] += forgeReport[key] ?? 0;
      report.issues = [...report.issues, ...forgeReport.issues].slice(0, 100);
      report.scope = 'Minecraft and Forge files';
    } else if (currentLoader === 'fabric') {
      const fabricReport = await fabricVulkan.verify(options);
      controller.signal.throwIfAborted();
      for (const key of ['checked', 'total', 'repaired', 'remaining', 'unverified']) report[key] += fabricReport[key] ?? 0;
      report.issues = [...report.issues, ...fabricReport.issues].slice(0, 100);
      report.scope = 'Minecraft and Fabric (Argentum/OpenGL) files';
    }
    const message = report.remaining ? `Missing library or client files: ${report.remaining} need attention.`
      : `${repair ? 'Repair' : 'Verification'} completed: ${report.checked} files checked${report.unverified ? `; ${report.unverified} legacy files have no published hash` : ''}.`;
    runtimeLog(id, message);
    center().finish(id, { report, message });
    return { ok: report.remaining === 0, message, report, install: minecraft.installationStatus(distDir()) };
  } catch (error) {
    const cancelled = controller.signal.aborted;
    const message = cancelled ? 'File check cancelled.' : center().redact(String(error?.message ?? error));
    runtimeLog(id, message);
    center().finish(id, { exitCode: -1, message, cancelled, report: error.report });
    return { ok: false, cancelled, message };
  } finally {
    maintenanceController = null;
    if (autoUpdatePending) setTimeout(runAutoUpdate, 1200);
    else updateSession.queueRestart();
  }
}

/* ---------------- updates ---------------- */

function updateUrl() {
  const configured = readState().updateUrl;
  if (typeof configured === 'string' && configured.trim() !== '') {
    return configured.trim();
  }
  const baked = bakedUpdateUrl();
  try {
    if (baked) {
      updater.validateUrl(baked);
    }
  } catch {
    /* a malformed baked URL would fail on every start; behave as if none was set */
    console.error(`[update] ignoring the baked manifest URL: ${baked}`);
    return '';
  }
  return baked;
}

async function checkUpdate({ allowCached = false, signal } = {}) {
  const url = updateUrl();
  if (!url) {
    return { ok: false, message: 'Set an update manifest URL in Settings first.' };
  }
  const local = updater.localVersion(distDir());
  const update = await updater.check(url, { cacheDir: path.join(updateWorkDir(), 'feeds'), allowCached, signal });
  const launcherLocal = app.getVersion();
  const launcherRemote = update.launcher?.version ?? null;
  const launcherChoice = delivery(update);
  const runtime = app.isPackaged ? installedRuntime(process.resourcesPath) : {};
  const runtimeMismatch = update.launcher?.runtime && Object.entries(update.launcher.runtime).some(([key, value]) => runtime[key] !== value);
  return {
    ok: true,
    local,
    remote: update.version,
    newer: updater.isNewer(local, update.version),
    changelog: update.changelog,
    files: update.files.length,
    fromCache: Boolean(update.fromCache),
    checkedAt: update.checkedAt ?? Date.now(),
    sequence: update.sequence,
    update,
    launcher: {
      local: launcherLocal,
      remote: launcherRemote,
      /* a checkout has no asar to swap: the app only updates once packaged */
      newer: Boolean(launcherRemote) && app.isPackaged && (updater.isNewer(launcherLocal, launcherRemote)
        || (launcherLocal === launcherRemote && Boolean(runtimeMismatch))),
      packaged: app.isPackaged,
      files: update.launcher?.files.length ?? 0,
      delivery: launcherChoice
    },
    pending: pendingLauncher()?.version ?? null
  };
}

/**
 * Install the game files and/or stage the launcher update from a manifest that
 * has already been fetched and signature-checked.
 *
 * `parts` is 'game', 'launcher' or 'both'. Staging the launcher is cheap and
 * safe — nothing is replaced until the app closes — so the start-up update
 * stages it too, then the update session restarts the launcher automatically.
 */
async function applyChecked(update, parts, id, signal) {
  parts = parts === 'game' || parts === 'launcher' ? parts : 'both';
  const result = { ok: true, version: updater.localVersion(distDir()), launcher: null };

  if (parts !== 'launcher') {
    signal?.throwIfAborted();
    await snapshotBefore('Before client update');
    await updater.apply(update, distDir(), (progress) => {
      updateProgress(progress);
      if (id) runtimeProgress(id, { ...progress, phase: 'client' });
    }, signal);
    result.version = updater.localVersion(distDir());
  }

  if (parts !== 'game' && update.launcher) {
    if (!app.isPackaged) {
      result.launcher = { skipped: true, reason: 'A development checkout has no app.asar to replace.' };
    } else {
      const choice = delivery(update);
      if (choice.kind === 'manual') {
        result.launcher = { manual: true, message: choice.message, version: update.launcher.version };
      } else {
        const stage = choice.kind === 'installer' ? installerUpdate.stage : launcherUpdate.stage;
        const staged = await stage({
          version: update.launcher.version,
          files: update.launcher.files,
          installer: update.launcher.installer,
          runtime: update.launcher.runtime,
          workDir: updateWorkDir(),
          signal,
          onProgress: (progress) => {
            updateProgress(progress);
            if (id) runtimeProgress(id, { ...progress, phase: 'client' });
          }
        });
        if (choice.kind === 'installer') launcherUpdate.clear(updateWorkDir());
        else installerUpdate.clear(updateWorkDir());
        result.launcher = { staged: true, version: staged.version, kind: choice.kind,
          attempted: launcherAttempted(staged) };
      }
    }
  }

  const messages = [];
  if (parts !== 'launcher') {
    messages.push(`client ${result.version}`);
  }
  if (result.launcher?.staged) {
    messages.push(`launcher ${result.launcher.version} ready`);
  }
  result.message = messages.length ? `Updated ${messages.join(' · ')}` : 'Nothing to install';
  return result;
}

/** The renderer's entry point. It only names the part to install: the manifest
 *  is always fetched from the configured feed here, never taken from the page. */
async function applyUpdate(payload) {
  const url = updateUrl();
  if (!url) {
    return { ok: false, message: 'Set an update manifest URL in Settings first.' };
  }
  if (updateApplying || autoUpdateRunning || autoRestartPending || restarting || quittingForUpdate) throw new Error('An update is already in progress.');
  if (gameBusy()) throw new Error('Close Minecraft before installing an update.');
  updateApplying = true;
  const id = center().start('update', { profile: readState().activeProfile, loader: readState().loader });
  try {
    center().phase(id, 'client', 'Checking signed update manifest');
    updateNotice({ phase: 'checking' });
    const checked = await checkUpdate();
    if (!checked.ok) throw new Error(checked.message);
    const gameWanted = payload?.parts !== 'launcher' && (checked.newer || checked.remote === checked.local);
    const launcherWanted = payload?.parts !== 'game' && checked.launcher.newer;
    let result = { ok: true, version: checked.local, message: 'Mix Client is up to date. No older build was installed.' };
    if (launcherWanted) {
      updateNotice({ phase: 'launcher-downloading', version: checked.launcher.remote, kind: checked.launcher.delivery.kind, changelog: checked.changelog });
      result = await applyChecked(checked.update, 'launcher', id);
      if (result.launcher?.staged) {
        updateNotice({ phase: result.launcher.attempted ? 'launcher-retry' : 'launcher-ready', version: result.launcher.version, kind: result.launcher.kind });
        center().finish(id, { message: result.message });
        return result;
      }
      if (result.launcher?.manual) {
        updateNotice({ phase: 'launcher-manual', version: result.launcher.version, message: result.launcher.message });
      }
    }
    if (gameWanted) {
      updateNotice({ phase: 'downloading', version: checked.remote, kind: 'client', changelog: checked.changelog });
      const gameResult = await applyChecked(checked.update, 'game', id);
      result = { ...gameResult, launcher: result.launcher ?? null };
      if (result.launcher?.manual) {
        result.message = `${gameResult.message} · ${result.launcher.message}`;
        updateNotice({ phase: 'launcher-manual', version: result.launcher.version, message: result.message });
      } else {
        updateNotice({ phase: 'done', version: result.version });
      }
    } else if (!launcherWanted) {
      updateNotice({ phase: 'done', version: result.version });
    }
    center().finish(id, { message: result.message });
    return result;
  } catch (error) {
    runtimeLog(id, error.message ?? error);
    center().finish(id, { exitCode: -1, message: center().redact(error.message ?? error) });
    updateNotice({ phase: 'error', message: center().redact(error.message ?? error) });
    throw error;
  } finally {
    updateApplying = false;
    updateSession.queueRestart();
  }
}

/**
 * Restart into the staged launcher build. The helper takes over the moment
 * this process exits: it swaps app.asar and starts the app again.
 */
async function restartToUpdate({ automatic = false } = {}) {
  if (!app.isPackaged || gameBusy() || autoUpdateRunning || updateApplying || restarting || quittingForUpdate) {
    return { ok: false, message: 'Close Minecraft and wait for current tasks before restarting to update.' };
  }
  updateSession.cancelRestart();
  restarting = true;
  const apply = installerUpdate.pending(updateWorkDir()) ? installerUpdate.applyOnQuit : launcherUpdate.applyOnQuit;
  let result;
  try { result = await apply({
    workDir: updateWorkDir(),
    targetDir: process.resourcesPath,
    exe: process.execPath,
    relaunch: true,
    retry: !automatic
  }); } catch (error) { restarting = false; updateNotice({ phase: 'error', message: error.message, automatic }); throw error; }
  if (!result.ok) {
    restarting = false;
    updateNotice({ phase: 'error', message: result.message, automatic });
    return result;
  }
  updateNotice({ phase: 'launcher-restarting', version: result.version, automatic });
  setTimeout(() => app.exit(0), 300);
  return { ok: true, message: `Restarting to install ${result.version}` };
}

/**
 * The start-up update: check, download and install the newer client build
 * before the player presses Play. Like Luka, upgrade the launcher first and
 * reopen it automatically before downloading client files or starting Minecraft.
 *
 * The client jars are held open by a running game on Windows, so an update is
 * deferred (and re-run once the game closes) instead of failing on a rename.
 * Failures never block the launcher: the player keeps the build they have.
 */
async function runAutoUpdate({ beforePlay = false, id, signal } = {}) {
  if (autoUpdateRunning || updateApplying || restarting || quittingForUpdate || autoRestartPending) {
    return;
  }
  const state = readState();
  if (state.autoUpdate === false && state.autoUpdateLauncher === false) {
    return;
  }
  if (!updateUrl()) {
    return;
  }
  if (gameBusy() && !beforePlay) {
    autoUpdatePending = true;
    updateNotice({ phase: 'deferred', message: 'Update queued until the game closes.' });
    return;
  }
  autoUpdatePending = false;
  autoUpdateRunning = true;
  let updateJob = null;
  try {
    updateNotice({ phase: 'checking' });
    if (id) center().phase(id, 'client', 'Checking signed updates before Play');
    const check = await checkUpdate({ allowCached: true, signal });
    if (!check.ok) {
      updateNotice({ phase: 'error', message: check.message });
      return;
    }
    const repairCurrent = beforePlay && check.local === check.remote && state.autoUpdate !== false
      && !await updater.filesCurrent(check.update, distDir(), signal);
    const gameWanted = (check.newer || repairCurrent) && state.autoUpdate !== false;
    const launcherWanted = check.launcher.newer && state.autoUpdateLauncher !== false;
    if (!gameWanted && !launcherWanted) {
      const staged = pendingLauncher();
      const attempted = staged && launcherAttempted(staged);
      updateNotice({ phase: staged ? (attempted ? 'launcher-retry' : 'launcher-ready')
        : check.fromCache ? 'cached' : 'current', version: staged?.version ?? check.local, kind: staged?.kind,
        launcher: check.launcher.local, checkedAt: check.checkedAt, pending: staged?.version ?? null });
      if (staged && !attempted && state.autoUpdateLauncher !== false) return { restartRequired: true };
      return;
    }
    updateJob = id ?? center().start('update', { profile: state.activeProfile, loader: state.loader });

    if (launcherWanted) {
      updateNotice({ phase: 'launcher-downloading', version: check.launcher.remote, local: check.launcher.local,
        kind: check.launcher.delivery.kind, changelog: check.changelog, automatic: true });
      const staged = await applyChecked(check.update, 'launcher', updateJob, signal);
      if (staged.launcher?.staged) {
        updateNotice({
          phase: staged.launcher.attempted ? 'launcher-retry' : 'launcher-ready',
          version: staged.launcher.version,
          kind: staged.launcher.kind,
          local: check.launcher.local,
          changelog: check.changelog
        });
        if (!staged.launcher.attempted) {
          if (!id) center().finish(updateJob, { message: 'Launcher verified. Restarting automatically before the client update.' });
          return { restartRequired: true };
        }
      } else if (staged.launcher?.manual) {
        updateNotice({ phase: 'launcher-manual', version: staged.launcher.version, message: staged.launcher.message });
      }
    }
    if (gameWanted) {
      updateNotice({ phase: 'downloading', version: check.remote, local: check.local, kind: 'client',
        changelog: check.changelog, files: check.files, automatic: true });
      await applyChecked(check.update, 'game', updateJob, signal);
      updateNotice({ phase: 'done', version: updater.localVersion(distDir()), kind: 'client',
        previous: check.local, changelog: check.changelog });
    }
    if (!id) center().finish(updateJob, { message: launcherWanted ? 'Launcher update checked. See Updates for its status.' : 'Client update installed.' });
  } catch (error) {
    /* no network is not an error the player needs to see: the build they have
       still works, and the next start tries again */
    const message = String(error?.message ?? error);
    if (updateJob && !id) {
      runtimeLog(updateJob, message);
      center().finish(updateJob, { exitCode: -1, message: center().redact(message) });
    }
    signal?.throwIfAborted();
    const offline = ['TypeError', 'TimeoutError'].includes(error?.name) || /fetch failed|ENOTFOUND|ECONNREFUSED|ETIMEDOUT/i.test(message);
    console.error(`[update] ${message}`);
    updateNotice({ phase: offline ? 'offline' : 'error', message, automatic: true });
    if (id) runtimeLog(id, `Update check: ${message}. Keeping the installed build.`);
  } finally {
    autoUpdateRunning = false;
    updateSession.queueRestart();
  }
}

/* ---------------- window ---------------- */

function createWindow() {
  win = new BrowserWindow({
    width: 1180,
    height: 740,
    minWidth: 980,
    minHeight: 620,
    frame: false,
    show: false,
    backgroundColor: '#0F0F23',
    webPreferences: {
      preload: path.join(here, 'preload.cjs'),
      contextIsolation: true,
      nodeIntegration: false
    }
  });

  win.once('ready-to-show', () => win.show());
  win.on('show', () => trayController?.update());
  win.on('hide', () => trayController?.update());
  win.on('closed', () => {
    win = null;
    trayController?.update();
  });
  win.on('focus', () => updateSession.focus());
  win.webContents.on('did-start-loading', () => updateSession.pause());
  win.webContents.setWindowOpenHandler(() => ({ action: 'deny' }));
  win.webContents.on('will-navigate', event => event.preventDefault());

  const devUrl = process.env.VITE_DEV_SERVER_URL;
  if (devUrl) {
    win.loadURL(devUrl);
  } else {
    win.loadFile(path.join(here, '..', 'dist', 'index.html'));
  }
}

function latestUpdateAttempt(staged = pendingLauncher()) {
  if (staged) {
    return staged.kind === 'installer'
      ? installerUpdate.lastAttempt(updateWorkDir())
      : launcherUpdate.lastAttempt(updateWorkDir());
  }
  const asar = launcherUpdate.lastAttempt(updateWorkDir());
  const installer = installerUpdate.lastAttempt(updateWorkDir());
  if (!asar) return installer;
  if (!installer) return asar;
  return (asar.attemptedAt ?? 0) >= (installer.attemptedAt ?? 0) ? asar : installer;
}

ipcMain.handle('app:state', () => {
  const staged = pendingLauncher();
  return {
    state: readState(),
    portable,
    account: accountView(),
    credentialStorage: credentials().status(),
    distDir: distDir(),
    jarExists: fs.existsSync(jarPath()),
    install: minecraft.installationStatus(distDir()),
    clientVersion: updater.localVersion(distDir()),
    updateUrl: updateUrl(),
    updateConfigured: Boolean(updateUrl()),
    java: resolveJava(readState().javaPath),
    bundledJava: Boolean(bundledJavaHome()),
    javaRuntime: lastJava,
    runtime: center().snapshot(),
    forge: activeLoader() === 'fabric' ? fabricVulkan.status() : forge.status(),
    mods: mods.list(activeGameDir(), activeLoader()),
    launcherVersion: app.getVersion(),
    launcherPackaged: app.isPackaged,
    pendingLauncher: staged?.version ?? null,
    pendingLauncherKind: staged?.kind ?? (staged ? 'asar' : null),
    updateStatus: latestUpdateStatus,
    updateRevision,
    updateProgress: latestUpdateProgress,
    updateAttempt: latestUpdateAttempt(staged),
    version: app.getVersion(),
    packaged: app.isPackaged
  };
});

ipcMain.handle('app:save', (_event, patch) => mutateData(async () => {
  if (['activeProfile', 'profiles', 'ramMb', 'javaPath', 'loader', 'width', 'height', 'fullscreen'].some(key => Object.hasOwn(patch ?? {}, key))) await snapshotBefore('Before changing settings or profile');
  return writeState(patch ?? {});
}));
ipcMain.handle('profiles:save', (_event, payload) => mutateData(async () => {
  await snapshotBefore('Before saving mod profile');
  const name = profileName(payload?.name);
  const state = readState();
  const current = selectedProfile(state);
  const existing = state.profiles.find(entry => entry.name.toLowerCase() === name.toLowerCase());
  if (!existing) {
    const created = await profileService().change({ operation: 'duplicate', id: current.id, name, instance: current.instance });
    const profiles = created.profiles.map(profile => profile.name === name ? { ...profile, note: String(payload?.note ?? '').slice(0, 512) } : profile);
    const saved = writeState({ profiles, activeProfile: name });
    return { state: saved, mods: mods.list(activeGameDir(saved), activeLoader(saved)) };
  }
  const currentDir = activeGameDir(state, current);
  const existingDir = activeGameDir(state, existing);
  if (existingDir !== currentDir) {
    throw new Error(`"${existing.name}" uses a different game folder. Switch to that profile first or choose a new name.`);
  }
  const inventory = mods.list(currentDir, activeLoader(state, existing));
  const profile = {
    ...existing,
    name: existing.name,
    note: String(payload?.note ?? '').slice(0, 512),
    mods: inventory.mods.filter(entry => entry.enabled).map(entry => entry.name),
    modLocks: await modLocks(inventory)
  };
  const profiles = state.profiles.map(entry => entry.id === existing.id ? profile : entry);
  const saved = writeState({ profiles, activeProfile: profile.name });
  return { state: saved, mods: mods.list(activeGameDir(saved), activeLoader(saved)) };
}));
ipcMain.handle('profiles:change', (_event, payload) => mutateData(async () => {
  const target = readState().profiles.find(profile => profile.id === payload?.id);
  await snapshotBefore('Before profile change', target);
  const state = await profileService().change(payload);
  return { ok: true, state, mods: mods.list(activeGameDir(state), activeLoader(state)) };
}));
ipcMain.handle('profiles:export', async (_event, id) => {
  const result = await dialog.showSaveDialog(win, { title: 'Export profile (no accounts or JARs)',
    defaultPath: 'mixclient-profile.json', filters: [{ name: 'Mix Client profile', extensions: ['json'] }] });
  if (result.canceled || !result.filePath) return { canceled: true };
  return mutateData(async () => {
    const document = await profileService().exportProfile(id);
    atomicBytes(result.filePath, Buffer.from(JSON.stringify(document, null, 2)));
    return { ok: true, message: 'Profile exported without accounts, JARs or a machine-local Java path.' };
  });
});
ipcMain.handle('profiles:open-folder', async (_event, id) => {
  const state = readState();
  const profile = state.profiles.find(profile => profile.id === id);
  if (!profile) throw new Error('That profile no longer exists.');
  const dir = mods.modsDir(activeGameDir(state, profile), activeLoader(state, profile));
  fs.mkdirSync(dir, { recursive: true });
  const error = await shell.openPath(dir);
  if (error) throw new Error(error);
  return { ok: true, message: `Opened ${profile.name}'s mods folder. Add matching JARs here, then select the profile.` };
});
ipcMain.handle('profiles:import', async (_event, payload) => {
  const result = await dialog.showOpenDialog(win, { title: 'Import Mix Client profile', properties: ['openFile'], filters: [{ name: 'Mix Client profile', extensions: ['json'] }] });
  if (result.canceled || !result.filePaths[0]) return { canceled: true };
  return mutateData(async () => {
    const document = JSON.parse(readBounded(result.filePaths[0], 26 * 1024 * 1024).toString('utf8'));
    await snapshotBefore('Before profile import');
    const state = await profileService().change({ operation: 'import', document, name: payload?.name || undefined, instance: payload?.instance });
    return { ok: true, state, mods: mods.list(activeGameDir(state), activeLoader(state)), message: 'Profile imported. Supply matching mod JARs before selecting it. Shared video/keybind options were not overwritten.' };
  });
});
ipcMain.handle('backups:list', () => backups().list());
ipcMain.handle('backups:create', () => mutateData(async () => {
  const entry = await backups().create(backupContext());
  return { ok: true, id: entry.id, ...backups().list() };
}));
ipcMain.handle('backups:restore', (_event, id) => mutateData(async () => {
  const context = backupContext();
  const plan = backups().prepare(id, context);
  for (const lock of plan.backup.profile.modLocks ?? []) {
    const mod = context.mods.mods.find(mod => mod.name.toLowerCase() === lock.name.toLowerCase());
    if (!mod || await fileDigest(path.join(context.mods.dir, mod.file), 'sha256') !== lock.sha256) throw new Error(`Restore needs the original ${lock.name}. Re-add the exact JAR before restoring; no settings were changed.`);
  }
  const result = await dialog.showMessageBox(win, { type: 'warning', title: 'Restore snapshot?', buttons: ['Cancel', 'Restore'], defaultId: 0, cancelId: 0,
    message: `Restore ${context.profile.name}?`, detail: 'This replaces its HUD profile, shared keybind/video options and saved runtime/mod selection. Accounts, worlds and mod JAR contents are not replaced. A recovery snapshot is created first.' });
  if (result.response !== 1) return { ok: false, canceled: true };
  await backups().create(context, 'Before restore — recovery snapshot', { protect: [id] });
  const previous = readState();
  const selection = context.mods.mods.filter(mod => mod.enabled).map(mod => mod.name);
  const state = backups().restore(plan, context, backup => {
    try {
      mods.applySelection(backup.profile.mods ?? [], context.gameDir, context.loader);
      return writeState({ ...backup.defaults, profiles: previous.profiles.map(profile => profile.id === context.profile.id
        ? { ...backup.profile, id: profile.id, name: profile.name, instance: profile.instance } : profile) });
    } catch (error) { mods.applySelection(selection, context.gameDir, context.loader); throw error; }
  });
  return { ok: true, state, mods: mods.list(context.gameDir, activeLoader(state)), ...backups().list() };
}));
ipcMain.handle('auth:begin', () => beginLogin());
ipcMain.handle('auth:offline', (_event, username) => loginOffline(username));
ipcMain.handle('accounts:list', () => accountsView());
ipcMain.handle('accounts:add-offline', (_event, name) => addOfflineAccount(name));
ipcMain.handle('accounts:select', (_event, id) => selectAccount(id));
ipcMain.handle('accounts:remove', (_event, id) => removeAccount(id));
ipcMain.handle('auth:cancel', () => cancelLogin());
ipcMain.handle('auth:signout', () => signOut());
ipcMain.handle('game:launch', (_event, options) => launch(options ?? {}));
ipcMain.handle('runtime:state', () => center().snapshot());
ipcMain.handle('runtime:cancel', () => cancelRuntime());
ipcMain.handle('runtime:verify', (_event, payload) => verifyFiles({ repair: payload?.repair === true }));
ipcMain.handle('runtime:export', async () => {
  const result = await dialog.showSaveDialog(win, { title: 'Export local diagnostics',
    defaultPath: 'mixclient-diagnostics.json', filters: [{ name: 'JSON report', extensions: ['json'] }] });
  if (result.canceled || !result.filePath) return { ok: false, cancelled: true };
  try {
    const report = center().exportReport({ clientVersion: updater.localVersion(distDir()), launcherVersion: app.getVersion(), java: lastJava });
    let json = JSON.stringify(report, null, 2);
    for (const value of [app.getPath('home'), process.env.APPDATA].filter(Boolean)) json = json.split(JSON.stringify(value).slice(1, -1)).join('<user-data>');
    fs.writeFileSync(result.filePath, json, { encoding: 'utf8', mode: 0o600 });
    return { ok: true, message: 'Diagnostics exported locally. No upload was performed.' };
  } catch (error) { return { ok: false, message: center().redact(String(error?.message ?? error)) }; }
});
ipcMain.handle('install:ensure', async () => {
  return verifyFiles({ repair: true });
});
ipcMain.handle('update:check', async () => {
  try {
    return await checkUpdate();
  } catch (error) {
    return { ok: false, message: String(error.message ?? error) };
  }
});
ipcMain.handle('update:ready', () => {
  updateSession.ready();
  return updateSnapshot();
});
ipcMain.handle('update:state', () => updateSnapshot());
ipcMain.handle('update:apply', async (_event, payload) => {
  try {
    return await applyUpdate(payload);
  } catch (error) {
    return { ok: false, message: String(error.message ?? error) };
  }
});
ipcMain.handle('update:restart', async () => {
  try {
    return await restartToUpdate();
  } catch (error) {
    return { ok: false, message: String(error.message ?? error) };
  }
});

ipcMain.handle('servers:list', () => servers().list());
ipcMain.handle('servers:change', (_event, payload) => mutateData(async () => servers().change(payload)));
ipcMain.handle('servers:status', (_event, payload) => {
  if (payload?.id) {
    const entry = servers().list().favorites.find(entry => entry.id === payload.id);
    if (!entry) throw new Error('That saved server no longer exists.');
    return serverStatus.check(entry.address);
  }
  return serverStatus.check(payload?.address);
});
ipcMain.handle('servers:connect', async (_event, payload) => {
  try {
    const connection = servers().connection(payload);
    if (connection.profile && connection.profile !== readState().activeProfile) {
      await mutateData(async () => {
        await snapshotBefore('Before Quick Connect profile switch');
        writeState({ activeProfile: connection.profile });
      });
    }
    return await launch(connection);
  }
  catch (error) { return { ok: false, message: error.message }; }
});

/* ---------------- wardrobe ---------------- */

ipcMain.handle('skin:account', async (_event, username) => {
  try {
    return await skins.accountSkin(app.getPath('userData'), username || readState().username);
  } catch {
    return null;
  }
});

ipcMain.handle('skin:local', () => skins.listLocal(app.getPath('userData')));

ipcMain.handle('skin:add', async () => {
  const result = await dialog.showOpenDialog(win, {
    title: 'Add a skin',
    filters: [{ name: 'Minecraft skin (64×64 PNG)', extensions: ['png'] }],
    properties: ['openFile']
  });
  if (result.canceled || !result.filePaths[0]) {
    return { ok: false, skins: skins.listLocal(app.getPath('userData')) };
  }
  let added = null;
  try {
    added = skins.addLocal(app.getPath('userData'), result.filePaths[0]);
  } catch (error) {
    return { ok: false, message: String(error.message ?? error), skins: skins.listLocal(app.getPath('userData')) };
  }
  return { ok: true, added, skins: skins.listLocal(app.getPath('userData')) };
});

ipcMain.handle('app:open-dir', (_event, target) => {
  if (target === 'minecraft') {
    return shell.openPath(minecraft.minecraftDir());
  }
  if (target === 'game') {
    fs.mkdirSync(activeGameDir(), { recursive: true });
    return shell.openPath(activeGameDir());
  }
  if (target === 'logs') {
    const dir = path.join(minecraft.dataDir(), 'logs');
    fs.mkdirSync(dir, { recursive: true });
    return shell.openPath(dir);
  }
  if (target === 'updates') {
    fs.mkdirSync(updateWorkDir(), { recursive: true });
    return shell.openPath(updateWorkDir());
  }
  if (target === 'mods') {
    const dir = mods.modsDir(activeGameDir(), activeLoader());
    fs.mkdirSync(dir, { recursive: true });
    return shell.openPath(dir);
  }
  return shell.openPath(distDir());
});

/* ---------------- mods ---------------- */

ipcMain.handle('mods:list', () => mods.list(activeGameDir(), activeLoader()));
ipcMain.handle('mods:check', () => mutateData(async () => {
  const state = readState();
  const profile = selectedProfile(state);
  const loader = activeLoader(state, profile);
  const inventory = mods.list(activeGameDir(state), loader);
  const compatibility = await inspectCompatibility(inventory, { loader, locks: profile.modLocks ?? [] });
  return { ok: true, ...inventory, compatibility };
}));
ipcMain.handle('mods:add', async () => {
  if (gameBusy()) return { ok: false, message: 'Close Minecraft before changing mods.' };
  const loader = activeLoader();
  const label = loader === 'fabric' ? 'Fabric' : 'Forge';
  const result = await dialog.showOpenDialog(win, {
    title: `Add ${label} mods`,
    buttonLabel: 'Add',
    properties: ['openFile', 'multiSelections'],
    filters: [{ name: `${label} mods`, extensions: ['jar'] }]
  });
  if (result.canceled || result.filePaths.length === 0) {
    return { ok: false, canceled: true };
  }
  return mutateData(async () => { await snapshotBefore('Before changing mods'); return mods.add(result.filePaths, activeGameDir(), activeLoader()); });
});
ipcMain.handle('mods:add-files', (_event, paths) => {
  if (!Array.isArray(paths) || paths.length === 0) return { ok: false, canceled: true };
  const cleaned = paths.filter(entry => typeof entry === 'string' && entry.trim()).slice(0, 50);
  if (!cleaned.length) return { ok: false, message: 'Drop one or more .jar mod files.' };
  return mutateData(async () => { await snapshotBefore('Before changing mods'); return mods.add(cleaned, activeGameDir(), activeLoader()); });
});
ipcMain.handle('mods:toggle', (_event, payload) => mutateData(async () => {
  await snapshotBefore('Before changing mods');
  return mods.setEnabled(payload?.file ?? '', payload?.enabled === true, activeGameDir(), activeLoader());
}));
ipcMain.handle('mods:remove', (_event, file) => mutateData(async () => {
  await snapshotBefore('Before changing mods');
  return mods.remove(file, activeGameDir(), activeLoader());
}));
ipcMain.handle('mods:reveal', (_event, file) => {
  const full = path.join(mods.modsDir(activeGameDir(), activeLoader()), path.basename(file ?? ''));
  if (fs.existsSync(full)) {
    shell.showItemInFolder(full);
  }
});
ipcMain.handle('mods:modrinth-search', async (_event, payload) => {
  try {
    return await modrinth.searchMods(payload?.query ?? '', {
      sort: payload?.sort,
      offset: payload?.offset,
      limit: payload?.limit,
      loader: activeLoader()
    });
  } catch (error) {
    return { ok: false, hits: [], totalHits: 0, message: String(error?.message ?? error) };
  }
});
ipcMain.handle('mods:modrinth-versions', async (_event, payload) => {
  try {
    const versions = await modrinth.projectVersions(payload?.projectId, { loader: activeLoader() });
    return { ok: true, versions };
  } catch (error) {
    return { ok: false, versions: [], message: String(error?.message ?? error) };
  }
});
ipcMain.handle('mods:modrinth-install', (_event, payload) => mutateData(async () => {
  await snapshotBefore('Before installing Modrinth mod');
  return modrinth.installMod({
    projectId: payload?.projectId,
    versionId: payload?.versionId,
    gameDir: activeGameDir(),
    loader: activeLoader()
  });
}));

ipcMain.handle('forge:status', () => (activeLoader() === 'fabric' ? fabricVulkan.status() : forge.status()));
ipcMain.handle('forge:ensure', async () => {
  return verifyFiles({ repair: true });
});
ipcMain.handle('app:open-url', (_event, url) => {
  if (typeof url !== 'string') return null;
  let parsed;
  try {
    parsed = new URL(url);
  } catch {
    return null;
  }
  if (parsed.protocol === 'https:' && !parsed.username && !parsed.password) {
    return shell.openExternal(parsed.toString());
  }
  return null;
});
ipcMain.handle('app:window', (_event, action) => {
  if (!win) {
    return;
  }
  if (action === 'minimize') {
    win.minimize();
  } else if (action === 'maximize') {
    win.isMaximized() ? win.unmaximize() : win.maximize();
  } else if (action === 'close') {
    win.close();
  }
});

app.whenReady().then(() => {
  if (app.isPackaged) {
    try {
      installerUpdate.confirmInstalled(updateWorkDir(), app.getVersion(), installedRuntime(process.resourcesPath));
      const staged = launcherUpdate.pending(updateWorkDir());
      if (staged && !updater.isNewer(app.getVersion(), staged.version)) launcherUpdate.clear(updateWorkDir());
    } catch (error) { console.error('Could not reconcile launcher update:', error.message); }
  }
  try {
    /* a token left behind by a build that still wrote launch.json */
    fs.rmSync(legacyLaunchFile(), { force: true });
  } catch {
    /* read-only user data: nothing to clean up then */
  }
  createWindow();
  initTray();
  // The renderer calls update:ready after subscribing, so no progress is lost.
});

app.on('window-all-closed', () => {
  if (process.platform !== 'darwin') {
    app.quit();
  }
});
app.on('will-quit', () => {
  trayController?.destroy();
  updateSession.dispose();
});

/* A staged launcher build is installed on the way out: the helper waits for
   this process to disappear, then swaps app.asar. The "Restart & update"
   button has already spawned it, hence the flag. */
app.on('before-quit', event => {
  if (restarting || quittingForUpdate || gameBusy() || autoUpdateRunning || updateApplying || readState().autoUpdateLauncher === false) {
    return;
  }
  const staged = pendingLauncher();
  if (!staged || launcherAttempted(staged)) {
    return;
  }
  event.preventDefault();
  quittingForUpdate = true;
  const apply = staged.kind === 'installer' ? installerUpdate.applyOnQuit : launcherUpdate.applyOnQuit;
  apply({
    workDir: updateWorkDir(),
    targetDir: process.resourcesPath,
    exe: process.execPath,
    relaunch: false
  }).then(result => {
    if (result.ok) updateNotice({ phase: 'launcher-installing', version: result.version });
    app.quit();
  }).catch(error => {
    console.error('Could not prepare launcher update:', error.message);
    app.quit();
  });
});

app.on('activate', () => {
  if (BrowserWindow.getAllWindows().length === 0) {
    createWindow();
  } else {
    hiddenForGame = false;
    win?.show();
  }
});
