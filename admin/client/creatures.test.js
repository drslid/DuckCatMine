import assert from 'node:assert/strict';
import test from 'node:test';
import { readFileSync } from 'node:fs';
import { creatureList } from './src/creatures.ts';

test('Val d’Aube keeps the complete vanilla creature catalogue and exact icon keys', () => {
  const catalog = JSON.parse(readFileSync(new URL('../items.json', import.meta.url)));
  const creatures = creatureList(catalog);
  assert.ok(creatures.length > 24);
  assert.equal(creatures.length, catalog.items.filter((key) => key.endsWith('_spawn_egg')).length);
  for (const { id, name, icon } of creatures) {
    assert.equal(icon, 'minecraft:' + id + '_spawn_egg');
    assert.doesNotMatch(name, /apparition/i);
    assert.ok(catalog.meta[icon].icon);
  }
  assert.equal(creatures.find((m) => m.id === 'cow').name, 'Vache');
});

test('Val d’Aube handles both apostrophes, missing labels and unrelated items', () => {
  const items = ['minecraft:allay_spawn_egg', 'minecraft:cow_spawn_egg', 'minecraft:iron_golem_spawn_egg',
    'minecraft:egg', 'other:cat_spawn_egg'];
  const meta = { [items[0]]: { name: "Oeuf d'apparition d'Allay" }, [items[1]]: { name: 'Œuf d’apparition de vache' } };
  assert.deepEqual(creatureList({ items, meta }).map((m) => m.name), ['Allay', 'Iron golem', 'Vache']);
});

test('the eight demo creatures have distinct offline icons', async () => {
  const { image } = await import('./src/demo-image.ts');
  const icons = ['wolf', 'horse', 'villager', 'cat', 'zombie', 'fox', 'cow', 'bee']
    .map(kind => image('minecraft:' + kind + '_spawn_egg'));
  assert.ok(icons.every(icon => icon.startsWith('data:image/svg+xml,')));
  assert.equal(new Set(icons).size, icons.length);
});
