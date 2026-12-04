# Updater flow reference audit — 2026-12-04

Read directly from the requested `lukalul` repositories. GitHub main HEADs
matched these local read-only reference checkouts at audit time:

| Repository | Commit | Relevant code |
| --- | --- | --- |
| `lukalul/luka-launcher` | `c78d715a7942a570ee842384f60eddcb09bdcdb6` | `src/lib/state.svelte.ts:55–107`, `src-tauri/src/lib.rs:195–225`, `src-tauri/src/selfupdate.rs:47–71` |
| `lukalul/luka-client` | `22c7012369b36e3490e7d8e0923a9fe87b04c6e8` | `luka-launcher/src/dev/luka/launcher/Updater.java:26–48`, `LauncherFrame.java:394–423`, `Boot.java` |
| `lukalul/OneLauncher` | `e2447fcf2c1a22598c2277233684cb7907b84106` | `packages/oneclient_app/src/updater.rs:78–100,160–205` |

## What the references actually do

- **Luka Tauri:** load the manifest at startup after registering event listeners;
  a newer launcher immediately triggers `updateLauncher` when idle. It shows
  an update notification, downloads/checks the installer, starts NSIS in silent
  update/relaunch mode, then exits the old process. `launcherUpdateTried` prevents
  repeatedly retrying a version that did not take. Its launcher download callback
  discards byte progress: a percent modal is a Mix requirement, not an exact
  copy of Luka's existing notification.
- **Luka Java:** `Updater.check` stages a changed launcher JAR then calls
  `listener.restart()` immediately. `prepareGame` checks this before game-file
  preparation. A separate small bootstrap JAR avoids retaining a launcher JAR
  lock; a failed-update marker prevents a restart loop.
- **The requested OneLauncher fork:** automatic installation bypasses the prompt
  when enabled. It emits byte progress under one operation ID, installs the
  verified download, and turns the same progress card into its finished state.
  This module ends with “restart to apply”; it does not explicitly call relaunch.
  Do not claim all three implementations have an identical modal/restart API.

## Mix 1.9.20 adaptation

Keep Electron/React, existing settings and the signed Mix feed. Adopt Luka's
automatic launcher-first handoff/reopen, plus OneLauncher's streamed progress.
The requested UI is a persistent, accessible modal: download percent, byte
counts/rate, verification, countdown and automatic restart. Main owns scheduling;
renderer subscriptions and a revisioned snapshot prevent missed startup events.

Defer while Minecraft or maintenance is active. Resume after the lock releases.
Record attempted ASAR and installer handoffs so a failed application does not
restart indefinitely. Preserve staging and expose an explicit retry/log action.

NSIS switches are **not portable between frameworks**. Luka Tauri's
`/S /UPDATE /R` is not electron-builder's interface. Mix retains its verified
`/S --updated /currentuser --keep-shortcuts --force-run /D=...` handoff, with
the unquoted target directory last. Portable builds never use NSIS.

The old installed 1.9.18 helper cannot acquire new UI or its `noAsar` fix from
a manifest alone. A hotfix publication and a successful migration of that old
installation are separate verification steps. Do not report the installed
application repaired merely because source tests or public asset checks pass.

## Isolated checks

- `npm run test:regression`: updater/session, stale IPC, game/data locks, first
  launcher handoff, runtime compatibility, retry-ledger and broader regressions.
- `npm run test:updater`: signed feed/generator tests; real Electron ASAR fixture
  automatic countdown → parent exit → hash-verified swap → new-version reopen;
  independent PowerShell/installer-helper test using an inert compiled EXE.
- `tools/regression/updater-ui.mjs`: no-click modal, byte progress, countdown,
  errors/logs, game deferral, reload/late-snapshot recovery and three window sizes.

No product installer, release publication or installed-app mutation is performed
by these tests. A real NSIS upgrade still requires an isolated machine/VM.
