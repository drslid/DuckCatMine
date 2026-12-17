import { test } from 'node:test';
import assert from 'node:assert/strict';
import catalogue from '../items.json' with { type: 'json' };
import { readDemoBestiary } from './demo-assets.mjs';
import { image } from './src/demo-image.ts';
import { barDrinks } from './src/bar-drinks.ts';

test('the demo distinguishes decoys, building upgrades, extraction equipment and camouflage with live catalogue icons', async (t) => {
  globalThis.__DEMO_BESTIARY__ = readDemoBestiary();
  t.after(() => delete globalThis.__DEMO_BESTIARY__);
  const { gzItems } = await import('./src/ground-zero-demo.ts');
  const items = [
    'decoy', 'sonic_decoy', 'smoke_flare', 'snare',
    'generator', 'fortify_kit', 'power_kit', 'vault_kit',
    'jetpack_turbine', 'jetpack', 'macabre_veil',
    'build_hammer', 'tape_measure', 'tool_belt', 'silent_boots',
  ].map((id) =>
    gzItems.find((item) => item.id === id),
  );
  assert.deepEqual(items.map((item) => item.maxStack), [8, 4, 4, 4, 1, 1, 1, 1, 4, 1, 4, 1, 1, 1, 1]);
  assert.equal(new Set(items.map((item) => item.name)).size, items.length);
  assert.equal(new Set(items.map((item) => image(item.icon))).size, items.length);
  for (const { icon } of items) assert.equal(catalogue.meta[icon].icon, true, icon);
});

test('bar drinks have distinct bottles and stack limits, separate from medical alcohol', async (t) => {
  globalThis.__DEMO_BESTIARY__ = readDemoBestiary();
  t.after(() => delete globalThis.__DEMO_BESTIARY__);
  const { gzItems } = await import('./src/ground-zero-demo.ts');
  const drinks = gzItems.filter((item) => barDrinks.has(item.id));
  assert.deepEqual(drinks.map((item) => [item.id, item.name, item.maxStack]), [
    ['beer', 'Bière', 4], ['vodka', 'Vodka', 4], ['whisky', 'Whisky', 4],
  ]);
  assert.equal(new Set(barDrinks.values()).size, 3);
  assert.equal(gzItems.find((item) => item.id === 'alcohol').maxStack, 8);
});
