import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  mapView,
  radarProjection,
  intensity,
  noiseLabel,
  infectionLabel,
  extractionLabel,
  locateBag,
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
  extractions: [{ x: -18, y: 80, z: 42, label: 'Toit', radius: 7, remainingSeconds: 2, passengers: 2 }],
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

test('the extraction uses the freshest snapshot and clears on cancellation, expiry or missing data', () => {
  const flight = frame.extractions[0];
  const scene = { ...status, extractions: [{ ...flight, passengers: 1 }] };
  const map = (patch, now = 50_000) => mapView(scene, { ...frame, ...patch }, now).extractions;
  assert.equal(extractionLabel(map({})[0]), 'Extraction · 2 s · 2 passagers · Toit');
  assert.equal(map({}, 50_500)[0].remainingSeconds, 1);
  assert.equal(flight.remainingSeconds, 2);
  assert.deepEqual(map({}, 51_500), []);
  assert.deepEqual(map({ extractions: [] }), []);
  assert.deepEqual(map({ extractions: undefined }), []);
  assert.equal(extractionLabel(map({ generatedAt: 999 })[0]), 'Extraction · 2 s · 1 passager · Toit');
  assert.deepEqual(mapView(status, { ...frame, generatedAt: 999 }, 50_000).extractions, []);
});

test('driver gauges update with the live sample and disappear on foot or on stale data', () => {
  const gauges = {model:'4x4', kmh:30, fuel:22.3, capacity:58.5, engine:42, noise:51, attached:1};
  const riding = {...frame.survivorPositions[0], inVehicle:true, gauges};
  const feed = {...frame, survivorPositions:[riding]};
  const seated = mapView(status, feed, 50_500);
  assert.deepEqual(seated.survivors[0].gauges, gauges);
  assert.equal(seated.survivors[0].health, 12);
  const foot = mapView(seated, {...feed, survivorPositions:[{...riding, inVehicle:false}]}, 50_900);
  assert.equal(foot.survivors[0].gauges, undefined);
  assert.equal(foot.survivors[0].inVehicle, false);
  assert.deepEqual(mapView(seated, feed, 55_000).survivors, []);
});

test('infection readings come from the full snapshot, never the timer or position feed', () => {
  const patient = { ...status.survivors[0], infectionSeconds: 30, infectionPercent: 80, infectionStage: 'Hallucinations' };
  const view = mapView({ ...status, survivors: [patient] },
    { ...frame, survivorPositions: [{...frame.survivorPositions[0], infectionPercent: 0}] }, 50_500);
  assert.equal(infectionLabel(view.survivors[0]), 'Hallucinations 80 %');
  assert.equal(infectionLabel({ ...patient, infectionSeconds: null }), '');
  assert.equal(infectionLabel({ infectionSeconds: 30 }), 'Infection');
  assert.equal(infectionLabel({ ...patient, infectionPercent: 101 }), 'Infection');
});

test('a bag follows its own carrier until defeat and cannot outlive its city or snapshot', () => {
  const selected = { world: 'zero', epoch: 3, bagId: 'second' };
  const bag = { id: 'second', owner: 'Sam', x: 7, y: 58, z: 9, guarded: true, secondsLeft: 310, items: 4 };
  const first = { ...bag, id: 'first', guarded: false, x: -12 };
  const scene = { ...status, bags: [first, bag] };
  assert.equal(locateBag(scene, selected).y, 58);
  assert.equal(locateBag(scene, selected).label, 'Revenant · Sac de Sam');
  assert.equal(locateBag({ ...scene, bags: [{ ...bag, x: 41 }] }, selected).x, 41);
  assert.equal(locateBag({ ...scene, bags: [{ ...bag, guarded: false }] }, selected).label, 'Sac de Sam');
  for (const change of [{ stale: true }, { enabled: false }, { epoch: 4 }, { world: 'val' },
      { bags: [first] }, { bags: [{ ...bag, secondsLeft: 0 }] }])
    assert.equal(locateBag({ ...scene, ...change }, selected), null);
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
      'extractions',
      'activeSieges',
      'vehiclePositions',
      'bags',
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
