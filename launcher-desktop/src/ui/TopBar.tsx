import { Minus, Settings, Square, User, X } from 'lucide-react';
import SkinAvatar from './SkinAvatar';
import BadgeChip from './BadgeChip';

/* Launcher destinations, in the order they sit in the bar. Versions is a
   first-class tab now: it is where the Minecraft game build is picked,
   so it should not be buried behind a menu. The pack editor lives in Mods, the
   recovery points in Backup & Restore, and Launch Center is reached from the
   Home footer while a job is running. */
const PAGES = [
  { id: 'home', label: 'Home' },
  { id: 'versions', label: 'Versions' },
  { id: 'mods', label: 'Mods' },
  { id: 'wardrobe', label: 'Wardrobe' }
];

type Props = {
  page: string;
  account?: { name: string; mode?: string } | null;
  skin?: string | null;
  badge?: string | null;
  onNavigate: (page: string) => void;
  onMinimize: () => void;
  onMaximize?: () => void;
  onClose: () => void;
  onSettings?: () => void;
  onOpenAccounts?: () => void;
};

export default function TopBar({
  page, account, skin = null, badge = null, onNavigate, onMinimize, onMaximize,
  onClose, onSettings, onOpenAccounts
}: Props) {
  return (
    <header className="launcher-topbar drag-region">
      <button type="button" onClick={() => onNavigate('home')} aria-label="Mix Client home" className="launcher-brand no-drag">
        <span className="launcher-brand-icon"><img src="./assets/mix-logo.svg" alt="" draggable={false} /></span>
        <span className="launcher-wordmark">MIX<span>CLIENT</span></span>
      </button>

      {/* No no-drag on the nav itself: its empty flex area is the main
          window-drag surface. The link/utilities clusters opt out in CSS. */}
      <nav aria-label="Main navigation" className="launcher-navigation">
        <div className="launcher-nav-links">
          {PAGES.map(item => (
            <button key={item.id} type="button" onClick={() => onNavigate(item.id)}
              aria-current={page === item.id ? 'page' : undefined}
              className={`launcher-nav-link ${page === item.id ? 'is-active' : ''}`}>
              {item.label}
            </button>
          ))}
        </div>

        <div className="launcher-utilities">
          {onOpenAccounts ? <button type="button" aria-label="Account" aria-current={page === 'account' ? 'page' : undefined}
            onClick={onOpenAccounts} className={`launcher-account ${page === 'account' ? 'is-active' : ''}`}
            title={account ? `${account.name} · ${account.mode === 'offline' ? 'Offline account' : 'Microsoft account'}` : 'Choose an account'}>
            {account ? <SkinAvatar skin={skin} size={26} className="rounded-lg" /> : <span className="launcher-account-placeholder"><User size={16} aria-hidden="true" /></span>}
            <span className="launcher-account-name">{account?.name ?? 'Sign in'}</span>
            {account ? <BadgeChip id={badge} size={15} /> : null}
          </button> : null}
          {onSettings ? <button type="button" aria-label="Settings" aria-current={page === 'settings' ? 'page' : undefined}
            title="Settings & appearance" onClick={onSettings}
            className={`launcher-icon-button ${page === 'settings' ? 'is-active' : ''}`}>
            <Settings size={18} strokeWidth={1.7} aria-hidden="true" />
          </button> : null}
        </div>
      </nav>

      <div className="launcher-window-controls no-drag">
        <button type="button" onClick={onMinimize} aria-label="Minimize" className="launcher-window-button"><Minus size={15} aria-hidden="true" /></button>
        {onMaximize ? <button type="button" onClick={onMaximize} aria-label="Maximize" className="launcher-window-button"><Square size={12} aria-hidden="true" /></button> : null}
        <button type="button" onClick={onClose} aria-label="Close" className="launcher-window-button launcher-window-close"><X size={17} aria-hidden="true" /></button>
      </div>
    </header>
  );
}
