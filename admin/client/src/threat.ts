import type { Archetype } from './bestiary';

export const lastWave = 200;
export const milestones = [1, 50, 100, 150, lastWave] as const;
const bootRanks = ['I', 'II', 'III', 'IV', 'V'];
const healthCeiling = 1024;

export function threatLimit(threat?: { maxLevel?: number }) {
  return threat?.maxLevel === lastWave ? lastWave : 50;
}

// Match the precision accepted by the panel. Rounding 49.99 up would unlock new gear early.
export function threatLevel(level: number) {
  return Number.isFinite(level) ? Math.max(1, Math.floor(level * 10) / 10) : 1;
}

// Mirror of Paper's curve for uncommitted previews and the static demo only.
export function wavePreview(level: number, wave = Math.floor(level)) {
  const steps = Math.max(0, wave - 1);
  return {
    level,
    maxLevel: lastWave,
    wave,
    healthMultiplier: (1000 + steps * 15) / 1000,
    damageMultiplier: (1000 + steps * 6) / 1000,
    rewardMultiplier: (1000 + steps * 5) / 1000,
  };
}

type Wave = ReturnType<typeof wavePreview>;
export function activeWave(threat?: Wave) {
  if (
    threat?.maxLevel === lastWave && Number.isInteger(threat.wave) &&
    threat.wave >= 0 && threat.wave <= lastWave &&
    Number.isFinite(threat.healthMultiplier) && threat.healthMultiplier >= 1 &&
    Number.isFinite(threat.damageMultiplier) && threat.damageMultiplier >= 1
  ) return threat;
  return null;
}

export function rewards(wave: number) {
  const tier = Math.floor(wave / 20);
  const boots = Math.floor(wave / 50);
  return {
    hp: tier * 2,
    damagePercent: tier * 10,
    bootRank: bootRanks[boots],
    speedPercent: 6 + boots * 4,
  };
}

// A high-health creature approaches the cap gradually, never plateauing halfway through.
export function waveHealth(base: number, wave: Wave) {
  return Math.min(
    base * wave.healthMultiplier,
    base + (healthCeiling - base) * Math.max(0, wave.wave - 1) / (lastWave - 1),
  );
}

// Keep configuration fields and live boss health separate from adjusted maximums.
export function atWave(type: Archetype, wave: Wave | null): Archetype {
  if (!wave) return type;
  const copy = { ...type };
  if (type.health != null) copy.health = waveHealth(type.health, wave);
  if (type.damage != null)
    copy.damage = type.damage * wave.damageMultiplier;
  return copy;
}

export function increase(multiplier: number) {
  return '+' + ((multiplier - 1) * 100).toLocaleString('fr', { maximumFractionDigits: 1 }) + ' %';
}
