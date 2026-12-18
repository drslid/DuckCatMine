'use strict';
const test = require('node:test');
const assert = require('node:assert/strict');
const { makeApocalypseCommands, failure, SETTINGS } = require('./apocalypse');
class HttpError extends Error { constructor(status, message) { super(message); this.status = status; } }
const { command } = makeApocalypseCommands(HttpError);
const status = () => ({ installed: true, stale: false, world: 'ground_zero',
  capabilities:['departure','teleport','bed-spawns'], departure:{members:['Noah'],phase:'waiting'},
  survivors: [{ name: 'Alex', inRefuge: false }, { name: 'Sam', inRefuge: true }],
  items: [{ id: 'antidote' }, { id: 'pistol' }], });
const build = (action, value, extra = {}, state = status()) => command({ action, value, ...extra }, state);
const refused = (fn, code = 400) => assert.throws(fn, error => error instanceof HttpError && error.status === code);

test('all supported admin operations produce bounded, explicit commands', () => {
  for (const action of ['status', 'settings', 'enable', 'disable', 'selftest', 'reload'])
    assert.equal(build(action).command, `apocalypse admin ${action}`);
  assert.equal(build('give', { player: 'Alex', item: 'antidote', count: 2 }).command, 'apocalypse admin give Alex antidote 2');
  assert.equal(build('evacuate', 'Alex').command, 'apocalypse admin evacuate Alex');
  assert.equal(build('horde', 'Alex').command, 'apocalypse admin horde Alex');
  assert.equal(build('preset', 'relaxed').command, 'apocalypse admin preset relaxed');
  assert.equal(build('map', { radius: 1536, slice: 65 }).command, 'apocalypse admin map 1536 65');
  assert.equal(build('upgrade', 96, { confirmation: 'ACTUALISER' }).command, 'apocalypse admin upgrade 96');
});

test('a gift must fit one stack of an item published by this version of Paper', () => {
  const state = status();
  for (const [id, maxStack] of [
    ['sonic_decoy', 4], ['smoke_flare', 4], ['snare', 4],
    ['generator', 1], ['fortify_kit', 1], ['power_kit', 1], ['vault_kit', 1],
  ]) {
    const give = count => build('give', { player: 'Alex', item: id, count }, {}, state);
    refused(() => give(1));
    state.items.push({ id, maxStack });
    assert.equal(give(maxStack).command, `apocalypse admin give Alex ${id} ${maxStack}`);
    refused(() => give(maxStack + 1));
  }
  // Old snapshots only publish the item id, name and icon.
  assert.equal(build('give', { player: 'Alex', item: 'antidote', count: 64 }).command, 'apocalypse admin give Alex antidote 64');
});

test('atmosphere commands require a fresh alert, a free route and no overlapping cold front', () => {
  const state = { ...status(), enabled: true, capabilities: ['atmosphere', 'cold-front'],
    cold: { phase: 'idle' }, atmosphere: { phase: 'idle', canMarch: false } };
  const send = (value, patch) => build('atmosphere', value, {}, { ...state, ...patch });
  refused(() => send('eclipse', { capabilities: [] }), 409);
  refused(() => send('rain', { stale: true }), 409);
  refused(() => send('rain', { enabled: false }), 409);
  refused(() => send('rain', { cold: { phase: 'warning' } }), 409);
  refused(() => send('migration'), 409);
  refused(() => send('stop'), 409);
  refused(() => send('eclipse\nstop'));
  state.atmosphere.canMarch = true;
  for (const kind of ['eclipse', 'rain', 'migration'])
    assert.equal(send(kind).command, `apocalypse admin meteo ${kind}`);
  for (const phase of ['warning', 'active']) {
    state.atmosphere.phase = phase;
    refused(() => send('rain'), 409);
    refused(() => build('cold', 'start', {}, state), 409);
    assert.equal(send('stop').command, 'apocalypse admin meteo stop');
  }
});

test('cold front validates the live phase and allows ending a paused front', () => {
  const state = { ...status(), enabled: true, capabilities: ['cold-front'], cold: { phase: 'idle' } };
  refused(() => build('cold', 'start'), 409);
  refused(() => build('cold', 'start\nstop', {}, state));
  refused(() => build('cold', 'start', {}, { ...state, enabled: false }), 409);
  refused(() => build('cold', 'stop', {}, state), 409);
  assert.equal(build('cold', 'start', {}, state).command, 'apocalypse admin froid start');
  for (const phase of ['warning', 'active']) {
    state.cold.phase = phase;
    refused(() => build('cold', 'start', {}, state), 409);
    assert.equal(build('cold', 'stop', {}, { ...state, enabled: false }).command, 'apocalypse admin froid stop');
  }
});

