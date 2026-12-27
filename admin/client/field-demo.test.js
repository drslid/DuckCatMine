import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { registerHooks } from 'node:module';
import { parse } from 'yaml';
import { SETTINGS } from '../apocalypse.js';
import { readDemoBestiary, readDemoMetro, readDemoWeaponLab } from './demo-assets.mjs';
import { buildDemoEnvironment } from './src/bestiary-demo.ts';

test('demo environment follows the public YAML fields with the API bounds', () => {
  const config = parse(readFileSync(new URL('../../apocalypse/src/main/resources/config.yml', import.meta.url), 'utf8'));
  config.infection['duration-seconds'] = 210;
  config.vehicles['tank-litres'] = 57;
  config.vehicles.secret = 'private';
  config.threat.atmosphere['rain-seconds'] = 75;
  config.threat.atmosphere.secret = 'private';
  config['cold-front'].automatic = false;
  config.spawn['tool-chance'] = 0.325;
  config.spawn['city-chance'] = 0;
  config.noise.walk = 2.5;
  config.noise.sprint = 0;
  const demo = buildDemoEnvironment(config);
  assert.equal(demo.settings['walk-noise'], 2.5);
  assert.equal(demo.settings['sprint-noise'], 0);
  assert.equal(demo.settings['infection-seconds'], 210);
  assert.equal(demo.settings['tool-chance'], 0.325);
  assert.equal(demo.settings['city-chance'], 0);
  assert.equal(demo.settings['leave-seconds'], 10);
  assert.equal(demo.settings['protection-seconds'], 30);
  for (const bad of [false, '1', 1.01, -0.01, NaN]) {
    config.spawn['tool-chance'] = bad;
    assert.throws(() => buildDemoEnvironment(config), /tool-chance/);
  }
  config.spawn['tool-chance'] = 0.5;
  assert.equal(demo.tankLitres, 57);
  assert.equal(demo.settings['rain-seconds'], 75);
  assert.equal(demo.settings['cold-front'], false);
  assert.doesNotMatch(JSON.stringify(demo), /private/);
  for (const { key, kind, min, max } of demo.catalog)
    assert.deepEqual(kind === 'boolean' ? [kind] : [kind, min, max], SETTINGS[key], key);
  config.threat.atmosphere['rain-seconds'] = 0;
  assert.throws(() => buildDemoEnvironment(config), /rain-seconds/);
});

