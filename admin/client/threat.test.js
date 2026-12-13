import { test } from 'node:test';
import assert from 'node:assert/strict';
import { activeWave, atWave, increase, rewards, threatLevel, threatLimit, wavePreview } from './src/threat.ts';
import { simulate, simulationTarget } from './src/weapon-lab.ts';

test('old and incomplete snapshots do not invent a wave or inflate base stats', () => {
  for (const data of [undefined, { level: 12 }, { maxLevel: 500 }, { maxLevel: '200' }]) {
    assert.equal(threatLimit(data), 50);
    assert.equal(activeWave(data), null);
  }
  assert.equal(activeWave({ maxLevel: 200, wave: 3 }), null);
  assert.equal(activeWave(wavePreview(199, 201)), null);
  assert.equal(activeWave(wavePreview(1, 0)).wave, 0);
  assert.equal(threatLimit(wavePreview(1)), 200);
  assert.equal(threatLevel(44.99), 44.9);
  assert.equal(threatLevel(199.99), 199.9);
  const base = { health: 60, damage: 2 };
  assert.deepEqual(atWave(base, null), base);
});

test('each wave adds strength, including the last one for high-health creatures', () => {
  const base = { id: 'walker', health: 24, damage: 2, speed: .1 };
  const boss = { id: 'nemesis', health: 380 };
  let prev = base, prevBoss = boss;
  for (let wave = 2; wave <= 200; wave++) {
    const raw = wavePreview(wave);
    const current = atWave(base, raw);
    const currentBoss = atWave(boss, raw);
    assert.ok(current.health > prev.health);
    assert.ok(current.damage > prev.damage);
    assert.ok(currentBoss.health > prevBoss.health);
    assert.equal(current.speed, base.speed);
    prev = current;
    prevBoss = currentBoss;
  }
  assert.equal(prevBoss.health, 1024);
  assert.equal(increase(wavePreview(200).damageMultiplier), '+119,4 %');
  assert.equal(atWave({ id: 'smiler', damage: 7 }, wavePreview(1)).damage, 7);
  assert.equal(atWave({ id: 'runner', damage: 0 }, wavePreview(200)).damage, 0);
  assert.equal(base.health, 24);
  const live = activeWave({ ...wavePreview(3), healthMultiplier: 1.125 });
  assert.equal(atWave(base, live).health, 27);
});

test('survivor upgrades and boot tiers have separate thresholds', () => {
  assert.equal(rewards(19).hp, 0);
  assert.equal(rewards(20).hp, 2);
  assert.equal(rewards(199).damagePercent, 90);
  assert.equal(rewards(200).damagePercent, 100);
  for (const [wave, speed] of [[1, 6], [50, 10], [100, 14], [150, 18], [200, 22]]) {
    assert.equal(rewards(wave).speedPercent, speed);
    if (wave > 1) assert.equal(rewards(wave - 1).speedPercent, speed - 4);
  }
});

test('simulation uses live boss health and applies the survivor tier exactly once', () => {
  const boss = atWave({ id: 'nemesis', health: 380 }, wavePreview(200));
  const target = simulationTarget(boss, {
    alive: true, health: 212, resistanceType: 'BULLET', damageMultiplier: .7,
  });
  assert.equal(target.health, 212);
  const stats = { kind: 'BULLET', pellets: 1, damage: 10 };
  const result = simulate(stats, target, 1, 1, rewards(200).damagePercent);
  assert.equal(result.damage, 14);
  assert.equal(result.remaining, 198);
});
