import { test } from 'node:test';
import assert from 'node:assert/strict';
import { entrance, mapIntent, metroPlan, metroView, rebuildIssue } from './src/metro.ts';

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

test('both render choices are the image command, independent of rebuilding', () => {
  assert.equal(mapIntent(640).action, 'map');
  assert.deepEqual(mapIntent(640).value, { radius: 640 });
  assert.equal(mapIntent(640, 46).action, 'map');
  assert.deepEqual(mapIntent(640, 46).value, { radius: 640, slice: 46 });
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
