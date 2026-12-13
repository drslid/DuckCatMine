import type { Values } from './ground-zero-settings';

export type Archetype = {
  id: string;
  name: string;
  health?: number;
  damage?: number;
  speed?: number;
};

export function nemesisLabel(boss: { health: number; resistance?: string }) {
  const life = `${boss.health} PV`;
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

export const monsters: Record<
  string,
  { name: string; role: string; note: string; model?: boolean }
> = {
  walker: {
    name: 'Errant',
    role: 'La horde',
    model: true,
    note: 'Lent seul, dangereux quand les rues se remplissent. Il cherche l’origine des bruits.',
  },
  pursuer: {
    name: 'Poursuivant',
    role: 'La traque',
    model: true,
    note: 'Tenace et attentif. Brise sa ligne de vue puis reste silencieux pour lui échapper.',
  },
  runner: {
    name: 'Sprinteur',
    role: 'La vitesse',
    model: true,
    note: 'Une accélération brutale, puis un temps de récupération. Garde une porte de sortie.',
  },
  howler: {
    name: 'Hurleur',
    role: 'L’alarme',
    model: true,
    note: 'Son cri rameute les infectés. Un coup pendant sa préparation peut l’interrompre.',
  },
  spitter: {
    name: 'Cracheur d’acide',
    role: 'L’acide',
    model: true,
    note: 'Gorge déformée et poches corrosives. Esquive le crachat annoncé et évite la flaque verte.',
  },
  jumper: {
    name: 'Bondisseur',
    role: 'Le bond',
    model: true,
    note: 'Longs bras griffus, silhouette ramassée. Dès qu’il prend son élan, écarte-toi.',
  },
  crawler: {
    name: 'Rampant',
    role: 'L’embuscade',
    model: true,
    note: 'Colonne apparente, langue et membres au ras du sol. Il passe sous les ouvertures d’un bloc.',
  },
  stalker: {
    name: 'Traqueur décharné',
    role: 'La surprise',
    model: true,
    note: 'Pâle, maigre et silencieux. Ses longues griffes deviennent redoutables pendant sa charge.',
  },
  bloated: {
    name: 'Boursouflé',
    role: 'Le poison',
    model: true,
    note: 'Un corps gonflé de poches toxiques. Même mort, son nuage vous oblige à reculer.',
  },
  breaker: {
    name: 'Briseur',
    role: 'La force',
    model: true,
    note: 'Un bras monstrueux, des excroissances osseuses. Très robuste, il enfonce les murs et les barricades.',
  },
  abomination: {
    name: 'Abomination',
    role: 'Le cauchemar',
    model: true,
    note: 'Mutation massive et asymétrique. Quand il prépare sa frappe au sol, éloigne-toi avant l’impact.',
  },
  infected_wolf: {
    name: 'Loup infecté',
    role: 'Le prédateur',
    model: true,
    note: 'Rapide, mobile et capable de mordre. La limite globale de faune reste applicable.',
  },
  infected_livestock: {
    name: 'Bête infectée',
    role: 'La contamination',
    model: true,
    note: 'Une bête autrefois paisible devenue dangereuse. La limite globale de faune reste applicable.',
  },
  nemesis: {
    name: 'Némésis',
    role: 'Le traqueur',
    model: true,
    note: 'Il remonte les bruits et charge les portes fragiles. Sa barre de vie indique la résistance acquise au combat précédent.',
  },
  smiler: {
    name: 'Souriant',
    role: 'La terreur nocturne',
    model: true,
    note: 'Son sourire luit dans le noir. Repère-le avant qu’il ne s’approche.',
  },
};
