import type { Values } from './ground-zero-settings';

export type Archetype = {
  id: string;
  name: string;
  health?: number;
  damage?: number;
  speed?: number;
};

export function nemesisLabel(boss: { health: number; resistance?: string }) {
  const life = `${boss.health.toLocaleString('fr', { maximumFractionDigits: 2 })} PV`;
  return boss.resistance ? `${life} · ${boss.resistance}` : life;
}

export const coreStats = [
  { key: 'health', label: 'PV max.' },
  { key: 'damage', label: 'Dégâts' },
  { key: 'speed', label: 'Vitesse' },
] as const;

// Keep custom server precision, including values finer than the editor's step.
const formatter = new Intl.NumberFormat('fr', { maximumSignificantDigits: 15 });
export function formatStat(value?: number) {
  return Number.isFinite(value) ? formatter.format(value) : '—';
}

export function activeArchetypes(status: {
  archetypes?: Archetype[];
  archetypeLabels?: Record<string, string>;
  settings?: Values;
}): Archetype[] {
  const rows: Archetype[] =
    status.archetypes ??
    Object.entries(status.archetypeLabels ?? {}).map(([id, name]) => ({
      id,
      name,
    }));
  return rows.map((row) => {
    const { id } = row;
    const name =
      row.name || status.archetypeLabels?.[id] || monsters[id]?.name || id;
    const current: Archetype = { id, name };
    for (const { key } of coreStats) {
      // Apocalypse.svelte keeps acknowledged settings during a stale poll.
      const saved = status.settings?.[`mob-${id}-${key}`];
      const value = [saved, row[key]].find(
        (v): v is number =>
          typeof v === 'number' &&
          Number.isFinite(v) &&
          (key === 'damage' ? v >= 0 : v > 0),
      );
      if (value !== undefined) current[key] = value;
    }
    return current;
  });
}

type FieldNotes = {
  name: string;
  role: string;
  note: string;
  weakness: string;
  noise: string;
  light: string;
  model?: boolean;
  ability?: [key: string, label: string, unit: string];
};

// Most infected use the same hearing radius. The Résonant amplifies each signal.
const search = 'Cherche la source du bruit quand il perd sa cible de vue.';
const shadow = 'La lampe ne le repousse pas. Dans l’ombre, reste silencieux.';
const handle = 'Si l’adulte t’a vu et garde ta piste, il ouvre la porte en bois une seconde après le clic.';
const resonantSpeedFactor = 1.5;

