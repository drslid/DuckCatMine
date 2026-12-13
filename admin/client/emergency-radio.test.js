import { test } from 'node:test';
import assert from 'node:assert/strict';
import { radioBlock, signals, validateBroadcast } from './src/emergency-radio.ts';

test('radio feed distinguishes all eight signals without relying on colour alone', () => {
  const keys = ['alarm', 'broadcast', 'drop', 'eclipse', 'extraction', 'generator', 'siege', 'zombie'];
  assert.deepEqual(Object.keys(signals).sort(), keys);
  for (const field of ['label', 'icon', 'color']) {
    assert.equal(new Set(Object.values(signals).map((signal) => signal[field])).size, keys.length);
  }
});

test('only an active current Ground Zero feed can send public broadcasts', () => {
  const active = { available: true, stale: false, enabled: true, events: [] };
  assert.equal(radioBlock(active), '');
  assert.ok(radioBlock(undefined));
  for (const patch of [{ stale: true }, { enabled: false }, { available: false }])
    assert.ok(radioBlock({ ...active, ...patch }));
});

test('broadcast length counts Unicode code points and excludes game control codes', () => {
  assert.deepEqual(validateBroadcast('    '), { length: 0, error: '' });
  assert.deepEqual(validateBroadcast('  ' + '📡'.repeat(180) + '  '), { length: 180, error: '' });
  assert.ok(validateBroadcast('📡'.repeat(181)).error);
  assert.equal(validateBroadcast("Urgence à l'hôpital !").error, '');
  for (const invalid of ['§6', '\0', '\n', '\r', '\u0085', '\u2028', '\u2029', '\u202e', '\ud800'])
    assert.ok(validateBroadcast('Texte' + invalid).error);
});
