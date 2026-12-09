import { useMemo, useState } from 'react';
import {
  ArrowLeft,
  Award,
  Check,
  ChevronRight,
  Crown,
  Pencil,
  Plus,
  RotateCw,
  Shirt,
  Store,
  Upload,
  Feather,
  X
} from 'lucide-react';
import Skin3D from '../ui/Skin3D.jsx';
import SkinPreview from '../SkinPreview.jsx';
import BadgeChip from '../ui/BadgeChip';
import { BADGES, badgeById } from '../data/badges';
import defaultSkinUrl from '../assets/default-skin.png';

/* Wardrobe: 3D preview on the left, skins and cosmetics on the right. */

const COSMETICS = [
  { id: 'badge', name: 'Badge', Icon: Award },
  { id: 'cape', name: 'Cape', Icon: Shirt },
  { id: 'headwear', name: 'Headwear', Icon: Crown },
  { id: 'wings', name: 'Wings', Icon: Feather }
];

type Props = {
  skin: string | null;
  slim: boolean;
  localSkins: { id: string; name: string; url: string; variant?: 'slim' | 'classic' }[];
  selected: string;
  badge?: string | null;
  capes?: { name: string; group: string; thumb: string | null; texture: string | null; frames?: string[] | null; frameMs?: number | null }[];
  cape?: string;
  wings?: { id: string; name: string; accent1: string; accent2: string; texture?: string | null; model?: string | null; kind?: string; flap?: number; axis?: 'x' | 'y' }[];
  wingsEquipped?: string | null;
  username?: string;
  onSelect: (id: string) => void;
  onVariant: (variant: 'classic' | 'slim') => void;
  onBadge: (id: string | null) => void;
  onCape?: (name: string) => void;
  onWings?: (id: string | null) => void;
  onAdd: () => void;
};

