import { activeArchetypes, spawnBlock, spawnPlayers } from './bestiary';
import { demoMap, type Metro } from './metro';
import { lastWave, rewards, threatLevel, waveHealth, wavePreview } from './threat';
import { validateBroadcast, type RadioEvent } from './emergency-radio';
import { valid, type Setting } from './ground-zero-settings';
import type { WeaponLab } from './weapon-lab';
// This adapter runs entirely in the browser. It never contacts a game server.
import {
  gzSettings, gzCatalog, gzPresets, gzItems, demoArchetypes,
  demoVehicles, demoEncounters, demoCanMarch, demoSpawn, pauseHunter, resetHunter,
  forecasts, migrationDuration, migrationSize,
} from './ground-zero-demo';
declare const __DEMO_WEAPON_LAB__: WeaponLab;
declare const __DEMO_METRO__: Metro;
const metro = __DEMO_METRO__;
const meta = {
  diamond: ['Diamant', 'other'],
  elytra: ['Élytres', 'tools'],
  golden_apple: ['Pomme dorée', 'food'],
  netherite_sword: ['Épée en netherite', 'tools'],
  oak_planks: ['Planches de chêne', 'blocks'],
  stick: ['Bâton', 'other'],
  string: ['Ficelle', 'other'],
  torch: ['Torche', 'decor'],
  bread: ['Pain', 'food'],
  rail: ['Rails', 'transport'],
  minecart: ['Wagonnet', 'transport'],
  stone: ['Pierre', 'blocks'],
  glass: ['Verre', 'blocks'],
  oak_log: ['Bûche de chêne', 'blocks'],
  emerald: ['Émeraude', 'other'],
  iron_pickaxe: ['Pioche en fer', 'tools'],
  diamond_boots: ['Bottes en diamant', 'tools'],
  redstone: ['Redstone', 'other'],
  apple: ['Pomme', 'food'],
  lantern: ['Lanterne', 'decor'],
  chest: ['Coffre', 'decor'],
  wolf_spawn_egg: ['Loup', 'creatures'],
  horse_spawn_egg: ['Cheval', 'creatures'],
  villager_spawn_egg: ['Villageois', 'creatures'],
  cat_spawn_egg: ['Chat', 'creatures'],
  zombie_spawn_egg: ['Zombie', 'creatures'],
  fox_spawn_egg: ['Renard', 'creatures'],
  cow_spawn_egg: ['Vache', 'creatures'],
  bee_spawn_egg: ['Abeille', 'creatures'],
};
const catalog = {
  items: Object.keys(meta).map((k) => 'minecraft:' + k),
  meta: Object.fromEntries(
    Object.entries(meta).map(([k, [name, category]]) => [
      'minecraft:' + k,
      { name, category, icon: true },
    ]),
  ),
};
const messages = [
  {
    id: 'demo:1',
    at: '18:42',
    author: 'Alex',
    message: 'Le village prend forme !',
  },
  {
    id: 'demo:2',
    at: '18:43',
    author: 'Sam',
    message: 'Je ramène du bois pour la prochaine tour 🌲',
  },
  {
    id: 'demo:3',
    at: '18:44',
    author: 'Alex',
    message: 'On se retrouve près du spawn ?',
  },
];
function demoArchive(
  scope: string,
  ageMinutes: number,
  mib: number,
  { safety = false, canDelete = false } = {},
) {
  const at = new Date(Date.now() - ageMinutes * 60_000).toISOString();
  const stamp = at.replace(/[-:.Z]/g, '').replace('T', '-');
  const prefix = safety ? 'pre-restore' : scope === 'server' ? 'world' : 'terrain';
  const suffix = scope === 'server' ? '' : '-' + scope;
  return { scope, at, size: mib * 1024 ** 2, name: prefix + suffix + '-' + stamp + '.tar.gz', canDelete };
}

