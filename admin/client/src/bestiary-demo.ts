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
      // Keep the walk speed in archetypes, but mirror the plugin's editable settings.
      if (id === 'resonant' && ['speed', 'max-alive', 'siege-power', 'spawn-weight'].includes(field)) return;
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

// SettingsService paths used by the demo simulation. Only scalar values from
// this list cross the build boundary, including the driver's tank capacity.
const environmentFields: [string, string, Setting['kind'], number, number, string, string][] = [
  ['infection-seconds', 'infection.duration-seconds', 'integer', 10, 600, 'Délai pour finir un antidote après une morsure (s)', 'Infection'],
  ['tool-chance', 'spawn.tool-chance', 'decimal', 0, 1, 'Chance de se réveiller avec un outil', 'Survie'],
  ['city-chance', 'spawn.city-chance', 'decimal', 0, 1, 'Part des réveils en ville', 'Monde'],
  ['protection-seconds', 'respawn.protection-seconds', 'integer', 0, 120, 'Protection au réveil (s)', 'Mort'],
  ['leave-seconds', 'session.leave-seconds', 'integer', 0, 120, 'Délai pour quitter Ground Zero (s)', 'Monde'],
  ['spawning', 'spawning.enabled', 'boolean', 0, 1, 'Apparition des infectés', 'Infectés'],
  ['global-cap', 'spawning.global-cap', 'integer', 0, 400, 'Plafond d’infectés dans tout le monde', 'Infectés'],
  ['walk-noise', 'noise.walk', 'decimal', 0, 64, 'Marche · portée du bruit (blocs)', 'Discrétion'],
  ['sprint-noise', 'noise.sprint', 'decimal', 0, 64, 'Course · portée du bruit (blocs)', 'Discrétion'],
  ['fauna', 'fauna.enabled', 'boolean', 0, 1, 'Animaux contaminés', 'Faune'],
  ['horses', 'fauna.horses', 'boolean', 0, 1, 'Chevaux sauvages hors de la ville', 'Faune'],
  ['vehicles', 'vehicles.enabled', 'boolean', 0, 1, 'Voitures conduisibles', 'Monde'],
  ['boss', 'boss.enabled', 'boolean', 0, 1, 'Némésis toutes les N vagues', 'Survie'],
  ['boss-every-waves', 'boss.every-waves', 'integer', 1, 200, 'Némésis : nombre de vagues entre deux venues', 'Survie'],
  ['atmosphere', 'threat.atmosphere.automatic', 'boolean', 0, 1, 'Événements automatiques au début des indices', 'Survie'],
  ['eclipse-seconds', 'threat.atmosphere.eclipse-seconds', 'integer', 30, 600, 'Durée de la prochaine éclipse (s)', 'Survie'],
  ['rain-seconds', 'threat.atmosphere.rain-seconds', 'integer', 30, 600, 'Durée de la prochaine pluie contaminée (s)', 'Survie'],
  ['cold-front', 'cold-front.automatic', 'boolean', 0, 1, 'Vagues de froid automatiques', 'Survie'],
  ['cold-interval', 'cold-front.interval-minutes', 'integer', 5, 240, 'Répit entre deux vagues de froid (min de jeu)', 'Survie'],
  ['cold-duration', 'cold-front.duration-minutes', 'integer', 1, 10, 'Durée de la prochaine vague de froid (min)', 'Survie'],
];

export function buildDemoEnvironment(config: Record<string, unknown>) {
  const settings: Record<string, number | boolean> = {};
  const catalog = environmentFields.map(([key, path, kind, min, max, label, group]) => {
    const value = path.split('.').reduce<unknown>((parent, field) =>
      (parent as Record<string, unknown>)?.[field], config);
    if (kind === 'boolean' && typeof value === 'boolean') settings[key] = value;
    else if (kind !== 'boolean' && typeof value === 'number' && Number.isFinite(value) &&
      (kind === 'decimal' || Number.isInteger(value)) && value >= min && value <= max) settings[key] = value;
    else throw new Error('Invalid ' + path);
    return { key, kind, min, max, label, group };
  });
  const tankLitres = (config.vehicles as Record<string, unknown>)['tank-litres'];
  if (typeof tankLitres !== 'number' || !Number.isFinite(tankLitres) || tankLitres < 5 || tankLitres > 200)
    throw new Error('Invalid vehicles.tank-litres');
  return { settings, catalog, tankLitres };
}
