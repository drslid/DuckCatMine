import { test } from 'node:test';
import assert from 'node:assert/strict';
import { demoMap, entrance, mapIntent, metroPins, metroPlan, metroRoutes, metroView, rebuildIssue, SEWER_Y, sewerPoint } from './src/metro.ts';
import demoMetro from '../../apocalypse/src/test/resources/metro-plan.json' with { type: 'json' };

const status = {
  world: 'ground_zero', generatedCity: true, capabilities: ['metro', 'terrain-rebuild'],
  running: true, enabled: false, database: true, activeBags: 0, mapRendering: false,
  metro: { line: 'M1', y: 46, stations: [
    { name: 'Les Docks', x: -480, z: -120, entryX: -490, entryZ: -116 },
    { name: 'Halles', x: -96, z: -120, entryX: -106, entryZ: -116 },
  ] },
};

test('metro plans are bounded, optional and specific to generated cities', () => {
  assert.deepEqual(metroPlan(status), status.metro);
  assert.deepEqual(entrance(status.metro.stations[0], status.world, 'M1'),
    { world: 'ground_zero', x: -490, z: -116, label: 'M1 · Les Docks' });
  for (const patch of [{ world: null }, { capabilities: [] }, { generatedCity: false }, { metro: null },
      { metro: { ...status.metro, y: 5000 } }, { metro: { ...status.metro, stations: [null, null] } },
      { metro: { ...status.metro, stations: Array(33).fill(status.metro.stations[0]) } }])
    assert.equal(metroPlan({ ...status, ...patch }), null);
});

test('M2 closes through all its corners and shares the République entrance with M1', () => {
  const { loops, transfers, ...legacy } = demoMetro;
  const plan = metroPlan({ ...status, metro: legacy });
  assert.deepEqual(plan, legacy);
  const [main, loop, transfer] = metroRoutes(plan);
  assert.equal(main.points.length, 7);
  assert.equal(loop.points.length, 9);
  assert.deepEqual(loop.points.at(-1), loop.points[0]);
  for (const [i, a] of loop.points.slice(0, -1).entries()) {
    const b = loop.points[i + 1];
    assert.ok(a.x === b.x || a.z === b.z);
  }
  assert.deepEqual(transfer.points.map(p => [p.x, p.z]), [[0, -120], [0, -96]]);
  const pins = metroPins(plan);
  assert.equal(pins.length, 14);
  assert.equal(metroPins(plan, true).length, 15);
  const shared = pins.find(p => p.station.name === 'République');
  assert.deepEqual(entrance(shared.station, status.world, shared.line),
    { world: 'ground_zero', x: -10, z: -116, label: 'M1 / M2 · République' });
});

