import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
  adjust,
  differences,
  displayValue,
  edit,
  valid,
} from './src/ground-zero-settings.ts';

test('presets list only changed keys and leave current and draft settings untouched', () => {
  const values = { density: 3.5, 'fauna-share': 0.15, spawning: false };
  const fields = [{ key: 'fauna-share', label: 'Part de faune' }];
  const preset = {
    label: 'Détendu',
    values: { density: 3.5, 'fauna-share': 0.1 },
  };
  assert.deepEqual(differences(preset, values, fields), [
    {
      key: 'fauna-share',
      label: 'Part de faune',
      current: '15 %',
      next: '10 %',
    },
  ]);
  assert.equal(values['fauna-share'], 0.15);
  assert.equal(displayValue('bite-multiplier', 1.25), '1,25');
  assert.equal(displayValue('mob-walker-bite-chance', 0.304), '30,4 %');
  assert.equal(displayValue('tool-chance', 0.5), '50 %');
  assert.equal(displayValue('city-chance', 0.65), '65 %');
  assert.equal(displayValue('spawning', false), 'Désactivé');
});

test('clearing an input does not save zero, reverting a draft removes it', () => {
  const draft = {};
  edit(draft, 'density', undefined, 3.5);
  edit(draft, 'global-cap', 0, 200);
  edit(draft, 'thirst', false, true);
  assert.deepEqual(draft, {
    density: undefined,
    'global-cap': 0,
    thirst: false,
  });
  edit(draft, 'density', 3.5, 3.5);
  assert.deepEqual(draft, { 'global-cap': 0, thirst: false });
});

test('steppers respect server precision, bounds and data types', () => {
  const speed = {
    key: 'mob-walker-speed',
    min: 0.05,
    max: 0.6,
    kind: 'decimal',
  };
  assert.equal(adjust(speed, 0.17, 1), 0.18);
  assert.equal(adjust(speed, 0.59, 1), 0.6);
  assert.equal(adjust(speed, 0.05, -1), 0.05);
  assert.ok(valid(speed, 0.578));
  for (const invalid of [0.5784, 0.61, 0.01, undefined, NaN, true])
    assert.ok(!valid(speed, invalid));
  assert.ok(!valid({ kind: 'integer', min: 0, max: 10 }, 1.2));
  assert.ok(valid({ kind: 'boolean' }, false));
});