export default function WardrobeView({ skin, slim, localSkins, selected, badge, capes = [], cape = 'None', wings = [], wingsEquipped = null, username = 'Player', onSelect, onVariant, onBadge, onCape = () => {}, onWings = () => {}, onAdd }: Props) {
  const [spin, setSpin] = useState(true);
  const [openType, setOpenType] = useState<string | null>(null);
  const equipped = badgeById(badge);
  const equippedCape = capes.find((entry) => entry.name === cape) ?? null;
  const equippedWing = wings.find((entry) => entry.id === wingsEquipped) ?? null;
  /* Stable identity: Skin3D rebuilds its wing meshes whenever this object
     changes, so an inline literal would reload the dragon texture on every
     render of this view. */
  const wingProp = useMemo(() => equippedWing ? {
    kind: equippedWing.kind,
    id: equippedWing.id,
    texture: equippedWing.texture ?? null,
    accent1: equippedWing.accent1,
    accent2: equippedWing.accent2,
    flap: equippedWing.flap,
    axis: equippedWing.axis
  } : null, [equippedWing]);
  const openEntry = COSMETICS.find((entry) => entry.id === openType) ?? null;

  const entries = [
    ...(skin ? [{ id: 'account', name: 'Account skin', note: 'Minecraft', url: skin }] : []),
    ...localSkins.map((entry) => ({
      id: entry.id,
      name: entry.name,
      note: `Local · ${entry.variant === 'slim' ? 'Slim' : 'Classic'}`,
      url: entry.url
    }))
  ];
  /* With no signed-in account and no local skins the preview must still show
     a model — fall back to the bundled default skin (cape/wings still apply). */
  const current = entries.find((entry) => entry.id === selected) ?? entries[0]
    ?? { id: 'default', name: 'Default skin', note: 'Built-in', url: defaultSkinUrl };

  return (
    <div className="grid h-full min-h-0 grid-cols-1 gap-6 overflow-auto pb-6 pr-6 min-[1000px]:grid-cols-[minmax(0,38%)_minmax(0,1fr)] min-[1000px]:overflow-hidden">
      <section className="flex min-h-0 min-w-0 flex-col rounded-card border border-line bg-surface p-5">
        <header className="flex items-center justify-between gap-3">
          <div className="inline-flex rounded-[10px] border border-line bg-canvas p-[3px]">
            {(['classic', 'slim'] as const).map((id) => (
              <button
                key={id}
                type="button"
                onClick={() => onVariant(id)}
                className={`rounded-[7px] px-3.5 py-1.5 text-[12.5px] font-medium capitalize transition ${
                  (id === 'slim') === slim ? 'bg-elevated text-ink' : 'text-ink-2 hover:text-ink'
                }`}
              >
                {id}
              </button>
            ))}
          </div>
          <button
            type="button"
            onClick={() => setSpin((value) => !value)}
            className={`inline-flex items-center gap-2 rounded-lg px-2 py-1.5 text-[12.5px] transition ${
              spin ? 'text-ink hover:bg-elevated' : 'text-ink-2 hover:text-ink'
            }`}
          >
            <RotateCw size={14} strokeWidth={1.6} />
            Rotate
          </button>
        </header>

        <div className="relative grid min-h-0 flex-1 place-items-center py-2">
          <div className="relative">
            <Skin3D
              skin={current?.url ?? null}
              cape={equippedCape?.frames?.length ? null : equippedCape?.texture ?? null}
              capeFrames={equippedCape?.frames ?? null}
              capeFrameMs={equippedCape?.frameMs ?? null}
              wing={wingProp}
              slim={slim}
              spin={spin}
              backView={openType === 'cape' || openType === 'wings'}
              width={300}
              height={400}
              /* Dragon wings are wider than the player; zoom out so the tips
                 stay inside the 300px preview canvas. */
              zoom={equippedWing ? 0.62 : 0.86}
            />

            {/* In-game nametag: a camera-facing overlay pinned just above the
                head, so it stays readable while the model turns and previews
                exactly how a picked badge reads in game. */}
            {openType ? (
              <div className="pointer-events-none absolute inset-x-0 -top-2 flex justify-center">
                <div className="flex max-w-[92%] items-center gap-0 overflow-hidden rounded-[7px] bg-[rgba(8,12,18,0.64)] ring-1 ring-white/15 [text-shadow:0_1px_2px_rgba(0,0,0,0.75)]">
                  {openType === 'badge' && equipped ? (
                    <>
                      <span className="grid h-[26px] w-[26px] flex-none place-items-center bg-white/[0.07]">
                        <BadgeChip id={badge} size={16} />
                      </span>
                      <span className="h-[14px] w-px flex-none bg-white/20" aria-hidden="true" />
                    </>
                  ) : null}
                  <span className="truncate px-2.5 py-[5px] text-[12.5px] font-semibold leading-none text-white">{username}</span>
                </div>
              </div>
            ) : null}
          </div>

          <span className="pointer-events-none absolute bottom-5 h-4 w-2/5 rounded-full bg-[radial-gradient(closest-side,rgba(0,0,0,0.55),transparent_72%)]" />
        </div>

        <footer className="flex items-center justify-between gap-3 border-t border-line-soft pt-4">
          <div className="grid min-w-0 gap-0.5">
            <b className="page-title truncate text-[19px] text-ink">
              {current ? current.name : 'Nothing equipped'}
            </b>
            <small className="text-[12px] text-ink-3">{current ? current.note : 'Nothing equipped'}</small>
          </div>
          <button
            type="button"
            disabled
            title="Uploading a skin needs a Mojang upload token — coming with the store"
            className="inline-flex h-9 flex-none items-center gap-2 whitespace-nowrap rounded-[10px] border border-line bg-elevated px-3.5 text-[12.5px] font-semibold text-ink-2 opacity-60"
          >
            <Check size={14} strokeWidth={2} />
            Apply to Minecraft
          </button>
        </footer>
      </section>

      <section className="flex min-h-0 flex-col overflow-auto pr-1">
        {openType ? (
          /* One cosmetic type open: the picker owns the column, so neither the
             skins rail nor the type grid pushes it below the fold. */
          <div className="flex min-h-0 flex-1 flex-col">
            <header className="mb-4 flex items-center gap-3">
              <button
                type="button"
                onClick={() => setOpenType(null)}
                aria-label="Back to cosmetics"
                title="Back"
                className="grid h-9 w-9 flex-none place-items-center rounded-[10px] border border-line bg-elevated text-ink-2 transition hover:bg-hover hover:text-ink"
              >
                <ArrowLeft size={16} strokeWidth={1.8} aria-hidden="true" />
              </button>
              <div className="grid min-w-0 gap-0.5">
                <h2 className="truncate text-[15px] font-semibold text-ink">{openEntry?.name ?? 'Cosmetics'}</h2>
                <span className="truncate text-[12px] text-ink-3">
                  {openType === 'badge'
                    ? 'Shown beside your name in the launcher. One at a time.'
                    : openType === 'cape'
                      ? 'The cape you wear in game — synced both ways.'
                      : openType === 'wings'
                        ? 'Wings show on your back in game.'
                        : 'Nothing owned yet — unlocks from the store and events.'}
                </span>
              </div>
              <div className="flex-1" />
              {openType === 'badge' ? (
                <button
                  type="button"
                  onClick={() => onBadge(null)}
                  disabled={!equipped}
                  className="inline-flex h-9 flex-none items-center gap-2 rounded-[10px] border border-line bg-elevated px-3.5 text-[12.5px] font-semibold text-ink transition hover:bg-hover disabled:opacity-45"
                >
                  <X size={13} strokeWidth={2.2} aria-hidden="true" />
                  Clear badge
                </button>
              ) : null}
              {openType === 'cape' && cape && cape !== 'None' ? (
                <button
                  type="button"
                  onClick={() => onCape('None')}
                  className="inline-flex h-9 flex-none items-center gap-2 rounded-[10px] border border-line bg-elevated px-3.5 text-[12.5px] font-semibold text-ink transition hover:bg-hover"
                >
                  <X size={13} strokeWidth={2.2} aria-hidden="true" />
                  Clear cape
                </button>
              ) : null}
              {openType === 'wings' && wingsEquipped ? (
                <button
                  type="button"
                  onClick={() => onWings(null)}
                  className="inline-flex h-9 flex-none items-center gap-2 rounded-[10px] border border-line bg-elevated px-3.5 text-[12.5px] font-semibold text-ink transition hover:bg-hover"
                >
                  <X size={13} strokeWidth={2.2} aria-hidden="true" />
                  Clear wings
                </button>
              ) : null}
            </header>

            {openType === 'badge' ? (
              <div className="grid grid-cols-1 gap-2 min-[820px]:grid-cols-2">
                {BADGES.map(({ id, name, hint }) => {
                  const active = badge === id;
                  return (
                    <button
                      key={id}
                      type="button"
                      onClick={() => onBadge(active ? null : id)}
                      aria-pressed={active}
                      className={`flex items-center gap-3 rounded-[12px] border px-3.5 py-3 text-left transition ${
                        active
                          ? 'border-accent bg-[rgba(210,221,232,0.12)]'
                          : 'border-line bg-surface hover:bg-elevated'
                      }`}
                    >
                      <BadgeChip id={id} size={26} />
                      <span className="grid min-w-0 flex-1 gap-0.5">
                        <b className="truncate text-[13px] font-semibold text-ink">{name}</b>
                        <small className="truncate text-[11.5px] text-ink-3">{hint}</small>
                      </span>
                      {active ? <Check size={15} strokeWidth={2.4} className="flex-none text-accent-text" aria-hidden="true" /> : null}
                    </button>
                  );
                })}
              </div>
            ) : openType === 'cape' ? (
              capes.length ? (
                <div className="grid grid-cols-1 gap-2 min-[820px]:grid-cols-2">
                  {capes.map((entry) => {
                    const active = cape === entry.name;
                    return (
                      <button
                        key={entry.name}
                        type="button"
                        onClick={() => onCape(active ? 'None' : entry.name)}
                        aria-pressed={active}
                        className={`flex items-center gap-3 rounded-[12px] border px-3.5 py-3 text-left transition ${
                          active
                            ? 'border-accent bg-[rgba(210,221,232,0.12)]'
                            : 'border-line bg-surface hover:bg-elevated'
                        }`}
                      >
                        {entry.thumb ? (
                          <img src={entry.thumb} alt="" className="h-[26px] w-[26px] flex-none rounded-[6px] object-cover" />
                        ) : (
                          <span className="grid h-[26px] w-[26px] flex-none place-items-center rounded-[6px] bg-elevated text-ink-3">
                            <Shirt size={14} strokeWidth={1.6} />
                          </span>
                        )}
                        <span className="grid min-w-0 flex-1 gap-0.5">
                          <b className="truncate text-[13px] font-semibold text-ink">{entry.name}</b>
                          <small className="truncate text-[11.5px] text-ink-3">{entry.group === 'Custom' ? 'Custom cape' : `${entry.group} cape`}</small>
                        </span>
                        {active ? <Check size={15} strokeWidth={2.4} className="flex-none text-accent-text" aria-hidden="true" /> : null}
                      </button>
                    );
                  })}
                </div>
              ) : (
                <p className="rounded-[12px] border border-line bg-surface px-4 py-6 text-center text-[12.5px] text-ink-3">
                  No capes found for the active profile yet.
                </p>
              )
            ) : openType === 'wings' ? (
              <div className="grid grid-cols-1 gap-2 min-[820px]:grid-cols-2">
                {wings.map((entry) => {
                  const active = wingsEquipped === entry.id;
                  return (
                    <button
                      key={entry.id}
                      type="button"
                      onClick={() => onWings(active ? null : entry.id)}
                      aria-pressed={active}
                      className={`flex items-center gap-3 rounded-[12px] border px-3.5 py-3 text-left transition ${
                        active
                          ? 'border-accent bg-[rgba(210,221,232,0.12)]'
                          : 'border-line bg-surface hover:bg-elevated'
                      }`}
                    >
                      <span
                        className="h-[26px] w-[26px] flex-none rounded-[6px] ring-1 ring-white/10"
                        style={{ background: `linear-gradient(135deg, ${entry.accent1}, ${entry.accent2})` }}
                        aria-hidden="true"
                      />
                      <span className="grid min-w-0 flex-1 gap-0.5">
                        <b className="truncate text-[13px] font-semibold text-ink">{entry.name}</b>
                        <small className="truncate text-[11.5px] text-ink-3">Wings</small>
                      </span>
                      {active ? <Check size={15} strokeWidth={2.4} className="flex-none text-accent-text" aria-hidden="true" /> : null}
                    </button>
                  );
                })}
              </div>
            ) : (
              <p className="rounded-[12px] border border-line bg-surface px-4 py-6 text-center text-[12.5px] text-ink-3">
                No {openEntry?.name.toLowerCase()} owned yet. Cosmetics unlock from the store and from events.
              </p>
            )}
          </div>
        ) : (
          <>
        <header className="mb-3 flex items-center gap-2">
          <h2 className="text-[15px] font-semibold text-ink">Skins</h2>
          <span className="text-[13px] text-ink-3">{entries.length}</span>
          <div className="flex-1" />
          <button
            type="button"
            disabled
            className="inline-flex h-9 items-center gap-2 rounded-[10px] border border-line bg-elevated px-3.5 text-[12.5px] font-semibold text-ink-2 opacity-60"
          >
            <Store size={14} strokeWidth={1.8} />
            Open Store
          </button>
          <button
            type="button"
            onClick={onAdd}
            className="inline-flex h-9 items-center gap-2 rounded-[10px] bg-accent px-3.5 text-[12.5px] font-semibold text-[#0b0b0c] transition hover:bg-[#e2eaf2]"
          >
            <Upload size={14} strokeWidth={2} />
            Add skin
          </button>
        </header>

        <div className="mb-6 flex flex-wrap gap-3">
          {entries.map((entry) => (
            <button
              key={entry.id}
              type="button"
              onClick={() => onSelect(entry.id)}
              className={`flex h-[140px] w-[120px] flex-col rounded-[12px] border p-3 text-left transition ${
                current?.id === entry.id
                  ? 'border-accent bg-[rgba(210,221,232,0.12)]'
                  : 'border-line bg-surface hover:border-white/10 hover:bg-elevated'
              }`}
            >
              <span className="grid flex-1 place-items-center text-ink-2">
                {entry.id === 'account' ? (
                  <Pencil size={20} strokeWidth={1.5} />
                ) : (
                  <SkinPreview skin={entry.url} slimModel={entry.variant === 'slim'} scale={4} headOnly />
                )}
              </span>
              <b className="truncate text-[12.5px] font-semibold text-ink">{entry.name}</b>
              <small className="mt-0.5 text-[11.5px] text-ink-3">{entry.note}</small>
            </button>
          ))}

          <button
            type="button"
            onClick={onAdd}
            className="flex h-[140px] w-[120px] flex-col items-center justify-center gap-1.5 rounded-[12px] border border-dashed border-white/15 text-center transition hover:bg-elevated"
          >
            <span className="grid h-9 w-9 place-items-center text-ink-3">
              <Plus size={20} strokeWidth={1.7} />
            </span>
            <b className="text-[12.5px] font-semibold text-ink">Add skin</b>
            <small className="text-[11.5px] text-ink-3">PNG 64×64</small>
          </button>
        </div>

        <header className="mb-3 flex items-center gap-2">
          <h2 className="text-[15px] font-semibold text-ink">Cosmetics</h2>
          <div className="flex-1" />
          <span className="text-[12px] text-ink-3">Open a type to equip</span>
        </header>

        <div className="grid grid-cols-1 gap-3 min-[820px]:grid-cols-2">
          {COSMETICS.map(({ id, name, Icon }) => {
            const summary = id === 'badge'
              ? equipped?.name ?? 'None equipped'
              : id === 'cape'
                ? (cape && cape !== 'None' ? cape : 'None equipped')
                : id === 'wings'
                  ? (equippedWing?.name ?? 'None equipped')
                  : 'None owned';
            return (
              <button
                key={id}
                type="button"
                onClick={() => setOpenType(openType === id ? null : id)}
                className={`flex h-16 items-center gap-3 rounded-[12px] border px-3.5 text-left transition ${
                  openType === id ? 'border-accent/60 bg-elevated' : 'border-line bg-surface hover:bg-elevated'
                }`}
              >
                <span className="grid h-8 w-8 flex-none place-items-center rounded-lg bg-elevated text-ink-2">
                  {id === 'badge' && equipped ? <BadgeChip id={badge} size={20} /> : <Icon size={16} strokeWidth={1.6} />}
                </span>
                <span className="grid min-w-0 flex-1 gap-0.5">
                  <b className="truncate text-[12.5px] font-semibold text-ink">{name}</b>
                  <small className="truncate text-[11.5px] text-ink-3">{summary}</small>
                </span>
                <ChevronRight size={15} className="flex-none text-ink-3" />
              </button>
            );
          })}
        </div>

          </>
        )}
      </section>
    </div>
  );
}
