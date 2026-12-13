'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const { randomUUID } = require('node:crypto');
const { parseTopics, parseGrant, announcement, radioSnapshot, radioMonitor } = require('./radio');

const player = randomUUID();
const topics = { chat: false, drop: true, siege: 'team' };
const now = Date.now();
function event(signal, at = now) {
  return { id: randomUUID(), at, signal, text: 'Signal', recipients: [player], recipientNames: ['Alex'] };
}
function snapshot(events, overrides) {
  return radioSnapshot({ generatedAt: now, running: true, enabled: true,
    capabilities: ['emergency-radio'], events, ...overrides }, now);
}

test('existing chat opt-in stays limited to chat, players cannot request admin topics', () => {
  assert.deepEqual(parseTopics(), { chat: true, drop: false, siege: 'off' });
  assert.equal(parseTopics({ ...topics, siege: 'off', drop: false }), null);
  for (const invalid of [undefined, null, { ...topics, siege: 'all' }, { ...topics, chat: true }, { ...topics, drop: 1 }])
    assert.equal(parseTopics(invalid, true), null);
  assert.deepEqual(parseTopics({ ...topics, player: randomUUID() }, true), topics);
  const generation = randomUUID();
  const reply = '☣ DCAPO_PAIR:' + player + ':' + generation;
  assert.deepEqual(parseGrant(reply), { player, generation });
  for (const invalid of [reply + '/..', reply.replace(player, '..'), 'DCAPO_ERROR ' + reply])
    assert.equal(parseGrant(invalid), null);
});

test('broadcast preserves literal text in a single RCON argument and counts Unicode code points', () => {
  const message = '@a ' + '📻'.repeat(177);
  const [cmd, admin, mode, author, encoded, extra] = announcement('Alex', message).split(' ');
  assert.deepEqual([cmd, admin, mode, author, extra], ['apocalypse', 'admin', 'broadcast', 'Alex', undefined]);
  assert.equal(Buffer.from(encoded, 'base64url').toString(), message);
  for (const bad of [message + '!', '', '  ', '§cTest', 'a\nb', 'a\u202eb', 'a\u2029b', 'a\ud800b'])
    assert.equal(announcement('Alex', bad), null);
  assert.equal(announcement('Alex Mia', message), null);
});

test('the public event shape omits delivery metadata, old plugins and non-signals', () => {
  const first = event('siege');
  const { id, at, signal, text } = first;
  const { view } = snapshot([first, { ...event('drop'), id: null }, event('unknown'), { kind: 'drop' }]);
  assert.deepEqual(view, { available: true, stale: false, enabled: true, events: [{ id, at, signal, text }] });
  assert.deepEqual(snapshot([first], { capabilities: [] }).view.events, []);
  assert.equal(snapshot([first], { generatedAt: now - 30000 }).view.stale, true);
  assert.equal(snapshot([first], { running: false }).view.stale, true);
  assert.equal(snapshot(Array.from({ length: 61 }, () => event('drop'))).view.events.length, 60);
});

test('an offline team member receives one siege alert even during simultaneous reads, no replay after a pause', async () => {
  const sent = [];
  const entries = [
    { username: 'Admin', topics: { ...topics, siege: 'all', drop: false } },
    { username: 'alex', topics },
    { username: 'Offline', minecraftUuid: player, topics },
    { username: 'Alex', minecraftUuid: randomUUID(), topics: { ...topics, drop: false } },
    { player, topics }, { player: randomUUID(), topics: { ...topics, drop: false } },
    { username: 'Legacy' }, { player, topics, at: new Date(now + 100).toISOString() },
  ];
  const process = radioMonitor({
    started: now - 100, readEntries: () => entries,
    deliver: async (entry, payload) => {
      sent.push([entry.username || entry.player, payload.id]);
      if (entry.username === 'Admin') throw Error('provider unavailable');
    },
  });
  const siege = event('siege'), drop = event('drop');
  const paused = event('drop'), stale = event('siege');
  await process(snapshot([paused], { enabled: false }), now);
  await process(snapshot([stale], { running: false }), now);
  const state = snapshot([drop, siege, siege, paused, stale, event('alarm'), event('drop', now - 101)]);
  await Promise.all([process(state, now), process(state, now)]);
  await process(state, now + 5000);
  assert.deepEqual(sent, [
    ...['Admin', 'alex', 'Offline', player].map(name => [name, 'radio:' + siege.id]),
    ...['alex', 'Offline', player].map(name => [name, 'radio:' + drop.id]),
  ]);
});
