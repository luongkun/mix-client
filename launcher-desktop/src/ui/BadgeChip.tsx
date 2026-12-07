import { badgeById } from '../data/badges';

/* Renders one equipped badge. Tints are baked into the style rather than into
   a Tailwind class, because the palette lives with the catalogue. */
export default function BadgeChip({ id, size = 18 }: { id?: string | null; size?: number }) {
  const badge = badgeById(id);
  if (!badge) return null;
  const { Icon, tint, name } = badge;
  return (
    <span
      title={name}
      className="inline-grid flex-none place-items-center rounded-full leading-none"
      style={{
        width: size,
        height: size,
        backgroundColor: `${tint}2e`,
        border: `1px solid ${tint}8c`
      }}
    >
      <Icon size={Math.max(9, Math.round(size * 0.6))} style={{ color: tint }} strokeWidth={2} aria-hidden="true" />
    </span>
  );
}