test('wave controls require the new server limit and never round into another wave', () => {
  const set = (value, maxLevel) => build('threat', value, {}, { ...status(), threat: { maxLevel } });
  for (const max of [undefined, 50, 201, '200']) {
    assert.equal(set(50, max).command, 'apocalypse admin threat 50.0');
    refused(() => set(50.1, max));
  }
  for (const [value, expected] of [[1, '1.0'], [44.99, '44.9'], [199.99, '199.9'], [200, '200.0']])
    assert.equal(set(value, 200).command, 'apocalypse admin threat ' + expected);
  for (const invalid of [0.99, 200.01, '200', NaN]) refused(() => set(invalid, 200));
  refused(() => build('set', { key: 'boss-every-waves', value: 101 }));
  refused(() => build('threat', 200, {}, { ...status(), stale: true, threat: { maxLevel: 200 } }), 409);
});

test('every live setting enforces its kind and both bounds', () => {
  const current = { ...status(), threat: { maxLevel: 200 } };
  for (const [key, [kind, min, max]] of Object.entries(SETTINGS)) {
    if (kind === 'boolean') {
      assert.equal(build('set', { key, value: false }).command, `apocalypse admin set ${key} false`);
      refused(() => build('set', { key, value: 'false' }));
    } else {
      assert.equal(build('set', { key, value: min }).command, `apocalypse admin set ${key} ${min}`);
      assert.equal(build('set', { key, value: max }, {}, current).command, `apocalypse admin set ${key} ${max}`);
      refused(() => build('set', { key, value: min - 1 }));
      refused(() => build('set', { key, value: max + 1 }, {}, current));
      refused(() => build('set', { key, value: String(min) }));
      if (kind === 'integer') refused(() => build('set', { key, value: min + .5 }));
    }
  }
});

test('tool chance replaces optional beds and legacy servers keep their own switch', () => {
  const old = { ...status(), capabilities: [], settings: { 'bed-respawn': false } };
  const set = (key, value, state) => build('set', { key, value }, {}, state);
  assert.equal(set('tool-chance', 0.375).command, 'apocalypse admin set tool-chance 0.375');
  refused(() => set('bed-respawn', false));
  refused(() => set('tool-chance', 0.25, old), 409);
  assert.equal(set('bed-respawn', true, old).command, 'apocalypse admin set bed-respawn true');
  refused(() => set('bed-respawn', 'true', old));
});

test('howlers and alarms share one coordination radius in blocks, with zero disabling it', () => {
  const setRadius = value => build('set', { key: 'pack-radius', value }).command;
  for (const value of [0, 27.5, 128]) assert.equal(setRadius(value), `apocalypse admin set pack-radius ${value}`);
  for (const value of [-0.1, 128.1, NaN, false]) refused(() => setRadius(value));
});

test('command injection, non-finite values and unlisted items are rejected before RCON', () => {
  for (const input of [null, [], { action: 'enable\nstop' }, { action: '__proto__' }]) refused(() => command(input, status()));
  for (const name of ['Alex\nstop', '@a', 'Alex;op']) refused(() => build('evacuate', name));
  for (const key of ['__proto__', 'constructor', 'spawning\nstop']) refused(() => build('set', { key, value: true }));
  for (const value of [NaN, Infinity, '2', null]) refused(() => build('threat', value));
  for (const item of ['diamond', 'antidote\nstop', '@a']) refused(() => build('give', { player: 'Alex', item, count: 1 }));
  for (const count of [0, 65, 1.5, '1']) refused(() => build('give', { player: 'Alex', item: 'antidote', count }));
  refused(() => build('preset', 'nightmare\nstop'));
  refused(() => build('map', { radius: 640, slice: '65\nstop' }));
});

test('stale state, missing targets and the refuge protect a running game', () => {
  refused(() => build('enable', null, {}, { ...status(), stale: true }), 409);
  refused(() => build('enable', null, {}, { installed: false }), 409);
  refused(() => build('horde', 'Sam'), 409);
  refused(() => build('evacuate', 'Offline'), 409);
  refused(() => build('give', { player: 'Offline', item: 'antidote', count: 1 }), 409);
});

