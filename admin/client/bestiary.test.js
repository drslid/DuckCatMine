import { test } from 'node:test';
import assert from 'node:assert/strict';
import { SETTINGS } from '../apocalypse.js';
import {
  activeArchetypes,
  formatStat,
  monsters,
  nemesisLabel,
  nemesisReport,
  resonantDelay,
  resonantHearing,
  resonantPopulation,
  spawnBlock,
  spawnPlayers,
  specialStat,
} from './src/bestiary.ts';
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
  assert.equal(nemesisLabel({ health: 0.25 }), "0,25 PV");
  assert.equal(nemesisLabel({ health: 380, resistance: '' }), '380 PV');
  assert.equal(
    nemesisLabel({ health: 65, resistance: 'Feu −30 %' }),
    '65 PV · Feu −30 %',
  );
});

test('only human infected describe the one-second door warning', () => {
  const warned = Object.keys(monsters).filter((id) => {
    const { note } = monsters[id];
    return /porte en bois/.test(note) && /clic/.test(note) && /une seconde/.test(note);
  });
  assert.deepEqual(warned.sort(), ['howler', 'pursuer', 'runner', 'walker']);
});

test('every configured archetype has tactics and valid special ability references', () => {
  const { archetypes, settings } = readDemoBestiary();
  assert.deepEqual(
    Object.keys(monsters).sort(),
    archetypes.map(({ id }) => id).sort(),
  );
  for (const { id } of archetypes) {
    const notes = monsters[id];
    for (const key of ['note', 'weakness', 'noise', 'light'])
      assert.ok(notes[key]?.trim(), `${id}.${key}`);
    if (notes.ability) assert.ok(specialStat(id, settings), id);
  }
  assert.match(monsters.smiler.light, /éclipse/);
  assert.match(monsters.stalker.light, /éclipse/);
  assert.match(monsters.nemesis.noise, /moteurs/);
  assert.equal(
    specialStat('bloated', { 'mob-bloated-gas-radius': 2.5 }),
    'Rayon du nuage · 2,5 blocs',
  );
  assert.equal(specialStat('spitter', {}), undefined);
  assert.equal(
    specialStat('bloated', { 'mob-bloated-gas-radius': 1 }),
    'Rayon du nuage · 1 bloc',
  );
  assert.equal(specialStat('visitor', settings), undefined);
});

const active = {
  running: true,
  enabled: true,
  capabilities: ['bestiary-spawn'],
  resonant: { alive: false, cooldownSeconds: 0 },
  ...readDemoBestiary(),
};

test('the blind hunter follows active wolf speed and respects its spawn cooldown', () => {
  const { settings } = active;
  assert.equal(specialStat('resonant', settings), 'Vitesse de charge · 0,66');
  assert.equal(specialStat('resonant', { 'mob-infected_black_wolf-speed': 0.3 }), 'Vitesse de charge · 0,45');
  assert.equal(specialStat('resonant', {}), undefined);
  assert.deepEqual(Object.keys(settings).filter(key => key.startsWith('mob-resonant-')).sort(),
    ['armor', 'bite-chance', 'damage', 'health', 'scale'].map(key => 'mob-resonant-' + key));
  const blocked = resonant => spawnBlock({ ...active, resonant }, 'resonant');
  assert.match(blocked(undefined), /indisponible/);
  assert.match(blocked({ alive: true, cooldownSeconds: 0 }), /déjà en ville/);
  assert.match(blocked({ alive: false, cooldownSeconds: 1141 }), /19 min 01 s/);
  assert.equal(blocked({ alive: false, cooldownSeconds: 0 }), undefined);
});

test('living hunters include those outside the active area and do not prevent the next arrival', () => {
  const resonant = { alive: true, count: 3, active: 2, cooldownSeconds: 0 };
  const city = { ...active, resonant, infected: { resonant: 2 }, settings: { 'mob-resonant-max-alive': 1 } };
  assert.deepEqual(resonantPopulation(city), { count: 3, active: 2 });
  assert.equal(spawnBlock(city, 'resonant'), undefined);
  assert.equal(resonantPopulation(active), undefined);
  assert.equal(resonantPopulation({ ...city, stale: true }), undefined);
  assert.equal(resonantDelay({ ...city, running: false }), undefined);
  assert.equal(resonantDelay({ ...city, enabled: false, resonant: { ...resonant, cooldownSeconds: 305 } }), '5 min 05 s');
  const blocked = patch => spawnBlock({ ...city, resonant: { ...resonant, ...patch } }, 'resonant');
  assert.match(blocked({ cooldownSeconds: 600 }), /10 min 00 s/);
  assert.match(blocked({ cooldownSeconds: 1 }), /0 min 01 s/);
  for (const patch of [{ active: 4 }, { count: -1 }, { alive: false }, { cooldownSeconds: -1 }])
    assert.match(blocked(patch), /indisponible/);
  assert.match(spawnBlock({ ...city, rules: { globalCap: 2 }, infectedTotal: 2 }, 'resonant'), /plafond global/);
});

