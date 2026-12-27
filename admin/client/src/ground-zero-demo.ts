import type { buildDemoBestiary, buildDemoEnvironment } from './bestiary-demo';

declare const __DEMO_BESTIARY__: ReturnType<typeof buildDemoBestiary> & {
  environment: ReturnType<typeof buildDemoEnvironment>;
};
// Browser-only mirror of SettingsService and the bundled config.yml.
const definitions: [
  string,
  string,
  number,
  number,
  string,
  string,
  boolean | number,
][] = [
  [
    'bite-multiplier',
    'decimal',
    0.0,
    3.0,
    'Risque de morsure (× la chance de chaque infecté)',
    'Infection',
    1.0,
  ],
  [
    'medical-boost',
    'decimal',
    0.25,
    10.0,
    'Antidotes, sérums et inhibiteurs trouvés (×)',
    'Infection',
    3,
  ],
  [
    'density',
    'decimal',
    0.25,
    5.0,
    "Densité d'infectés autour des survivants (×)",
    'Infectés',
    3.5,
  ],
  [
    'per-tick',
    'integer',
    1.0,
    5.0,
    'Renforts par passage (vitesse de repeuplement)',
    'Infectés',
    4,
  ],
  [
    'night-bonus',
    'integer',
    0.0,
    16.0,
    'Infectés en plus la nuit, par survivant',
    'Infectés',
    2,
  ],
  [
    'threat-per-hour',
    'decimal',
    0.0,
    100.0,
    'Pression par heure entre deux vagues (plafond +0,99)',
    'Infectés',
    3,
  ],
  [
    'search-seconds',
    'decimal',
    2.0,
    120.0,
    'Abandon après perte de vue et silence (s)',
    'Discrétion',
    30,
  ],
  [
    'pack-radius',
    'decimal',
    0.0,
    128.0,
    'Hurleurs et alarmes · rayon de coordination (blocs, 0 = désactivé)',
    'Discrétion',
    48,
  ],
  [
    'break-noise',
    'decimal',
    0.0,
    64.0,
    'Casser un bloc : portée du bruit (blocs)',
    'Discrétion',
    12,
  ],
  [
    'place-noise',
    'decimal',
    0.0,
    64.0,
    'Poser un bloc : portée du bruit (blocs)',
    'Discrétion',
    8,
  ],
  [
    'fauna-share',
    'decimal',
    0.0,
    0.6,
    "Part d'animaux contaminés parmi les nouveaux infectés",
    'Faune',
    0.15,
  ],
  [
    'fauna-chance',
    'decimal',
    0.0,
    1.0,
    "Risque qu'un animal mordu soit contaminé",
    'Faune',
    0.5,
  ],
  [
    'intro',
    'boolean',
    0.0,
    1.0,
    'Introduction à la première entrée',
    'Monde',
    true,
  ],
  [
    'team-size',
    'integer',
    2.0,
    16.0,
    "Taille maximale d'une équipe",
    'Monde',
    4,
  ],
  [
    'indoor-chance',
    'decimal',
    0.0,
    1.0,
    'Part des rencontres dans les bâtiments abandonnés',
    'Infectés',
    0.3,
  ],
  [
    'thirst',
    'boolean',
    0.0,
    1.0,
    "Soif (jauge dans la barre d'expérience)",
    'Survie',
    true,
  ],
  [
    'thirst-minutes',
    'decimal',
    5.0,
    600.0,
    'Soif : minutes de jeu pour vider la jauge',
    'Survie',
    35,
  ],
  [
    'supply-drops',
    'boolean',
    0.0,
    1.0,
    'Largages de ravitaillement',
    'Survie',
    true,
  ],
  [
    'drop-min-minutes',
    'decimal',
    1.0,
    240.0,
    'Largage : délai minimum (min)',
    'Survie',
    5,
  ],
  [
    'drop-max-minutes',
    'decimal',
    1.0,
    240.0,
    'Largage : délai maximum (min)',
    'Survie',
    15,
  ],
  [
    'drop-lifetime',
    'decimal',
    1.0,
    120.0,
    'Largage : minutes avant disparition',
    'Survie',
    10,
  ],
  ['survivors', 'boolean', 0.0, 1.0, 'Survivants à recruter', 'Survie', true],
  [
    'survivor-minutes',
    'decimal',
    1.0,
    600.0,
    'Survivants : un appel toutes les N minutes',
    'Survie',
    15,
  ],
  [
    'economy',
    'boolean',
    0.0,
    1.0,
    'Argent, distributeurs et pompes',
    'Économie',
    true,
  ],
  [
    'fuel-price',
    'integer',
    0.0,
    100.0,
    'Essence : prix du litre (pièces)',
    'Économie',
    2,
  ],
  [
    'ration-price',
    'integer',
    0.0,
    1000.0,
    'Ration · prix de base en pièces',
    'Économie',
    6,
  ],
  [
    'water-price',
    'integer',
    0.0,
    1000.0,
    'Bouteille d’eau · prix de base en pièces',
    'Économie',
    3,
  ],
  [
    'rescue-bounty',
    'integer',
    0.0,
    10000.0,
    'Prime pour un survivant sauvé (pièces)',
    'Économie',
    25,
  ],
  [
    'outages',
    'boolean',
    0.0,
    1.0,
    'Pannes de courant de quartier',
    'Économie',
    true,
  ],
  [
    'outage-interval',
    'integer',
    5.0,
    1440.0,
    'Panne : une toutes les N minutes',
    'Économie',
    40,
  ],
  [
    'outage-minutes',
    'integer',
    1.0,
    240.0,
    'Panne : durée (min)',
    'Économie',
    12,
  ],
  [
    'generator-litres',
    'integer',
    1.0,
    50.0,
    'Groupe électrogène : litres pour relancer',
    'Économie',
    5,
  ],
];
export const gzSettings: Record<string, any> = Object.fromEntries(
  definitions.map(([key, , , , , , value]) => [key, value]),
);
export const gzCatalog = definitions.map(
  ([key, kind, min, max, label, group]) => ({
    key,
    kind,
    min,
    max,
    label,
    group,
  }),
);
export const gzPresets = {
  relaxed: {
    label: 'Détendu',
    values: {
      'infection-seconds': 360,
      'bite-multiplier': 0.6,
      'medical-boost': 4,
      'protection-seconds': 45,
      density: 1,
      'per-tick': 1,
      'global-cap': 50,
      'night-bonus': 1,
      'threat-per-hour': 1.5,
      'fauna-share': 0.1,
    },
  },
  normal: {
    label: 'Normal',
    values: {
      'infection-seconds': 180,
      'bite-multiplier': 1,
      'medical-boost': 3,
      'protection-seconds': 30,
      density: 3.5,
      'per-tick': 4,
      'global-cap': 200,
      'night-bonus': 2,
      'threat-per-hour': 3,
      'fauna-share': 0.15,
    },
  },
  nightmare: {
    label: 'Cauchemar',
    values: {
      'infection-seconds': 135,
      'bite-multiplier': 1.5,
      'medical-boost': 1.5,
      'protection-seconds': 15,
      density: 5,
      'per-tick': 5,
      'global-cap': 300,
      'night-bonus': 4,
      'threat-per-hour': 6,
      'fauna-share': 0.25,
    },
  },
};
const demoItems: [string, string, string, number?][] = [
  ['antidote', 'Antidote NEXUS', 'experience_bottle'],
  ['bandage', 'Bandage', 'paper'],
  ['scrap', 'Ferraille', 'iron_nugget', 32],
  ['cloth', 'Tissu récupéré', 'white_carpet', 32],
  ['tape', 'Ruban technique', 'gray_dye', 16],
  ['spring', 'Ressort', 'tripwire_hook', 16],
  ['gun_parts', "Pièces d'arme", 'netherite_scrap', 16],
  ['casings', 'Douilles', 'gold_nugget', 32],
  ['propellant', 'Charge propulsive', 'gunpowder', 16],
  ['alcohol', 'Alcool médical', 'honey_bottle', 8],
  ['beer', 'Bière', 'potion', 4],
  ['vodka', 'Vodka', 'potion', 4],
  ['whisky', 'Whisky', 'potion', 4],
  ['syringe', 'Seringue', 'end_rod'],
  ['serum', 'Sérum NEXUS', 'dragon_breath'],
  ['inhibitor', 'Inhibiteur', 'prismarine_crystals'],
  ['club', 'Massue improvisée', 'wooden_shovel', 1],
  ['blade', 'Lame de récupération', 'stone_sword', 1],
  ['spear', 'Lance courte', 'stone_spear', 1],
  ['heavy_club', 'Massue renforcée', 'mace', 1],
  ['pistol', 'Pistolet de fortune', 'crossbow', 1],
  ['shotgun', 'Fusil à pompe', 'crossbow', 1],
  ['smg', 'Mitraillette', 'crossbow', 1],
  ['rocket_launcher', 'Lance-roquettes', 'crossbow', 1],
  ['radar', 'GPS de survie', 'filled_map', 1],
  ['ammo', 'Balles', 'copper_nugget', 64],
  ['rocket', 'Roquette', 'firework_rocket', 16],
  ['decoy', 'Leurre de poche', 'note_block', 8],
  ['sonic_decoy', 'Leurre sonore', 'bell', 4],
  ['smoke_flare', 'Fumigène lumineux', 'soul_lantern', 4],
  ['snare', 'Fil-piège', 'cobweb', 4],
  ['workshop', 'Atelier mécanique', 'smithing_table'],
  ['build_hammer', 'Marteau de chantier', 'mace', 1],
  ['tape_measure', 'Mètre ruban', 'lead', 1],
  ['tool_belt', 'Ceinture de chantier', 'orange_bundle', 1],
  ['medical_station', 'Poste médical', 'brewing_stand'],
  ['barricade', 'Barricade légère', 'dark_oak_fence'],
  [
    'barricade_reinforced',
    'Barricade renforcée',
    'waxed_weathered_copper_grate',
  ],
  ['spike_trap', 'Piège à pointes', 'pointed_dripstone'],
  ['beacon', 'Balise de base', 'lodestone'],
  ['generator', 'Générateur de bâtiment', 'blast_furnace', 1],
  ['fortify_kit', 'Kit de barricadage (I)', 'oak_trapdoor', 1],
  ['power_kit', 'Kit d’atelier (II)', 'copper_bulb', 1],
  ['vault_kit', 'Kit de coffre fortifié (III)', 'trial_key', 1],
  ['pipe_bomb', 'Bombe artisanale', 'tnt'],
  ['molotov', 'Cocktail Molotov', 'splash_potion'],
  ['fire_axe', "Hache d'incendie", 'iron_axe', 1],
  ['bow', 'Arc de fortune', 'bow', 1],
  ['arrow', 'Flèche artisanale', 'arrow', 32],
  ['jerrycan', 'Jerrican', 'bucket'],
  ['repair_kit', 'Kit de réparation', 'red_shulker_box'],
  ['macabre_veil', 'Voile macabre', 'rabbit_hide', 4],
  ['jetpack_turbine', 'Turbine de jetpack', 'nautilus_shell', 4],
  ['jetpack', 'Jetpack', 'elytra', 1],
  ['parachute', 'Parachute de secours', 'phantom_membrane', 1],
  ['silent_boots', 'Bottes silencieuses', 'leather_boots', 1],
  ['speed_boots', 'Bottes de rapidité I', 'leather_boots', 1],
  ['speed_boots_2', 'Bottes de rapidité II', 'leather_boots', 1],
  ['speed_boots_3', 'Bottes de rapidité III', 'leather_boots', 1],
  ['speed_boots_4', 'Bottes de rapidité IV', 'leather_boots', 1],
  ['speed_boots_5', 'Bottes de rapidité V', 'leather_boots', 1],
  ['manual_vitality', 'Manuel · Vitalité', 'enchanted_book', 1],
  ['manual_strength', 'Manuel · Force', 'enchanted_book', 1],
  ['manual_endurance', 'Manuel · Endurance', 'enchanted_book', 1],
  ['manual_melee', 'Manuel · Mêlée', 'enchanted_book', 1],
  ['manual_breath', 'Manuel · Souffle', 'enchanted_book', 1],
  ['impact_helmet', 'Casque antiémeute', 'leather_helmet', 1],
  ['medic_helmet', 'Casque de secouriste', 'leather_helmet', 1],
  ['parkour_pants', 'Jambières de voltige', 'leather_leggings', 1],
  ['combat_pants', 'Jambières d’assaut', 'leather_leggings', 1],
  ['nexus_helmet', 'Casque NEXUS · Bastion', 'leather_helmet', 1],
  ['nexus_pants', 'Jambières NEXUS · Percée', 'leather_leggings', 1],
];
export const gzItems = demoItems.map(([id, name, icon, maxStack]) => ({
  id, name, icon: 'minecraft:' + icon, maxStack,
}));

