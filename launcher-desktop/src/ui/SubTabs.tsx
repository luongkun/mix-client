/* Pill tab bar used under the page title (Settings). */

type Props = {
  tabs: { id: string; label: string }[];
  active: string;
  onChange: (id: string) => void;
};

export default function SubTabs({ tabs, active, onChange }: Props) {
  return (
    <div role="tablist" className="inline-flex flex-wrap items-center gap-1 rounded-xl border border-line bg-surface p-1">
      {tabs.map((tab) => {
        const selected = active === tab.id;
        return (
          <button
            key={tab.id}
            type="button"
            role="tab"
            aria-selected={selected}
            onClick={() => onChange(tab.id)}
            className={`rounded-lg px-3.5 py-1.5 text-[13px] font-medium transition duration-150 ${
              selected
                ? 'bg-accent-soft text-ink shadow-[inset_0_1px_0_rgba(255,255,255,0.12)] ring-1 ring-accent/25'
                : 'text-ink-2 hover:bg-elevated/60 hover:text-ink'
            }`}
          >
            {tab.label}
          </button>
        );
      })}
    </div>
  );
}
