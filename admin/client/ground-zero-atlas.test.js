import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  cityCenter,
  viewport,
  contains,
  project,
  reserveExtraction,
  unproject,
  terrainPoint,
  labels,
} from './src/ground-zero-atlas.ts';

const map = { minX: -320, minZ: -320, size: 640 };
test('BlueMap centres on the terrain without requiring a refuge or a player', () => {
  const offset = { minX: -850, minZ: 390, size: 640 };
  assert.deepEqual(cityCenter(offset), { x: -530, z: 710 });
  assert.deepEqual(cityCenter(offset, { x: 40, z: -30 }), { x: 40, z: -30 });
  assert.deepEqual(cityCenter(), { x: 0, z: 0 });
  assert.deepEqual(cityCenter({}), { x: 0, z: 0 });
  assert.equal(contains(map, undefined), false);
});

test('a crowded 320 px screen keeps the active extraction clear of player names', () => {
  const width = 268;
  const flight = {x:-144, z:96};
  const player = {...project(map, {x:-124, z:172}, width), name:'Alex', extra:16};
  const reserved = reserveExtraction(map, flight, width);
  const [pin] = reserved;
  const crowd = Array.from({length:10}, (_, i) => ({x:player.x, y:player.y - 100 + i * 22}));
  const [label] = labels([player], width, crowd, reserved);
  assert.ok(label.x >= pin.x + pin.w || label.x + label.w <= pin.x ||
            label.y >= pin.y + pin.h || label.y + 26 <= pin.y);
  assert.deepEqual(reserveExtraction(map, null, width), []);
  assert.deepEqual(reserveExtraction(map, {x:400, z:100}, width), []);
});
test('a siege icon near the top label moves the label, never the player', () => {
  const player = { name: 'Sam', x: 150, y: 150 };
  const [label] = labels([player], 320, [{ x: 150, y: 124 }]);
  assert.ok(label.y > player.y);
  assert.equal(player.y, 150);
});
test('a vehicle passenger label stays above the mobile scale', () => {
  const [label] = labels(
    [{ name: 'Alex', x: 103, y: 259, extra: 16 }],
    338,
    [
      { x: 103, y: 259 },
      { x: 93, y: 226 },
    ],
    [{ x: 8, y: 289, w: 153, h: 45 }],
  );
  assert.ok(label.y + 26 <= 289);
});
test('edges of the rendered terrain stay inside the world even after panning', () => {
  assert.deepEqual(viewport(map, 1, { x: 4000, z: -900 }), map);
  const view = viewport(map, 4, { x: 319, z: -320 });
  assert.deepEqual(view, { minX: 160, minZ: -320, size: 160 });
  assert.deepEqual(unproject(view, 500, -2, 500), { x: 319, z: -320 });
  assert.equal(contains(map, { x: 320, z: 0 }), false);
  assert.equal(contains(map, { x: -320, z: -320 }), true);
});

test('markers point at the same blocks as mouse clicks at every scale', () => {
  for (const zoom of [1, 2, 4, 8]) {
    const view = viewport(map, zoom, { x: 50.2, z: -15.75 });
    for (const point of [
      { x: 50, z: -16 },
      { x: 34, z: -36 },
    ]) {
      const px = project(view, point, 375);
      assert.deepEqual(unproject(view, px.x, px.y, 375), point);
    }
  }
});

test('players in one block have distinct labels, also at the edge on mobile', () => {
  const names = ['Alex', 'Sam', 'Mia'];
  for (const pos of [1, 150, 299]) {
    const layout = labels(
      names.map((name) => ({ name, x: pos, y: pos })),
      300,
    );
    for (const a of layout) {
      assert.ok(a.x >= 0 && a.x + a.w <= 300 && a.y >= 0 && a.y + 26 <= 300);
      assert.ok(layout.every((b) => b === a || Math.abs(b.y - a.y) >= 29));
    }
  }
});

test('clicks on a 2D section retain its height, plain maps target the surface', () => {
  const pos = { x: -321, z: -323 };
  for (const y of [0, -12, 46]) {
    assert.deepEqual(terrainPoint('ground_zero', pos, y), { world:'ground_zero', ...pos, y });
  }
  assert.deepEqual(terrainPoint('ground_zero', pos, null), { world:'ground_zero', ...pos, y:null });
  assert.equal(terrainPoint('ground_zero', pos).y, null);
});