const bestiary = __DEMO_BESTIARY__;
Object.assign(gzSettings, bestiary.environment.settings, bestiary.settings);
gzCatalog.push(...bestiary.environment.catalog, ...bestiary.catalog);
export const demoArchetypes = bestiary.archetypes;

// Same model ids and labels as VehicleService.positions, including its non-drivable wreck.
const fleet = [
  { model: 'sedan', label: 'voiture', x: -124, z: 172 },
  { model: 'van', label: 'camionnette', x: 68, z: -16 },
  { model: 'motorbike', label: 'moto', x: -210, z: 123 },
  { model: 'jeep', label: '4x4', x: -58, z: -101 },
  { model: 'suv', label: 'SUV Traverse', x: -420, z: 350 },
  { model: 'pickup', label: 'pick-up Silex', x: 212, z: 460 },
  { model: 'ambulance', label: 'ambulance Relève', x: -370, z: -242 },
  { model: 'patrol', label: 'blindé Bastion', x: 445, z: -219 },
  { model: 'coupe', label: 'coupé Éclair', x: 298, z: 215 },
  { model: 'truck', label: 'camion Fret', x: -199, z: -513 },
  { model: 'speedboat', label: 'hors-bord Rafale', x: -2056, z: -44 },
  { model: 'river_patrol', label: 'patrouilleur Roseau', x: -2024, z: -44 },
  { model: 'wreck', label: 'épave', x: 158, z: -74 },
];
export function demoVehicles(driving: boolean) {
  const capacity = bestiary.environment.tankLitres;
  const vehiclePositions = gzSettings.vehicles ? fleet.map(p => ({
    ...p, id: p.model, y: p.model === 'speedboat' || p.model === 'river_patrol' ? 63 : 65, yaw: 90, occupied: driving && p.model === 'sedan',
  })) : [];
  const car = vehiclePositions.find(p => p.occupied);
  const gauges = car && {
    model: car.label, kmh: 32, fuel: capacity * 0.3, capacity, engine: 62, noise: 54, attached: 1,
  };
  return {
    vehiclePositions, gauges,
    vehicles: { enabled: gzSettings.vehicles, loaded: vehiclePositions.length, driven: car ? 1 : 0 },
  };
}