const creatures = ['walker', 'pursuer', 'runner', 'howler', 'breaker', 'abomination', 'spitter', 'jumper',
  'crawler', 'stalker', 'bloated', 'infected_wolf', 'infected_black_wolf', 'infected_livestock', 'nemesis', 'smiler', 'resonant'];
const spawn = (kind, patch = {}, player = 'Alex') => build('spawn', { player, kind }, {}, {
  ...status(), running: true, enabled: true, capabilities: ['bestiary-spawn'],
  survivors: status().survivors.map(p => ({ ...p, canAssist: true })),
  archetypes: creatures.map(id => ({ id })), infectedTotal: 7, rules: { globalCap: 8 },
  resonant: { alive: false, cooldownSeconds: 0 },
  settings: { 'mob-nemesis-spawn-weight': 0, 'mob-resonant-spawn-weight': 0 }, ...patch,
});

test('a hunter can join other living hunters, but only with a valid census, expired cooldown and room for one more', () => {
  const resonant = { alive: true, count: 3, active: 2, cooldownSeconds: 0 };
  assert.equal(spawn('resonant', {
    resonant, infected: { resonant: 2 }, settings: { 'mob-resonant-max-alive': 1 },
  }).command, 'apocalypse admin spawn Alex resonant');
  for (const patch of [
    { resonant: undefined }, { resonant: { alive: false } }, { resonant: { alive: false, cooldownSeconds: 1 } },
    { resonant: { alive: true, cooldownSeconds: 0 } }, { infected: { resonant: 1 } }, { settings: { spawning: false } },
    { resonant: { ...resonant, active: 4 } }, { resonant: { ...resonant, count: null } },
    { resonant: { ...resonant, alive: false } }, { resonant: { ...resonant, cooldownSeconds: 1 } },
    { resonant, infectedTotal: 8 }, { resonant, nemesis: { incoming: true } },
  ]) refused(() => spawn('resonant', patch), 409);
  const set = (field, value) => build('set', { key: 'mob-resonant-' + field, value });
  for (const field of ['speed', 'max-alive', 'spawn-weight', 'siege-power']) refused(() => set(field, 0.3));
  assert.equal(set('damage', 12).command, 'apocalypse admin set mob-resonant-damage 12');
  refused(() => set('damage', 101));
});

test('bestiary only sends a configured kind and an available survivor, with audit details', () => {
  for (const kind of creatures) assert.deepEqual(spawn(kind), {
    command: `apocalypse admin spawn Alex ${kind}`, detail: `Alex ${kind}`,
  });
  for (const kind of [undefined, 'wolf', 'walker 10', 'runner\nstop', '__proto__', ['smiler']])
    refused(() => spawn(kind, { archetypes: [{ id: kind }] }));
  for (const player of ['@a', 'Alex\nstop', 'Alex extra']) refused(() => spawn('runner', {}, player));
  for (const player of ['Sam', 'Offline']) refused(() => spawn('runner', {}, player), 409);
});

test('bestiary respects availability, caps and the unique boss even during its approach', () => {
  for (const patch of [{ stale: true }, { enabled: false }, { running: false }, { capabilities: [] },
    { survivors: [{ name: 'Alex', canAssist: false, inRefuge: false }] }, { archetypes: [] },
    { infectedTotal: 8 }, { nemesis: { incoming: true } }, { settings: { 'global-cap': 0 } }, { settings: { spawning: false } },
    { settings: { 'mob-runner-max-alive': 1 }, infected: { runner: 1 } }, { settings: { 'mob-runner-spawn-weight': 0 } }])
    refused(() => spawn('runner', patch), 409);
  assert.doesNotThrow(() => spawn('runner', { settings: { 'mob-runner-max-alive': 0 }, infected: { runner: 7 } }));
  for (const kind of ['infected_wolf', 'infected_black_wolf', 'infected_livestock'])
    refused(() => spawn(kind, { settings: { fauna: false } }), 409);
  refused(() => spawn('infected_black_wolf', { archetypes: [{ id: 'infected_wolf' }] }), 409);
  for (const patch of [{ nemesis: { incoming: true } }, { nemesis: { alive: true } }, { settings: { boss: false } }])
    refused(() => spawn('nemesis', patch), 409);
});

