import type { Setting } from './ground-zero-settings.ts';
import type { Archetype } from './bestiary.ts';

// Mirror the bounds exposed by SettingsService, never the configured values.
// Only these public attributes enter the demo bundle, never the full YAML.
type Field = [string, string, number, number];
const attributes: Field[] = [
  ['health', 'Vie maximale', 1, 1024],
  ['damage', 'Dégâts par coup', 0, 100],
  ['speed', 'Vitesse de déplacement', 0.05, 0.6],
  ['armor', 'Armure', 0, 20],
  ['scale', 'Taille', 0.4, 2],
  ['siege-power', 'Force contre les murs', 0, 500],
  ['bite-chance', 'Risque de morsure', 0, 1],
  ['max-alive', 'Nombre maximum (0 = plafond global)', 0, 50],
];
const spawn: Field = ['spawn-weight', 'Fréquence × (0 = désactivé)', 0, 5];
const sprint: Field[] = [
  ['sprint-speed', 'Vitesse de la charge', 0.1, 0.6],
  ['sprint-seconds', 'Durée de la charge (s)', 0.5, 10],
  ['cooldown-seconds', 'Pause entre charges (s)', 1, 60],
];
const special: Record<string, Field[]> = {
  runner: sprint,
  stalker: sprint,
  spitter: [
    ['acid-damage', 'Dégâts du crachat', 0, 20],
    ['acid-range', 'Portée du crachat', 4, 32],
    ['acid-cooldown-seconds', 'Pause entre crachats (s)', 1, 60],
  ],
  jumper: [
    ['jump-range', 'Portée du bond', 4, 24],
    ['jump-cooldown-seconds', 'Pause entre bonds (s)', 1, 60],
  ],
  bloated: [
    ['gas-radius', 'Rayon du nuage toxique', 0.5, 4],
    ['gas-damage', 'Dégâts du nuage par seconde', 0, 10],
    ['gas-seconds', 'Durée du nuage (s)', 1, 8],
  ],
  abomination: [
    ['slam-damage', 'Dégâts de la frappe au sol', 0, 50],
    ['slam-radius', 'Rayon de la frappe au sol', 1, 8],
    ['slam-cooldown-seconds', 'Pause entre frappes (s)', 2, 60],
  ],
};

type ConfiguredMob = Omit<Archetype, 'id'> & {
  abilities?: Record<string, number>;
} & Record<string, unknown>;

export function buildDemoBestiary(config: Record<string, ConfiguredMob>) {
  const settings: Record<string, number> = {};
  const catalog: Setting[] = [];
  const archetypes: Archetype[] = [];
  for (const [id, mob] of Object.entries(config)) {
    const { name, health, damage, speed } = mob;
    if (typeof name !== 'string' || !name.trim())
      throw new Error(`Invalid archetypes.${id}.name`);
    archetypes.push({ id, name, health, damage, speed });
    function add([field, label, min, max]: Field, value: unknown) {
      const key = `mob-${id}-${field}`;
      const kind = field === 'max-alive' ? 'integer' : 'decimal';
      if (
        typeof value !== 'number' ||
        !Number.isFinite(value) ||
        value < min ||
        value > max ||
        (kind === 'integer' && !Number.isInteger(value))
      )
        throw new Error(`Invalid archetypes.${id}.${field}`);
      settings[key] = value;
      catalog.push({ key, kind, min, max, label, group: 'Bestiaire' });
    }
    for (const field of attributes) add(field, mob[field[0]]);
    if (!id.startsWith('infected_')) add(spawn, mob.abilities?.[spawn[0]]);
    for (const field of special[id] ?? [])
      add(field, mob.abilities?.[field[0]]);
  }
  return { archetypes, settings, catalog };
}