export const migrationSize = 32;
export const migrationDuration = 300; // Time to cross the smaller, 640-block demo map.
export const forecasts = {
  eclipse: ['Nuit d’éclipse', 'Dehors, vise les Traqueurs et les Souriants avec ta lampe. Entre dans un bâtiment ou le métro pour échapper au brouillard.'],
  rain: ['Pluie contaminée', 'Cherche un toit ou monte dans un véhicule. Purifie l’eau suspecte au feu de camp.'],
  migration: ['Horde migratoire', 'Éteins ta lumière, accroupis-toi et laisse passer la colonne.'],
};

type Position = { x: number; z: number };
function marker(index: number, type: string, x: number, z: number) {
  return {
    id: '00000000-0000-4000-8000-' + String(index).padStart(12, '0'),
    type, x, y: 65, z,
  };
}

// A single population feeds the census, tactical sheets, atlas and radar.
const population = demoArchetypes
  .filter(({ id }) => id !== 'nemesis' && id !== 'resonant' &&
    (id.startsWith('infected_') ? gzSettings.fauna : gzSettings['mob-' + id + '-spawn-weight'] > 0))
  .slice(0, gzSettings.spawning ? gzSettings['global-cap'] : 0)
  .map(({ id }, i) => marker(i, id, 103 + (i % 5) * 13, -80 + Math.floor(i / 5) * 15));
