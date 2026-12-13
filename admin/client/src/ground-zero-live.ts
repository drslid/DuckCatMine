import type { Point } from './ground-zero-atlas';

export type NoiseZone = Point & {
  id: string;
  kind: 'shot' | 'noise';
  count: number;
  radius: number;
  remainingMs: number;
};

export function noiseLabel(zone: NoiseZone) {
  const name = zone.kind === 'shot' ? 'Tir' : 'Bruit';
  return (
    name +
    (zone.count > 1 ? ' × ' + zone.count : '') +
    ' · rayon ' +
    Math.round(zone.radius) +
    ' blocs'
  );
}

export function intensity(zone: NoiseZone) {
  const recency = Math.min(1, Math.max(0, zone.remainingMs / 12000));
  return Math.min(1, 0.32 + 0.4 * recency + 0.1 * Math.log2(zone.count));
}

export function siegeLabel(p: { attackers: number }) {
  return (
    'Siège · ' +
    p.attackers +
    (p.attackers > 1 ? ' assaillants' : ' assaillant')
  );
}

export function vehicleLabel(p: { label: string; occupied: boolean }) {
  return p.label + (p.occupied ? ' · à bord' : ' · sans passager');
}

// Never infer a stage from a countdown. Each life retains its original duration.
export function validPercent(percent?: number): percent is number {
  return typeof percent === 'number' && Number.isInteger(percent) && percent >= 0 && percent <= 100;
}

export function infectionLabel(player: {
  infectionSeconds?: number | null;
  infectionPercent?: number;
  infectionStage?: string;
}) {
  if (player.infectionSeconds == null) return '';
  const percent = player.infectionPercent;
  return validPercent(percent)
    ? (player.infectionStage || 'Infection') + ' ' + percent + ' %'
    : 'Infection';
}

type Bag = Point & {
  y?: number;
  id?: string;
  owner: string;
  guarded?: boolean;
  items: number;
  secondsLeft: number;
};

export function bagLabel(bag: Bag) {
  return (bag.guarded ? 'Revenant · ' : '') + 'Sac de ' + bag.owner;
}

// Two deaths by the same player may overlap. Only follow the selected bag in the same city.
export function locateBag(status: any, selection: { bagId: string; world: string; epoch: number }) {
  if (!status || status.stale || !status.enabled || status.world !== selection.world ||
      status.epoch !== selection.epoch || !selection.bagId) return null;
  const bag: Bag | undefined = status.bags?.find((p: Bag) => p.id === selection.bagId);
  if (!bag || bag.secondsLeft <= 0) return null;
  return { ...selection, x: bag.x, y: bag.y, z: bag.z, label: bagLabel(bag), bag };
}

export function dropLabel(p: { landed: boolean; secondsLeft: number }) {
  const t = Math.max(0, Math.floor(p.secondsLeft));
  return (
    'Ravitaillement ' +
    (p.landed ? 'au sol' : 'en vol') +
    ' · ' +
    Math.floor(t / 60) +
    ' min ' +
    String(t % 60).padStart(2, '0') +
    ' s'
  );
}

type Extraction = Point & { y: number; label: string; radius: number; passengers: number; remainingSeconds: number };

export function extractionLabel(p: Extraction) {
  return `Extraction · ${p.remainingSeconds} s · ${p.passengers} passager${p.passengers > 1 ? 's' : ''} · ${p.label}`;
}

// Keep the countdown moving between samples without extending a flight after its last second.
function activeFlight(flights: Extraction[] | undefined, ageMs: number) {
  const flight = flights?.[0];
  if (!flight) return [];
  const remainingSeconds = flight.remainingSeconds - Math.floor(ageMs / 1000);
  return remainingSeconds > 0 ? [{ ...flight, remainingSeconds }] : [];
}

// Minecraft yaw zero points south (+Z). The player always faces the top of the radar.
export function radarProjection(
  player: Point & { yaw?: number },
  range: number,
) {
  const yaw = ((player.yaw || 0) * Math.PI) / 180;
  const cos = Math.cos(yaw),
    sin = Math.sin(yaw);
  return (point: Point, edge = false) => {
    const dx = point.x - player.x,
      dz = point.z - player.z;
    const distance = Math.hypot(dx, dz);
    const far = distance > range;
    const scale = far && edge ? 89 / distance : 70 / range;
    return {
      x: 100 + (-dx * cos - dz * sin) * scale,
      y: 100 - (-dx * sin + dz * cos) * scale,
      distance,
      far,
    };
  };
}

const empty = {
  survivors: [],
  bags: [],
  infectedPositions: [],
  noiseZones: [],
  activeSieges: [],
  supplyDrops: [],
  extractions: [],
  vehiclePositions: [],
  liveMapFresh: false,
};

// Only the map reads this merged view. Positions cannot undo a confirmed setting or grant player actions.
// Use the server's reported age plus local elapsed time, independent of the operator's clock offset.
export function mapView(status: any, frame: any, now: number) {
  if (!status || status.stale || !status.enabled)
    return { ...status, ...empty, stale: true };
  if (!status.capabilities?.includes('live-map')) return status;
  const elapsed = Math.max(0, now - frame?.receivedAt);
  if (
    !frame ||
    frame.stale ||
    frame.world !== status.world ||
    frame.epoch !== status.epoch ||
    !(elapsed + frame.ageMs < 4000)
  )
    return { ...status, ...empty, stale: true };
  // A full poll may race the previous frame. Use its newer positions until the next sample.
  if (frame.generatedAt < status.generatedAt) {
    const ageMs = Math.max(0, frame.ageMs + elapsed - (status.generatedAt - frame.generatedAt));
    return { ...status, extractions: activeFlight(status.extractions, ageMs), liveMapFresh: false };
  }
  const crew = new Map<string, any>(
    (status.survivors || []).map((s: any) => [s.name, s]),
  );
  return {
    ...status,
    liveMapFresh: true,
    survivors: frame.survivorPositions
      .filter((p: any) => crew.has(p.name))
      .map(({ name, x, y, z, yaw, inVehicle, gauges }: any) => ({
        ...crew.get(name),
        x,
        y,
        z,
        yaw,
        ...(typeof inVehicle === 'boolean' ? { inVehicle, gauges: inVehicle ? gauges : undefined } : {}),
      })),
    infectedPositions: frame.infectedPositions,
    vehiclePositions: frame.vehiclePositions,
    supplyDrops: frame.supplyDrops,
    extractions: activeFlight(frame.extractions, frame.ageMs + elapsed),
    activeSieges: frame.activeSieges,
    noiseZones: frame.noiseZones
      .filter((p: NoiseZone) => p.remainingMs > elapsed)
      .map((p: NoiseZone) => ({ ...p, remainingMs: p.remainingMs - elapsed })),
  };
}