export const monsters: Record<string, FieldNotes> = {
  walker: {
    name: 'Errant',
    role: 'La horde',
    model: true,
    note: 'La meute suit le cri du Hurleur. Même en civil, un adulte qui t’a vu peut ouvrir une porte en bois s’il garde ta piste. Le clic te laisse une seconde.',
    weakness: 'Le camouflage te cache à plus de 3 blocs.',
    noise: 'Suit les alarmes et se laisse détourner par le leurre sonore.',
    light: shadow,
  },
  pursuer: {
    name: 'Poursuivant',
    role: 'La traque',
    model: true,
    note: `Il accélère jusqu’au dernier point de contact. ${handle}`,
    weakness: 'Brise sa ligne de vue et quitte les lieux en silence.',
    noise: 'Un nouveau bruit peut le remettre sur ta piste.',
    light: shadow,
  },
  runner: {
    name: 'Sprinteur',
    role: 'La vitesse',
    model: true,
    note: `Un cri aigu précède sa charge. Il peut s’agripper aux véhicules. ${handle}`,
    weakness: 'Profite de son essoufflement après la charge pour t’éloigner.',
    noise: 'Accourt au bruit du moteur. Un leurre peut le détourner.',
    light: shadow,
    ability: ['sprint-seconds', 'Charge', 's'],
  },
  howler: {
    name: 'Hurleur',
    role: 'L’alarme',
    model: true,
    note: `Dès qu’il te voit, son cri rameute les renforts et effraie les chevaux. ${handle}`,
    weakness:
      'Il s’immobilise avant de crier. Un coup interrompt sa préparation.',
    noise: search,
    light: shadow,
  },
  spitter: {
    name: 'Cracheur d’acide',
    role: 'L’acide',
    model: true,
    note: 'Son crachat laisse une flaque corrosive. Repère les particules vertes avant de traverser.',
    weakness: 'Passe derrière un obstacle pendant qu’il prépare son crachat.',
    noise: search,
    light: shadow,
    ability: ['acid-range', 'Portée du crachat', 'blocs'],
  },
  jumper: {
    name: 'Bondisseur',
    role: 'Le bond',
    model: true,
    note: 'Il bondit depuis le sol et peut s’accrocher à un véhicule en marche.',
    weakness:
      'Cache-toi dès qu’il prend son élan. Sans contact visuel, il renonce au bond.',
    noise: 'Accélère en direction des moteurs qu’il entend.',
    light: shadow,
    ability: ['jump-range', 'Portée du bond', 'blocs'],
  },
  crawler: {
    name: 'Rampant',
    role: 'L’embuscade',
    model: true,
    note: 'Il se faufile sous les ouvertures d’un bloc et se tapit dans les sous-sols.',
    weakness:
      'Le camouflage te dissimule tant que tu restes à plus de 3 blocs.',
    noise: search,
    light: shadow,
  },
  stalker: {
    name: 'Traqueur décharné',
    role: 'La surprise',
    model: true,
    note: 'Il surgit dans les galeries et charge à vue. Ton chien peut te prévenir en grognant.',
    weakness: 'Après son sprint, il doit reprendre son souffle.',
    noise: search,
    light:
      'Pendant l’éclipse, le faisceau direct interrompt sa charge et le fait fuir.',
    ability: ['sprint-seconds', 'Charge', 's'],
  },
  bloated: {
    name: 'Boursouflé',
    role: 'Le poison',
    model: true,
    note: 'À sa mort, ses poches toxiques libèrent un nuage qui persiste autour du corps.',
    weakness:
      'Son nuage reste sur place. Laisse-le se dissiper avant de récupérer le butin.',
    noise: search,
    light: shadow,
    ability: ['gas-radius', 'Rayon du nuage', 'blocs'],
  },
  breaker: {
    name: 'Briseur',
    role: 'La force',
    model: true,
    note: 'En siège, il frappe les portes et les barricades qui lui barrent la route.',
    weakness:
      'Un bruit seul ne suffit pas à lancer un siège. Reste hors de sa vue.',
    noise: search,
    light: shadow,
  },
  abomination: {
    name: 'Abomination',
    role: 'Le cauchemar',
    model: true,
    note: 'Un rugissement annonce sa frappe au sol, qui repousse les survivants autour d’elle.',
    weakness:
      'Elle s’immobilise avant l’impact et ralentit juste après. Sors du cercle.',
    noise: 'Cherche l’origine du bruit sans cible en vue.',
    light: 'Elle ne recule pas devant la lampe. Évite les zones éclairées.',
    ability: ['slam-radius', 'Rayon de la frappe', 'blocs'],
  },
  infected_wolf: {
    name: 'Loup infecté',
    role: 'Le prédateur',
    model: true,
    note: 'Impossible à apprivoiser, il traque les survivants et peut se rabattre sur un animal sain.',
    weakness: 'Un écran de fumée lui fait perdre le contact visuel.',
    noise: 'Suit une piste sonore avant de chercher du bétail.',
    light: shadow,
  },
  infected_black_wolf: {
    name: 'Loup noir infecté',
    role: 'La poursuite',
    model: true,
    note: 'Sur terrain plat, il te rattrape même au sprint. Son pelage noir et ses yeux rouges le distinguent des autres loups.',
    weakness: 'Tourne à l’angle d’un bâtiment, puis éloigne-toi en silence.',
    noise: 'Un sprint peut le remettre sur ta piste après une perte de vue.',
    light: shadow,
  },
  infected_livestock: {
    name: 'Bête infectée',
    role: 'La contamination',
    model: true,
    note: 'Elle délaisse le pâturage pour poursuivre les survivants et peut contaminer le troupeau.',
    weakness: 'Elle ne frappe qu’à 2,2 blocs ou moins. Garde tes distances.',
    noise: 'Suit une piste sonore avant de chercher un autre animal.',
    light: 'La lampe ne la repousse pas. Profite de l’ombre.',
  },
  nemesis: {
    name: 'Némésis',
    role: 'Le traqueur',
    model: true,
    note: 'Il charge les portes fragiles. Sa frappe au corps à corps reste mortelle, même avec des PV supplémentaires. À chaque retour, il résiste au type de dégâts qui lui a coûté le plus de vie.',
    weakness: 'Un leurre sonore peut le détourner pendant 12 secondes.',
    noise: 'Remonte les traces des tirs, des moteurs et des alarmes.',
    light: shadow,
  },
  resonant: {
    name: 'Le Résonant',
    role: 'Chasseur aveugle',
    model: true,
    note: `Après un cri strident, il charge à ${formatStat(resonantSpeedFactor)} fois la vitesse du loup noir. Il bondit de 3 blocs et perce les murs à la vitesse d’une pioche en cuivre.`,
    weakness: 'À moins de 10 blocs, reste immobile, même avec des bottes silencieuses. Il perd ta trace en 10 s de silence au maximum.',
    noise: 'Il monte les escaliers vers le dernier bruit et y frappe. Il entend huit fois plus loin, jusqu’à 160 blocs.',
    light: 'Il est totalement aveugle. À moins de 10 blocs, il entend même les pas accroupis.',
  },
  smiler: {
    name: 'Souriant',
    role: 'La terreur nocturne',
    model: true,
    note: 'Son rire trahit sa présence dans le noir. Ses coups ignorent l’armure.',
    weakness: 'L’éclat du fumigène peut l’étourdir brièvement.',
    noise: search,
    light: 'Pendant l’éclipse, dirige le faisceau sur lui pour le repousser.',
  },
};

