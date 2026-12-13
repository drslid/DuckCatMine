import test from 'node:test';
import assert from 'node:assert/strict';
import { alertLevel, sampleAge, remaining, teammates, radioError } from './src/biometrics.ts';

test('alert stages include their exact threshold', () => {
  assert.deepEqual([0, 24, 25, 49, 50, 79, 80, 100].map(alertLevel), [0, 0, 1, 1, 2, 2, 3, 3]);
});

test('the monitor corrects for transmission age, excludes paused worlds and expires cover', () => {
  const snapshot = { enabled: true, stale: false, ageSeconds: 4 };
  const age = sampleAge(snapshot, 900, 3950);
  assert.equal(age, 7);
  assert.equal(remaining(60, age), 53);
  assert.equal(remaining(3, age), 0);
  assert.equal(remaining(undefined, age), null);
  for (const change of [{ stale: true }, { enabled: false }, { ageSeconds: undefined }])
    assert.equal(sampleAge({ ...snapshot, ...change }, 0, 1000), Infinity);
  assert.equal(sampleAge(snapshot, 0, 26000), 30);
});

test('only available members of the same team other than the player can be selected', () => {
  const me = { name: 'Sam', team: 'Corbeaux', canAssist: true };
  const crew = [
    me,
    { ...me, name: 'Alex' },
    { ...me, name: 'Mia', team: 'Loups' },
    { ...me, name: 'Bob', canAssist: false },
    { name: 'Noah', canAssist: true },
  ];
  assert.deepEqual(teammates(crew, me), ['Alex']);
  assert.deepEqual(teammates(crew, { ...me, team: null }), []);
  assert.deepEqual(teammates(crew, { ...me, canAssist: false }), []);
});

test('radio allows French text and blocks formatting and control characters', () => {
  for (const s of ['Évacuation à l’hôpital !', 'a'.repeat(160)]) assert.equal(radioError(s), '');
  for (const s of ['§6danger', 'a\nb', 'x\u202ey', 'x\u2028y', 'a'.repeat(161)]) assert.ok(radioError(s));
});
