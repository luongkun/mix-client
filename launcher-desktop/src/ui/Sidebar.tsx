import {
  Archive,
  Boxes,
  Cog,
  Compass,
  FolderCog,
  Home,
  Layers,
  Shirt,
  Terminal,
  User
} from 'lucide-react';

/* Floating glass pill sidebar: only live, usable destinations so the rail
   fits cleanly on every supported window height without clipping. */

type Item = {
  id: string;
  label: string;
  Icon: typeof Home;
};

const MAIN: Item[] = [
  { id: 'home', label: 'Home', Icon: Home },
  { id: 'launch-center', label: 'Launch Center', Icon: Terminal },
  { id: 'profiles', label: 'Profiles', Icon: FolderCog },
  { id: 'versions', label: 'Versions', Icon: Layers },
  { id: 'mods', label: 'Mods', Icon: Boxes },
  { id: 'servers', label: 'Servers', Icon: Compass },
  { id: 'wardrobe', label: 'Wardrobe', Icon: Shirt },
  { id: 'backups', label: 'Backup & Restore', Icon: Archive }
];

const SYSTEM: Item[] = [
  { id: 'settings', label: 'Settings', Icon: Cog },
  { id: 'account', label: 'Account', Icon: User }
];

type Props = {
  page: string;
  onNavigate: (id: string) => void;
};

function RailButton({ item, active, onNavigate }: { item: Item; active: boolean; onNavigate: (id: string) => void }) {
  const { Icon, label, id } = item;
  return (
    <div className="group relative flex items-center">
      {active ? (
        <span
          aria-hidden="true"
          className="absolute -left-[7px] h-4 w-[3px] rounded-full bg-accent shadow-[0_0_10px_rgba(var(--accent-rgb),0.85)]"
        />
      ) : null}
      <button
        type="button"
        aria-label={label}
        aria-current={active ? 'page' : undefined}
        onClick={() => onNavigate(id)}
        className={`grid h-9 w-9 place-items-center rounded-full transition duration-150 active:scale-95 ${
          active
            ? 'bg-accent-soft text-accent shadow-[inset_0_1px_0_rgba(255,255,255,0.16),0_0_18px_-6px_rgba(var(--glow-rgb),0.75)] ring-1 ring-accent/30'
            : 'text-ink-2 hover:bg-elevated hover:text-ink'
        }`}
      >
        <Icon size={17.5} strokeWidth={active ? 1.85 : 1.55} aria-hidden="true" />
      </button>
      <span
        role="presentation"
        className="pointer-events-none invisible absolute left-[calc(100%+10px)] z-40 whitespace-nowrap rounded-lg border border-line bg-[#111116]/95 px-2.5 py-1 text-[11.5px] font-medium text-ink opacity-0 shadow-xl backdrop-blur-md transition duration-150 group-hover:visible group-hover:translate-x-0.5 group-hover:opacity-100 group-focus-within:visible group-focus-within:opacity-100"
      >
        {label}
      </span>
    </div>
  );
}

export default function Sidebar({ page, onNavigate }: Props) {
  return (
    <nav
      aria-label="Main navigation"
      className="ml-4 flex h-full w-14 flex-none flex-col items-center justify-between gap-2 pb-3 pt-1"
    >
      <div className="flex w-13 flex-none flex-col items-center gap-0.5 rounded-[26px] border border-line bg-surface py-1.5">
        {MAIN.map((item) => (
          <RailButton key={item.id} item={item} active={page === item.id} onNavigate={onNavigate} />
        ))}
      </div>

      <div className="flex w-13 flex-none flex-col items-center gap-0.5 rounded-[26px] border border-line bg-surface py-1.5">
        {SYSTEM.map((item) => (
          <RailButton key={item.id} item={item} active={page === item.id} onNavigate={onNavigate} />
        ))}
      </div>
    </nav>
  );
}