export function specialStat(kind: string, settings?: Values) {
  if (kind === 'resonant') {
    const wolf = settings?.['mob-infected_black_wolf-speed'];
    if (typeof wolf === 'number' && Number.isFinite(wolf) && wolf > 0)
      return `Vitesse de charge · ${formatStat(wolf * resonantSpeedFactor)}`;
    return;
  }
  const ability = monsters[kind]?.ability;
  if (!ability) return;
  const [key, label, unit] = ability;
  const value = settings?.[`mob-${kind}-${key}`];
  if (typeof value === 'number' && Number.isFinite(value)) {
    const suffix = unit === 'blocs' && value < 2 ? 'bloc' : unit;
    return `${label} · ${formatStat(value)} ${suffix}`;
  }
}

export function resonantReach(noise: number) {
  return Math.min(160, noise * 8);
}

export function resonantHearing(settings?: Values) {
  return [['walk-noise', 'Marche'], ['sprint-noise', 'Course']].flatMap(([key, label]) => {
    const noise = settings?.[key];
    if (typeof noise !== 'number' || !Number.isFinite(noise) || noise < 0) return [];
    return [{ label, reach: Math.max(10, resonantReach(noise)), softReach: Math.max(10, resonantReach(noise / 2)) }];
  });
}

type FieldStatus = {
  running?: boolean;
  enabled?: boolean;
  stale?: boolean;
  capabilities?: string[];
  archetypes?: Archetype[];
  settings?: Values;
  rules?: { globalCap?: number };
  infectedTotal?: number;
  infected?: Record<string, number>;
  resonant?: { alive: boolean; count?: number; active?: number; cooldownSeconds: number };
  nemesis?: {
    alive: boolean;
    incoming?: boolean;
    health?: number;
    resistance?: string;
  };
  survivors?: { name: string; canAssist?: boolean; inRefuge?: boolean }[];
};