const residents = population.length;
let boss: (Position & { arrives: number }) | undefined;
const hunters: ReturnType<typeof marker>[] = [];
let nextHunter = 0;
let pausedAt: number | undefined;

export function pauseHunter(paused: boolean) {
  if (paused) pausedAt ??= Date.now();
  else if (pausedAt != null) {
    nextHunter += Date.now() - pausedAt;
    pausedAt = undefined;
  }
}

export function resetHunter() {
  hunters.length = 0;
  nextHunter = 0;
  pausedAt = undefined;
}

export function demoEncounters(waves: number, bossHealth: number, marchSeconds?: number) {
  const now = Date.now();
  const every = gzSettings['boss-every-waves'];
  const incoming = !!boss && now < boss.arrives;
  const nemesis = boss && !incoming ? {
    waves, nextIn: 0, alive: true, incoming, x: boss.x, z: boss.z, health: bossHealth,
    resistance: 'Balles −30 %', resistanceType: 'BULLET', damageMultiplier: 0.7,
  } : { waves, nextIn: incoming ? 0 : every - waves % every, alive: false, incoming };
  const infectedPositions = population.map((p, i) => i >= residents ? p : {
    ...p, x: p.x + Math.round(Math.sin(now / 5000 + i) * 3),
  });
  if (nemesis.alive) infectedPositions.push(marker(500, 'nemesis', nemesis.x, nemesis.z));
  // Test spawns remain near their players. A pause hides the markers without killing the hunters.
  if (pausedAt == null) infectedPositions.push(...hunters);
  const resonant = {
    alive: hunters.length > 0, count: hunters.length, active: pausedAt == null ? hunters.length : 0,
    cooldownSeconds: Math.max(0, Math.ceil((nextHunter - (pausedAt ?? now)) / 1000)),
  };
  if (marchSeconds !== undefined) {
    // Migration's eight ranks, four lanes and two-block spacing on the X 120 avenue.
    const centre = Math.floor(600 * marchSeconds / migrationDuration) - 300;
    for (let i = 0; i < migrationSize; i++) {
      const x = 120 + [-2, -1, 1, 2][i % 4];
      infectedPositions.push(marker(600 + i, 'walker', x, centre + 7 - 2 * Math.floor(i / 4)));
    }
  }
  const infected: Record<string, number> = {};
  for (const { type } of infectedPositions) infected[type] = (infected[type] ?? 0) + 1;
  return { infected, infectedPositions, infectedTotal: infectedPositions.length, nemesis, resonant };
}