const state: any = {
  gameVersion: '26.4',
  mapPolicy: 'idle',
  online: true,
  valIdentity: 'a'.repeat(64),
  address: 'votre-monde.duckdns.org',
  players: 'There are 4 of a max of 10 players online: Alex, Sam, Mia, Robin',
  tps: 'TPS from last 1m: 20.0',
  mspt: 'Average: 4.2',
  whitelist: [{ name: 'Alex' }, { name: 'Sam' }, { name: 'Robin' }, { name: 'Lea' }],
  ops: [{ name: 'Alex' }, { name: 'Sam' }],
  properties: {
    motd: 'Notre petit monde',
    'max-players': '10',
    pvp: 'false',
    'view-distance': '8',
    'simulation-distance': '6',
  },
  gamerules: {
    keep_inventory: 'true',
    advance_time: 'true',
    players_sleeping_percentage: '50',
    mob_griefing: 'false',
    spawn_mobs: 'true',
  },
  pending: {},
  backupLimit: 5,
  backups: [
    demoArchive('zero', 12, 72),
    demoArchive('server', 32, 384),
    demoArchive('val', 50, 201),
    demoArchive('zero', 170, 68, { safety: true, canDelete: true }),
    demoArchive('server', 1472, 360, { canDelete: true }),
    demoArchive('val', 2045, 194, { canDelete: true }),
    demoArchive('server', 2912, 359, { canDelete: true }),
  ],
  metrics: {
    cpuCount: 4,
    memoryBytes: 2.4 * 1024 ** 3,
    memoryLimitBytes: 4 * 1024 ** 3,
    cpu: '18.4%',
    memory: '2.4 GiB / 4 GiB',
    host: { MemAvailable: 5.6 * 1024 ** 3 },
    services: [
      { name: 'duckcatmine-minecraft-1', memoryBytes: 2.4 * 1024 ** 3 },
      { name: 'duckcatmine-admin-panel-1', memoryBytes: 42 * 1024 ** 2 },
    ],
  },
  logs: '[18:44:02] Server ready. 4 players online.',
  plugins: 'DuckCatWelcome, DuckCatTowers, BlueMap, SkinsRestorer, mCraft',
};
let messageId = 3;
const inventories: any = {};
const statusByPlayer: any = {};
const towers = [
  {
    id: 'medieval',
    name: 'Bastion médiéval',
    style: 'Pierre et bois',
    width: 3,
    height: 6,
    length: 3,
    range: 32,
    defensive: true,
  },
  {
    id: 'fantasy',
    name: 'Tour arcanique',
    style: 'Améthyste et purpur',
    width: 3,
    height: 6,
    length: 3,
    range: 32,
    defensive: true,
  },
  {
    id: 'modern',
    name: 'Poste moderne',
    style: 'Fer et cuivre',
    width: 3,
    height: 6,
    length: 3,
    range: 32,
    defensive: true,
  },
];
const demoPlugins = [
  {
    name: 'DuckCatWelcome',
    version: '2.0.0',
    filename: 'DuckCatWelcome.jar',
    core: true,
  },
  {
    name: 'DuckCatTowers',
    version: '2.0.0',
    filename: 'DuckCatTowers.jar',
    core: true,
  },
  { name: 'BlueMap', version: '5.29', filename: 'BlueMap.jar', core: true },
  {
    name: 'WorldEdit',
    version: '7.4.6',
    filename: 'WorldEdit.jar',
    core: true,
  },
  {
    name: 'SkinsRestorer',
    version: '15.12.6',
    filename: 'SkinsRestorer.jar',
    core: true,
  },
];
let demoPending: any[] = [];
const demoCatalog = [
  {
    id: 'permissions',
    name: 'Permissions du village',
    description:
      'Des rôles simples pour les joueurs, les bâtisseurs et les administrateurs.',
    author: 'Exemple fictif',
    downloads: 24500,
  },
  {
    id: 'quests',
    name: 'Les petites quêtes',
    description:
      'Quelques objectifs à partager pour animer les soirées de jeu.',
    author: 'Exemple fictif',
    downloads: 18200,
  },
  {
    id: 'protect',
    name: 'Protection des constructions',
    description: 'Protéger sa maison et inviter ses amis à y construire.',
    author: 'Exemple fictif',
    downloads: 46700,
  },
];
const apocalypseRules = { pvp: false, destruction: true, globalCap: gzSettings['global-cap'] };
let apocalypseThreat = wavePreview(3.4);
function encountersAtWave(marchSeconds?: number) {
  const hp = waveHealth(gzSettings['mob-nemesis-health'], apocalypseThreat);
  return demoEncounters(apocalypseThreat.wave, hp, marchSeconds);
}
let apocalypseEnabled = true;
let cityEpoch = 2;
let freshCity = false;
let renderedAt = Date.now() - 3600000;
let mapSlice: number | null = null;
const evacuated = new Set<string>();
let weather: { kind: keyof typeof forecasts, start: number, duration: number, marching?: boolean, announced?: boolean } | null = null;
const crewAt = { Alex: { x: -124, z: 172 }, Sam: { x: 126, z: -58 }, Mia: { x: 2, z: 4 } };
function canMarch(encounters: ReturnType<typeof demoEncounters>) {
  return apocalypseEnabled && Date.now() >= gzFlightEnd && demoCanMarch(encounters) &&
    Object.keys(crewAt).some(name => !evacuated.has(name));
}
function demoAtmosphere() {
  const age = weather ? Math.floor((Date.now() - weather.start) / 1000) - 20 : 0;
  if (weather && (!apocalypseEnabled || age >= weather.duration)) weather = null;
  // A new spawn or evacuation during the warning can leave the column without a route or room.
  if (weather?.kind === 'migration' && age >= 0 && !weather.marching) {
    if (canMarch(encountersAtWave())) weather.marching = true;
    else {
      weather = null;
      gzEvents.unshift({ at: Date.now(), kind: 'atmosphere', text: 'Traversée annulée, aucun axe ou groupe disponible.' });
    }
  }
  if (weather?.kind === 'eclipse' && age >= 0 && !weather.announced) {
    weather.announced = true;
    gzEvents.unshift(signal('eclipse', 'atmosphere', 'Éclipse en cours. Les lampadaires viennent de s’éteindre.'));
  }
  const phase = !weather ? 'idle' : age < 0 ? 'warning' : 'active';
  const [label, hint] = weather ? forecasts[weather.kind] : ['', ''];
  const march = phase === 'active' && weather?.kind === 'migration';
  const encounters = encountersAtWave(march ? age : undefined);
  const atmosphere = {
    phase, label, hint, kind: weather?.kind ?? '', automatic: gzSettings.atmosphere,
    routeLength: 600,
    canMarch: !weather && coldPhase === 'idle' && canMarch(encounters),
    secondsLeft: weather ? (age < 0 ? -age : weather.duration - age) : 0,
    count: march ? migrationSize : 0, progress: march ? Math.floor(age * 100 / migrationDuration) : 0,
    route: march ? 'Nord → Sud · X 120' : '',
  };
  return { atmosphere, encounters };
}
// Match the scenario clock. The demo opens 35 seconds into an automatic front.
let coldPhase: 'idle' | 'warning' | 'active' = gzSettings['cold-front'] ? 'active' : 'idle';
let coldElapsed = coldPhase === 'active' ? 35 : 0;
let coldDuration = gzSettings['cold-duration'] * 60;
let coldUpdated = 0;
let coldManual = false;
function setColdPhase(phase: typeof coldPhase, manual = false) {
  coldPhase = phase;
  coldElapsed = 0;
  coldUpdated = Date.now();
  if (phase === 'warning') {
    coldDuration = gzSettings['cold-duration'] * 60;
    coldManual = manual;
  }
}
function demoCold() {
  const now = Date.now();
  const automatic = gzSettings['cold-front'];
  const paused = () => !apocalypseEnabled || !!weather || (coldPhase === 'idle'
    ? !automatic || evacuated.size >= 3
    : !coldManual && evacuated.size >= 3);
  const duration = () => coldPhase === 'idle' ? gzSettings['cold-interval'] * 60
    : coldPhase === 'warning' ? 30 : coldDuration;
  if (!coldUpdated || paused()) coldUpdated = now;
  const elapsed = Math.floor((now - coldUpdated) / 1000);
  coldUpdated += elapsed * 1000;
  coldElapsed += elapsed;
  if (coldPhase === 'idle' && !automatic) coldElapsed = 0;
  if (!paused() && coldElapsed >= duration()) {
    setColdPhase(coldPhase === 'idle' ? 'warning' : coldPhase === 'warning' ? 'active' : 'idle');
  }
  return {
    phase: coldPhase, paused: paused(), automatic, nativeFrostbite: true,
    secondsLeft: coldPhase === 'idle' && !automatic ? 0 : Math.max(0, duration() - coldElapsed),
    durationMinutes: gzSettings['cold-duration'],
  };
}
// This bite predates any settings edits. Keep the original duration for Sam's snapshot.
const biteDuration = gzSettings['infection-seconds'];
const bitePercent = 63;
const biteAge = Math.ceil(biteDuration * bitePercent / 100);
let signalId = 0;
function signal(type: RadioEvent['signal'], kind: string, text: string, age = 0) {
  return { id: 'radio-demo-' + ++signalId, signal: type, kind, text, at: Date.now() - age * 1000 };
}
const gzEvents: { at: number; kind: string; text: string; id?: string; signal?: RadioEvent['signal'] }[] = [
  signal('siege', 'siege', 'L’avant-poste des Corbeaux est attaqué. Boutique est, X 89 · Z −66.', 3),
  signal('zombie', 'carrier', 'Le Revenant de Lea porte son sac dans le quartier est.', 7),
  signal('extraction', 'extraction', 'Balise activée sur le parvis du commissariat ouest. Deux survivants à évacuer.', 12),
  signal('alarm', 'alarm', 'Une alarme retentit près de l’hôpital. X 162 · Z −6.', 18),
  signal('drop', 'drop', 'La caisse de ravitaillement a touché le sol. X −65 · Z −207.', 24),
  signal('generator', 'generator', 'Panne sèche à l’atelier sud. L’éclairage et les défenses sont coupés.', 29),
  {at:Date.now()-32000, kind:'survivor', text:'Alma appelle à l’aide dans le secteur ouest.'},
  {at:Date.now()-56000, kind:'death', text:'Noah a laissé son sac dans le quartier est.'},
  { at: Date.now() - biteAge * 1000, kind: 'bite', text: 'Sam a été mordu près de l’hôpital.' },
  { at: Date.now() - (biteAge + 42) * 1000, kind: 'join', text: 'Sam a rejoint Ground Zero' },
  {
    at: Date.now() - 180000,
    kind: 'horde',
    text: 'Une horde approche du centre-ville',
  },
  signal('eclipse', 'atmosphere', 'Une éclipse recouvre la ville. Les lampadaires s’éteignent.', 680),
];
let gzDeparture = {
  members: ['Noah', 'Lea'],
  phase: 'waiting',
  target: 'chambres séparées',
};
let gzDepartureEnd = 0;
const gzRelocated = new Map<string, { x: number; z: number }>();
const gzOutages = new Set<string>();
let gzFlightEnd = Date.now() + 108_000;
const gzCrates = [
  {id:'north',x:-65,y:65,z:-207,landed:true,secondsLeft:226},
  {id:'east',x:195,y:65,z:-98,landed:false,secondsLeft:416},
];
function demoLayers(gauges: ReturnType<typeof demoVehicles>['gauges']) {
  const second = Date.now() / 1000;
  const remainingSeconds = Math.ceil((gzFlightEnd - Date.now()) / 1000);
  return {
    supplyDrops: gzCrates,
    extractions: apocalypseEnabled && remainingSeconds > 0 ? [{
      x: -144, y: 65, z: 96, label: 'Parvis du commissariat ouest', radius: 7, passengers: 2, remainingSeconds,
    }] : [],
    activeSieges: [{id:'shop',x:89,y:66,z:-110,attackers:3},{id:'office',x:-183,y:66,z:211,attackers:1}],
    noiseZones: [
      {id:'signal',x:162,y:65,z:-6,radius:78,count:4,kind:'shot',remainingMs:12000-(second%10)*1000},
      {id:'steps',x:102,y:65,z:-68,radius:32,count:2,kind:'noise',remainingMs:12000-(second%7)*1000},
      ...(gauges ? [{id:'south',x:-124,y:65,z:172,radius:gauges.noise,count:3,kind:'noise',remainingMs:12000-(second%1)*1000}] : []),
    ],
  };
}
const gzHelp = [{x:-180,y:65,z:-58,name:'Alma',role:'cook',state:'waiting'}];
let cured = false;
const coverStart = Date.now();
function demoApocalypse() {
  if (gzDepartureEnd && Date.now() >= gzDepartureEnd) {
    gzEvents.unshift({
      at: gzDepartureEnd, kind: 'departure',
      text: gzDeparture.members.join(' et ') + ' se réveillent dans des maisons différentes.',
    });
    gzDeparture = { ...gzDeparture, members: [], phase: 'waiting' };
    gzDepartureEnd = 0;
  }
  const { atmosphere, encounters } = demoAtmosphere();
  const cold = demoCold();
  const { vehicles, vehiclePositions, gauges } = demoVehicles(
    apocalypseEnabled && !evacuated.has('Alex') && !gzRelocated.has('Alex'),
  );
  const layers = apocalypseEnabled ? {
    ...demoLayers(gauges), vehiclePositions, infectedPositions: encounters.infectedPositions,
  } : {
    infectedPositions: [], vehiclePositions: [], activeSieges: [], noiseZones: [], supplyDrops: [], extractions: [],
  };
  return {
    installed: true,
    stale: false,
    ageSeconds: 0,
    version: 3,
    capabilities: [
      'live-map', 'extractions', 'biometrics', 'bestiary-spawn', 'weapon-lab', 'emergency-radio',
      'cold-front', 'atmosphere', 'metro', 'terrain-rebuild',
      'departure', 'supply-drops', 'survivors', 'nemesis', 'power-grid',
      'teleport',
      'mouse-driving',
      'infected-map',
      'map-teleport',
      'bed-spawns', 'survivor-gps', 'visual-gps',
      'city-renovation',
      'radar-100',
      'horror-v1',
      'horror-v2',
      'infected-tuning',
      'weapon-recoil',
      'indoor-encounters',
      'renovation-v3',
    ],
    departure: gzDeparture,
    generatedAt: Date.now(),
    running: true,
    enabled: apocalypseEnabled,
    cold, atmosphere,
    world: 'ground_zero',
    epoch: cityEpoch,
    generatedCity: true, metro, mapRendering: false,
    express: [
      {name:'Nacelle', x:-48, z:-816, district:'Docks'},
      {name:'Cryoparc', x:-48, z:-1584, district:'La Fracture'},
      {name:'Col Blanc', x:-48, z:-2256, district:'La Fracture'},
      {name:'Solstice', x:1584, z:-1872, district:'Verre Noir'},
      {name:'Verre Noir', x:2160, z:-816, district:'Verre Noir'},
      {name:'Silex', x:1008, z:-48, district:'Silex'},
      {name:'Arcades', x:2064, z:48, district:'Verre Noir'},
      {name:'Silice', x:1872, z:1776, district:'Faubourgs'},
      {name:'Canopée', x:48, z:2160, district:'Les Vergers'},
      {name:'Équinoxe', x:48, z:912, district:'Orchidées'},
      {name:'Vergers', x:-1392, z:1776, district:'Docks'},
      {name:'Digue', x:-1584, z:528, district:'Docks'},
      {name:'Marée', x:-912, z:48, district:'Docks'},
      {name:'Amirauté', x:-1584, z:-528, district:'Docks'},
      {name:'Ferrières', x:-1968, z:-1200, district:'Port englouti'},
      {name:'Aurore', x:-1296, z:-1968, district:'Docks'},
      {name:'Belvédère', x:528, z:-4656, district:'Hauts de givre'},
      {name:'Chantiers', x:4368, z:-2736, district:'Forges mortes'},
      {name:'Roselière', x:-2736, z:3120, district:'Les Vergers'},
      {name:'Serrières', x:-4944, z:144, district:'Archipel'},
      {name:'Cantera', x:4176, z:3216, district:'Salines rouges'},
      {name:'Bois Long', x:-240, z:4944, district:'Les Vergers'},
    ],
    database: true,
    time: { day: 4, night: false, ticks: 11400 },
    grid: { vending:12, pumps:4, generators:3, outages:gzOutages.size },
    ...encounters, ...layers, survivorNpcs:gzHelp, nextSupplyDropSeconds:400,
    bags: !apocalypseEnabled || cityEpoch > 2 ? [] : [
      { id:'noah-1', owner:'Noah', x:207, y:65, z:110, secondsLeft:97, items:14, guarded:false },
      { id:'lea-2', owner:'Lea', x:207, y:58, z:-10, secondsLeft:296, items:9, guarded:true },
    ],
    sites:[], landmarks:[
      {label:'Hôpital',kind:'hospital',x:142,z:-142},
      {label:'Supermarché',kind:'supermarket',x:192,z:192},
      {label:'Pharmacie',kind:'pharmacy',x:83,z:37},
      {label:'Commissariat',kind:'police',x:-144,z:96},
      {label:'Supermarché',kind:'supermarket',x:-96,z:-144},
    ],
    vehicles, resourcePack:{available:true,readyPlayers:3},
    threat: {
      ...apocalypseThreat,
      phase: freshCity ? 'preparation' : 'pressure',
      phaseLabel: freshCity ? 'préparation' : 'pression',
      secondsLeft: 74,
      hordes: 3,
    },
    rules: {...apocalypseRules,minSpawnDistance:110,maxSpawnDistance:190,despawnDistance:200},
    radarRange: 100,
    weaponModels: true,
    weaponLab: __DEMO_WEAPON_LAB__,
    archetypes: activeArchetypes({ archetypes: demoArchetypes, settings: gzSettings }),
    archetypeLabels: Object.fromEntries(demoArchetypes.map(a => [a.id, a.name])),
    incubatingAnimals: 1,
    activeInfections: cured || freshCity ? 0 : 1,
    activeBags: apocalypseEnabled && cityEpoch === 2 ? 2 : 0,
    damagedBlocks: freshCity ? 0 : 3,
    survivors: [
      {
        name: 'Alex',
        y: 65,
        yaw: 0,
        ...crewAt.Alex,
        water:82,
        inVehicle: !!gauges, gauges,
        health: 14,
        mainHand: { ...gzItems.find(i => i.id === 'smg'), amount: 1 },
        infectionSeconds: null,
        team: 'Corbeaux',
        points: 340,
        lifeSeconds: 2710,
      },
      {
        name: 'Sam',
        y: 65,
        yaw: -90,
        ...crewAt.Sam,
        health: 6.5,
        water:24,
        mainHand: { ...gzItems.find(i => i.id === 'pistol'), amount: 1 },
        offHand: { ...gzItems.find(i => i.id === 'smoke_flare'), amount: 2 },
        infectionSeconds: cured ? null : biteDuration - biteAge,
        infectionPercent: cured ? undefined : bitePercent,
        infectionStage: cured ? undefined : 'Toux',
        team: 'Corbeaux',
        points: 95,
        lifeSeconds: 980,
      },
      {
        name: 'Mia',
        water:98,
        y: 65,
        yaw: 0,
        ...crewAt.Mia,
        health: 20,
        infectionSeconds: null,
        team: null,
        points: 0,
        lifeSeconds: 120,
      },
    ]
      .map(s => {
        const at = gzRelocated.get(s.name) ?? s;
        return { ...s, x: at.x, z: at.z, inRefuge: false, sector: 'Centre-ville' };
      })
      .map((s) => ({
        skills: { vitality: s.name === 'Alex' ? 1 : 0, strength: s.name === 'Sam' ? 1 : 0 },
        maxHealth: 20 + rewards(apocalypseThreat.wave).hp + (s.name === 'Alex' ? 4 : 0), canAssist: true,
        camouflageSeconds: s.name === 'Sam' ? Math.max(0, 60 - Math.floor((Date.now() - coverStart) / 1000)) : 0,
        jetpack: { equipped: s.name !== 'Mia', active: false, fuelLitres: s.name === 'Sam' ? 8.5 : 0 },
        ...s, powerOff: gzOutages.has(s.name),
        rainExposure: atmosphere.kind === 'rain' && atmosphere.phase === 'active'
          ? (s.name === 'Sam' ? 100 : 0) : undefined,
        cold: cold.phase !== 'active' ? undefined
          : s.name === 'Alex' ? { exposure: 0, protection: 'Cuir' }
          : { exposure: Math.min(100, Math.floor(coldElapsed * 100 / 45)), protection: '' },
      }))
      .filter((s) => apocalypseEnabled && !evacuated.has(s.name)),
    teams: freshCity ? [] : [{ name: 'Corbeaux', members: ['Alex', 'Sam'] }],
    classicProfilesHeld: 0,
    borderSize: 3072,
    map: demoMap(mapSlice, metro.y).bounds,
    mapRenderedAt: renderedAt,
    settings: gzSettings,
    settingsCatalog: gzCatalog,
    presets: gzPresets,
    items: gzItems,
    events: gzEvents.slice(0, 60),
    leaderboard: freshCity ? [] : [
      { name: 'Alex', points: 340, alive:true, kills:12, lifeSeconds:2710, careerPoints:890, bestSurvivalSeconds:4310 },
      { name: 'Sam', points: 95, alive:true, kills:4, lifeSeconds:980, careerPoints:290, bestSurvivalSeconds:1500 },
      { name: 'Mia', points: 0, alive:true, kills:0, lifeSeconds:120, careerPoints:20, bestSurvivalSeconds:300 },
    ],
  };
}
export async function request(url: string, method = 'GET', data: any = {}) {
  const u = new URL(url, 'https://demo.invalid');
  if (u.pathname === '/api/me' || u.pathname === '/api/login')
    return { username: 'Alex', csrf: 'demo' };
  state.metrics.at = new Date().toISOString();
  if (u.pathname === '/api/plugins')
    return {
      gameVersion: '26.4',
      observedAt: Date.now(),
      installed: demoPlugins,
      pending: demoPending,
    };
  if (u.pathname === '/api/plugins/search')
    return {
      gameVersion: '26.4',
      hits: demoCatalog.filter((p) =>
        (p.name + ' ' + p.description)
          .toLowerCase()
          .includes((u.searchParams.get('query') || '').toLowerCase()),
      ),
    };
  if (u.pathname.startsWith('/api/plugins/project/')) {
    const p =
      demoCatalog.find((p) => p.id === u.pathname.split('/').at(-1)) ||
      demoCatalog[0];
    return {
      ...p,
      gameVersion: '26.4',
      url: 'https://modrinth.com/plugins',
      versions: [
        {
          id: p.id + '-v',
          name: '1.0.0',
          type: 'release',
          date: '2026-10-01',
          dependencies: [],
        },
      ],
    };
  }
  if (
    u.pathname === '/api/plugins/install' ||
    u.pathname === '/api/plugins/upload'
  ) {
    const p = demoCatalog.find((p) => p.id === data.projectId);
    demoPending.push({
      id: 'demo-' + Date.now(),
      name: p?.name || data.filename.replace(/\.jar$/i, ''),
      version: '1.0.0',
      source: 'Démonstration',
      missingDependencies: [],
    });
    return { id: 'demo-job' };
  }
  if (u.pathname === '/api/plugins/cancel') {
    demoPending = demoPending.filter((p) => p.id !== data.artifact);
    return { id: 'demo-job' };
  }
  if (u.pathname === '/api/apocalypse') {
    const status = demoApocalypse();
    const name = u.searchParams.get('monitor');
    if (name) status.bags = status.bags.filter(bag => bag.owner === name);
    return structuredClone(status);
  }
  if (u.pathname === '/api/apocalypse/live') {
    const { generatedAt, world, epoch, survivors, infectedPositions, vehiclePositions,
      activeSieges, noiseZones, supplyDrops, extractions } = demoApocalypse();
    return structuredClone({ generatedAt, world, epoch, ageMs: 0, stale: !apocalypseEnabled,
      survivorPositions: survivors, infectedPositions, vehiclePositions, activeSieges, noiseZones,
      supplyDrops, extractions });
  }
  if (u.pathname === '/api/apocalypse/action') {
    if (data.action === 'map') {
      mapSlice = data.value?.slice ?? null;
      renderedAt = Date.now();
      return { result: 'Aperçu de démonstration actualisé.' };
    }
    if (['cure', 'rally', 'radio'].includes(data.action)) {
      const crew = demoApocalypse().survivors;
      const player = crew.find(s => s.name === data.player);
      if (!player) throw new Error('Ce joueur a quitté Ground Zero.');
      if (data.action === 'cure') {
        if (!player.infectionSeconds) throw new Error('Aucune infection à soigner.');
        cured = true;
      }
      if (data.action === 'rally') {
        const mate = crew.find(s => s.name === data.beside);
        if (!mate?.team || mate === player || mate.team !== player.team)
          throw new Error('Sélectionne un coéquipier en ligne.');
        gzRelocated.set(player.name, { x: mate.x + 2, z: mate.z });
      }
      return { result: 'Démonstration · Action simulée pour ' + player.name + '.' };
    }
    if (data.action === 'atmosphere') {
      const { atmosphere: current } = demoAtmosphere();
      const kind = data.value as keyof typeof forecasts | 'stop';
      if (kind === 'stop') weather = null;
      else {
        if (!apocalypseEnabled || weather || demoCold().phase !== 'idle' || !Object.hasOwn(forecasts, kind)
            || (kind === 'migration' && !current.canMarch)) throw new Error('Événement indisponible.');
        weather = { kind, start: Date.now(), duration: kind === 'migration' ? migrationDuration : gzSettings[kind + '-seconds'] };
      }
      const text = weather ? forecasts[weather.kind][0] + ' dans 20 secondes.' : 'Fin de l’alerte.';
      gzEvents.unshift({ at: Date.now(), kind: 'atmosphere', text });
      return { result: text };
    }
    if (data.action === 'cold') {
      const start = data.value === 'start';
      if (start && weather) throw new Error('Termine d’abord l’événement en cours.');
      if (start && !apocalypseEnabled) throw new Error('Ouvre Ground Zero pour lancer une vague de froid.');
      demoCold();
      if (start !== (coldPhase === 'idle')) throw new Error('L’alerte au froid a changé.');
      setColdPhase(start ? 'warning' : 'idle', start);
      const text = start ? 'Une vague de froid arrive dans 30 secondes.' : 'Fin de l’alerte au froid.';
      gzEvents.unshift({ at: Date.now(), kind: 'cold', text });
      return { result: text };
    }
    if(data.action === 'outage'){
      if(data.value.minutes==='stop') gzOutages.delete(data.value.player);
      else gzOutages.add(data.value.player);
      return { result: 'Réseau du quartier modifié dans la démo.' };
    }
    if (data.action === 'spawn' || data.action === 'nemesis') {
      const current = demoApocalypse();
      const { player, kind } = data.action === 'spawn' ? data.value ?? {} : { player: data.value, kind: 'nemesis' };
      const blocked = spawnBlock(current, kind);
      if (blocked) throw new Error(blocked);
      if (!spawnPlayers(current).includes(player)) throw new Error('Choisis un survivant disponible.');
      const target = current.survivors.find(s => s.name === player);
      const mob = current.archetypes.find(m => m.id === kind);
      demoSpawn(kind, target, current);
      const text = kind === 'nemesis' ? 'Némésis approche de ' + target.name + '.'
        : mob.name + ' apparu près de ' + target.name + '.';
      gzEvents.unshift({ at: Date.now(), kind: 'admin', text });
      return { result: 'Démonstration · ' + text };
    }
    if(['drop','survivor'].includes(data.action)){
      const target = demoApocalypse().survivors.find(s=>s.name===data.value);
      if(!target || !target.canAssist) throw new Error('Choisis un survivant disponible.');
      const point={x:target.x+52,y:65,z:target.z+54};
      if(data.action==='drop') gzCrates.push({...point,id:'drop-'+gzCrates.length,landed:false,secondsLeft:420});
      if(data.action==='survivor') gzHelp.push({...point,name:'Indra',role:'scientist',state:'waiting'});
      return {result:'Signal ajouté à la carte de démonstration.'};
    }
    if (data.action === 'departure-start') {
      gzDeparture.phase = 'countdown';
      gzDepartureEnd = Date.now() + 5000;
      return { result: 'Dans 5 secondes, chaque joueur se réveillera dans une chambre différente.' };
    }
    if (data.action === 'departure-cancel') {
      gzDeparture.members = [];
      gzDeparture.phase = 'waiting';
      gzDepartureEnd = 0;
    }
    if (data.action === 'teleport-point') {
      gzRelocated.set('Alex', { x: data.value.x, z: data.value.z });
      return {
        result:
          'Démonstration : Alex a rejoint le point choisi. Aucun serveur contacté.',
      };
    }
    if (data.action === 'teleport') {
      const at = demoApocalypse().survivors.find(
        (s) => s.name === data.value.target,
      );
      if (!at || at.name === data.value.player)
        throw new Error('Choisis un autre survivant présent.');
      gzRelocated.set(data.value.player, { x: at.x + 2, z: at.z });
      return {
        result: `Démonstration : ${data.value.player} a rejoint ${at.name}.`,
      };
    }
    if (data.action === 'enable' || data.action === 'disable') {
      demoCold();
      apocalypseEnabled = data.action === 'enable';
      pauseHunter(!apocalypseEnabled);
    }
    if (data.action === 'set') {
      const field = gzCatalog.find(f => f.key === data.value?.key) as Setting | undefined;
      if (!field || !valid(field, data.value.value)) throw new Error('Réglage invalide.');
      gzSettings[field.key] = data.value.value;
      if (coldPhase === 'idle' && data.value.key === 'cold-front')
        setColdPhase('idle');
    }
    if (data.action === 'preset')
      Object.assign(gzSettings, gzPresets[data.value].values);
    if (data.action === 'evacuate') evacuated.add(data.value);
    if (data.action === 'give') {
      gzEvents.unshift({
        at: Date.now(),
        kind: 'admin',
        text: `Alex a donné ${data.value.count} × ${gzItems.find((i) => i.id === data.value.item)?.name} à ${data.value.player} (démo)`,
      });
      return { result: 'Démonstration : don simulé, aucun serveur contacté.' };
    }
    if (data.action === 'lives-reset') {
      if (demoApocalypse().survivors.length)
        throw new Error(
          'Fais d’abord sortir tous les survivants de Ground Zero.',
        );
      evacuated.clear();
      apocalypseThreat = wavePreview(1, 0);
    }
    if (data.action.startsWith('world-'))
      throw new Error(
        'Le monde de démonstration est déjà associé. Cette opération est simulée uniquement sur un monde absent.',
      );
    apocalypseRules.globalCap = gzSettings['global-cap'];
    if (data.action === 'status' || data.action === 'settings')
      return {
        result:
          'Monde : ground_zero | base : OK\nInventaires classiques gardés : 0\nDémonstration : aucune action sur un serveur réel.',
      };
    if (data.action === 'pvp') apocalypseRules.pvp = !!data.value;
    if (data.action === 'destruction')
      apocalypseRules.destruction = !!data.value;
    if (data.action === 'threat') {
      if (!Number.isFinite(data.value) || data.value < 1 || data.value > lastWave)
        throw new Error('Choisis une menace entre 1 et ' + lastWave + '.');
      apocalypseThreat = wavePreview(threatLevel(data.value));
      return { result: 'Démonstration · Vague ' + apocalypseThreat.wave + ' sur ' + lastWave };
    }
    if (data.action === 'selftest')
      return {
        result: [
          'OK  objets du scénario : 27 objets authentifiés',
          'OK  siège en situation : porte en bois enfoncée par un errant en 14 coups, roche intacte',
          'OK  faune contaminée : vache convertie en bétail infecté',
          'OK  réveil dans un lit intact, mains vides ou un seul outil',
          'Autotest réussi.',
        ].join('\n'),
      };
    return { result: 'Démonstration : action simulée.' };
  }
  if (u.pathname === '/api/status')
    return structuredClone({ ...state, observedAt: new Date().toISOString() });
  if (u.pathname === '/api/chat') {
    demoAtmosphere();
    const events = gzEvents.slice(0, 60).filter(row => row.signal).map(({ id, at, text, signal }) => ({ id, at, text, signal }));
    return { messages: [...messages], radio: { available: true, stale: false, enabled: apocalypseEnabled, events } };
  }
  if (u.pathname === '/api/chat/send') {
    if (data.mode === 'broadcast') {
      const draft = validateBroadcast(data.message);
      if (draft.error || !draft.length) throw new Error(draft.error || 'Écris une annonce.');
      const count = demoApocalypse().survivors.length;
      if (!apocalypseEnabled || !count) throw new Error('Aucun survivant disponible.');
      gzEvents.unshift(signal('broadcast', 'broadcast', 'Alex · ' + data.message.trim()));
      gzEvents.length = Math.min(60, gzEvents.length);
      return { ok: true, result: 'Annonce simulée pour ' + count + ' survivant' + (count > 1 ? 's.' : '.') };
    }
    messages.push({
      id: `demo:${++messageId}`,
      at: new Date().toLocaleTimeString('fr', {
        hour: '2-digit',
        minute: '2-digit',
      }),
      author: 'Alex',
      message: data.message,
      ...{ source: 'web' },
    });
    return { ok: true };
  }
  if (u.pathname === '/api/items/catalog') return catalog;
  if (u.pathname === '/api/skins/catalog')
    return {
      source: 'https://craftdex.net',
      skins: Array.from({ length: 12 }, (_, i) => ({
        id: `demo${i}`,
        hash: `demo${i}`,
        name:
          [
            u.searchParams.get('query') || 'Explorateur',
            'Bâtisseur',
            'Aventurier',
            'Gardien',
          ][i % 4] +
          ' ' +
          (i + 1),
        source: 'craftdex',
      })),
    };
  if (/\/api\/players\/[^/]+\/details/.test(u.pathname)) {
    const name = u.pathname.split('/')[3];
    statusByPlayer[name] ||= {
      name,
      health: 20,
      maxHealth: 20,
      food: 18,
      level: 12,
      gamemode: 'survival',
      world: 'world',
      x: 40,
      y: 65,
      z: -80,
      op: state.ops.some((p) => p.name === name),
      selected: 0,
    };
    const make = (section, count) =>
      Array.from({ length: count }, (_, i) => ({
        slot: `${section}:${section === 'equipment' ? ['head', 'chest', 'legs', 'feet', 'offhand'][i] : i}`,
        rev: '1',
        id: i < 6 && section === 'main' ? catalog.items[i] : '',
        name:
          i < 6 && section === 'main'
            ? catalog.meta[catalog.items[i]].name
            : '',
        amount: i < 6 ? i * 3 + 1 : 0,
      }));
    inventories[name] ||= {
      main: make('main', 36),
      equipment: make('equipment', 5),
      ender: make('ender', 27),
    };
    return structuredClone({
      status: { ...statusByPlayer[name], scenario: demoApocalypse().survivors.some(s => s.name === name) ? 'ground_zero' : null },
      inventory: inventories[name],
    });
  }
  if (u.pathname === '/api/players/live-action') {
    const s = statusByPlayer[data.player];
    if (data.operation === 'heal') s.health = 20;
    if (data.operation === 'feed') s.food = 20;
    if (data.operation === 'xp') s.level += data.levels;
    if (data.slot) {
      const group = data.slot.split(':')[0],
        item = inventories[data.player][group].find(
          (i) => i.slot === data.slot,
        );
      if (data.operation === 'set')
        Object.assign(item, {
          id: data.item,
          amount: data.count,
          name: catalog.meta[data.item]?.name,
        });
      if (data.operation === 'clear')
        Object.assign(item, { id: '', amount: 0, name: '' });
      if (data.operation === 'amount') item.amount = data.count;
      if (data.operation === 'swap') {
        const target = inventories[data.player][
          data.targetSlot.split(':')[0]
        ].find((i) => i.slot === data.targetSlot);
        const a = { id: item.id, amount: item.amount, name: item.name };
        Object.assign(item, {
          id: target.id,
          amount: target.amount,
          name: target.name,
        });
        Object.assign(target, a);
      }
    }
    return { ok: true };
  }
  if (u.pathname === '/api/command') {
    const [cmd, p1, p2] = data.command.split(' ');
    if (cmd === 'gamemode' && statusByPlayer[p2])
      statusByPlayer[p2].gamemode = p1;
    if (cmd === 'op' && !state.ops.some((p) => p.name === p1))
      state.ops.push({ name: p1 });
    if (cmd === 'deop') state.ops = state.ops.filter((p) => p.name !== p1);
    if (
      cmd === 'whitelist' &&
      p1 === 'add' &&
      !state.whitelist.some((p) => p.name === p2)
    )
      state.whitelist.push({ name: p2 });
    if (cmd === 'gamerule') state.gamerules[p1] = p2;
    return { result: 'Modification appliquée dans cette démo.' };
  }
  if (u.pathname === '/api/towers/catalog')
    return { active: true, towers: [...towers] };
  if (u.pathname === '/api/towers/check')
    return { result: 'Terrain libre. Prêt à construire.' };
  if (u.pathname === '/api/towers/place')
    return { result: 'Construction posée dans la démo.' };
  if (u.pathname === '/api/mobs/spawn') return { spawned: data.count };
  if (u.pathname === '/api/towers/upload') {
    const tower = {
      id: 'personal',
      name: data.filename,
      width: 12,
      height: 8,
      length: 12,
      preview: Array(16).fill('SSSSSSSSSSSSSSSS').join('/'),
    };
    towers.push(tower as any);
    return { tower };
  }
  if (u.pathname === '/api/settings') {
    state.pending = data;
    return { pending: data };
  }
  if (u.pathname === '/api/map/policy') {
    state.mapPolicy = data.policy;
    return { id: 'demo-policy' };
  }
  if (u.pathname === '/api/jobs') {
    if (data.type === 'val-reset' || data.type === 'zero-reset') {
      const val = data.type === 'val-reset';
      if (data.password !== 'demo' || data.confirm !== (val ? 'EFFACER VAL' : 'EFFACER ZERO'))
        throw new Error('Vérifie la confirmation et le code de démonstration.');
      if (val) {
        if (data.identity !== state.valIdentity) throw new Error('Le Val a changé.');
        state.valIdentity = crypto.randomUUID().replaceAll('-', '').repeat(2);
      } else {
        if (data.epoch !== cityEpoch || data.world !== 'ground_zero') throw new Error('La ville a changé.');
        for (const name of Object.keys(crewAt)) evacuated.add(name);
        freshCity = true;
        weather = null;
        gzFlightEnd = renderedAt = gzDepartureEnd = 0;
        gzDeparture = { ...gzDeparture, members: [], phase: 'waiting' };
        cityEpoch++;
        resetHunter();
        mapSlice = null;
        gzRelocated.clear();
        gzOutages.clear();
        apocalypseThreat = wavePreview(1, 0);
        apocalypseEnabled = true;
      }
      return { id: 'demo-' + data.type };
    }
    if (data.type === 'terrain-rebuild') {
      if (apocalypseEnabled || data.epoch !== cityEpoch || data.world !== 'ground_zero' ||
          data.confirm !== 'RECONSTRUIRE' || data.password !== 'demo')
        throw new Error('Vérifie la pause, la confirmation et le code de démonstration.');
      cityEpoch++;
      resetHunter();
      renderedAt = 0;
      mapSlice = null;
      gzRelocated.clear();
      return { id: 'demo-rebuild' };
    }
    if (['backup', 'restore', 'backup-delete'].includes(data.type)) {
      const scope = data.scope ?? 'server';
      if (!['server', 'val', 'zero'].includes(scope)) throw new Error('Catégorie inconnue.');
      const current = state.backups.filter(b => b.scope === scope);
      if (data.type !== 'backup') {
        const archive = current.find(b => b.name === data.backup);
        if (!archive) throw new Error('Archive indisponible pour cette catégorie.');
        const keyword = data.type === 'restore' ? 'RESTAURER' : 'SUPPRIMER';
        if (data.confirm !== keyword || data.password !== 'demo')
          throw new Error('Vérifie la confirmation et le code de démonstration.');
        if (data.type === 'backup-delete') {
          if (!archive.canDelete) throw new Error('La sauvegarde la plus récente est protégée.');
          state.backups = state.backups.filter(b => b !== archive);
          return { id: 'demo-job' };
        }
      }
      const mib = current[0]?.size / 1024 ** 2 || 100;
      const snapshot = demoArchive(scope, 0, mib, { safety: data.type === 'restore' });
      state.backups = [
        snapshot,
        ...current.slice(0, state.backupLimit - 1).map(b => ({...b, canDelete: true})),
        ...state.backups.filter(b => b.scope !== scope),
      ].sort((a,b) => b.at.localeCompare(a.at));
      return { id: 'demo-job' };
    }
    if (data.type === 'restart') {
      demoPlugins.push(
        ...demoPending.map((p) => ({
          name: p.name,
          version: p.version,
          filename: p.name + '.jar',
          core: false,
        })),
      );
      demoPending = [];
    }
    return { id: 'demo-job' };
  }
  if (u.pathname === '/api/jobs/demo-val-reset')
    return { status: 'done', ok: true, message: 'Démonstration · Nouveau Val créé. Ground Zero conservé.' };
  if (u.pathname === '/api/jobs/demo-zero-reset')
    return { status: 'done', ok: true, message: 'Démonstration · Génération ' + cityEpoch + ' ouverte. Progression remise à zéro.' };
  if (u.pathname === '/api/jobs/demo-rebuild')
    return { status: 'done', ok: true, message: 'Reconstruction simulée. Génération ' + cityEpoch + ' en pause.' };
  if (u.pathname.startsWith('/api/jobs/'))
    return { status: 'done', ok: true, message: 'Opération simulée terminée.' };
  return { ok: true, result: 'Action simulée.' };
}
export { image } from './demo-image';
