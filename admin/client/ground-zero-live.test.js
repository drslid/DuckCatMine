import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  mapView,
  radarProjection,
  intensity,
  noiseLabel,
} from './src/ground-zero-live.ts';

const status = {
  capabilities: ['live-map'],
  enabled: true,
  world: 'zero',
  epoch: 3,
  generatedAt: 1_000,
  survivors: [
    { name: 'Sam', x: 1, z: 2, health: 12 },
    { name: 'Ana', x: 20, z: 1 },
  ],
  infectedPositions: [],
  settings: { 'mob-walker-health': 20 },
  supplyDrops: [{ id: 'gone' }],
};
const zone = {
  id: '1',
  x: 2,
  z: -3,
  kind: 'shot',
  radius: 32,
  count: 3,
  remainingMs: 1500,
};
const frame = {
  world: 'zero',
  epoch: 3,
  generatedAt: 2_000,
  receivedAt: 50_000,
  ageMs: 500,
  stale: false,
  survivorPositions: [
    { name: 'Sam', x: 10, y: 67, z: -23, yaw: -90, health: 1 },
    { name: 'unknown', x: 0, z: 0 },
  ],
  infectedPositions: [{ id: 'z' }],
  noiseZones: [zone],
  supplyDrops: [{ id: 'crate' }],
  activeSieges: [{ id: 'bridge' }],
  vehiclePositions: [{ id: 'car' }],
  settings: {},
};

test('a live frame updates positions without changing admin state, roster or health', () => {
  const view = mapView(status, frame, 50_500);
  assert.deepEqual(view.survivors, [
    { name: 'Sam', x: 10, y: 67, z: -23, yaw: -90, health: 12 },
  ]);
  assert.equal(view.settings, status.settings);
  assert.deepEqual(view.supplyDrops, frame.supplyDrops);
  assert.equal(view.noiseZones[0].remainingMs, 1000);
  assert.equal(zone.remainingMs, 1500);
  assert.equal(status.survivors[0].x, 1);
  assert.equal(mapView(status, frame, 51_500).noiseZones.length, 0);
  assert.deepEqual(
    mapView(status, { ...frame, generatedAt: 999 }, 50_500).supplyDrops,
    status.supplyDrops,
  );
});

test('world changes, shutdown or a four-second gap purge all live markers', () => {
  for (const [main, sample, now] of [
    [status, frame, 53_500],
    [status, { ...frame, epoch: 4 }],
    [status, { ...frame, world: 'val' }],
    [status, { ...frame, stale: true }],
    [{ ...status, enabled: false }, frame],
    [{ ...status, stale: true }, frame],
    [status, null],
  ]) {
    const view = mapView(main, sample, now ?? 50_000);
    assert.ok(view.stale);
    for (const key of [
      'survivors',
      'infectedPositions',
      'noiseZones',
      'supplyDrops',
      'activeSieges',
      'vehiclePositions',
    ])
      assert.deepEqual(view[key], []);
  }
  assert.equal(
    mapView({ ...status, capabilities: [] }, null, 50_500).supplyDrops,
    status.supplyDrops,
  );
});

test('radar yaw, edge bearings and heat radius retain their scale at 50 and 100 blocks', () => {
  const sam = { x: 120, z: -110, yaw: -90 };
  const front = { x: 170, z: -110 };
  assert.equal(radarProjection(sam, 50)(front).y, 30);
  assert.equal(radarProjection(sam, 100)(front).y, 65);
  assert.equal(radarProjection(sam, 50)({ x: 120, z: -60 }).x, 170);
  const outside = radarProjection(sam, 50)({ x: 180, z: -110 });
  assert.equal(outside.y, 16);
  assert.equal(outside.far, true);
  assert.equal(radarProjection(sam, 50)({ x: 180, z: -110 }, true).y, 11);
  assert.equal(
    radarProjection({ ...sam, yaw: 0 }, 50)({ x: 120, z: -60 }).y,
    30,
  );
  assert.equal(
    radarProjection({ ...sam, yaw: 180 }, 50)({ x: 120, z: -160 }).y,
    30,
  );
});

test('repeated sounds look stronger and fade before disappearing', () => {
  assert.match(noiseLabel(zone), /Tir × 3 .*32 blocs/);
  assert.ok(intensity(zone) > intensity({ ...zone, count: 1 }));
  assert.ok(intensity(zone) < intensity({ ...zone, remainingMs: 12000 }));
  assert.ok(intensity({ ...zone, count: 10000 }) <= 1);
});
