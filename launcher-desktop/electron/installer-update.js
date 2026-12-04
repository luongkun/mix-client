import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { spawn } from 'node:child_process';
import { setTimeout as delay } from 'node:timers/promises';
import { downloadFile, fileMatches, validateDownloadUrl } from './downloads.js';
import { atomicBytes, localFile, readBounded } from './safe-files.js';
import { isNewer } from './update.js';

const PENDING = 'installer-pending.json';
const ATTEMPT = 'installer-attempt.json';
export const logPath = workDir => path.join(workDir, 'apply-installer.log');

function entry(value) {
  if (!value || !/^\d+(?:\.\d+){0,2}(?:[-+][\w.+-]+)?$/.test(value.version ?? '')
      || !/^[0-9a-f]{64}$/.test(value.sha256 ?? '') || !Number.isSafeInteger(value.size) || value.size <= 0) {
    throw new Error('Invalid staged installer metadata.');
  }
  return value;
}

export function pending(workDir) {
  try {
    const value = entry(JSON.parse(readBounded(path.join(workDir, PENDING), 8192)));
    const file = localFile(workDir, `installers/${value.sha256}.exe`);
    const stat = fs.statSync(file);
    if (value.file !== file || !stat.isFile() || stat.size !== value.size) return null;
    return { ...value, kind: 'installer', file };
  } catch { return null; }
}

export function lastAttempt(workDir) {
  try { return entry(JSON.parse(readBounded(path.join(workDir, ATTEMPT), 16384))); }
  catch { return null; }
}

export function attempted(workDir, update = pending(workDir)) {
  const previous = lastAttempt(workDir);
  return Boolean(previous && update && previous.version === update.version && previous.sha256 === update.sha256);
}

export function clear(workDir) {
  const staged = pending(workDir);
  fs.rmSync(path.join(workDir, PENDING), { force: true });
  if (staged) { try { fs.rmSync(staged.file, { force: true }); } catch { /* a running installer keeps its executable */ } }
}

export function confirmInstalled(workDir, currentVersion, runtime = {}) {
  const update = pending(workDir);
  if (!update || (update.version !== currentVersion && !isNewer(update.version, currentVersion))) return;
  if (update.runtime && Object.entries(update.runtime).some(([key, value]) => runtime[key] !== value)) return;
  const previous = lastAttempt(workDir);
  if (previous?.sha256 === update.sha256) atomicBytes(path.join(workDir, ATTEMPT), JSON.stringify({ ...previous, phase: 'confirmed', confirmedAt: Date.now() }));
  fs.rmSync(path.join(workDir, PENDING), { force: true });
  try { fs.rmSync(update.file, { force: true }); } catch { /* NSIS may still hold its own executable. */ }
}

export async function stage({ version, installer, runtime, workDir, signal, onProgress = () => {} }) {
  validateDownloadUrl(installer.url);
  const state = entry({ version, sha256: installer.sha256, size: installer.size });
  const file = localFile(workDir, `installers/${state.sha256}.exe`);
  await downloadFile(installer.url, file, { sha256: state.sha256, size: state.size, signal,
    onProgress: value => onProgress({ done: 0, total: 1, label: `Downloading launcher ${version} installer`,
      bytes: value.current, totalBytes: value.total, rate: value.rate, stage: value.stage }) });
  signal?.throwIfAborted();
  const staged = { ...state, ...(runtime ? { runtime } : {}), file, stagedAt: Date.now(), kind: 'installer' };
  atomicBytes(path.join(workDir, PENDING), JSON.stringify(staged));
  onProgress({ done: 1, total: 1, label: `Launcher ${version} installer is ready` });
  return staged;
}

