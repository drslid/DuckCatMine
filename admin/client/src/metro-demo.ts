import type { Metro, Station } from './metro';

function station(name: string, x: number, z: number, vertical = false): Station {
  return { name, x, z, vertical, entryX: x - (vertical ? 4 : 10), entryZ: z + (vertical ? -10 : 4) };
}

// Same platform centres, bends and shared street entrance as MetroNetwork.
export const demoMetro: Metro = {
  line: 'M1', y: 46,
  stations: [
    station('Les Docks', -480, -120), station('Briqueterie', -288, -120),
    station('Halles', -96, -120), station('République', 0, -120),
    station('Hôpital', 144, -120), station('Fonderie', 288, -120),
    station('Terminus Est', 480, -120),
  ],
  loop: {
    line: 'M2',
    corners: [[-168, 24], [-72, 24], [-72, -96], [72, -96], [72, 24], [264, 24],
      [264, 264], [-168, 264]].map(([x, z]) => ({ x, z })),
    stations: [
      station('Atelier', -96, 24), { ...station('République', 0, -96), entryZ: -116 },
      station('Archives', 96, 24), station('Jardin Est', 264, 152, true),
      station('Verrerie', 192, 264), station('Gare du Sud', 48, 264),
      station('Marché Sud', -96, 264), station('Université', -168, 140, true),
    ],
  },
};