const monitor = () => ({ ...status(), running: true, enabled: true, capabilities: ['biometrics'],
  survivors: [
    { name: 'Alex', team: 'Aube', canAssist: true, infectionSeconds: 12, infectionPercent: 0 },
    { name: 'Sam', team: 'Aube', canAssist: true, infectionSeconds: null },
    { name: 'Mia', team: 'Brume', canAssist: true, infectionSeconds: 0 },
  ] });

test('assistance requires a fresh, enabled, compatible scenario and an available survivor', () => {
  for (const action of ['cure', 'rally', 'radio']) {
    const send = (player, patch) => command({ action, player, beside: 'Sam', message: 'Reviens.' }, { ...monitor(), ...patch });
    for (const patch of [{ stale: true }, { enabled: false }, { running: false }, { capabilities: [] },
      { survivors: [{ ...monitor().survivors[0], canAssist: false }] }]) refused(() => send('Alex', patch), 409);
    refused(() => send('Offline'), 409);
    refused(() => send('@a'));
  }
});

test('cure uses the remaining time even just after a bite, rally requires distinct active teammates', () => {
  const state = monitor();
  const cure = player => command({ action: 'cure', player }, state);
  assert.equal(cure('Alex').command, 'apocalypse admin cure Alex');
  for (const name of ['Sam', 'Mia']) refused(() => cure(name), 409);
  const rally = beside => command({ action: 'rally', player: 'Alex', beside }, state);
  assert.equal(rally('Sam').command, 'apocalypse admin rally Alex Sam');
  refused(() => rally('Alex'));
  refused(() => rally('Sam\nstop'));
  for (const name of ['Mia', 'Offline']) refused(() => rally(name), 409);
  state.survivors[1].canAssist = false;
  refused(() => rally('Sam'), 409);
  state.survivors[1].canAssist = true;
  state.survivors[0].team = state.survivors[1].team = null;
  refused(() => rally('Sam'), 409);
});

test('private radio transports a single UTF-8 token and never journals the message', () => {
  const send = message => command({ action: 'radio', player: 'Alex', message }, monitor());
  for (const value of ['  À l’abri près du café !  ', '東'.repeat(160), '📻 Reçu, @a /message']) {
    const { command: line, detail } = send(value);
    assert.match(line, /^apocalypse admin radio Alex [A-Za-z0-9_-]+$/);
    assert.equal(Buffer.from(line.split(' ').at(-1), 'base64url').toString('utf8'), value.trim());
    assert.equal(detail, 'Alex');
  }
  for (const value of ['', 123, null, [], '  ', 'a'.repeat(161), 'stop\n', '\rstop', 'x\t', '\0', '§e', 'A\u202e', '\ud800', '\u2028', '\u2029'])
    refused(() => send(value));
});

test('reset and world operations require typed confirmation and preserve the active world', () => {
  refused(() => build('lives-reset'));
  refused(() => build('lives-reset', null, { confirmation: 'RECOMMENCER' }), 409);
  assert.equal(build('lives-reset', null, { confirmation: 'RECOMMENCER' }, { ...status(), survivors: [] }).command,
    'apocalypse admin lives reset confirm');
  refused(() => build('world-create', null, { confirmation: 'CREER' }), 409);
  const missing = { ...status(), world: null, problem: 'Le monde est introuvable.' };
  assert.equal(build('world-create', null, { confirmation: 'CREER' }, missing).command, 'apocalypse admin world create');
  refused(() => build('world-bind', 'world', { confirmation: 'world' }, missing));
  refused(() => build('world-bind', '../other', { confirmation: '../other' }, missing));
  refused(() => build('world-bind', 'dedicated', { confirmation: 'wrong' }, missing));
  assert.equal(build('world-bind', 'dedicated', { confirmation: 'dedicated' }, missing).command,
    'apocalypse admin world bind dedicated confirm');
  refused(() => build('world-recreate', null, { confirmation: 'RECREER' }), 409);
  assert.equal(build('world-recreate', null, { confirmation: 'RECREER' }, missing).command, 'apocalypse admin world recreate confirm');
});

test('refusals from both current and legacy plugins never appear as success', () => {
  assert.equal(failure('☣ DCAPO_ERROR: Sortie impossible.'), 'Sortie impossible.');
  assert.match(failure('☣ Le joueur doit être connecté et dans Ground Zero.'), /Le joueur doit/);
  assert.match(failure('☣ Alex est dans Ground Zero : attends que tous les survivants soient déconnectés ou sortis.'), /Alex/);
  assert.match(failure('☣ Le monde ground_zero existe encore : arrête le serveur.'), /existe/);
  assert.match(failure('☣ ÉCHEC objets : erreur'), /ÉCHEC/);
  assert.equal(failure('☣ OK objets\n☣ Autotest réussi.'), null);
});

