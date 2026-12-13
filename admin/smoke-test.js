'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const net = require('node:net');
const { spawn, spawnSync } = require('node:child_process');

test('activation, login, session, CSRF and logout', async () => {
  const state = fs.mkdtempSync(path.join(os.tmpdir(), 'duckcatmine-admin-test-'));
  const mcdata = path.join(state, 'mc-data');
  const backupDir = path.join(state, 'backups');
  fs.mkdirSync(backupDir);
  const backupNames = ['manual-20261030-180000.tar.gz', 'world-20261031-180000.tar.gz',
    'terrain-val-20261030-180000.tar.gz', 'pre-restore-val-20261031-180000.tar.gz',
    'terrain-zero-20261030-180000.tar.gz', 'pre-restore-zero-20261031-180000.tar.gz'];
  for (let i = 0; i < backupNames.length; i++) {
    const filename = path.join(backupDir, backupNames[i]);
    fs.writeFileSync(filename, 'test archive');
    fs.utimesSync(filename, 100 + i, 100 + i);
  }
  fs.mkdirSync(path.join(state, 'jobs'));
  fs.writeFileSync(path.join(state, 'jobs', 'backup-verification.json'), JSON.stringify({
    identity: [2, backupNames[1], 12, 101e9, 0, []], ok: false, error: 'Archive serveur invalide',
  }));
  fs.mkdirSync(path.join(mcdata, 'logs'), { recursive: true });
  fs.writeFileSync(path.join(mcdata, '.papermc-manifest.json'), JSON.stringify({ minecraftVersion: '26.4' }));
  fs.writeFileSync(path.join(mcdata, 'logs', 'latest.log'), [
    '[18:01:02] [Async Chat Thread - #2/INFO]: <Alex> Salut la team',
    '[18:01:03] [Server thread/INFO]: [Not Secure] [Rcon] Bienvenue',
    '[18:01:05] [Server thread/INFO]: [Rcon] [Web:Alex] Depuis le panneau',
    '[18:01:04] [Server thread/INFO]: IP privée: 127.0.0.1',
  ].join('\n'));
  const socket = net.createServer();
  await new Promise((resolve) => socket.listen(0, '127.0.0.1', resolve));
  const port = socket.address().port;
  await new Promise((resolve) => socket.close(resolve));
  const origin = `http://127.0.0.1:${port}`;
  const env = { ...process.env, STATE_DIR: state, MC_DATA_DIR: mcdata, BACKUP_DIR: backupDir, PUBLIC_ORIGIN: origin, PORT: String(port) };
  const rconCommands = [];
  let online = 0;
  const rconPacket = (id, type, value = '') => {
    const payload = Buffer.from(value);
    const packet = Buffer.alloc(14 + payload.length);
    packet.writeInt32LE(10 + payload.length, 0);
    packet.writeInt32LE(id, 4);
    packet.writeInt32LE(type, 8);
    payload.copy(packet, 12);
    return packet;
  };
  const rconServer = net.createServer((connection) => {
    let pending = Buffer.alloc(0);
    connection.on('data', (chunk) => {
      pending = Buffer.concat([pending, chunk]);
      while (pending.length >= 4 && pending.length >= pending.readInt32LE(0) + 4) {
        const size = pending.readInt32LE(0);
        const id = pending.readInt32LE(4);
        const type = pending.readInt32LE(8);
        const value = pending.subarray(12, size + 2).toString('utf8');
        pending = pending.subarray(size + 4);
        if (type === 3) connection.write(rconPacket(id, 2));
        if (type === 2) {
          rconCommands.push(value);
          const reply = value === 'list' ? `There are ${online} of a max of 10 players online:`
            : value.startsWith('apocalypse admin teleport-point ') ? '☣ DCAPO_PENDING:00000000-0000-4000-8000-000000000001'
            : value.startsWith('apocalypse admin radio Sam ') ? `☣ DCAPO_ERROR: ${value}`
            : value === 'apocalypse admin spawn Mia smiler' ? '☣ DCAPO_ERROR: Aucun espace libre.'
            : value === 'apocalypse admin reload' ? '☣ DCAPO_ERROR: Configuration refusée pour ce test.'
            : value === 'dctower' ? 'Usage : dctower inspect <id> | check/place <id> <monde> <x> <z>'
            : value.startsWith('dctower inspect ') ? `DCTOWER:${JSON.stringify({ width: 3, height: 3, length: 3,
              preview: Array(16).fill('S'.repeat(16)).join('/') })}`
              : value.startsWith('dctower check ') ? 'DCTOWER:Emplacement prêt en world X 100 Z 100 sur terrain plat.'
                : value.startsWith('dctower place ') ? 'DCTOWER:Construction posée en world X 100 Y 63 Z 100. Construction classique.'
                  : value === 'dcpanel status Zed' ? 'DCPLAYER:{"name":"Zed","world":"ground_zero","scenario":"ground_zero"}'
                    : value === 'dcpanel heal Zed' ? 'DCPLAYER:{"error":"scenario"}'
                      : 'OK';
          connection.write(rconPacket(id, 0, reply));
        }
      }
    });
  });
  await new Promise((resolve) => rconServer.listen(0, '127.0.0.1', resolve));
  const passwordFile = path.join(state, 'rcon-password');
  fs.writeFileSync(passwordFile, 'test-password');
  env.RCON_HOST = '127.0.0.1';
  env.RCON_PORT = String(rconServer.address().port);
  env.RCON_PASSWORD_FILE = passwordFile;
  let server;
  try {
    const invitation = spawnSync(process.execPath, ['server.js', 'invite', 'Alex'], { cwd: __dirname, env, encoding: 'utf8' });
    assert.equal(invitation.status, 0, invitation.stderr);
    const token = new URLSearchParams(new URL(invitation.stdout.trim()).hash.slice(1)).get('token');
    assert.match(token, /^[a-f0-9]{64}$/);
    server = spawn(process.execPath, ['server.js'], { cwd: __dirname, env, stdio: 'ignore' });
    for (let i = 0; i < 40; i++) {
      try { if ((await fetch(`${origin}/healthz`)).ok) break; } catch {}
      await new Promise((resolve) => setTimeout(resolve, 50));
    }
    const post = (endpoint, data, headers = {}) => fetch(`${origin}${endpoint}`, {
      method: 'POST', headers: { Origin: origin, 'Content-Type': 'application/json', ...headers }, body: JSON.stringify(data),
    });
    assert.equal((await post('/api/invite-info', { token })).status, 200);
    assert.equal((await post('/api/activate', { token, password: 'une-longue-phrase-secrete-123' })).status, 200);
    assert.equal((await post('/api/activate', { token, password: 'une-longue-phrase-secrete-123' })).status, 400);
    assert.equal((await post('/api/login', { username: 'Alex', password: 'incorrect' })).status, 401);
    const login = await post('/api/login', { username: 'Alex', password: 'une-longue-phrase-secrete-123' });
    assert.equal(login.status, 200);
    const csrf = (await login.json()).csrf;
    const cookie = login.headers.get('set-cookie').split(';')[0];
    assert.equal((await fetch(`${origin}/api/me`, { headers: { Cookie: cookie } })).status, 200);
    assert.equal((await fetch(`${origin}/api/status`)).status, 401);
    assert.equal((await fetch(`${origin}/api/events`)).status, 401);
    const warm = await fetch(`${origin}/api/status`, { headers: { Cookie: cookie } });
    assert.equal(warm.status, 200);
    const warmStatus = await warm.json();
    assert.equal(warmStatus.gameVersion, '26.4');
    assert.equal(warmStatus.backupLimit, 5);
    assert.equal(warmStatus.backupWarning, 'Archive serveur invalide');
    for (const scope of ['server', 'val', 'zero']) {
      assert.deepEqual(warmStatus.backups.filter((b) => b.scope === scope).map((b) => b.canDelete), [false, true]);
    }
    const collected = rconCommands.length;
    const started = performance.now();
    const simultaneous = await Promise.all(Array.from({ length: 30 }, async () => {
      const r = await fetch(`${origin}/api/status`, { headers: { Cookie: cookie } });
      assert.equal(r.status, 200);
      return r.json();
    }));
    assert.equal(simultaneous.length, 30);
    assert.equal(rconCommands.length, collected, 'cached requests must not issue any new Minecraft commands');
    console.log(`30 cached status requests: ${Math.round(performance.now() - started)} ms total; 0 extra RCON commands`);
    const stream = await fetch(`${origin}/api/events`, { headers: { Cookie: cookie } });
    assert.match(stream.headers.get('content-type'), /text\/event-stream/);
    const reader = stream.body.getReader();
    const firstEvent = await reader.read();
    assert.match(new TextDecoder().decode(firstEvent.value), /event: chat/);
    await reader.cancel();
    assert.equal((await fetch(`${origin}/api/skins/catalog`)).status, 401);
    assert.equal((await fetch(`${origin}/api/chat`)).status, 401);
    assert.equal((await fetch(`${origin}/api/push/config`)).status, 401);
    assert.equal((await fetch(`${origin}/map-picker.js`)).status, 200);
    assert.equal((await fetch(`${origin}/api/players/Alex/details`)).status, 401);
    assert.equal((await fetch(`${origin}/api/map-auth`)).status, 401);
    const chat = await fetch(`${origin}/api/chat`, { headers: { Cookie: cookie } });
    assert.equal(chat.status, 200);
    const chatMessages = (await chat.json()).messages;
    assert.deepEqual(chatMessages.map(({ id, ...entry }) => entry), [
      { at: '18:01:02', author: 'Alex', message: 'Salut la team' },
      { at: '18:01:03', author: 'Serveur', message: 'Bienvenue' },
      { at: '18:01:05', author: 'Alex', message: 'Depuis le panneau', source: 'web' },
    ]);
    assert.match(chatMessages[0].id, /^\d+:\d+$/);
    fs.appendFileSync(path.join(mcdata, 'logs', 'latest.log'), '\n[18:01:02] [Async Chat Thread - #2/INFO]: <Alex> Salut la team');
    const updatedChat = (await (await fetch(`${origin}/api/chat`, { headers: { Cookie: cookie } })).json()).messages;
    assert.equal(updatedChat.length, 4);
    assert.equal(updatedChat[0].id, chatMessages[0].id);
    assert.notEqual(updatedChat[3].id, chatMessages[0].id);
    assert.equal((await post('/api/chat/send', { message: 'Salut' }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/chat/send', { message: 'Bonjour\n/op' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/chat/send', { message: 'Salut du téléphone' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert(rconCommands.includes('say [Web:Alex] Salut du téléphone'));
    const pushConfig = await fetch(`${origin}/api/push/config`, { headers: { Cookie: cookie } });
    assert.equal(pushConfig.status, 200);
    assert.match((await pushConfig.json()).publicKey, /^[A-Za-z0-9_-]{80,100}$/);
    assert.equal((await post('/api/push/subscribe', { subscription: {} }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    const subscription = { endpoint: 'https://fcm.googleapis.com/fcm/send/test',
      keys: { p256dh: 'A'.repeat(87), auth: 'B'.repeat(22) } };
    assert.equal((await post('/api/push/subscribe', { subscription }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/push/subscribe', { subscription }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.equal(JSON.parse(fs.readFileSync(path.join(state, 'push-subscriptions.json')))[0].username, 'Alex');
    assert.equal((await post('/api/push/unsubscribe', { endpoint: subscription.endpoint }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.deepEqual(JSON.parse(fs.readFileSync(path.join(state, 'push-subscriptions.json'))), []);
    assert.equal((await fetch(`${origin}/api/map-auth`, { headers: { Cookie: cookie } })).status, 200);
    const catalog = await fetch(`${origin}/api/items/catalog`, { headers: { Cookie: cookie } });
    assert.equal(catalog.status, 200);
    assert((await catalog.json()).items.includes('minecraft:diamond'));
    const towers = await fetch(`${origin}/api/towers/catalog`, { headers: { Cookie: cookie } });
    assert.equal(towers.status, 200);
    const initialTowers = await towers.json();
    assert.equal(initialTowers.active, true);
    assert.equal(initialTowers.towers.length, 3);
    assert(initialTowers.towers.every((tower) => tower.defensive));
    const sampleSchematic = fs.readFileSync(path.join(__dirname, '..', 'tests', 'fixtures', 'sample.schem'));
    const upload = await post('/api/towers/upload', { filename: 'Maison.schem', data: sampleSchematic.toString('base64') },
      { Cookie: cookie, 'X-CSRF-Token': csrf });
    assert.equal(upload.status, 201);
    const personal = (await upload.json()).tower;
    assert.equal(personal.defensive, false);
    assert.equal(personal.name, 'Maison');
    assert.equal((await post('/api/towers/check', { id: personal.id, world: 'world', x: 100, z: 100 },
      { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.equal((await post('/api/towers/place', { id: personal.id, world: 'world', x: 100, z: 100 },
      { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    const updatedTowers = await (await fetch(`${origin}/api/towers/catalog`, { headers: { Cookie: cookie } })).json();
    assert.equal(updatedTowers.towers.at(-1).defensive, false);
    assert.equal((await fetch(`${origin}/api/skins/catalog?tag=../escape`, { headers: { Cookie: cookie } })).status, 400);
    if (process.env.TEST_SKIN_SOURCE === '1') {
      const gallery = await fetch(`${origin}/api/skins/catalog?query=knight`, { headers: { Cookie: cookie } });
      assert.equal(gallery.status, 200);
      const search = await gallery.json();
      assert.equal(search.source, 'https://mineskin.org');
      const skins = search.skins;
      assert(skins.length > 0);
      assert.equal(skins[0].source, 'mineskin');
      const detail = await (await fetch(`https://api.mineskin.org/v2/skins/${skins[0].id}`, {
        headers: { 'User-Agent': 'DuckCatMineAdmin/1.0 (skin gallery)' },
      })).json();
      assert.equal(detail.skin.texture.hash.skin, skins[0].hash);
      const preview = await fetch(`${origin}/api/skins/texture/${skins[0].hash}`, { headers: { Cookie: cookie } });
      assert.equal(preview.status, 200);
      assert.equal(preview.headers.get('content-type'), 'image/png');
      assert.equal((await fetch(`${origin}/api/skins/player-image/Notch`, { headers: { Cookie: cookie } })).status, 200);
    }
    assert.equal((await fetch(`${origin}/api/custom-items`, { headers: { Cookie: cookie } })).status, 200);
    assert.equal((await post('/api/custom-items', { slug: '../evil', name: 'Bad item', item: 'minecraft:diamond' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/custom-items/give', { id: 'dc_unknown', player: 'Alex', count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/events', { kind: 'command' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/items/give', { player: 'Alex', item: 'diamond', count: 1 }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/items/give', { player: 'Alex', item: 'diamond;op', count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/items/action', { player: 'Alex', item: 'minecraft:not_a_real_item', count: 1, mode: 'drop' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/items/action', { player: 'Alex', item: 'minecraft:diamond', count: 1, mode: 'drop' }, { Cookie: cookie })).status, 403);
    const beforeScenarioChecks = rconCommands.length;
    assert.equal((await post('/api/items/give', { player: 'Zed', item: 'diamond', count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 409);
    assert.equal((await post('/api/items/action', { player: 'Zed', item: 'minecraft:diamond', count: 1, mode: 'drop' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 409);
    const scenarioHeal = await post('/api/players/live-action', { player: 'Zed', operation: 'heal' }, { Cookie: cookie, 'X-CSRF-Token': csrf });
    assert.equal(scenarioHeal.status, 409);
    assert.match((await scenarioHeal.json()).error, /Ground Zero/);
    assert(!rconCommands.slice(beforeScenarioChecks).some((command) => command.startsWith('give Zed') || command.includes('summon item')),
      'no item may reach a Ground Zero survivor from the panel');
    assert.equal((await fetch(`${origin}/api/apocalypse`, { headers: { Cookie: cookie } })).status, 200);
    assert.equal((await (await fetch(`${origin}/api/apocalypse`, { headers: { Cookie: cookie } })).json()).installed, false);
    const apocalypseDir = path.join(mcdata, 'plugins', 'DuckCatApocalypse');
    fs.mkdirSync(apocalypseDir, { recursive: true });
    const flight = {x:-30, y:82, z:12, label:'Héliport', radius:7, remainingSeconds:72, passengers:2};
    fs.writeFileSync(path.join(apocalypseDir, 'status.json'), JSON.stringify({ version: 3, generatedAt: Date.now(), running: true,
      extractions:[flight],
      capabilities:['departure','teleport','map-teleport','city-renovation'], departure:{members:['Noah'],phase:'waiting'},
      enabled: true, world: 'ground_zero', threat: { level: 2.5, phase: 'pressure', phaseLabel: 'pression', secondsLeft: 40, hordes: 1 },
      rules: { pvp: false, destruction: true, globalCap: 60 }, infected: { walker: 3 }, infectedTotal: 3,
      infectedPositions:[{id:'00000000-0000-4000-8000-000000000001',type:'walker',x:15,y:65,z:-5}],
      survivors: [{ name: 'Mia', x: 10, z: -4, points: 30, infectionSeconds: null }, {name:'Sam',x:13,z:-4}], teams: [], items: [{id:'antidote',name:'Antidote'}] }));
    assert.equal((await fetch(`${origin}/api/apocalypse`)).status, 401);
    const apocalypse = await (await fetch(`${origin}/api/apocalypse`, { headers: { Cookie: cookie } })).json();
    assert.equal(apocalypse.installed, true);
    assert.equal(apocalypse.stale, false);
    assert.deepEqual(apocalypse.extractions, [flight]);
    assert.equal(apocalypse.infectedPositions[0].type,'walker');
    assert.equal(apocalypse.survivors[0].name, 'Mia');
    const liveUrl = origin + '/api/apocalypse/live';
    const getLive = async () => (await fetch(liveUrl, { headers: { Cookie: cookie } })).json();
    assert.equal((await fetch(liveUrl)).status, 401);
    assert.equal((await getLive()).stale, true);
    const spot = { id: 'a', x: -24, y: 65, z: 15 };
    const frame = {
      world: 'ground_zero', epoch: 5, generatedAt: Date.now() - 1500, enabled: true, running: true,
      survivorPositions: [{ name: 'Sam', x: 2, y: 65, z: 1, yaw: 90, inVehicle: true,
        gauges: {model:'4x4', kmh:30, fuel:22.3, capacity:58.5, engine:42, noise:51, attached:1} }],
      infectedPositions: apocalypse.infectedPositions, journal: ['not a map field'],
      noiseZones: [{ ...spot, radius: 64, kind: 'shot', count: 4, remainingMs: 12000 },
        { ...spot, radius: 8, kind: 'noise', count: 1, remainingMs: 100 }, null, { ...spot, radius: -1 }],
      activeSieges: [{ ...spot, attackers: 2 }, { ...spot, attackers: 0 }],
      vehiclePositions: Array.from({ length: 270 }, (_, i) =>
        ({ ...spot, id: String(i), model:'sedan', label:'Berline', occupied: false, yaw: 45 })),
      supplyDrops: [{ ...spot, secondsLeft: 21, landed: false }],
      extractions: [{ ...flight, privateField:'hidden' }, flight],
    };
    const writeFrame = patch => fs.writeFileSync(path.join(apocalypseDir, 'live-map.json'), JSON.stringify({ ...frame, ...patch }));
    writeFrame({});
    const live = await getLive();
    assert.equal(live.stale, false);
    assert.equal(live.epoch, 5);
    assert.equal(live.journal, undefined);
    assert.equal(live.noiseZones.length, 1);
    assert.equal(live.noiseZones[0].remainingMs, 12000 - live.ageMs);
    assert.equal(live.activeSieges.length, 1);
    assert.equal(live.survivorPositions[0].yaw, 90);
    assert.deepEqual(live.survivorPositions[0].gauges, frame.survivorPositions[0].gauges);
    assert.equal(live.vehiclePositions.length, 256);
    assert.equal(live.supplyDrops[0].landed, false);
    assert.deepEqual(live.extractions, [flight]);
    for (const bad of [null, { radius: 8 }, { x: 1.5 }, { passengers: 0 }, { passengers: '1' },
        { label: '' }, { remainingSeconds: 1 }, { remainingSeconds: 121 }]) {
      writeFrame({ extractions: bad ? [{ ...flight, ...bad }] : [] });
      assert.deepEqual((await getLive()).extractions, []);
    }
    for (const patch of [{ running:false }, { enabled:false }, { generatedAt:Date.now()-4001 }]) {
      writeFrame(patch);
      const expired = await getLive();
      assert.equal(expired.stale, true);
      for (const key of ['survivorPositions','infectedPositions','noiseZones','activeSieges','vehiclePositions','supplyDrops','extractions'])
        assert.deepEqual(expired[key], []);
    }
    assert.equal((await fetch(`${origin}/api/apocalypse/map.png`, { headers: { Cookie: cookie } })).status, 404);
    const beforeSurvivorGive = rconCommands.length;
    assert.equal((await post('/api/items/give', { player: 'Mia', item: 'diamond', count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 409,
      'a survivor listed by the plugin is protected even without the bridge');
    assert(!rconCommands.slice(beforeSurvivorGive).some((command) => command.startsWith('give Mia')));
    assert.equal((await post('/api/apocalypse/action', { action: 'threat', value: 3 }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/apocalypse/action', { action: 'threat', value: 3.14 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert(rconCommands.includes('apocalypse admin threat 3.1'));
    assert.equal((await post('/api/apocalypse/action', { action: 'threat', value: 99 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/apocalypse/action', { action: 'pvp', value: 'on' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/apocalypse/action', { action: 'pvp', value: true }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert(rconCommands.includes('apocalypse admin pvp on'));
    assert.equal((await post('/api/apocalypse/action', { action: 'horde', value: 'Mia;op' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/apocalypse/action', { action: 'map', value: 5000 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/apocalypse/action', { action: 'world recreate confirm' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/apocalypse/action', {action:'preset',value:'relaxed'}, {'X-CSRF-Token':csrf})).status, 401);
    const gzHeaders = {Cookie:cookie,'X-CSRF-Token':csrf};
    assert.equal((await post('/api/apocalypse/action', {action:'teleport',value:{player:'Mia',target:'Sam'}}, gzHeaders)).status,200);
    assert(rconCommands.includes('apocalypse admin teleport Mia Sam'));
    assert.equal((await post('/api/apocalypse/action', {action:'departure-start'}, gzHeaders)).status,200);
    assert(rconCommands.includes('apocalypse admin departure start'));
    const beforeBadRendezvous = rconCommands.length;
    assert.equal((await post('/api/apocalypse/action', {action:'teleport',value:{player:'Mia',target:'Mia'}}, gzHeaders)).status,400);
    assert.equal((await post('/api/apocalypse/action', {action:'teleport',value:{player:'Mia',target:'Offline'}}, gzHeaders)).status,409);
    assert.equal(rconCommands.length,beforeBadRendezvous);
    assert.equal((await post('/api/apocalypse/action', {action:'preset',value:'relaxed'}, gzHeaders)).status, 200);
    assert(rconCommands.includes('apocalypse admin preset relaxed'));
    const sentAt = Date.now();
    const savedSetting = await post('/api/apocalypse/action', {action:'set',value:{key:'infection-seconds',value:90}}, gzHeaders);
    assert.equal(savedSetting.status, 200);
    const { acknowledgedAt } = await savedSetting.json();
    assert(acknowledgedAt >= sentAt && acknowledgedAt <= Date.now());
    assert(rconCommands.includes('apocalypse admin set infection-seconds 90'));
    assert.equal((await post('/api/apocalypse/action', {action:'give',value:{player:'Mia',item:'antidote',count:2}}, gzHeaders)).status, 200);
    assert(rconCommands.includes('apocalypse admin give Mia antidote 2'));
    assert.equal((await post('/api/apocalypse/action', {action:'evacuate',value:'Mia'}, gzHeaders)).status, 200);
    assert(rconCommands.includes('apocalypse admin evacuate Mia'));
    const beforeUnsafeGroundZero = rconCommands.length;
    assert.equal((await post('/api/apocalypse/action', {action:'lives-reset',confirmation:'RECOMMENCER'}, gzHeaders)).status, 409);
    assert.equal((await post('/api/apocalypse/action', {action:'set',value:{key:'density\nstop',value:1}}, gzHeaders)).status, 400);
    assert.equal((await post('/api/apocalypse/action', {action:'give',value:{player:'Mia',item:'antidote',count:65}}, gzHeaders)).status, 400);
    assert.equal(rconCommands.length, beforeUnsafeGroundZero, 'unsafe Ground Zero operations never reach the server');
    const gzRefused = await post('/api/apocalypse/action', {action:'reload'}, gzHeaders);
    assert.equal(gzRefused.status, 409, 'a plugin refusal must not become a success toast');
    assert.match((await gzRefused.json()).error, /Configuration refusée/);
    const currentGroundZero = JSON.parse(fs.readFileSync(path.join(apocalypseDir,'status.json')));
    currentGroundZero.capabilities.push('biometrics', 'bestiary-spawn');
    currentGroundZero.archetypes = [{ id: 'walker' }, { id: 'smiler' }];
    for (const p of currentGroundZero.survivors) Object.assign(p, { team: 'Aube', canAssist: true, inRefuge: p.name === 'Sam', infectionSeconds: 30 });
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    const spawnCreature = (player, kind, headers = gzHeaders) =>
      post('/api/apocalypse/action', { action: 'spawn', value: { player, kind } }, headers);
    const beforeSpawns = rconCommands.length;
    assert.equal((await spawnCreature('Mia', 'walker', {})).status, 401);
    assert.equal((await spawnCreature('Mia', 'walker', { Cookie: cookie })).status, 403);
    assert.equal((await spawnCreature('Mia', 'walker\nstop')).status, 400);
    assert.equal((await spawnCreature('Sam', 'smiler')).status, 409);
    assert.equal((await spawnCreature('Mia', 'walker')).status, 200);
    const noSpace = await spawnCreature('Mia', 'smiler');
    assert.equal(noSpace.status, 409);
    assert.match((await noSpace.json()).error, /Aucun espace libre/);
    assert.deepEqual(rconCommands.slice(beforeSpawns), ['apocalypse admin spawn Mia walker', 'apocalypse admin spawn Mia smiler']);
    const monitorUrl = origin + '/api/apocalypse?monitor=';
    const getMonitor = async name => (await fetch(monitorUrl + name, { headers: { Cookie: cookie } })).json();
    assert.equal((await fetch(monitorUrl + 'Mia')).status, 401);
    assert.equal((await fetch(monitorUrl + 'Mia%20Sam', { headers: { Cookie: cookie } })).status, 400);
    const bag = { id: 'guard', owner: 'Mia', ownerUuid: 'one', x: 8, y: 58, z: -4, guarded: true, secondsLeft: 26 };
    currentGroundZero.bags = [bag, { ...bag, id: 'reused-name', ownerUuid: 'two' },
      { ...bag, id: 'expired', secondsLeft: 0 }, { ...bag, id: 'offline', owner: 'Lea', ownerUuid: 'three' }];
    Object.assign(currentGroundZero.survivors[0], { uuid: 'one', camouflageSeconds: 54, mainHand: { id: 'minecraft:iron_sword' } });
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    const monitored = await getMonitor('mia');
    assert.deepEqual(monitored.bags, [bag]);
    assert.equal(monitored.survivors[0].camouflageSeconds, 54);
    assert.equal(monitored.survivors[0].mainHand.name, 'Épée en fer');
    assert.deepEqual(monitored.survivors[1], { name: 'Sam', team: 'Aube', canAssist: true });
    assert.equal(monitored.items, undefined);
    assert.equal(monitored.infectedPositions, undefined);
    assert.deepEqual((await getMonitor('Lea')).bags.map(b => b.id), ['offline']);
    const privateText = 'À l’abri près du café !';
    const encoded = Buffer.from(privateText).toString('base64url');
    const assistance = (action, data, headers = gzHeaders) =>
      post('/api/apocalypse/action', { action, player: 'Mia', ...data }, headers);
    const beforeAssistance = rconCommands.length;
    assert.equal((await assistance('cure', {}, { Cookie: cookie })).status, 403);
    assert.equal((await assistance('rally', { beside: 'Mia' })).status, 400);
    assert.equal((await assistance('radio', { message: 'x\nstop' })).status, 400);
    assert.equal(rconCommands.length, beforeAssistance);
    assert.equal((await assistance('cure')).status, 200);
    assert.equal((await assistance('rally', { beside: 'Sam' })).status, 200);
    assert.equal((await assistance('radio', { message: privateText })).status, 200);
    const refusedRadio = await assistance('radio', { player: 'Sam', message: privateText });
    assert.equal(refusedRadio.status, 409);
    assert(!(await refusedRadio.text()).includes(encoded));
    assert.deepEqual(rconCommands.slice(beforeAssistance), [
      'apocalypse admin cure Mia', 'apocalypse admin rally Mia Sam',
      `apocalypse admin radio Mia ${encoded}`, `apocalypse admin radio Sam ${encoded}`,
    ]);
    const auditText = fs.readFileSync(path.join(state, 'audit.jsonl'), 'utf8');
    assert.match(auditText, /apocalypse_radio_refused/);
    assert.match(auditText, /"apocalypse_spawn".*"Mia walker"/);
    assert.match(auditText, /"apocalypse_spawn_refused".*"Mia smiler /);
    assert(!auditText.includes(privateText) && !auditText.includes(encoded));
    currentGroundZero.survivors.push({name:'Alex',x:0,y:65,z:0});
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    const mapTp = await post('/api/apocalypse/action',{action:'teleport-point',value:{player:'Mia',world:'ground_zero',x:10,y:64,z:15}},gzHeaders);
    assert.equal(mapTp.status,200);
    assert.equal((await mapTp.json()).pending,'00000000-0000-4000-8000-000000000001');
    assert(rconCommands.includes('apocalypse admin teleport-point Alex 10 64 15'));
    assert.equal((await post('/api/apocalypse/action',{action:'teleport-point',value:{world:'ground_zero',x:10,y:64,z:15}},{Cookie:cookie})).status,403);
    assert.equal((await post('/api/apocalypse/action',{action:'renovate',value:{x:0,z:0,radius:128},confirmation:'RENOVER'},gzHeaders)).status,409);
    currentGroundZero.survivors=[];
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    assert.equal((await post('/api/apocalypse/action',{action:'renovate',value:{x:0,z:0,radius:128},confirmation:'RENOVER'},gzHeaders)).status,200);
    assert(rconCommands.includes('apocalypse admin renovate 0 0 128 confirm'));
    fs.writeFileSync(path.join(apocalypseDir, 'status.json'), JSON.stringify({ version: 1, generatedAt: Date.now() - 120000, running: true,
      enabled: true, bags: [bag], survivors: [{ name: 'Mia' }], infectedPositions:[{id:'old',type:'walker',x:1,y:65,z:1}] }));
    const stale = await (await fetch(`${origin}/api/apocalypse`, { headers: { Cookie: cookie } })).json();
    assert.equal(stale.stale, true);
    assert.deepEqual(stale.survivors, [], 'an old status never lists survivors as present');
    assert.deepEqual(stale.infectedPositions, [], 'an old status never leaves ghost infected on the map');
    assert.deepEqual((await getMonitor('Mia')).bags, []);
    const beforeStaleAction = rconCommands.length;
    assert.equal((await post('/api/apocalypse/action', {action:'enable'}, gzHeaders)).status, 409);
    assert.equal(rconCommands.length, beforeStaleAction);
    assert.equal((await post('/api/mobs/spawn', { mob: 'cow', world: 'world', x: 0, z: 0, count: 1 }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/mobs/spawn', { mob: 'cow;op', world: 'world', x: 0, z: 0, count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/mobs/spawn', { mob: 'cow', world: 'elsewhere', x: 0, z: 0, count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/mobs/spawn', { mob: 'cow', world: 'world', x: 0, z: 0, count: 99 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/towers/place', { id: 'other', world: 'world', x: 0, z: 0 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/towers/check', { id: 'other', world: 'world', x: 0, z: 0 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/towers/upload', { filename: '../bad.schem', data: 'SGVsbG8=' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/players/live-action', { player: 'Alex', operation: 'heal' }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/players/live-action', { player: 'Alex', operation: 'clear', slot: 'main:99', rev: '0' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/players/live-action', { player: 'Alex', operation: 'set', slot: 'main:0', rev: '0', item: 'minecraft:diamond;op', count: 1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/trains/chest', { player: 'Alex', model: 'loco;op' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/skins/apply', { player: 'Alex', skin: 'xknat;op' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/skins/apply-gallery', { player: 'Alex', id: '../escape' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/skins/apply-gallery', { player: 'Alex', id: 'bad', source: 'mineskin' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    assert.equal((await post('/api/settings', { pvp: false }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/settings', { pvp: false, maxPlayers: 12 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.equal((await post('/api/settings', { viewDistance: 99 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    const queued = await post('/api/jobs', { type: 'backup' }, { Cookie: cookie, 'X-CSRF-Token': csrf });
    assert.equal(queued.status, 202);
    const jobId = (await queued.json()).id;
    assert.equal((await fetch(`${origin}/api/jobs/${jobId}`, { headers: { Cookie: cookie } })).status, 200);
    const deletion = { type: 'backup-delete', backup: backupNames[0], password: 'une-longue-phrase-secrete-123', confirm: 'SUPPRIMER' };
    assert.equal((await post('/api/jobs', deletion)).status, 401);
    assert.equal((await post('/api/jobs', deletion, { Cookie: cookie })).status, 403);
    const backupHeaders = { Cookie: cookie, 'X-CSRF-Token': csrf };
    assert.equal((await post('/api/jobs', { ...deletion, password: 'incorrect' }, backupHeaders)).status, 403);
    assert.equal((await post('/api/jobs', { ...deletion, confirm: '' }, backupHeaders)).status, 400);
    assert.equal((await post('/api/jobs', { ...deletion, backup: '../users.json' }, backupHeaders)).status, 400);
    assert.equal((await post('/api/jobs', { ...deletion, backup: 'world-19990101-000000.tar.gz' }, backupHeaders)).status, 404);
    assert.equal((await post('/api/jobs', { ...deletion, backup: backupNames[1] }, backupHeaders)).status, 409);
    const beforeDelete = rconCommands.length;
    const deleted = await post('/api/jobs', deletion, backupHeaders);
    assert.equal(deleted.status, 202);
    const deletedId = (await deleted.json()).id;
    const queuedDeletion = JSON.parse(fs.readFileSync(path.join(state, 'jobs', deletedId + '.request'), 'utf8'));
    assert.equal(queuedDeletion.type, 'backup-delete');
    assert.equal(queuedDeletion.backup, backupNames[0]);
    assert.equal(queuedDeletion.expected.size, 12);
    assert.equal(rconCommands.length, beforeDelete, 'deletion must not contact Minecraft or wait for empty server');
    const submitBackup = async (data) => {
      const request = await post('/api/jobs', data, backupHeaders);
      assert.equal(request.status, 202);
      const id = (await request.json()).id;
      return JSON.parse(fs.readFileSync(path.join(state, 'jobs', id + '.request'), 'utf8'));
    };
    assert.equal((await post('/api/jobs', { type: 'backup', scope: '../val' }, backupHeaders)).status, 400);
    assert.equal((await submitBackup({ type: 'backup', scope: 'val' })).scope, 'val');
    assert.equal((await submitBackup({ ...deletion, scope: 'zero', backup: backupNames[4] })).scope, 'zero');
    assert.equal((await post('/api/jobs', { ...deletion, scope: 'val', backup: backupNames[3] }, backupHeaders)).status, 409);
    assert.equal((await post('/api/jobs', { ...deletion, backup: backupNames[4] }, backupHeaders)).status, 400);
    const restore = { ...deletion, type: 'restore', confirm: 'RESTAURER', scope: 'zero', backup: backupNames[5] };
    assert.equal((await post('/api/jobs', { ...restore, scope: 'val' }, backupHeaders)).status, 400);
    online = 1;
    assert.equal((await post('/api/jobs', restore, backupHeaders)).status, 409);
    online = 0;
    const guard = path.join(state, 'jobs', '.restore-queue');
    fs.mkdirSync(guard);
    assert.equal((await post('/api/jobs', restore, backupHeaders)).status, 409);
    fs.rmdirSync(guard);
    const queuedRestore = await submitBackup(restore);
    assert.equal(fs.existsSync(guard), false);
    assert.equal(queuedRestore.scope, 'zero');
    assert.equal(queuedRestore.expected.size, 12);
    assert.equal(queuedRestore.password, undefined);
    const url = `${origin}/api/backups/${backupNames[4]}`;
    assert.equal((await fetch(url)).status, 401);
    assert.equal(await (await fetch(url, { headers: { Cookie: cookie } })).text(), 'test archive');
    assert.equal((await post('/api/jobs', { type: 'restart', password: 'incorrect' }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 403);
    const restart = await post('/api/jobs', { type: 'restart', password: 'une-longue-phrase-secrete-123' }, { Cookie: cookie, 'X-CSRF-Token': csrf });
    assert.equal(restart.status, 202);
    assert.match((await restart.json()).id, /^[a-f0-9]{32}$/);
    assert.equal((await fetch(`${origin}/api/backups/../../users.json`, { headers: { Cookie: cookie } })).status, 404);
    assert.equal((await post('/api/command', { command: 'list' }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/logout', {}, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.equal((await fetch(`${origin}/api/me`, { headers: { Cookie: cookie } })).status, 401);
  } finally {
    server?.kill();
    await new Promise((resolve) => rconServer.close(resolve));
    fs.rmSync(state, { recursive: true, force: true });
  }
});