test('grass and sand halve step noise before the blind hunter amplifies it and applies the cap', () => {
  assert.deepEqual(resonantHearing({ 'walk-noise': 8, 'sprint-noise': 32 }), [
    { label: 'Marche', reach: 64, softReach: 32 },
    { label: 'Course', reach: 160, softReach: 128 },
  ]);
  assert.deepEqual(resonantHearing({ 'walk-noise': 2.75, 'sprint-noise': 48 }), [
    { label: 'Marche', reach: 22, softReach: 11 },
    { label: 'Course', reach: 160, softReach: 160 },
  ]);
  assert.deepEqual(resonantHearing({ 'sprint-noise': 0 }), [
    { label: 'Course', reach: 10, softReach: 10 },
  ]);
  assert.deepEqual(resonantHearing({ 'walk-noise': -1, 'sprint-noise': NaN }), []);
});

test('the tactical report never carries resistance across encounters or a stale poll', () => {
  const nemesis = { alive: true, health: 102, resistance: 'Feu −30 %' };
  assert.equal(nemesisReport({ ...active, nemesis }), '102 PV · Feu −30 %');
  assert.equal(
    nemesisReport({ ...active, nemesis: { ...nemesis, resistance: '' } }),
    '102 PV · Aucune résistance',
  );
  assert.match(
    nemesisReport({ ...active, nemesis: { alive: true } }),
    /inconnue/,
  );
  for (const change of [
    { stale: true },
    { enabled: false },
    { running: false },
    { nemesis: { ...nemesis, alive: false } },
    { nemesis: { ...nemesis, alive: false, incoming: true } },
  ])
    assert.doesNotMatch(
      nemesisReport({ ...active, nemesis, ...change }),
      /Feu|PV/,
    );
});

test('test spawn offers only present, available survivors outside the refuge', () => {
  assert.deepEqual(spawnPlayers({}), []);
  assert.deepEqual(
    spawnPlayers({
      survivors: [
        { name: 'Sam', inRefuge: false, canAssist: true },
        { name: 'Mia', inRefuge: true, canAssist: true },
        { name: 'Alex', inRefuge: false, canAssist: false },
        { name: 'Unknown', canAssist: true },
        { name: 'Old', inRefuge: false },
      ],
    }),
    ['Sam'],
  );
});

test('spawn respects snapshot, capabilities, settings and caps independently of the editor', () => {
  for (const { id } of active.archetypes)
    assert.equal(spawnBlock(active, id), undefined, id);
  assert.ok(spawnBlock(active, 'visitor'));
  assert.ok(
    spawnBlock({ ...active, archetypes: [{ id: 'visitor' }] }, 'visitor'),
  );
  for (const change of [
    { running: false },
    { stale: true },
    { enabled: false },
    { capabilities: ['infected-tuning'] },
    { archetypes: [] },
    { settings: { spawning: false } },
    { settings: { 'mob-walker-spawn-weight': 0 } },
    { settings: { 'mob-walker-max-alive': 1 }, infected: { walker: 1 } },
    { rules: { globalCap: 6 }, infectedTotal: 6 },
    { rules: { globalCap: 6 }, infectedTotal: 5, nemesis: { incoming: true } },
    { rules: { globalCap: 6 }, settings: { 'global-cap': 0 } },
  ])
    assert.ok(
      spawnBlock({ ...active, ...change }, 'walker'),
      JSON.stringify(change),
    );
  assert.equal(
    spawnBlock(
      {
        ...active,
        settings: { 'mob-walker-max-alive': 0 },
        infected: { walker: 9 },
      },
      'walker',
    ),
    undefined,
  );
  for (const id of ['infected_livestock', 'infected_wolf', 'infected_black_wolf'])
    assert.ok(spawnBlock({ ...active, settings: { fauna: false } }, id));
  for (const change of [
    { settings: { boss: false } },
    { nemesis: { alive: true } },
    { nemesis: { incoming: true } },
  ])
    assert.ok(spawnBlock({ ...active, ...change }, 'nemesis'));
  assert.equal(
    spawnBlock(
      { ...active, settings: { 'mob-nemesis-spawn-weight': 0 } },
      'nemesis',
    ),
    undefined,
  );
});