export function installerArguments(installDir, relaunch = false) {
  if (!path.isAbsolute(installDir) || /[\r\n"]/.test(installDir)) throw new Error('Invalid launcher installation directory.');
  // electron-builder NSIS, not Tauri: /D must be last and must not be quoted.
  return ['/S', '--updated', '/currentuser', '--keep-shortcuts', ...(relaunch ? ['--force-run'] : []), `/D=${installDir}`];
}

// PowerShell outlives the app without keeping the installed Electron EXE locked.
// It checks the downloaded bytes again after the app has released its files.
const HELPER_SOURCE = `param([Parameter(Mandatory=$true)][string]$ConfigFile)
$ErrorActionPreference = 'Stop'
$config = Get-Content -LiteralPath $ConfigFile -Raw -Encoding UTF8 | ConvertFrom-Json
$utf8 = New-Object System.Text.UTF8Encoding($false)
function Log([string]$line) {
  try { [System.IO.File]::AppendAllText($config.logFile, ('[' + [DateTime]::UtcNow.ToString('o') + '] ' + $line + [Environment]::NewLine), $utf8) } catch {}
}
function Record([string]$phase, [string]$message) {
  $record = @{version=$config.version; sha256=$config.sha256; size=$config.size; phase=$phase; message=$message; helperPid=$PID; attemptedAt=[DateTimeOffset]::UtcNow.ToUnixTimeMilliseconds()}
  $temp = $config.attemptFile + '.tmp'
  [System.IO.File]::WriteAllText($temp, ($record | ConvertTo-Json -Compress), $utf8)
  Move-Item -LiteralPath $temp -Destination $config.attemptFile -Force
}
Log ('helper ready for launcher ' + $config.version)
Record 'queued' 'Waiting for the launcher to close.'
[System.IO.File]::WriteAllText($config.readyFile, $config.token, $utf8)
try {
  $deadline = [DateTime]::UtcNow.AddSeconds(60)
  while (Get-Process -Id $config.pid -ErrorAction SilentlyContinue) {
    if ([DateTime]::UtcNow -ge $deadline) { throw 'The launcher did not close within 60 seconds.' }
    Start-Sleep -Milliseconds 200
  }
  $file = Get-Item -LiteralPath $config.installer
  if ($file.Length -ne $config.size) { throw 'Staged installer size mismatch.' }
  if ((Get-FileHash -LiteralPath $config.installer -Algorithm SHA256).Hash.ToLowerInvariant() -ne $config.sha256) { throw 'Staged installer SHA-256 mismatch.' }
  Record 'installing' 'Starting the verified installer.'
  Log ('starting installer for ' + $config.version)
  $install = Start-Process -FilePath $config.installer -ArgumentList $config.installerArgs -PassThru
  if (-not $install.WaitForExit(180000)) { throw 'The installer is still running after three minutes. No automatic retry will be started.' }
  if ($install.ExitCode -ne 0) { throw ('Installer exited with code ' + $install.ExitCode + '.') }
  Record 'installed' 'Installer completed. Waiting for the updated launcher to confirm its version.'
  Log ('installer completed for ' + $config.version)
} catch {
  $message = $_.Exception.Message
  try { Record 'failed' $message } catch {}
  Log ('update failed: ' + $message)
  if ($config.relaunch -and (Test-Path -LiteralPath $config.exe)) {
    try { Start-Process -FilePath $config.exe -ArgumentList '--update-recovery' | Out-Null } catch { Log 'Could not reopen the launcher.' }
  }
  exit 1
}
`;

export async function applyOnQuit({ workDir, exe, relaunch = false, retry = false, pid = process.pid }) {
  if (process.platform !== 'win32') return { ok: false, message: 'Installer updates require Windows.' };
  const state = pending(workDir);
  if (!state) return { ok: false, message: 'No verified launcher installer is staged.' };
  const previous = lastAttempt(workDir);
  if (['queued', 'installing'].includes(previous?.phase) && Number.isSafeInteger(previous.helperPid) && previous.helperPid > 0) {
    let alive = false;
    try { process.kill(previous.helperPid, 0); alive = true; } catch { /* exited helper */ }
    if (alive) return { ok: false, message: 'A launcher installer helper is already running. Wait for it to finish.', log: logPath(workDir) };
  }
  if (!retry && attempted(workDir, state)) return { ok: false, message: 'This installer was already attempted. Use Restart & update to retry explicitly.', log: logPath(workDir) };
  if (!await fileMatches(state.file, { sha256: state.sha256, size: state.size })) {
    return { ok: false, message: 'The staged installer has changed. Download the update again.' };
  }
  const helper = localFile(workDir, 'apply-installer.ps1');
  atomicBytes(helper, HELPER_SOURCE);
  const token = crypto.randomUUID();
  const readyFile = localFile(workDir, `installer-ready-${token}`);
  const configFile = localFile(workDir, 'apply-installer.json');
  atomicBytes(configFile, JSON.stringify({ ...state, installer: state.file, pid, exe, relaunch, token, readyFile,
    installerArgs: installerArguments(path.dirname(exe), relaunch), attemptFile: path.join(workDir, ATTEMPT), logFile: logPath(workDir) }));
  const powershell = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32/WindowsPowerShell/v1.0/powershell.exe');
  const commandShell = path.join(process.env.SystemRoot || 'C:\\Windows', 'System32/cmd.exe');
  const command = `""${powershell}" -NoProfile -NonInteractive -ExecutionPolicy Bypass -File .\\apply-installer.ps1 -ConfigFile .\\apply-installer.json"`;
  const log = fs.openSync(path.join(workDir, 'installer-helper-output.log'), 'a');
  let child;
  try {
    // cmd supports DETACHED_PROCESS and starts PowerShell normally. This two-hop
    // handoff also escapes Electron/libuv's kill-on-parent-exit child job.
    // User-controlled directory names stay in cwd, never in a shell command.
    child = spawn(commandShell, ['/d', '/s', '/c', command], {
      cwd: workDir, detached: true, windowsVerbatimArguments: true,
      stdio: ['ignore', log, log], windowsHide: true
    });
  } finally { fs.closeSync(log); }
  let failure;
  child.once('error', error => { failure = error; });
  child.once('exit', code => { if (code !== 0) failure = new Error(`Installer helper exited with code ${code}. See the update log.`); });
  child.unref();
  const deadline = Date.now() + 15000;
  while (Date.now() < deadline && !failure && !fs.existsSync(readyFile)) await delay(50);
  if (failure || !fs.existsSync(readyFile) || fs.readFileSync(readyFile, 'utf8') !== token) {
    return { ok: false, message: `Could not start the installer helper${failure ? ': ' + failure.message : '.'}`, log: logPath(workDir) };
  }
  fs.rmSync(readyFile, { force: true });
  return { ok: true, version: state.version, log: logPath(workDir) };
}
