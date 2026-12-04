import { Minus, Plus, Settings, Square, User, X, Zap } from 'lucide-react';
import SkinAvatar from './SkinAvatar';

/* Frameless desktop top bar: draggable title region, active player chip,
   quick utility buttons, and native-feeling window controls. */

type Props = {
  title: string;
  account?: { name: string; mode?: string } | null;
  skin?: string | null;
  onMinimize: () => void;
  onMaximize?: () => void;
  onClose: () => void;
  onCreate?: () => void;
  onSettings?: () => void;
  onQuickLaunch?: () => void;
  onOpenAccounts?: () => void;
};

export default function TopBar({
  title,
  account,
  skin = null,
  onMinimize,
  onMaximize,
  onClose,
  onCreate,
  onSettings,
  onQuickLaunch,
  onOpenAccounts
}: Props) {
  return (
    <header className="drag-region flex h-16 flex-none items-center gap-4 pl-5 pr-3">
      <div className="flex items-center gap-3">
        <span className="grid h-9 w-9 place-items-center rounded-xl border border-line bg-surface shadow-[0_0_24px_-10px_rgba(var(--glow-rgb),0.55)]">
          <img src="./assets/mix-logo.svg" alt="" draggable={false} className="h-[22px] w-[22px]" />
        </span>
        <div className="flex flex-col">
          <h1 className="page-title text-ink">{title}</h1>
        </div>
      </div>

      <div className="flex-1" />

      {onOpenAccounts ? (
        <button
          type="button"
          onClick={onOpenAccounts}
          title={account ? `${account.name} (${account.mode === 'offline' ? 'Offline' : 'Microsoft'})` : 'Sign in'}
          className="no-drag hidden h-9 items-center gap-2 rounded-full border border-line bg-surface pl-1.5 pr-3 text-[12px] font-medium text-ink-2 transition hover:border-white/15 hover:bg-elevated hover:text-ink min-[860px]:inline-flex"
        >
          {account ? (
            <>
              <SkinAvatar skin={skin} size={22} className="rounded-full ring-1 ring-white/15" />
              <span className="max-w-28 truncate text-ink">{account.name}</span>
              <span
                aria-hidden="true"
                className={`h-1.5 w-1.5 rounded-full ${
                  account.mode === 'offline' ? 'bg-amber-300/80' : 'bg-emerald-400'
                }`}
              />
            </>
          ) : (
            <>
              <span className="grid h-[22px] w-[22px] place-items-center rounded-full bg-elevated text-ink-3">
                <User size={12} aria-hidden="true" />
              </span>
              <span>Sign in</span>
            </>
          )}
        </button>
      ) : null}

      <div className="no-drag flex items-center gap-1">
        <button
          type="button"
          onClick={onQuickLaunch}
          title="Quick launch"
          aria-label="Quick launch"
          className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-elevated hover:text-accent active:scale-95"
        >
          <Zap size={16} strokeWidth={1.6} />
        </button>
        <button
          type="button"
          onClick={onCreate}
          title="Create profile"
          aria-label="Create profile"
          className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-elevated hover:text-ink active:scale-95"
        >
          <Plus size={16} strokeWidth={1.6} />
        </button>
        <button
          type="button"
          onClick={onSettings}
          title="Settings"
          aria-label="Settings"
          className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-elevated hover:text-ink active:scale-95"
        >
          <Settings size={16} strokeWidth={1.6} />
        </button>
        <span className="mx-1 h-5 w-px bg-line" />
      </div>

      <div className="no-drag flex items-center gap-1">
        <button
          type="button"
          onClick={onMinimize}
          aria-label="Minimize"
          className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-elevated hover:text-ink active:scale-95"
        >
          <Minus size={15} strokeWidth={1.6} />
        </button>
        {onMaximize ? (
          <button
            type="button"
            onClick={onMaximize}
            aria-label="Maximize"
            className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-elevated hover:text-ink active:scale-95"
          >
            <Square size={12.5} strokeWidth={1.7} />
          </button>
        ) : null}
        <button
          type="button"
          onClick={onClose}
          aria-label="Close"
          className="grid h-8 w-8 place-items-center rounded-lg text-ink-2 transition hover:bg-[#e0313f] hover:text-white active:scale-95"
        >
          <X size={16} strokeWidth={1.6} />
        </button>
      </div>
    </header>
  );
}
