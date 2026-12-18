'use strict';

const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const os = require('node:os');
const path = require('node:path');
const net = require('node:net');
const { createHash, randomUUID } = require('node:crypto');
const { spawn, spawnSync } = require('node:child_process');

test('activation, login, session, CSRF and logout', async t => {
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
  const valFiles = ['overworld', 'the_nether', 'the_end'].map((name, i) => {
    const file = path.join(mcdata, 'world/dimensions/minecraft', name, 'data/paper/metadata.dat');
    fs.mkdirSync(path.dirname(file), { recursive: true });
    fs.writeFileSync(file, Buffer.alloc(57, i + 1));
    return file;
  });
  const identity = createHash('sha256').update(Buffer.alloc(57, 1)).update(Buffer.alloc(57, 2)).update(Buffer.alloc(57, 3)).digest('hex');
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
  const summonReplies = [];
  const apocalypseDir = path.join(mcdata, 'plugins', 'DuckCatApocalypse');
  const code = 'fedcba9876543210';
  const digest = createHash('sha256').update(code).digest('hex');
  const pairing = 'apocalypse admin radio-pair ' + digest;
  const playerId = randomUUID(), generation = randomUUID();
  const marker = path.join(apocalypseDir, 'radio-grants', playerId);
  const announcement = 'É'.repeat(179) + '📻';
  const broadcastCommand = 'apocalypse admin broadcast Alex ' + Buffer.from(announcement).toString('base64url');
  function pair(value) {
    if (value !== pairing || fs.existsSync(marker)) return '☣ DCAPO_ERROR: Code expiré.';
    fs.mkdirSync(path.dirname(marker), { recursive: true });
    fs.writeFileSync(marker, generation);
    return `☣ DCAPO_PAIR:${playerId}:${generation}`;
  }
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
            : value.includes(' run summon minecraft:') ? summonReplies.shift() || 'Unexpected summon'
            : value.startsWith('apocalypse admin teleport-point ') ? '☣ DCAPO_PENDING:00000000-0000-4000-8000-000000000001'
            : value.startsWith('apocalypse admin radio-pair ') ? pair(value)
            : value === broadcastCommand ? '☣ DCAPO_BROADCAST:2'
            : value.startsWith('apocalypse admin broadcast ') ? `☣ DCAPO_ERROR: ${value}`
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
    // The smoke server must never contact a push provider, even if an event races a subscription.
    const mock = path.join(state, 'push-double.cjs');
    const deliveries = path.join(state, 'push.jsonl');
    fs.writeFileSync(deliveries, '');
    fs.writeFileSync(mock, `
      require(${JSON.stringify(require.resolve('web-push'))}).sendNotification = async ({ endpoint }, data) => {
        require('node:fs').appendFileSync(${JSON.stringify(deliveries)}, JSON.stringify({ endpoint, body: JSON.parse(data) }) + '\\n');
      };
    `);
    server = spawn(process.execPath, ['--require', mock, 'server.js'], { cwd: __dirname, env, stdio: 'ignore' });
    for (let i = 0; i < 40; i++) {
      try { if ((await fetch(`${origin}/healthz`)).ok) break; } catch {}
      await new Promise((resolve) => setTimeout(resolve, 50));
    }
    const manifest = await fetch(origin + '/manifest.webmanifest');
    assert.equal(manifest.status, 200);
    assert.equal((await manifest.json()).scope, '/');
    for (const id of ['infected_black_wolf', 'resonant']) {
      const portrait = await fetch(origin + '/horror/' + id + '.svg');
      assert.equal(portrait.status, 200);
      assert.equal(portrait.headers.get('content-type'), 'image/svg+xml');
      assert.deepEqual(Buffer.from(await portrait.arrayBuffer()), fs.readFileSync(path.join(__dirname, 'public/horror/' + id + '.svg')));
    }
    const worker = await fetch(origin + '/sw.js');
    assert.equal(worker.headers.get('service-worker-allowed'), '/');
    const policy = worker.headers.get('content-security-policy').split(';').map(directive => directive.trim());
    for (const directive of ["default-src 'none'", "manifest-src 'self'", "worker-src 'self'"])
      assert.ok(policy.includes(directive), directive);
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
    assert.equal(warmStatus.valIdentity, identity);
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
    const { publicKey } = await pushConfig.json();
    assert.match(publicKey, /^[A-Za-z0-9_-]{80,100}$/);
    assert.deepEqual(await (await fetch(origin + '/api/push/player-config')).json(), { publicKey });
    assert.equal((await post('/api/push/subscribe', { subscription: {} }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
    const subscription = { endpoint: 'https://fcm.googleapis.com/fcm/send/test',
      keys: { p256dh: 'A'.repeat(87), auth: 'B'.repeat(22) } };
    const auth = { Cookie: cookie, 'X-CSRF-Token': csrf };
    const preferences = (endpoint, headers = auth) => post('/api/push/preferences', { endpoint }, headers);
    assert.equal((await preferences(subscription.endpoint, {})).status, 401);
    assert.equal((await preferences(subscription.endpoint, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/push/subscribe', { subscription }, { Cookie: cookie })).status, 403);
    assert.equal((await post('/api/push/subscribe', { subscription }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.equal(JSON.parse(fs.readFileSync(path.join(state, 'push-subscriptions.json')))[0].username, 'Alex');
    assert.deepEqual(await (await preferences(subscription.endpoint)).json(),
      { topics: { chat: true, drop: false, siege: 'off' } }, 'legacy subscriptions opt into chat only');
    const topics = { chat: false, drop: true, siege: 'all' };
    const subscribe = (topics) => post('/api/push/subscribe', { subscription, topics }, auth);
    assert.equal((await subscribe({ ...topics, siege: 'someone-else' })).status, 400);
    assert.equal((await subscribe(topics)).status, 200);
    assert.deepEqual(await (await preferences(subscription.endpoint)).json(), { topics });
    assert.equal((await post('/api/push/unsubscribe', { endpoint: subscription.endpoint }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert.deepEqual(JSON.parse(fs.readFileSync(path.join(state, 'push-subscriptions.json'))), []);
    assert.deepEqual(await (await preferences(subscription.endpoint)).json(), { topics: null });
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
    fs.mkdirSync(apocalypseDir, { recursive: true });
    const publish = patch => {
      const file = path.join(apocalypseDir, 'status.json');
      fs.writeFileSync(file + '.tmp', JSON.stringify({ running: true, enabled: true, generatedAt: Date.now(),
        capabilities: ['emergency-radio'], events: [], ...patch }));
      fs.renameSync(file + '.tmp', file);
    };
    await t.test('radio broadcast requires an active scenario and never echoes RCON payloads', async () => {
      const broadcast = (message = announcement, headers = auth) => post('/api/chat/send', { mode: 'broadcast', message }, headers);
      const before = rconCommands.length;
      assert.equal((await broadcast(announcement, {})).status, 401);
      assert.equal((await broadcast(announcement, { Cookie: cookie })).status, 403);
      assert.equal((await broadcast()).status, 409, 'missing plugin');
      for (const patch of [{ running: false }, { enabled: false }, { capabilities: [] }, { generatedAt: Date.now() - 40000 }]) {
        publish(patch);
        assert.equal((await broadcast()).status, 409);
      }
      publish({});
      for (const message of [null, ' ', announcement + 'x', 'a\nb', 'a\u200bb', 'a\ud800b', 'a\u2028b', 'a\u2029b', '§e']) {
        assert.equal((await broadcast(message)).status, 400);
      }
      assert.equal(rconCommands.length, before, 'invalid broadcasts never reach Minecraft');
      const refused = 'Message de test refusé';
      const failure = await broadcast(refused);
      assert.equal(failure.status, 409);
      const sent = await broadcast();
      assert.equal(sent.status, 200);
      assert.deepEqual(await sent.json(), { ok: true, result: 'Annonce transmise à 2 survivants.' });
      assert.equal(rconCommands.at(-1), broadcastCommand, '180 Unicode code points are accepted');
      const audit = fs.readFileSync(path.join(state, 'audit.jsonl'), 'utf8');
      assert.match(audit, /"broadcast_refused".*"Alex"/);
      assert.match(audit, /"broadcast".*"Alex".*"2 destinataire/);
      const exposed = audit + await failure.text();
      for (const text of [announcement, refused]) {
        assert(!exposed.includes(text) && !exposed.includes(Buffer.from(text).toString('base64url')));
      }
    });
    await t.test('radio SSE and push respect event privacy, team membership and pairing revocation', async () => {
      const player = { ...subscription, endpoint: subscription.endpoint + '-player' };
      const topics = { chat: false, drop: true, siege: 'team' };
      const pairPlayer = (patch, headers) => post('/api/push/player-subscribe', { subscription: player, code, topics, ...patch }, headers);
      const before = rconCommands.length;
      assert.equal((await pairPlayer({}, { Origin: 'https://other.invalid' })).status, 403);
      for (const patch of [{ code: '123' }, { code: code.toUpperCase() }, { topics: { ...topics, chat: true } },
        { topics: { ...topics, siege: 'all' } }]) assert.equal((await pairPlayer(patch)).status, 400);
      assert.equal(rconCommands.length, before);
      assert.equal((await pairPlayer()).status, 200);
      assert.equal((await pairPlayer()).status, 409, 'one-time pairing code');
      assert.deepEqual(rconCommands.slice(before), [pairing, pairing]);
      assert.deepEqual(await (await preferences(player.endpoint)).json(), { topics: null });
      assert.equal((await post('/api/push/subscribe', { subscription: player, topics }, auth)).status, 409);
      assert.equal((await subscribe({ ...topics, drop: false })).status, 200);
      const audit = fs.readFileSync(path.join(state, 'audit.jsonl'), 'utf8');
      assert.match(audit, /"push_player_subscribed"/);
      const stored = fs.readFileSync(path.join(state, 'push-subscriptions.json'), 'utf8');
      for (const secret of [code, digest]) assert(!(audit + stored).includes(secret));

      const event = (signal, text, recipients = [], recipientNames = []) =>
        ({ id: randomUUID(), at: Date.now(), kind: signal, signal, text, recipients, recipientNames });
      const alarm = event('alarm', 'Alarme');
      const ordinary = { at: Date.now(), kind: 'drop', text: 'En vol' };
      publish({ events: [alarm, ordinary] });
      const radio = async () => (await (await fetch(origin + '/api/chat', { headers: auth })).json()).radio;
      const view = rows => ({ available: true, stale: false, enabled: true,
        events: rows.map(({ id, at, signal, text }) => ({ id, at, signal, text })) });
      assert.deepEqual(await radio(), view([alarm]));
      const stream = await fetch(origin + '/api/events', { headers: auth, signal: AbortSignal.timeout(10000) });
      assert.match(stream.headers.get('content-type'), /text\/event-stream/);
      const reader = stream.body.pipeThrough(new TextDecoderStream()).getReader();
      let buffer = '';
      // Frames may span several reads, and several events can arrive in one read.
      async function next(type, accept = () => true) {
        while (true) {
          while (!buffer.includes('\n\n')) {
            const { value, done } = await reader.read();
            assert(!done, 'unexpected end of event stream');
            buffer += value;
          }
          const end = buffer.indexOf('\n\n');
          const frame = buffer.slice(0, end);
          buffer = buffer.slice(end + 2);
          if (!frame.startsWith('event: ' + type + '\n')) continue;
          const data = JSON.parse(frame.split('\ndata: ')[1]);
          if (accept(data)) return data;
        }
      }
      async function expectPush(expected) {
        const received = () => fs.readFileSync(deliveries, 'utf8').split('\n').filter(Boolean).map(line => JSON.parse(line));
        for (let i = 0; i < 40 && received().length < expected.length; i++) await new Promise(resolve => setTimeout(resolve, 50));
        assert.deepEqual(received(), expected, 'each authorized recipient gets exactly one notification per event');
      }
      const notification = ({ endpoint }, row) => ({ endpoint, body: { id: 'radio:' + row.id, body: row.text,
        title: row.signal === 'drop' ? 'Largage · Ground Zero' : 'Siège · Ground Zero', url: '/#radio' } });
      try {
        assert.deepEqual(await next('radio'), view([alarm]));
        assert.deepEqual((await next('chat')).messages, updatedChat);
        const drop = event('drop', 'Largage');
        const own = event('siege', 'Avant-poste du joueur', [playerId]);
        const team = event('siege', 'Avant-poste de l’équipe', [], ['Alex']);
        const other = event('siege', 'Autre équipe', [randomUUID()], ['Sam']);
        const rows = [drop, team, own, other, alarm];
        publish({ events: [...rows, ordinary] });
        assert.deepEqual(await next('radio', data => data.events[0]?.id === drop.id), view(rows));
        assert.deepEqual(await radio(), view(rows));
        const journal = await (await fetch(origin + '/api/apocalypse', { headers: auth })).json();
        assert.deepEqual(journal.events, [...rows, ordinary].map(({ recipients, recipientNames, ...entry }) => entry));
        const expected = [notification(player, own), notification(subscription, team), notification(player, drop)];
        await expectPush(expected);
        // A new pairing generation invalidates this device, including for the same player UUID.
        fs.writeFileSync(marker, randomUUID());
        // After a restart a disconnected administrator can still match by whitelist UUID.
        const adminId = randomUUID();
        fs.writeFileSync(path.join(mcdata, 'whitelist.json'), JSON.stringify([{ name: 'alex', uuid: adminId }]));
        const again = event('siege', 'Deuxième siège', [playerId, adminId]);
        publish({ events: [again, ...rows] });
        await next('radio', data => data.events[0]?.id === again.id);
        await expectPush([...expected, notification(subscription, again)]);
      } finally {
        await reader.cancel();
        fs.rmSync(path.join(mcdata, 'whitelist.json'), { force: true });
        fs.rmSync(marker, { force: true });
        await post('/api/push/unsubscribe', { endpoint: subscription.endpoint }, auth);
      }
    });
    const flight = {x:-30, y:82, z:12, label:'Héliport', radius:7, remainingSeconds:72, passengers:2};
    fs.writeFileSync(path.join(apocalypseDir, 'status.json'), JSON.stringify({ version: 3, generatedAt: Date.now(), running: true,
      extractions:[flight],
      capabilities:['departure','teleport','map-teleport','city-renovation'], departure:{members:['Noah'],phase:'waiting'},
      enabled: true, world: 'ground_zero', threat: { level: 2.5, phase: 'pressure', phaseLabel: 'pression', secondsLeft: 40, hordes: 1,
        maxLevel: 200, wave: 2, healthMultiplier: 1.015, damageMultiplier: 1.006 },
      rules: { pvp: false, destruction: true, globalCap: 60 }, infected: { walker: 3 }, infectedTotal: 3,
      infectedPositions:[{id:'00000000-0000-4000-8000-000000000001',type:'walker',x:15,y:65,z:-5}],
      survivors: [{ name: 'Mia', x: 10, z: -4, points: 30, infectionSeconds: null }, {name:'Sam',x:13,z:-4}], teams: [], items: [{id:'antidote',name:'Antidote'}] }));
    assert.equal((await fetch(`${origin}/api/apocalypse`)).status, 401);
    const apocalypse = await (await fetch(`${origin}/api/apocalypse`, { headers: { Cookie: cookie } })).json();
    assert.equal(apocalypse.installed, true);
    assert.equal(apocalypse.stale, false);
    assert.equal(apocalypse.threat.wave, 2);
    assert.equal(apocalypse.threat.maxLevel, 200);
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
    assert.equal((await post('/api/apocalypse/action', { action: 'threat', value: 200 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 200);
    assert(rconCommands.includes('apocalypse admin threat 200.0'));
    assert.equal((await post('/api/apocalypse/action', { action: 'threat', value: 200.1 }, { Cookie: cookie, 'X-CSRF-Token': csrf })).status, 400);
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
    const setTool = value => post('/api/apocalypse/action', { action: 'set', value: { key: 'tool-chance', value } }, gzHeaders);
    assert.equal((await setTool(0.75)).status, 409);
    currentGroundZero.capabilities.push('biometrics', 'bestiary-spawn', 'bed-spawns', 'survivor-gps');
    currentGroundZero.archetypes = [{ id: 'walker' }, { id: 'smiler' }, { id: 'resonant' }];
    currentGroundZero.resonant = { alive: true, count: 2, active: 1, cooldownSeconds: 2 };
    currentGroundZero.infected = { ...currentGroundZero.infected, resonant: 1 };
    for (const p of currentGroundZero.survivors) Object.assign(p, { team: 'Aube', canAssist: true, inRefuge: p.name === 'Sam', infectionSeconds: 30 });
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    assert.equal((await setTool(0.75)).status, 200);
    assert(rconCommands.includes('apocalypse admin set tool-chance 0.75'));
    assert.equal((await setTool(1.1)).status, 400);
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
    assert.equal((await spawnCreature('Mia', 'resonant')).status, 409);
    currentGroundZero.resonant.cooldownSeconds = 0;
    fs.writeFileSync(path.join(apocalypseDir,'status.json'), JSON.stringify(currentGroundZero));
    assert.equal((await spawnCreature('Mia', 'resonant')).status, 200);
    assert.deepEqual(rconCommands.slice(beforeSpawns), [
      'apocalypse admin spawn Mia walker', 'apocalypse admin spawn Mia smiler', 'apocalypse admin spawn Mia resonant',
    ]);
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
    const surface = await post('/api/apocalypse/action', {
      action:'teleport-point', value:{world:'ground_zero',x:-321,y:null,z:-323},
    },gzHeaders);
    assert.equal(surface.status,200);
    assert.equal((await surface.json()).pending,'00000000-0000-4000-8000-000000000001');
    assert.equal(rconCommands.at(-1),'apocalypse admin teleport-point Alex -321 surface -323');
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
    await t.test('Val d’Aube only counts confirmed summons in classic dimensions', async () => {
      const spawnMob = (patch = {}) => post('/api/mobs/spawn', { mob: 'cow', world: 'world', x: -3, z: 5, count: 1, ...patch }, auth);
      const before = rconCommands.length;
      for (const patch of [{ world: 'ground_zero' }, { world: 'constructor' }, { x: null }, { z: 1.5 }, { count: 0 }]) {
        assert.equal((await spawnMob(patch)).status, 400);
      }
      assert.equal(rconCommands.length, before);
      summonReplies.push('\x1b[32mSummoned new Cow\x1b[0m', 'L\'entité "Vache" a été invoquée');
      const pair = await spawnMob({ count: 2 });
      assert.equal(pair.status, 200);
      assert.equal((await pair.json()).spawned, 2);
      assert.deepEqual(rconCommands.slice(before), [-2.5, -0.5].map(x =>
        `execute in minecraft:overworld positioned ${x} 0 5.5 positioned over motion_blocking_no_leaves run summon minecraft:cow ~ ~1 ~`));
      for (const refusal of ['Monsters cannot be summoned in Peaceful difficulty',
        'Les monstres ne peuvent pas être invoqués en difficulté Paisible', "Impossible d'invoquer l'entité"]) {
        summonReplies.push(refusal);
        const denied = await spawnMob({ mob: 'zombie', world: 'world_the_nether' });
        assert.equal(denied.status, 409);
        assert.match(rconCommands.at(-1), /^execute in minecraft:the_nether /);
      }
      summonReplies.push('That position is not loaded', 'Summoned new Cow');
      const partial = await spawnMob({ world: 'world_the_end', count: 2 });
      assert.equal(partial.status, 200);
      const { spawned, requested, result } = await partial.json();
      assert.deepEqual([spawned, requested], [1, 2]);
      assert.match(result, /1 sur 2/);
      assert.match(result, /chargée/);
      assert.match(rconCommands.at(-1), /^execute in minecraft:the_end /);
    });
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
    await t.test('rebuild is authenticated, confirmed, generation-specific and private to the worker', async () => {
      const city = { capabilities: ['terrain-rebuild'], world: 'ground_zero', epoch: 2, generatedCity: true,
        enabled: false, survivors: [], activeBags: 0, mapRendering: false, database: true };
      const request = { type: 'terrain-rebuild', password: deletion.password, confirm: 'RECONSTRUIRE',
        world: city.world, epoch: city.epoch };
      publish(city);
      assert.equal((await post('/api/jobs', request, { Cookie: cookie })).status, 403);
      assert.equal((await post('/api/jobs', { ...request, password: '' }, backupHeaders)).status, 403);
      assert.equal((await post('/api/jobs', { ...request, confirm: '' }, backupHeaders)).status, 400);
      online = 1;
      assert.equal((await post('/api/jobs', request, backupHeaders)).status, 409);
      online = 0;
      for (const patch of [{ epoch: 3 }, { world: 'overworld' }, { generatedAt: 0 }, { generatedCity: false },
          { capabilities: [] }, { enabled: true }, { activeBags: 1 }, { survivors: [{}] }, { mapRendering: true },
          { renovation: { state: 'paused' } }, { running: false }, { configProblem: 'configuration invalide' }]) {
        publish({ ...city, ...patch });
        assert.equal((await post('/api/jobs', request, backupHeaders)).status, 409);
      }
      publish({ ...city, classicProfilesHeld: 1 });
      const task = await submitBackup(request);
      assert.equal(task.type, 'terrain-rebuild');
      assert.equal(task.world, city.world);
      assert.equal(task.epoch, city.epoch);
      assert.equal(task.password, undefined);
      assert.equal((await submitBackup(request)).id, task.id);
    });
    await t.test('fresh starts bind the chosen world, protect classic inventories and reserve the worker queue', async () => {
      const { password } = deletion;
      const val = { type: 'val-reset', confirm: 'EFFACER VAL', identity, password };
      const zero = { type: 'zero-reset', confirm: 'EFFACER ZERO', world: 'ground_zero', epoch: 5, password };
      const city = { capabilities: ['terrain-rebuild'], world: zero.world, epoch: zero.epoch, generatedCity: true,
        enabled: true, survivors: [], activeBags: 2, classicProfilesHeld: 0, mapRendering: false, database: true };
      const submit = (data, headers = auth) => post('/api/jobs', data, headers);
      const jobs = path.join(state, 'jobs');
      const pending = () => fs.readdirSync(jobs).filter(name => /\.(request|running)$/.test(name));
      const finish = name => fs.renameSync(path.join(jobs, name), path.join(jobs, name.split('.')[0] + '.done'));
      publish(city);
      // Previous tests leave real restore/rebuild requests in the isolated queue.
      assert.ok(pending().length > 0);
      for (const reset of [val, zero]) {
        assert.equal((await submit(reset, {})).status, 401);
        assert.equal((await submit(reset, { Cookie: cookie })).status, 403);
        assert.equal((await submit({ ...reset, password: 'bad' })).status, 403);
        assert.equal((await submit({ ...reset, confirm: reset === val ? zero.confirm : val.confirm })).status, 400);
        assert.equal((await submit({ ...reset, scope: 'val' })).status, 400);
        assert.equal((await submit(reset)).status, 409);
      }
      pending().forEach(finish);
      online = 1;
      for (const reset of [val, zero]) assert.equal((await submit(reset)).status, 409);
      online = 0;
      for (const patch of [{ identity: null }, { identity: 'a'.repeat(64) }])
        assert.equal((await submit({ ...val, ...patch })).status, 409);
      const nether = valFiles[1];
      fs.unlinkSync(nether);
      assert.equal((await submit(val)).status, 409);
      assert.equal((await (await fetch(origin + '/api/status', { headers: auth })).json()).valIdentity, null);
      const copy = nether + '.original';
      fs.writeFileSync(copy, Buffer.alloc(57, 2));
      fs.symlinkSync(copy, nether);
      assert.equal((await submit(val)).status, 409);
      fs.unlinkSync(nether);
      fs.writeFileSync(nether, Buffer.alloc(57, 4));
      assert.equal((await submit(val)).status, 409);
      fs.renameSync(copy, nether);
      for (const patch of [{ generatedAt: 0 }, { generatedAt: Date.now() + 60000 }, { capabilities: [] }, { epoch: 6 },
          { world: 'old_city' }, { database: false }, { enabled: null }, { survivors: null }, { survivors: [{}] },
          { classicProfilesHeld: 1 }, { classicProfilesHeld: -1 }, { renovation: { state: 'running' } }, { mapRendering: true }]) {
        publish({ ...city, ...patch });
        assert.equal((await submit(zero)).status, 409);
      }
      assert.deepEqual(pending(), []);
      publish(city);
      for (const reset of [zero, val]) {
        const [one, two] = await Promise.all([submitBackup(reset), submitBackup(reset)]);
        assert.equal(one.id, two.id);
        assert.deepEqual(pending(), [one.id + '.request']);
        const { id, username, at, type, ...args } = one;
        assert.equal(type, reset.type);
        assert.equal(username, 'Alex');
        assert.deepEqual(args, reset === zero ? { world: zero.world, epoch: zero.epoch } : { identity });
        fs.renameSync(path.join(jobs, id + '.request'), path.join(jobs, id + '.running'));
        const again = await submit(reset);
        assert.equal(again.status, 202);
        assert.deepEqual(await again.json(), { id });
        const changed = reset === zero ? { ...reset, epoch: 6 } : { ...reset, identity: 'b'.repeat(64) };
        for (const other of [changed, reset === zero ? val : zero, restore, deletion, { type: 'restart', password }, { type: 'apply', password }])
          assert.equal((await submit(other)).status, 409);
        assert.equal((await post('/api/apocalypse/action', { action: 'enable' }, auth)).status, 409);
        assert.equal((await post('/api/command', { command: 'apoc admin disable' }, auth)).status, 409);
        assert.deepEqual(pending(), [id + '.running']);
        finish(id + '.running');
      }
      publish({ ...city, enabled: false });
      assert.equal((await submit(zero)).status, 202);
      pending().forEach(finish);
      const race = await Promise.all([submit(val), submit(zero)]);
      assert.deepEqual(race.map(r => r.status).sort(), [202, 409]);
      assert.equal(pending().length, 1);
      pending().forEach(finish);
    });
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