export function demoCanMarch({ infectedTotal, infected, nemesis }: ReturnType<typeof demoEncounters>) {
  const limit = gzSettings['mob-walker-max-alive'];
  return gzSettings.spawning && gzSettings['mob-walker-spawn-weight'] > 0 &&
    infectedTotal + Number(nemesis.incoming) + migrationSize <= gzSettings['global-cap'] &&
    (!limit || (infected.walker ?? 0) + migrationSize <= limit);
}

// spawnBlock has checked this snapshot. Also reserve the pending boss's slot.
export function demoSpawn(kind: string, target: Position, current: ReturnType<typeof demoEncounters>) {
  if (current.infectedTotal + Number(current.nemesis.incoming) >= gzSettings['global-cap'])
    throw new Error('Le plafond des infectés est atteint ou réservé.');
  const angle = (population.length + hunters.length) * 2.4;
  const radius = kind === 'nemesis' ? 100 : 18;
  const dx = Math.round(radius * Math.cos(angle));
  const dz = Math.round(radius * Math.sin(angle));
  const x = target.x + dx, z = target.z + dz;
  if (kind === 'nemesis') {
    boss = { x, z, arrives: Date.now() + 3000 };
  } else if (kind === 'resonant') {
    hunters.push(marker(1000 + hunters.length, kind, x, z));
    nextHunter = Date.now() + 10 * 60_000;
  } else {
    population.push(marker(population.length, kind, x, z));
  }
}
