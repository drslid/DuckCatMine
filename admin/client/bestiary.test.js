import { test } from 'node:test';
import assert from 'node:assert/strict';
import { SETTINGS } from '../apocalypse.js';
import { activeArchetypes, formatStat, nemesisLabel } from './src/bestiary.ts';
import { buildDemoBestiary } from './src/bestiary-demo.ts';
import { readDemoBestiary } from './demo-assets.mjs';

test('confirmed stats take precedence over a stale snapshot without mutating it', () => {
  const mob = {
    id: 'walker',
    name: 'Veilleur',
    health: 37,
    damage: 6,
    speed: 0.1785,
  };
  const status = {
    archetypes: [mob],
    archetypeLabels: { walker: 'Ancien nom' },
    settings: {
      'mob-walker-damage': 0,
      'mob-walker-health': 25.5,
      'mob-runner-speed': 0.32,
    },
  };
  assert.deepEqual(activeArchetypes(status), [
    { ...mob, health: 25.5, damage: 0 },
  ]);
  assert.equal(mob.damage, 6);
  assert.equal(formatStat(mob.speed), '0,1785');
  assert.equal(formatStat(0), '0');
});

test('older snapshots use only available labels and numeric settings', () => {
  const status = {
    archetypeLabels: { infected_wolf: 'Loup gris' },
    settings: { 'mob-infected_wolf-speed': 0.34 },
  };
  assert.deepEqual(activeArchetypes(status), [
    { id: 'infected_wolf', name: 'Loup gris', speed: 0.34 },
  ]);
  assert.deepEqual(activeArchetypes({}), []);
  const unknown = { id: 'visitor', name: 'Visiteur' };
  const [partial] = activeArchetypes({
    archetypes: [{ ...unknown, speed: null, damage: '15', health: 43 }],
    settings: {
      'mob-visitor-speed': NaN,
      'mob-visitor-damage': false,
      'mob-visitor-health': -3,
    },
  });
  assert.deepEqual(partial, { ...unknown, health: 43 });
  assert.equal(formatStat(partial.speed), '—');
});

test('demo settings mirror every permitted bestiary key and its bounds', () => {
  const { archetypes, catalog, settings } = readDemoBestiary();
  const allowed = Object.keys(SETTINGS)
    .filter((key) => key.startsWith('mob-'))
    .sort();
  assert.deepEqual(catalog.map(({ key }) => key).sort(), allowed);
  assert.deepEqual(Object.keys(settings).sort(), allowed);
  for (const { key, kind, min, max } of catalog)
    assert.deepEqual([kind, min, max], SETTINGS[key], key);
  assert.deepEqual(activeArchetypes({ archetypes, settings }), archetypes);
});

test('demo builds follow changes to YAML values and omit unrelated plugin data', () => {
  const creature = {
    name: 'Cendre',
    health: 54.5,
    damage: 0,
    speed: 0.273,
    armor: 1,
    scale: 1,
    'bite-chance': 0.2,
    'siege-power': 3,
    'max-alive': 2,
    abilities: { 'spawn-weight': 0, unused: 999 },
    'bonus-loot': ['private'],
  };
  const demo = buildDemoBestiary({ ash: creature });
  assert.deepEqual(demo.archetypes, [
    { id: 'ash', name: 'Cendre', health: 54.5, damage: 0, speed: 0.273 },
  ]);
  assert.equal(demo.settings['mob-ash-speed'], 0.273);
  assert.equal(demo.settings['mob-ash-spawn-weight'], 0);
  assert.doesNotMatch(JSON.stringify(demo), /unused|private/);
  assert.throws(
    () => buildDemoBestiary({ ash: { ...creature, speed: null } }),
    /ash.speed/,
  );
});

test('Némésis shows its current resistance only when supplied by the plugin', () => {
  assert.equal(nemesisLabel({ health: 201 }), '201 PV');
  assert.equal(nemesisLabel({ health: 380, resistance: '' }), '380 PV');
  assert.equal(nemesisLabel({ health: 65, resistance: 'Feu −30 %' }), '65 PV · Feu −30 %');
});
