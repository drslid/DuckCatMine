export type BagFocus = { world: string; epoch: number; bagId: string };
export type Recovery = {
  id: string;
  owner: string;
  guarded: boolean;
  x: number;
  y?: number;
  z: number;
  secondsLeft: number;
  items: number;
};
export type HeldItem = { id: string; name: string; amount: number; icon: string };
export type Survivor = {
  name: string;
  health: number;
  maxHealth?: number;
  water?: number;
  infectionSeconds?: number | null;
  infectionPercent?: number;
  infectionStage?: string;
  camouflageSeconds?: number;
  team?: string;
  sector: string;
  x: number;
  y: number;
  z: number;
  canAssist?: boolean;
  mainHand?: HeldItem;
  offHand?: HeldItem;
  jetpack?: { equipped: boolean; active: boolean; fuelLitres: number };
};
export type Monitor = {
  enabled: boolean;
  stale: boolean;
  world: string;
  epoch: number;
  generatedAt: number;
  ageSeconds: number;
  capabilities: string[];
  survivors: Survivor[];
  bags: Recovery[];
  settings?: { thirst?: boolean };
};

export function teammates(crew: Survivor[], player: Survivor) {
  if (!player.team || !player.canAssist) return [];
  return crew
    .filter((other) => other.name !== player.name && other.team === player.team && other.canAssist === true)
    .map((other) => other.name);
}

// Time since Paper's sample, independent of clock skew between server and browser.
export function sampleAge(sample: Monitor, received: number, now: number) {
  if (!sample || sample.stale || !sample.enabled || !Number.isFinite(sample.ageSeconds)) return Infinity;
  return Math.max(0, sample.ageSeconds) + Math.max(0, Math.floor((now - received) / 1000));
}

export function remaining(seconds: number | null | undefined, age: number) {
  return Number.isFinite(seconds) ? Math.max(0, Math.ceil(seconds - age)) : null;
}

export const thresholds = [
  { at: 25, name: 'Fièvre' },
  { at: 50, name: 'Toux' },
  { at: 80, name: 'Hallucinations' },
];

export function alertLevel(percent: number) {
  return thresholds.filter((stage) => percent >= stage.at).length;
}

export function radioError(text: string) {
  if (/[§\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]/u.test(text))
    return 'Supprime les caractères de contrôle et de mise en forme.';
  if (text.trim().length > 160) return 'Limite le message à 160 caractères.';
  return '';
}