test('static demo shares its population, fleet and atmosphere across both polling routes', async (t) => {
  t.mock.timers.enable({ apis: ['Date'], now: Date.now() });
  globalThis.__DEMO_BESTIARY__ = readDemoBestiary();
  globalThis.__DEMO_METRO__ = readDemoMetro();
  globalThis.__DEMO_WEAPON_LAB__ = readDemoWeaponLab();
  t.after(() => {
    delete globalThis.__DEMO_BESTIARY__;
    delete globalThis.__DEMO_METRO__;
    delete globalThis.__DEMO_WEAPON_LAB__;
  });
  // Resolve the adapter's extensionless Vite imports in Node without starting an HTTP server.
  const hooks = registerHooks({
    resolve(specifier, context, next) {
      return next(context.parentURL.endsWith('/demo.ts') && specifier.startsWith('./')
        ? specifier + '.ts' : specifier, context);
    },
  });
  const { request } = await import('./src/demo.ts').finally(() => hooks.deregister());
  const status = () => request('/api/apocalypse');
  const live = () => request('/api/apocalypse/live');
  const act = (action, value) => request('/api/apocalypse/action', 'POST', { action, value });
  const set = (key, value) => act('set', { key, value });
  const spawn = (kind, player = 'Sam') => act('spawn', { kind, player });
  const initial = await status();
  assert.deepEqual(initial.metro, readDemoMetro());
  assert.equal(initial.threat.maxLevel, 200);
  assert.ok(initial.capabilities.includes('bed-spawns'));
  assert.ok(initial.capabilities.includes('survivor-gps'));
  assert.ok(initial.capabilities.includes('visual-gps'));
  assert.equal(initial.refuge, undefined);
  assert.ok(initial.survivors.every(p => p.inRefuge === false));
  assert.equal(initial.departure.target, 'chambres séparées');
  assert.equal(initial.settings['tool-chance'], 0.5);
  assert.equal(initial.settings['city-chance'], 0.65);
  assert.equal(initial.settings['bed-respawn'], undefined);
  assert.equal(initial.settings['infection-seconds'], 180);
  assert.deepEqual(['relaxed', 'normal', 'nightmare'].map(id =>
    initial.presets[id].values['infection-seconds']), [360, 180, 135]);
  const sam = initial.survivors.find(s => s.name === 'Sam');
  const bite = initial.events.find(e => e.kind === 'bite');
  assert.equal(initial.generatedAt - bite.at, 114_000);
  assert.deepEqual([sam.infectionSeconds, sam.infectionPercent, sam.infectionStage], [66, 63, 'Toux']);
  await set('infection-seconds', 135);
  assert.equal((await status()).survivors.find(s => s.name === 'Sam').infectionSeconds, 66);
  await set('infection-seconds', 180);
  await assert.rejects(set('bed-respawn', false));
  await assert.rejects(set('tool-chance', 1.5));
  await set('tool-chance', 0.28);
  assert.equal((await status()).settings['tool-chance'], 0.28);
  await set('tool-chance', 0.5);
  assert.equal(initial.threat.wave, 3);
  assert.equal(initial.items.filter(i => i.id.startsWith('speed_boots')).length, 5);
  await assert.rejects(act('threat', 200.1));
  await act('threat', 199.99);
  const late = await status();
  assert.equal(late.threat.wave, 199);
  assert.equal(late.threat.level, 199.9);
  assert.equal(late.nemesis.nextIn, 1);
  assert.equal(late.survivors.find(s => s.name === 'Alex').maxHealth, 42);
  await act('threat', 1);
  const chat = () => request('/api/chat');
  const announce = message => request('/api/chat/send', 'POST', { message, mode: 'broadcast' });
  assert.ok(initial.capabilities.includes('emergency-radio'));
  const before = await chat();
  assert.deepEqual(before.radio.events.map(event => event.signal).sort(),
    ['alarm', 'drop', 'eclipse', 'extraction', 'generator', 'siege', 'zombie']);
  await assert.rejects(announce('§6Test'));
  await announce('Rendez-vous aux Halles.');
  const after = await chat();
  assert.deepEqual(after.messages, before.messages);
  assert.equal(after.radio.events[0].signal, 'broadcast');
  assert.equal(after.radio.events[0].text, 'Alex · Rendez-vous aux Halles.');
  assert.equal((await status()).events[0].id, after.radio.events[0].id);
  assert.ok(initial.capabilities.includes('bestiary-spawn'));
  assert.ok(initial.capabilities.includes('weapon-lab'));
  assert.deepEqual(initial.weaponLab, readDemoWeaponLab());
  const items = Object.fromEntries(initial.items.map(item => [item.id, item]));
  for (const [result, recipes] of Object.entries(initial.weaponLab.recipes)) {
    assert.ok(items[result]?.name && items[result]?.icon, result);
    for (const recipe of recipes)
      for (const id of Object.keys(recipe.ingredients))
        if (id.startsWith('apocalypse:')) assert.ok(items[id.slice(11)]?.name, id);
  }
  assert.deepEqual(initial.archetypes, readDemoBestiary().archetypes);
  assert.equal(initial.settingsCatalog.length, new Set(initial.settingsCatalog.map(f => f.key)).size);
  assert.equal(initial.infectedTotal, initial.infectedPositions.length);
  assert.deepEqual(initial.vehiclePositions, (await live()).vehiclePositions);
  assert.deepEqual(initial.vehiclePositions.map(p => p.model).sort(), ['ambulance', 'coupe', 'jeep', 'motorbike', 'patrol', 'pickup', 'river_patrol', 'sedan', 'speedboat', 'suv', 'truck', 'van', 'wreck']);
  assert.deepEqual(initial.vehicles, { loaded: 13, driven: 1, enabled: true });
  assert.equal(initial.survivors.find(s => s.inVehicle).gauges.capacity, readDemoBestiary().environment.tankLitres);
  await set('vehicles', false);
  assert.deepEqual((await live()).vehiclePositions, []);
  assert.ok(!(await status()).survivors.some(s => s.inVehicle || s.gauges));
  await set('vehicles', true);

  await assert.rejects(spawn('walker', 'Offline'));
  await assert.rejects(spawn('unknown'));
  await assert.rejects(spawn('abomination')); // Already at its per-species cap.
  await set('fauna', false);
  await assert.rejects(spawn('infected_wolf'));
  await assert.rejects(spawn('infected_black_wolf'));
  await set('fauna', true);
  await set('global-cap', initial.infectedTotal);
  await assert.rejects(spawn('runner'));
  await set('global-cap', initial.rules.globalCap);
  await spawn('runner');
  const next = await status();
  assert.equal(next.infected.runner, initial.infected.runner + 1);
  assert.equal(next.infectedTotal, initial.infectedTotal + 1);
  const target = next.survivors.find(s => s.name === 'Sam');
  const distance = p => Math.hypot(p.x - target.x, p.z - target.z);
  const runner = (await live()).infectedPositions.at(-1);
  assert.equal(runner.type, 'runner');
  assert.ok(distance(runner) >= 12 && distance(runner) <= 28);

  await spawn('infected_black_wolf');
  const wolves = await status();
  assert.equal(wolves.infected.infected_black_wolf, initial.infected.infected_black_wolf + 1);
  assert.equal(wolves.infected.infected_wolf, initial.infected.infected_wolf);
  assert.equal((await live()).infectedPositions.at(-1).type, 'infected_black_wolf');
  await set('mob-infected_black_wolf-max-alive', wolves.infected.infected_black_wolf);
  await assert.rejects(spawn('infected_black_wolf'));

  await set('mob-nemesis-health', 415);
  await spawn('nemesis');
  assert.equal((await status()).nemesis.incoming, true);
  await assert.rejects(act('nemesis', 'Alex'));
  t.mock.timers.tick(3100);
  const hunt = await status();
  assert.equal(hunt.nemesis.alive, true);
  assert.equal(hunt.nemesis.health, 415);
  await act('threat', 200);
  const last = await status();
  assert.equal(last.nemesis.health, 1024);
  assert.equal(last.nemesis.nextIn, 0);
  assert.equal(last.threat.healthMultiplier, 3.985);
  assert.equal(last.threat.damageMultiplier, 2.194);
  assert.equal(last.threat.rewardMultiplier, 1.995);
  await act('threat', 3.4);
  assert.equal(hunt.nemesis.resistanceType, 'BULLET');
  assert.equal(hunt.nemesis.resistance, 'Balles −30 %');
  assert.equal(hunt.nemesis.damageMultiplier, 0.7);
  assert.ok(distance(hunt.nemesis) >= 80 && distance(hunt.nemesis) <= 120);
  assert.deepEqual(hunt.infectedPositions, (await live()).infectedPositions);
  assert.deepEqual(Object.keys(hunt.infected).sort(), hunt.archetypes.map(m => m.id).filter(id => id !== 'resonant').sort());
  await assert.rejects(spawn('nemesis'));

  await assert.rejects(act('atmosphere', 'rain')); // The cold front is still active.
  await act('cold', 'stop');
  await assert.rejects(act('atmosphere', 'migration')); // Extraction in progress.
  t.mock.timers.tick(108000);
  await act('atmosphere', 'migration');
  await set('global-cap', hunt.infectedTotal + 31);
  t.mock.timers.tick(20000);
  assert.equal((await status()).atmosphere.phase, 'idle');
  assert.equal((await live()).infectedPositions.length, hunt.infectedTotal);
  await set('global-cap', initial.rules.globalCap);
  for (const kind of ['eclipse', 'rain', 'migration']) {
    await act('atmosphere', kind);
    assert.equal((await status()).atmosphere.phase, 'warning');
    await assert.rejects(act('cold', 'start'));
    t.mock.timers.tick(20000);
    const active = await status();
    assert.equal(active.atmosphere.phase, 'active');
    assert.equal(active.atmosphere.kind, kind);
    if (kind === 'rain') {
      assert.match(active.atmosphere.hint, /véhicule/);
      assert.equal(active.survivors.find(s => s.inVehicle).rainExposure, 0);
      assert.equal(active.survivors.find(s => s.name === 'Sam').rainExposure, 100);
    }
    if (kind === 'migration') {
      assert.equal(active.atmosphere.count, 32);
      assert.equal(active.atmosphere.routeLength, 600);
      assert.equal(active.infected.walker, hunt.infected.walker + 32);
      t.mock.timers.tick(10000);
      assert.ok((await live()).infectedPositions.at(-1).z > active.infectedPositions.at(-1).z);
    } else assert.equal(active.atmosphere.secondsLeft, initial.settings[kind + '-seconds']);
    if (kind === 'eclipse') {
      assert.equal((await chat()).radio.events.filter(event => event.signal === 'eclipse').length, 2);
      await set('eclipse-seconds', 45);
      assert.equal((await status()).atmosphere.secondsLeft, active.atmosphere.secondsLeft);
      t.mock.timers.tick(active.atmosphere.secondsLeft * 1000);
      assert.equal((await status()).atmosphere.phase, 'idle');
    } else await act('atmosphere', 'stop');
    assert.equal((await live()).infectedPositions.length, hunt.infectedTotal);
  }
  await act('teleport', { player: 'Alex', target: 'Mia' });
  assert.equal((await status()).vehicles.driven, 0);
  // Mia stands at the city centre, now open to encounters.
  await spawn('runner', 'Alex');
  assert.equal((await status()).infected.runner, hunt.infected.runner + 1);
  await act('departure-start');
  assert.equal((await status()).departure.phase, 'countdown');
  t.mock.timers.tick(5000);
  const started = await status();
  assert.equal(started.departure.members.length, 0);
  assert.match(started.events[0].text, /Noah et Lea .*maisons différentes/);
  await spawn('resonant');
  assert.deepEqual((await status()).resonant, { alive: true, count: 1, active: 1, cooldownSeconds: 600 });
  const hunter = (await live()).infectedPositions.find(m => m.type === 'resonant');
  assert.ok(distance(hunter) >= 12 && distance(hunter) <= 28);
  await assert.rejects(spawn('resonant'), /10 min 00 s/);
  t.mock.timers.tick(18000);
  assert.deepEqual((await status()).resonant, { alive: true, count: 1, active: 1, cooldownSeconds: 582 });
  assert.ok((await live()).infectedPositions.some(m => m.id === hunter.id));
  await act('disable');
  t.mock.timers.tick(1200000);
  assert.deepEqual((await status()).resonant, { alive: true, count: 1, active: 0, cooldownSeconds: 582 });
  await act('enable');
  await assert.rejects(spawn('resonant'), /9 min 42 s/);
  t.mock.timers.tick(581999);
  await assert.rejects(spawn('resonant'), /0 min 01 s/);
  t.mock.timers.tick(1);
  await spawn('resonant');
  const pack = await status();
  assert.deepEqual(pack.resonant, { alive: true, count: 2, active: 2, cooldownSeconds: 600 });
  assert.equal(pack.infected.resonant, 2);
  const hunters = (await live()).infectedPositions.filter(m => m.type === 'resonant');
  assert.equal(hunters.length, 2);
  assert.deepEqual(hunters[0], hunter);
  assert.notEqual(hunters[0].id, hunters[1].id);
  assert.deepEqual(hunters, pack.infectedPositions.filter(m => m.type === 'resonant'));
  await act('disable');
  assert.equal((await chat()).radio.enabled, false);
  await assert.rejects(announce('Retour aux Halles.'));
  await assert.rejects(spawn('runner'));
  assert.deepEqual((await live()).infectedPositions, []);
  await request('/api/jobs', 'POST', {
    type: 'terrain-rebuild', world: pack.world, epoch: pack.epoch, confirm: 'RECONSTRUIRE', password: 'demo',
  });
  await act('enable');
  assert.deepEqual((await status()).resonant, { alive: false, count: 0, active: 0, cooldownSeconds: 0 });
  assert.ok(!(await live()).infectedPositions.some(m => m.type === 'resonant'));
});
