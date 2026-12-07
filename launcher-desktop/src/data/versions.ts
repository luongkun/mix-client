/* The build catalogue. Home and Versions both render it, so the thumbnails,
   labels and availability flags live here instead of in either view. */

export const versionArt = (id: string) => `./assets/versions/${id}.jpg`;

export type Version = {
  id: string;
  label: string;
  /** Short line for the Home cards; the long text stays in Versions. */
  tagline: string;
  available: boolean;
  badge?: string;
  notes: string;
  shot: string;
};

export const VERSIONS: Version[] = [
  {
    id: '1.8.9',
    label: 'MIX 1.8.9',
    tagline: 'PvP baseline',
    available: true,
    notes:
      'Minecraft 1.8, the Bountiful Update, reworked combat, added slime blocks, armour stands and the new launcher. 1.8.9 is its final bug-fix build and the one every PvP server still runs, which is why Mix Client is built on it.',
    shot: versionArt('1.8.9')
  },
  {
    id: '1.7.10',
    label: 'MIX 1.7.10',
    tagline: 'Modding golden age',
    available: false,
    notes:
      'The modding golden age: 1.7.10 still carries the largest mod library ever assembled for Minecraft, at the cost of a much older renderer and no off-hand slot.',
    shot: versionArt('1.7.10')
  },
  {
    id: '1.12.2',
    label: 'MIX 1.12.2',
    tagline: 'Second modding era',
    available: false,
    notes:
      'The World of Color Update brought concrete, parrots and the recipe book, and with them the second great era of modpacks.',
    shot: versionArt('1.12.2')
  },
  {
    id: '1.16.5',
    label: 'MIX 1.16.5',
    tagline: 'Nether Update',
    available: false,
    notes:
      'Nether Update: new biomes, ancient debris and netherite gear, running on a modern renderer with far better chunk performance.',
    shot: versionArt('1.16.5')
  },
  {
    id: '1.20.1',
    label: 'MIX 1.20.1',
    tagline: 'Current modding baseline',
    available: false,
    badge: 'NEW',
    notes:
      'Trails & Tales: archaeology, cherry groves, camels and the sniffer. The current modding baseline for new packs.',
    shot: versionArt('1.20.1')
  },
  {
    id: '1.21',
    label: 'MIX 1.21',
    tagline: 'Tricky Trials',
    available: false,
    notes:
      'Tricky Trials: trial chambers, the breeze and the mace, with the new combat balance pass on top.',
    shot: versionArt('1.21')
  }
];

export const DEFAULT_ART = VERSIONS[0].shot;
