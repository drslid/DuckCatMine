'use strict';
// Run ONLY in the isolated installation: docker compose exec -T panel node - < tests/integration.cjs
// Terrain only, with Ground Zero already created: docker compose exec -T -e TEST_TERRAIN=1 panel node - < tests/integration.cjs
// The test refuses the production project and makes changes to its disposable world.
const fs = require('node:fs');
const crypto = require('node:crypto');
const assert = require('node:assert/strict');
assert.equal(process.env.PUBLIC_ORIGIN, 'http://127.0.0.1:18080', 'Isolated localhost installation required');
const base = 'http://https';
const file = `${process.env.STATE_DIR}/users.json`;
const username = `DcTest${crypto.randomBytes(4).toString('hex')}`;
const password = crypto.randomBytes(32).toString('hex');
const salt = crypto.randomBytes(16);
const hash = crypto.scryptSync(password, salt, 64, { N: 32768, r: 8, p: 1, maxmem: 128 * 1024 * 1024 });
let cookie = '', csrf = '';
function users() { return fs.existsSync(file) ? JSON.parse(fs.readFileSync(file, 'utf8')) : {}; }
function save(value) { const temp = `${file}.test-${process.pid}`; fs.writeFileSync(temp, JSON.stringify(value), { mode: 0o600 }); fs.renameSync(temp, file); }
async function request(url, method = 'GET', body) {
  return fetch(base + url, { method, headers: { Origin: process.env.PUBLIC_ORIGIN, Cookie: cookie, 'X-CSRF-Token': csrf, 'Content-Type': 'application/json' }, body: body ? JSON.stringify(body) : undefined });
}
async function json(url, method = 'GET', body) {
  const reply = await request(url, method, body); const value = await reply.json();
  assert(reply.ok, `${url}: ${reply.status} ${JSON.stringify(value)}`); return value;
}
async function command(command) { return (await json('/api/command', 'POST', { command })).result; }
async function waitMap() {
  for (let n = 0; n < 90; n++) {
    if ((await request('/map/settings.json')).ok) return;
    await new Promise(r => setTimeout(r, 1000));
  }
  throw new Error('Map is not ready');
}
async function waitJob(id) {
  for (let n = 0; n < 600; n++) {
    const result = await json(`/api/jobs/${id}`);
    if (result.status === 'done') { assert(result.ok, JSON.stringify(result)); return result; }
    await new Promise(r => setTimeout(r, 1000));
  }
  throw new Error('Job timeout');
}
async function testWorlds() {
  const wait = () => new Promise(resolve => setTimeout(resolve, 1000));
  const idle = async () => assert.match(await command('list'), /\b0 of a max of \d+ players online\b/i);
  await idle();
  const status = await json('/api/status');
  assert.match(status.valIdentity, /^[a-f0-9]{64}$/);
  const city = await json('/api/apocalypse');
  assert(city.enabled && city.generatedCity && !city.stale);
  const eggs = (await json('/api/items/catalog')).items.filter(id => id.endsWith('_spawn_egg'));
  const images = new Set();
  for (const id of eggs) {
    const reply = await request('/icons/' + id.slice(10) + '.png');
    assert.equal(reply.status, 200, id);
    assert.equal(reply.headers.get('content-type'), 'image/png');
    const data = Buffer.from(await reply.arrayBuffer());
    assert.equal(data.toString('hex', 0, 8), '89504e470d0a1a0a');
    images.add(crypto.createHash('sha256').update(data).digest('hex'));
  }
  assert(eggs.length >= 88);
  assert.equal(eggs.length, images.size);
  const val = action => command('execute in minecraft:overworld run ' + action);
  const ticket = await val('forceload add 2 2');
  try {
    for (let n = 0; n < 30; n++) {
      if (/Test passed/.test(await command('execute in minecraft:overworld if loaded 2 90 2'))) break;
      await wait();
    }
    const cow = await json('/api/mobs/spawn', 'POST', { world: 'world', mob: 'cow', count: 1, x: 2, z: 2 });
    assert.equal(cow.spawned, 1);
    assert.match(await val('data get entity @e[type=minecraft:cow,x=2,y=-64,z=2,dx=1,dy=400,dz=1,limit=1] Pos'), /Cow|entity data/i);
    console.log(JSON.stringify({ png: images.size, spawned: cow.spawned }));
  } finally {
    if (/Marked/.test(ticket)) await val('forceload remove 2 2');
  }
  if (process.env.TEST_WORLDS === 'icons') return;
  const submit = async payload => {
    await idle();
    const { id } = await json('/api/jobs', 'POST', { ...payload, password });
    const result = await waitJob(id);
    assert.match(result.message, /Sauvegarde complète/);
    console.log(result.message);
  };
  async function ready(epoch, changedVal) {
    for (let n = 0; n < 90; n++) {
      const current = await json('/api/apocalypse');
      const server = await json('/api/status');
      if (current.epoch === epoch && current.enabled && !current.stale && current.database && current.generatedCity &&
          server.online && server.valIdentity && (server.valIdentity !== status.valIdentity) === changedVal) {
        assert.equal(current.world, city.world);
        assert.equal(current.metro.stations.length, 7);
        if (epoch !== city.epoch) {
          for (const kind of ['hunting', 'library', 'greenhouse', 'factory', 'raider_camp', 'bunker']) {
            const shops = current.landmarks.filter(site => site.kind === kind);
            assert(shops.length > 0 && shops.length <= 3, kind);
            assert(shops.every(site => Number.isInteger(site.x) && Number.isInteger(site.z)));
          }
        }
        assert.equal(current.threat.wave, 0);
        return;
      }
      await wait();
    }
    throw new Error('Expected fresh worlds not available');
  }
  if (process.env.TEST_WORLDS !== 'val') {
    await submit({ type: 'zero-reset', confirm: 'EFFACER ZERO', epoch: city.epoch, world: city.world });
    await ready(city.epoch + 1, false);
  }
  if (process.env.TEST_WORLDS !== 'zero') {
    await submit({ type: 'val-reset', confirm: 'EFFACER VAL', identity: status.valIdentity });
    await ready(city.epoch + (process.env.TEST_WORLDS === 'val' ? 0 : 1), true);
  }
}
async function testTerrain() {
  const dimensions = { val: 'minecraft:overworld', zero: 'minecraft:ground_zero' };
  const position = '244 205 244';
  const run = (scope, action) => command(`execute in ${dimensions[scope]} run ${action}`);
  const check = (scope, predicate) => command(`execute in ${dimensions[scope]} if ${predicate}`);
  const passed = /Test passed/i;
  const pause = () => new Promise(resolve => setTimeout(resolve, 1000));
  async function ready() {
    let detail = '';
    for (let n = 0; n < 180; n++) {
      try {
        if ((await json('/api/status')).online) {
          assert.match(await command('list'), /\b0 of a max of \d+ players online\b/i);
          for (const scope of Object.keys(dimensions)) {
            await run(scope, 'forceload add 244 244');
            assert.match(await check(scope, `loaded ${position}`), passed, scope);
          }
          return;
        }
      } catch (error) { detail = error.message; }
      await pause();
    }
    throw new Error(`Terrain worlds not ready: ${detail}`);
  }
  async function expectBlock(scope, block) {
    const result = await check(scope, `block ${position} minecraft:${block}`);
    assert.match(result, passed, `${scope}: expected ${block} at ${position}, got ${result}`);
  }
  async function place(scope, block) {
    await run(scope, `setblock ${position} minecraft:${block}`);
    await expectBlock(scope, block);
  }
  async function archive(scope, backup) {
    const previous = new Set((await json('/api/status')).backups.map(b => b.name));
    const payload = backup ? { type: 'restore', scope, backup, password, confirm: 'RESTAURER' } : { type: 'backup', scope };
    const prefix = `${backup ? 'pre-restore' : 'terrain'}-${scope}-`;
    const job = await json('/api/jobs', 'POST', payload);
    await waitJob(job.id);
    if (backup) await ready();
    for (let n = 0; n < 45; n++) {
      const entries = (await json('/api/status')).backups;
      const created = entries.find(b => b.scope === scope && b.name.startsWith(prefix) && !previous.has(b.name));
      if (created) {
        assert(created.size > 0 && created.canDelete === false, `New archive must be nonempty and protected: ${created.name}`);
        console.log(payload.type, scope, created.name);
        return created.name;
      }
      await pause();
    }
    throw new Error(`No new ${prefix} archive after ${payload.type}`);
  }
  await ready();
  try {
    await place('val', 'emerald_block');
    await place('zero', 'diamond_block');
    const val = await archive('val');
    const zero = await archive('zero');
    await place('val', 'iron_block');
    await place('zero', 'gold_block');
    await archive('val', val);
    await expectBlock('val', 'emerald_block');
    await expectBlock('zero', 'gold_block');
    await place('val', 'copper_block');
    await archive('zero', zero);
    await expectBlock('zero', 'diamond_block');
    await expectBlock('val', 'copper_block');
    console.log(JSON.stringify({ ok: true, terrainIsolation: true, safetyCopies: true }));
  } finally {
    for (const scope of Object.keys(dimensions)) {
      await run(scope, 'forceload remove 244 244').catch(() => {});
    }
  }
}
(async () => {
  try {
    assert.equal((await request('/api/status')).status, 401);
    assert.equal((await request('/map/')).status, 401);
    const initial = users();
    for (const name of Object.keys(initial)) if (/^DcTest[a-f0-9]{8}$/.test(name)) delete initial[name];
    initial[username] = { salt: salt.toString('hex'), hash: hash.toString('hex') }; save(initial);
    const login = await request('/api/login', 'POST', { username, password }); assert(login.ok);
    cookie = login.headers.get('set-cookie').split(';')[0]; csrf = (await login.json()).csrf;
    if (['both','icons','val','zero'].includes(process.env.TEST_WORLDS)) {
      await testWorlds();
      return;
    }
    if (process.env.TEST_TERRAIN === '1') {
      await testTerrain();
      return;
    }
    const status = await json('/api/status'); assert(status.online); assert.equal(status.mapPolicy, 'idle');
    await waitMap();
    assert.equal((await request('/map/')).status, 200);
    const mapSettings = await json('/map/settings.json'); assert(mapSettings.maps.length);
    assert.equal((await request('/map-picker.js')).status, 200);
    assert.equal((await request('/icons/diamond.png')).status, 200);
    assert.equal((await json('/api/items/catalog')).items.length, 1685);
    assert((await json('/api/towers/catalog')).active);
    const stream = await request('/api/events'); assert.match(stream.headers.get('content-type'), /text\/event-stream/);
    const reader = stream.body.getReader(); assert.match(new TextDecoder().decode((await reader.read()).value), /event: chat/); await reader.cancel();
    const center = 1000 + crypto.randomInt(1, 100) * 32;
    await command(`forceload add ${center - 8} ${center - 8} ${center + 8} ${center + 8}`);
    await command(`fill ${center - 8} 90 ${center - 8} ${center + 8} 119 ${center + 8} air`);
    await command(`fill ${center - 8} 89 ${center - 8} ${center + 8} 89 ${center + 8} stone`);
    const placement = { id: 'medieval', world: 'world', x: center, z: center };
    await json('/api/towers/check', 'POST', placement);
    await json('/api/towers/place', 'POST', placement);
    await command(`summon zombie ${center + 7} 90 ${center} {Tags:["duckcatmine-test"],NoAI:1b,PersistenceRequired:1b,Invulnerable:0b}`);
    await new Promise(r => setTimeout(r, 3500));
    const defense = await command('dctower status'); assert.match(defense, /[1-9]\d* tirs/);
    await command('kill @e[tag=duckcatmine-test]');
    await command(`forceload remove ${center - 8} ${center - 8} ${center + 8} ${center + 8}`);
    const policy = await json('/api/map/policy', 'POST', { policy: 'idle' }); await waitJob(policy.id);
    const backup = await json('/api/jobs', 'POST', { type: 'backup' }); await waitJob(backup.id);
    await new Promise(r => setTimeout(r, 5100));
    const backups = (await json('/api/status')).backups; assert(backups.length);
    const name = backups[0].name;
    const download = await request(`/api/backups/${name}`); assert(download.ok);
    let downloaded = 0;
    for await (const chunk of download.body) downloaded += chunk.byteLength;
    assert(downloaded > 1000);
    const restore = await json('/api/jobs', 'POST', { type: 'restore', backup: name, password, confirm: 'RESTAURER' }); await waitJob(restore.id);
    for (let n = 0; n < 180; n++) {
      await new Promise(r => setTimeout(r, 2000));
      if ((await json('/api/status')).online) break;
      if (n === 179) throw new Error('Minecraft did not return after restore');
    }
    assert((await json('/api/towers/catalog')).active, 'construction plugin must survive restore');
    const plugins = await command('plugins');
    for (const plugin of ['BlueMap', 'DuckCatTowers', 'DuckCatWelcome', 'SkinsRestorer', 'WorldEdit']) assert(plugins.includes(plugin), `${plugin} missing after restore`);
    await waitMap();
    for (const directory of [process.env.CUSTOM_ITEMS_DIR, process.env.TOWER_SCHEMATICS_DIR]) {
      const filename = `${directory}/.integration-write-test`;
      fs.writeFileSync(filename, 'test');
      fs.unlinkSync(filename);
    }
    console.log(JSON.stringify({ ok: true, httpsProxy: true, unauthorizedMap: 401, authenticatedMap: 200, mapCount: mapSettings.maps.length, icons: true, eventStream: true, towerPlacement: true, automaticDefense: true, backup: true, backupDownload: true, restore: true, minecraftReturned: true, pluginsSurvivedRestore: true, mapReturned: true }, null, 2));
  } finally {
    if (cookie) await request('/api/logout', 'POST').catch(() => {});
    const value = users(); delete value[username]; save(value);
  }
})().catch(error => { console.error(error); process.exitCode = 1; });
