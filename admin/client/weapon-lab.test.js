import test from 'node:test';
import assert from 'node:assert/strict';
import { readDemoWeaponLab } from './demo-assets.mjs';
import {
  ingredientName,
  simulate,
  simulationTarget,
} from './src/weapon-lab.ts';

const { weapons, recipes } = readDemoWeaponLab();
const nemesis = { id: 'nemesis', name: 'Nemesis', health: 400 };
const boss = {
  alive: true,
  health: 125,
  resistanceType: 'BULLET',
  resistance: 'Balles −30 %',
  damageMultiplier: 0.7,
};
const target = simulationTarget(nemesis, boss);

test('demo covers all ten weapons, their ammunition and craft stations', () => {
  assert.equal(Object.keys(weapons).length, 10);
  for (const [id, stats] of Object.entries(weapons)) {
    assert.ok(recipes[id].length && recipes[id][0].station);
    if (stats.ammo) assert.ok(recipes[stats.ammo].length);
    assert.ok(stats.noise >= 0 && stats.recoil >= stats.crouchRecoil);
  }
  assert.equal(recipes.arrow[0].amount, 6);
  assert.equal(weapons.pistol.noise, 48);
  assert.equal(weapons.bow.noise, 0);
});

test('same attack aggregates only connected impacts, then applies the active resistance once', () => {
  assert.deepEqual(simulate(weapons.shotgun, target, 2, 4), {
    damage: 14,
    remaining: 111,
    multiplier: 0.7,
  });
  assert.equal(simulate(weapons.shotgun, target, 1, 0).remaining, 125);
  assert.equal(simulate(weapons.shotgun, target, 1, 9), null);
  assert.equal(simulate(weapons.rocket_launcher, target, 2, 1).remaining, 0);
  assert.equal(simulate(weapons.bow, target, 2, 1), null);
  assert.equal(simulate(weapons.pistol, target, NaN, 1), null);
});

test('current health and resistance never cross encounters or leak to another creature', () => {
  for (const t of [
    simulationTarget(nemesis, boss, true),
    simulationTarget(nemesis, { ...boss, alive: false }),
  ]) {
    assert.equal(simulate(weapons.pistol, t, 1, 1).remaining, 392);
    assert.equal(t.resistance, undefined);
  }
  const other = simulationTarget({ id: 'walker', health: 20 }, boss);
  assert.equal(simulate(weapons.pistol, other, 1, 1).remaining, 12);
  const unknown = simulationTarget({ id: 'custom' }, boss);
  assert.equal(simulate(weapons.pistol, unknown, 1, 1).remaining, undefined);
  assert.equal(
    simulationTarget(nemesis, { ...boss, health: 0.25 }).health,
    0.25,
  );
  const explosion = simulationTarget(nemesis, {
    ...boss,
    resistanceType: 'EXPLOSION',
  });
  assert.equal(simulate(weapons.rocket_launcher, explosion, 1, 1).damage, 56);
});

test('craft references keep vanilla, tags and custom materials separate', () => {
  const items = { scrap: { name: 'Ferraille' } };
  const meta = { 'minecraft:stick': { name: 'Bâton localisé' } };
  assert.equal(ingredientName('apocalypse:scrap', items, meta), 'Ferraille');
  assert.equal(
    ingredientName('minecraft:stick', items, meta),
    'Bâton localisé',
  );
  assert.equal(ingredientName('#planks', items, meta), 'Planches');
  assert.equal(
    ingredientName('apocalypse:missing', items, meta),
    'apocalypse:missing',
  );
});