test('all nine lines follow the Paper plan with one pin per entrance and distinct route colours', () => {
  const plan = metroPlan({ ...status, metro: demoMetro });
  assert.deepEqual(plan, demoMetro);
  const routes = metroRoutes(plan);
  const lines = routes.filter(r => r.line !== 'transfer');
  assert.deepEqual(lines.map(r => r.line), ['M1', 'M2', 'M3', 'M4', 'M5', 'M6', 'M7', 'M8', 'M9']);
  assert.equal(new Set(lines.map(r => r.color)).size, 9);
  const platforms = metroPins(plan, true);
  assert.equal(platforms.length, 86);
  assert.equal(metroPins(plan).length, 81);
  for (const route of lines) {
    assert.match(route.color, /^#[0-9a-f]{6}$/);
    if (route.line !== 'M1') assert.deepEqual(route.points[0], route.points.at(-1));
    for (const pin of platforms.filter(p => p.line === route.line)) {
      assert.equal(pin.color, route.color);
      const { x, z, entryX, entryZ } = pin.station;
      assert.ok(Math.max(...[x, z, entryX, entryZ].map(Math.abs)) < (route.line < 'M6' ? 640 : 5000));
      assert.ok(route.points.slice(1).some((b, i) => {
        const a = route.points[i];
        return (a.x === b.x || a.z === b.z) && (x - a.x) * (x - b.x) <= 0 && (z - a.z) * (z - b.z) <= 0;
      }), pin.station.name);
    }
  }
  const links = routes.filter(r => r.line === 'transfer');
  assert.equal(links.length, 17);
  for (const { points: [a, b] } of links) assert.ok(a.x === b.x || a.z === b.z);
  assert.ok(links.some(({ points: [a, b] }) => a.x === -492 && b.x === -492 && a.z === -168 && b.z === -120));
});

test('invalid loops and disconnected footpaths are ignored without hiding valid stations', () => {
  const [m3, m4, m5] = demoMetro.loops;
  const read = overrides => metroPlan({ ...status, metro: { ...demoMetro, ...overrides } });
  assert.deepEqual(read({ loops: [null, m4, m4] }).loops, [m4]);
  assert.deepEqual(read({ loops: [m3, { ...m4, color: 'var(--fake)' }, m5] }).loops, [m3, m5]);
  assert.deepEqual(read({ loops: [m3, m4, m5, m3, m3, m3, m3, m3] }).loops, undefined);
  const invalid = [null, {}, { from: m3.stations[0], to: m3.stations[1] }, { from: m4.stations[0], to: m5.stations[0] }];
  assert.deepEqual(read({ transfers: invalid }).transfers, []);
  assert.equal(read({ transfers: Array(33).fill(demoMetro.transfers[0]) }).transfers, undefined);
});

test('a malformed or diagonal M2 route never hides the legacy M1 view', () => {
  const loop = demoMetro.loop;
  for (const override of [{ line: 'M3' }, { stations: [null, null] },
    { corners: [null, ...loop.corners] }, { corners: Array(33).fill({ x: 0, z: 0 }) },
    { corners: loop.corners.slice(1) }]) {
    const plan = metroPlan({ ...status, metro: { ...status.metro, loop: { ...loop, ...override } } });
    assert.deepEqual(plan, status.metro);
    assert.equal(metroRoutes(plan).length, 1);
  }
});

test('metro view removes surface markers without touching sonar data', () => {
  const live = { ...status, map: { sliceY: 46 }, infectedPositions: [{ y: 45 }, { y: 65 }],
    activeSieges: [{ y: 48 }, { y: 63 }], survivors: [{ y: 63 }], sites: [{}] };
  const view = metroView(live, live.metro);
  assert.deepEqual(view.infectedPositions, [{ y: 45 }]);
  assert.deepEqual(view.activeSieges, [{ y: 48 }]);
  assert.deepEqual(view.survivors, []);
  assert.deepEqual(view.sites, []);
  assert.equal(live.infectedPositions.length, 2);
  assert.equal(metroView(live, null), live);
  assert.equal(metroView(status, status.metro), status);
});

test('only the three-wide transfer passages extend the live metro cut below the rails', () => {
  const rows = [
    { x: -493, y: 40, z: -145 }, { x: -491.1, y: 41, z: -145 }, { x: -189, y: 42, z: 129 },
    { x: -490, y: 40, z: -145 }, { x: -492, y: 39, z: -145 }, { x: -189, y: 40, z: 130 },
    { x: 0, y: 40, z: -108 }, { y: 40 },
  ];
  const live = { ...status, map: { sliceY: 46 }, survivors: rows };
  assert.deepEqual(metroView(live, demoMetro).survivors, rows.slice(0, 3));
  assert.deepEqual(metroView(live, status.metro).survivors, []);
});

test('sewer cut keeps water and both gallery levels without moving the sonar or exposing cellars', () => {
  const rows = [{ y: 45 }, { y: 54 }, { y: 55 }, { y: 56 }, { y: 57 }, { y: 58 }, { y: 59 },
    { y: 65 }, {}, { y: '56' }, null];
  const layers = ['survivors', 'infectedPositions', 'vehiclePositions', 'activeSieges', 'noiseZones',
    'sites', 'landmarks', 'bags', 'survivorNpcs', 'supplyDrops', 'extractions'];
  const live = { ...status, map: { sliceY: 56 }, nemesis: { y: 59 }, refuge: { y: 65 },
    ...Object.fromEntries(layers.map(key => [key, rows])) };
  const view = metroView(live, live.metro);
  for (const layer of layers) {
    assert.deepEqual(view[layer], rows.slice(2, 6), layer);
    assert.equal(live[layer], rows);
  }
  assert.equal(view.refuge, null);
  assert.equal(view.nemesis, null);
  assert.deepEqual(metroView({ ...live, nemesis: { y: 55 } }, live.metro).nemesis, { y: 55 });
  assert.equal(sewerPoint(entrance(live.metro.stations[0], live.world, 'M1')), false);
  assert.equal(sewerPoint({ y: 56 }), true);
  for (const other of [{ ...live, generatedCity: false }, { ...live, map: { sliceY: 57 } }])
    assert.equal(metroView(other, other.metro), other);
});

test('demo uses the dedicated sewer image at full city scale and returns to the centre at street level', () => {
  assert.deepEqual(demoMap(SEWER_Y, demoMetro.y), {
    image: 'ground-zero-sewers.png', bounds: { minX: -640, minZ: -640, size: 1280, sliceY: 56 }
  });
  assert.deepEqual(demoMap(demoMetro.y, demoMetro.y), {
    image: 'ground-zero-metro.png', bounds: { minX: -640, minZ: -640, size: 1280, sliceY: 46 }
  });
  assert.deepEqual(demoMap(null, demoMetro.y), {
    image: 'ground-zero-map.png', bounds: { minX: -320, minZ: -320, size: 640, sliceY: null }
  });
});

test('all render choices are the image command, independent of rebuilding', () => {
  assert.equal(mapIntent(640).action, 'map');
  assert.deepEqual(mapIntent(640).value, { radius: 640 });
  assert.equal(mapIntent(640, 46).action, 'map');
  assert.deepEqual(mapIntent(640, 46).value, { radius: 640, slice: 46 });
  assert.equal(mapIntent(640, SEWER_Y).action, 'map');
  assert.deepEqual(mapIntent(640, SEWER_Y).value, { radius: 640, slice: 56 });
  assert.deepEqual(mapIntent(320, 0).value, { radius: 320, slice: 0 });
});

test('rebuild is only offered for a paused eligible city, even with offline profiles', () => {
  assert.equal(rebuildIssue({ ...status, classicProfilesHeld: 2 }), '');
  for (const patch of [{ stale: true }, { database: false }, { running: false }, { generatedCity: false },
      { capabilities: [] }, { mapRendering: true }, { renovation: { state: 'paused' } }, { activeBags: 1 },
      { survivors: [{}] }, { enabled: true }, { configProblem: 'configuration invalide' }])
    assert.ok(rebuildIssue({ ...status, ...patch }));
});

test('une nouvelle partie peut effacer les sacs, jamais les inventaires du Val', () => {
  const fresh = { ...status, enabled: true, activeBags: 5, classicProfilesHeld: 0 };
  assert.equal(rebuildIssue(fresh, true), '');
  assert.ok(rebuildIssue(fresh));
  for (const patch of [{classicProfilesHeld:1}, {classicProfilesHeld:-1}, {survivors:[{}]}, {stale:true}, {generatedCity:false}])
    assert.ok(rebuildIssue({ ...fresh, ...patch }, true));
});