export function nemesisReport(status: FieldStatus) {
  const boss = status.nemesis;
  if (status.stale || !status.running || !status.enabled || !boss)
    return 'Relevé indisponible';
  if (!boss.alive) return boss.incoming ? 'En approche' : 'Absent de la ville';
  const resistance =
    boss.resistance === '' ? 'Aucune résistance' : boss.resistance;
  const label = resistance || 'Résistance inconnue';
  return typeof boss.health === 'number'
    ? nemesisLabel({ health: boss.health, resistance: label })
    : label;
}

// A hunter outside the simulation area still belongs to the city. Stale or
// legacy reports cannot confirm that overlapping encounters are supported.
export function resonantPopulation(status: FieldStatus) {
  const { count, active, alive } = status.resonant ?? {};
  if (status.stale || !status.running || count == null || active == null ||
      !Number.isSafeInteger(count) || !Number.isSafeInteger(active) ||
      active < 0 || active > count || alive !== (count > 0)) return;
  return { count, active };
}

export function resonantDelay(status: FieldStatus) {
  const seconds = status.resonant?.cooldownSeconds;
  if (status.stale || !status.running || seconds == null || !Number.isSafeInteger(seconds) || seconds < 0)
    return;
  return seconds === 0 ? '' : `${Math.floor(seconds / 60)} min ${String(seconds % 60).padStart(2, '0')} s`;
}

// Only rule out known refusals. Paper rechecks the player, protections, free
// space and reserved slots against the live world when it receives the action.
export function spawnBlock(status: FieldStatus, kind: string) {
  if (status.stale || !status.running)
    return 'Le relevé du serveur est indisponible.';
  if (!status.capabilities?.includes('bestiary-spawn'))
    return 'Cette version du plugin ne permet pas les apparitions de test.';
  if (!status.enabled) return 'Ouvre Ground Zero pour tester une apparition.';
  if (
    !Object.hasOwn(monsters, kind) ||
    !status.archetypes?.some((row) => row.id === kind)
  )
    return 'Créature indisponible pour les tests.';
  const { settings, nemesis } = status;
  if (settings?.spawning === false) return 'Les apparitions sont désactivées.';
  if (kind === 'nemesis') {
    // The boss never participates in ordinary weighted draws (weight zero).
    if (settings?.boss === false)
      return 'Les apparitions de Némésis sont désactivées.';
    if (nemesis?.alive || nemesis?.incoming)
      return 'Némésis est déjà en ville ou en approche.';
  } else if (kind === 'resonant') {
    const hunter = status.resonant;
    if (hunter?.count === undefined && (hunter?.alive || (status.infected?.resonant ?? 0) > 0))
      return 'Le Résonant est déjà en ville.';
    const delay = resonantDelay(status);
    if (delay === undefined || (hunter?.count === undefined ? hunter?.alive !== false : !resonantPopulation(status)))
      return 'Le délai du Résonant est indisponible.';
    if (delay) return `Prochaine apparition possible dans ${delay}.`;
  } else if (settings?.[`mob-${kind}-spawn-weight`] === 0)
    return 'La fréquence de cette créature est réglée sur zéro.';
  if (kind.startsWith('infected_') && settings?.fauna === false)
    return 'Les animaux contaminés sont désactivés.';
  const cap = settings?.['global-cap'] ?? status.rules?.globalCap;
  const taken = (status.infectedTotal ?? 0) + Number(!!nemesis?.incoming);
  if (typeof cap === 'number' && taken >= cap)
    return 'Le plafond global des infectés est atteint ou réservé.';
  const limit = settings?.[`mob-${kind}-max-alive`];
  if (
    kind !== 'resonant' &&
    typeof limit === 'number' &&
    limit > 0 &&
    (status.infected?.[kind] ?? 0) >= limit
  )
    return 'Le nombre maximum de cette créature est atteint.';
}

export function spawnPlayers(status: FieldStatus) {
  return (status.survivors ?? [])
    .filter((player) => player.canAssist === true && player.inRefuge === false)
    .map((player) => player.name);
}
