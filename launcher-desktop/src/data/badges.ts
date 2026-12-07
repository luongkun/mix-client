import { Crown, FlaskConical, Hammer, Moon, Package, Shield, Star, Swords, Timer } from 'lucide-react';

/* Equipped cosmetic badges. The id is what launcher.json stores, so it has to
   stay stable even if a label or a colour changes. */
export type Badge = {
  id: string;
  name: string;
  hint: string;
  tint: string;
  Icon: typeof Crown;
};

export const BADGES: Badge[] = [
  { id: 'founder', name: 'Founder', hint: 'Here before the first release', tint: '#e5b357', Icon: Star },
  { id: 'beta', name: 'Beta tester', hint: 'Ran the pre-release builds', tint: '#a68bfa', Icon: FlaskConical },
  { id: 'pvp', name: 'Duelist', hint: 'Queued for the arena', tint: '#f2695c', Icon: Swords },
  { id: 'builder', name: 'Builder', hint: 'Shipped a structure worth keeping', tint: '#e08c4a', Icon: Hammer },
  { id: 'speedrun', name: 'Speedrunner', hint: 'Beat the dragon under the clock', tint: '#4bb6d8', Icon: Timer },
  { id: 'veteran', name: 'Veteran', hint: 'Years in the world', tint: '#9fb0c4', Icon: Shield },
  { id: 'nightowl', name: 'Night owl', hint: 'Always online after midnight', tint: '#7c8cf0', Icon: Moon },
  { id: 'collector', name: 'Collector', hint: 'Every cosmetic, eventually', tint: '#4fc08d', Icon: Package },
  { id: 'champion', name: 'Champion', hint: 'Top of a Mix Client event', tint: '#f0d15c', Icon: Crown }
];

export const badgeById = (id?: string | null) => BADGES.find((entry) => entry.id === id) ?? null;
