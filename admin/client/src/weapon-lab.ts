import type { Archetype } from './bestiary';

export type Stats = {
  kind: 'BULLET' | 'EXPLOSION' | 'MELEE' | 'ARROW';
  damage?: number;
  rate?: number;
  pellets: number;
  recoil: number;
  crouchRecoil: number;
  noise: number;
  ammo?: string;
  capacity: number;
  reloadMs: number;
};
export type WeaponLab = {
  weapons: Record<string, Stats>;
  recipes: Record<
    string,
    { station: string; amount: number; ingredients: Record<string, number> }[]
  >;
};
export type Item = { id: string; name: string; icon: string };
type Encounter = {
  alive: boolean;
  health?: number;
  resistance?: string;
  resistanceType?: string;
  damageMultiplier?: number;
};

export function simulationTarget(
  type: Archetype,
  boss?: Encounter,
  stale = false,
) {
  const active = !stale && type.id === 'nemesis' && boss?.alive;
  const liveHealth = active && Number.isFinite(boss.health) && boss.health > 0;
  return {
    health: liveHealth ? boss.health : type.health,
    liveHealth,
    resistance: active ? boss.resistance : undefined,
    resistanceType: active ? boss.resistanceType : undefined,
    multiplier:
      active &&
      Number.isFinite(boss.damageMultiplier) &&
      boss.damageMultiplier >= 0 &&
      boss.damageMultiplier <= 1
        ? boss.damageMultiplier
        : 1,
  };
}

// A single game attack groups all hits before NemesisAdaptation adjusts damage.
export function simulate(
  stats: Stats,
  target: ReturnType<typeof simulationTarget>,
  attacks: number,
  hits: number,
  waveBonusPercent = 0,
) {
  if (
    !Number.isFinite(stats.damage) ||
    !Number.isInteger(attacks) ||
    attacks < 1 ||
    !Number.isInteger(hits) ||
    hits < 0 ||
    hits > stats.pellets
  )
    return null;
  const multiplier =
    target.resistanceType === stats.kind ? target.multiplier : 1;
  const damage = stats.damage * hits * multiplier * attacks * (1 + waveBonusPercent / 100);
  const remaining =
    target.health > 0 ? Math.max(0, target.health - damage) : undefined;
  return { damage, remaining, multiplier };
}

const labels: Record<string, string> = {
  '#planks': 'Planches',
  'minecraft:string': 'Ficelle',
  'minecraft:stick': 'Bâton',
};
export function ingredientName(
  id: string,
  items: Record<string, Item>,
  meta: Record<string, { name: string }>,
) {
  if (id.startsWith('apocalypse:')) return items[id.slice(11)]?.name || id;
  return meta[id]?.name || labels[id] || id;
}