test('rendezvous and shared departures require current supported state and two distinct survivors', () => {
  assert.equal(build('teleport',{player:'Alex',target:'Sam'}).command,'apocalypse admin teleport Alex Sam');
  assert.equal(build('departure-start').command,'apocalypse admin departure start');
  assert.equal(build('departure-cancel').command,'apocalypse admin departure cancel');
  refused(() => build('teleport',{player:'Alex',target:'Alex'}));
  refused(() => build('teleport',{player:'Alex',target:'Offline'}),409);
  refused(() => build('teleport',{player:'Alex',target:'Sam\nstop'}));
  refused(() => build('teleport',{player:'Alex',target:'Sam'},{},{...status(),capabilities:[]}),409);
  refused(() => build('departure-start',null,{},{...status(),departure:{members:[],phase:'waiting'}}),409);
  refused(() => build('departure-start',null,{},{...status(),departure:{members:['Noah'],phase:'countdown'}}),409);
  refused(() => build('set',{key:{toString:null},value:1}));
});


test('map teleport follows the authenticated account and never a client supplied target', () => {
  const s = { ...status(), capabilities: ['map-teleport'], world: 'ground_zero' };
  const input = { action: 'teleport-point', value: { player: 'Sam', world: 'ground_zero', x: 12, y: 70, z: -32 } };
  assert.equal(command(input,s,'aLeX').command,'apocalypse admin teleport-point Alex 12 70 -32');
  assert.throws(() => command(input,s,'Unknown'));
  assert.throws(() => command({...input,value:{...input.value,world:'world'}},s,'Alex'));
  for (const x of [Infinity, '1\nstop', 2.5, 30000001]) assert.throws(() => command({...input,value:{...input.value,x}},s,'Alex'));
  assert.equal(command({...input,value:{...input.value,y:null}},s,'Alex').command,'apocalypse admin teleport-point Alex 12 surface -32');
});

test('renovation requires empty or excluded player locations, supported plugin and bounded area', () => {
  const input={action:'renovate',value:{x:0,z:0,radius:128},confirmation:'RENOVER'};
  const s={...status(),capabilities:['city-renovation'],survivors:[]};
  assert.equal(command(input,s,'Alex').command,'apocalypse admin renovate 0 0 128 confirm');
  assert.throws(() => command(input,{...s,survivors:[{name:'Alex'}]},'Alex'));
  assert.equal(command(input,{...s,survivors:[{name:'Alex'}],renovationBlocked:false},'Alex').command,'apocalypse admin renovate 0 0 128 confirm');
  assert.throws(() => command(input,{...s,survivors:[{name:'Alex'}],renovationBlocked:true},'Alex'));
  assert.throws(() => command({...input,confirmation:''},s,'Alex'));
  assert.throws(() => command({...input,value:{...input.value,radius:769}},s,'Alex'));
  assert.throws(() => command(input,{...s,renovation:{state:'paused'}},'Alex'));
});

test('district power uses the live scenario, its rules, an eligible player and an integer duration', () => {
  const active = { ...status(), enabled: true, settings: { economy: true, outages: true }, capabilities: ['power-grid'] };
  const power = (minutes, patch = {}, player = 'Alex') => build('outage', { player, minutes }, {}, { ...active, ...patch });
  assert.equal(power(240).command, 'apocalypse admin outage Alex 240');
  assert.equal(power('stop').command, 'apocalypse admin outage Alex stop');
  for (const value of [0, 241, 'stop\n', 1.5, '1']) refused(() => power(value));
  for (const patch of [{enabled:false},{stale:true},{settings:{economy:true,outages:false}},{capabilities:[]}])
    refused(() => power(1, patch), 409);
  refused(() => power(2, {}, 'Sam'), 409);
  refused(() => power(2, {}, 'Offline'), 409);
});

test('the panel covers every economy rule published by Ground Zero', () => {
  for (const key of ['economy', 'outages','outage-interval','outage-minutes','generator-litres','fuel-price','ration-price','water-price','rescue-bounty'])
    assert.ok(Object.hasOwn(SETTINGS, key), key);
});
