'use strict';

const http = require('node:http');
const net = require('node:net');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { promisify } = require('node:util');
const { LogReader, SharedSnapshot } = require('./runtime');
const { parseTopics, parseGrant, validGrant, announcement, radioSnapshot, radioMonitor } = require('./radio');
const { pluginRoutes } = require('./plugins');
const scrypt = promisify(crypto.scrypt);

const PORT = Number(process.env.PORT || 3000);
const ORIGIN = process.env.PUBLIC_ORIGIN || 'http://localhost:3000';
const STATE_DIR = process.env.STATE_DIR || path.join(__dirname, 'state');
const MC_DATA_DIR = process.env.MC_DATA_DIR || path.join(__dirname, '..', 'data');
const BACKUP_DIR = process.env.BACKUP_DIR || path.join(__dirname, '..', 'backups');
const JOBS_DIR = process.env.JOBS_DIR || path.join(STATE_DIR, 'jobs');
const CUSTOM_ITEMS_DIR = process.env.CUSTOM_ITEMS_DIR || path.join(STATE_DIR, 'custom-items');
const TOWER_SCHEMATICS_DIR = process.env.TOWER_SCHEMATICS_DIR || path.join(STATE_DIR, 'tower-schematics');
const RCON_HOST = process.env.RCON_HOST || '127.0.0.1';
const RCON_PORT = Number(process.env.RCON_PORT || 25575);
const RCON_PASSWORD_FILE = process.env.RCON_PASSWORD_FILE || '';
const USERS_FILE = path.join(STATE_DIR, 'users.json');
const AUDIT_FILE = path.join(STATE_DIR, 'audit.jsonl');
const PENDING_FILE = path.join(STATE_DIR, 'pending-settings.json');
const PUSH_KEYS_FILE = path.join(STATE_DIR, 'push-vapid.json');
const PUSH_SUBSCRIPTIONS_FILE = path.join(STATE_DIR, 'push-subscriptions.json');
const COOKIE = ORIGIN.startsWith('https://') ? '__Host-dc_session' : 'dc_session';
const ITEM_CATALOG = require('./items.json');
const ITEM_IDS = new Set(ITEM_CATALOG.items);
const MOB_IDS = new Set(ITEM_CATALOG.items.filter((id) => /^minecraft:[a-z0-9_]+_spawn_egg$/.test(id))
  .map((id) => id.slice('minecraft:'.length, -'_spawn_egg'.length)));
const MOB_WORLDS = { world: 'minecraft:overworld', world_the_nether: 'minecraft:the_nether', world_the_end: 'minecraft:the_end' };
// Match commands.summon.success. A refusal in Peaceful also contains "summoned" or "invoqués".
const SUMMONED = /^(?:Summoned new .+|L['’]entité ".+" a été invoquée)[.!]?$/iu;

function summonFailure(reply) {
  if (/peaceful|paisible/i.test(reply)) return 'La difficulté Paisible empêche l’apparition des monstres.';
  if (/not loaded|pas chargée/i.test(reply)) return 'Zone non chargée. Rapproche-toi de ce point en jeu.';
  return 'Minecraft n’a pas confirmé l’apparition de cette créature à cet endroit.';
}

const sessions = new Map();
const failures = new Map();
const eventCooldowns = new Map();
const skinCatalogCache = new Map();
const pushTestCooldowns = new Map();
let pushSetupPromise;

class HttpError extends Error {
  constructor(status, message) { super(message); this.status = status; }
}

const { makeApocalypseCommands, failure: apocalypseFailure } = require('./apocalypse');
const { command: apocalypseCommand } = makeApocalypseCommands(HttpError);

fs.mkdirSync(STATE_DIR, { recursive: true, mode: 0o700 });
fs.mkdirSync(JOBS_DIR, { recursive: true, mode: 0o700 });
fs.mkdirSync(CUSTOM_ITEMS_DIR, { recursive: true, mode: 0o700 });
fs.mkdirSync(TOWER_SCHEMATICS_DIR, { recursive: true, mode: 0o700 });

const GAME_RULES = ['keep_inventory', 'advance_time', 'players_sleeping_percentage', 'mob_griefing', 'spawn_mobs'];
const SETTINGS = {
  motd: { property: 'motd', valid: (v) => typeof v === 'string' && v.length >= 1 && v.length <= 80 && !/[\r\n\0]/.test(v) },
  maxPlayers: { property: 'max-players', valid: (v) => Number.isInteger(v) && v >= 2 && v <= 50 },
  pvp: { property: 'pvp', valid: (v) => typeof v === 'boolean' },
  viewDistance: { property: 'view-distance', valid: (v) => Number.isInteger(v) && v >= 4 && v <= 16 },
  simulationDistance: { property: 'simulation-distance', valid: (v) => Number.isInteger(v) && v >= 4 && v <= 12 },
};

function canonicalUser(value) {
  return Object.keys(readUsers()).find((name) => name.toLowerCase() === String(value || '').toLowerCase());
}

function readUsers() {
  try { return JSON.parse(fs.readFileSync(USERS_FILE, 'utf8')); }
  catch (error) {
    if (error.code === 'ENOENT') return {};
    throw error;
  }
}

function writeUsers(users) {
  const temp = `${USERS_FILE}.${process.pid}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(users, null, 2), { mode: 0o600 });
  fs.renameSync(temp, USERS_FILE);
}

function passwordRecord(password) {
  if (typeof password !== 'string' || password.length < 12 || password.length > 128) {
    throw new HttpError(400, 'Le mot de passe doit contenir entre 12 et 128 caractères.');
  }
  const salt = crypto.randomBytes(16);
  const hash = crypto.scryptSync(password, salt, 64, { N: 32768, r: 8, p: 1, maxmem: 128 * 1024 * 1024 });
  return { salt: salt.toString('hex'), hash: hash.toString('hex') };
}

function checkPassword(password, user) {
  if (!user?.salt || !user?.hash || typeof password !== 'string') return false;
  try {
    const actual = crypto.scryptSync(password, Buffer.from(user.salt, 'hex'), 64,
      { N: 32768, r: 8, p: 1, maxmem: 128 * 1024 * 1024 });
    return crypto.timingSafeEqual(actual, Buffer.from(user.hash, 'hex'));
  } catch { return false; }
}

async function passwordRecordAsync(password) {
  if (typeof password !== 'string' || password.length < 12 || password.length > 128)
    throw new HttpError(400, 'Le mot de passe doit contenir entre 12 et 128 caractères.');
  const salt = crypto.randomBytes(16);
  const hash = await scrypt(password, salt, 64, { N: 32768, r: 8, p: 1, maxmem: 128 * 1024 * 1024 });
  return { salt: salt.toString('hex'), hash: hash.toString('hex') };
}

async function checkPasswordAsync(password, user) {
  if (!user?.salt || !user?.hash || typeof password !== 'string' || password.length > 128) return false;
  try {
    const actual = await scrypt(password, Buffer.from(user.salt, 'hex'), 64, { N: 32768, r: 8, p: 1, maxmem: 128 * 1024 * 1024 });
    return crypto.timingSafeEqual(actual, Buffer.from(user.hash, 'hex'));
  } catch { return false; }
}

function audit(event, username, detail = '') {
  fs.appendFileSync(AUDIT_FILE, `${JSON.stringify({ at: new Date().toISOString(), event, username, detail })}\n`,
    { mode: 0o600 });
}

function customItems() {
  return fs.readdirSync(CUSTOM_ITEMS_DIR).filter((name) => /^dc_[a-z][a-z0-9_]{2,31}\.yml$/.test(name))
    .map((file) => {
      const content = fs.readFileSync(path.join(CUSTOM_ITEMS_DIR, file), 'utf8');
      const name = content.match(/^display-name: (.+)$/m);
      let label = file.slice(0, -4);
      try { if (name) label = JSON.parse(name[1]); } catch {}
      return { id: file.slice(0, -4), name: label };
    }).sort((a, b) => a.name.localeCompare(b.name, 'fr'));
}

if (process.argv[2] === 'invite') {
  const requested = String(process.argv[3] || '');
  if (!/^[A-Za-z0-9_]{3,16}$/.test(requested)) throw new Error('Pseudo Minecraft invalide');
  const username = canonicalUser(requested) || requested;
  const token = crypto.randomBytes(32).toString('hex');
  const users = readUsers();
  users[username] = {
    ...(users[username] || {}),
    inviteHash: crypto.createHash('sha256').update(token).digest('hex'),
    inviteExpires: Date.now() + 48 * 60 * 60 * 1000,
  };
  writeUsers(users);
  audit('invite_created', username);
  process.stdout.write(`${ORIGIN}/activate#token=${token}\n`);
  process.exit(0);
}

if (process.argv[2] === 'set-password') {
  const username = canonicalUser(process.argv[3]);
  if (!username) throw new Error('Compte inconnu');
  const password = fs.readFileSync(0, 'utf8').replace(/\r?\n$/, '');
  const users = readUsers();
  users[username] = { ...passwordRecord(password) };
  writeUsers(users);
  audit('password_set_cli', username);
  process.stdout.write('OK\n');
  process.exit(0);
}

function securityHeaders(res) {
  res.setHeader('X-Robots-Tag', 'noindex, nofollow, noarchive, nosnippet');
  res.setHeader('Content-Security-Policy', "default-src 'none'; script-src 'self'; worker-src 'self'; manifest-src 'self'; style-src 'self'; font-src 'self'; connect-src 'self'; img-src 'self' data:; frame-src 'self'; form-action 'self'; base-uri 'none'; frame-ancestors 'none'");
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=()');
  res.setHeader('Cache-Control', 'no-store');
  if (ORIGIN.startsWith('https://')) res.setHeader('Strict-Transport-Security', 'max-age=31536000');
}

function json(res, status, value) {
  res.statusCode = status;
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.end(JSON.stringify(value));
}

async function body(req, maxBytes = 8192) {
  let value = '';
  for await (const chunk of req) {
    value += chunk;
    if (value.length > maxBytes) throw new HttpError(413, 'Requête trop volumineuse.');
  }
  try { return JSON.parse(value || '{}'); }
  catch { throw new HttpError(400, 'JSON invalide.'); }
}

function requireOrigin(req) {
  if (req.headers.origin !== ORIGIN) throw new HttpError(403, 'Origine refusée.');
}

function clientIp(req) {
  return String(req.headers['x-forwarded-for'] || req.socket.remoteAddress).split(',')[0].trim();
}

function sessionOf(req) {
  const raw = String(req.headers.cookie || '').split(';').map((item) => item.trim());
  const cookie = raw.find((item) => item.startsWith(`${COOKIE}=`));
  const id = cookie?.slice(COOKIE.length + 1);
  const session = sessions.get(id);
  if (!session) return null;
  if (session.expires < Date.now()) { sessions.delete(id); return null; }
  return { id, ...session };
}

function requireSession(req) {
  const session = sessionOf(req);
  if (!session) throw new HttpError(401, 'Connexion requise.');
  return session;
}

function requireCsrf(req, session) {
  requireOrigin(req);
  if (req.headers['x-csrf-token'] !== session.csrf) throw new HttpError(403, 'Jeton de session invalide.');
}

function cookieValue(id, maxAge = 28800) {
  return `${COOKIE}=${id}; Path=/; HttpOnly; SameSite=Strict; Max-Age=${maxAge}${ORIGIN.startsWith('https://') ? '; Secure' : ''}`;
}

function throttle(key, failed = false) {
  const now = Date.now();
  const item = failures.get(key) || { count: 0, until: now + 15 * 60 * 1000 };
  if (item.until < now) { item.count = 0; item.until = now + 15 * 60 * 1000; }
  if (item.count >= 6) throw new HttpError(429, 'Trop de tentatives. Réessaie dans 15 minutes.');
  if (failed) { item.count += 1; failures.set(key, item); }
  return item;
}

function packet(id, type, value) {
  const payload = Buffer.from(value, 'utf8');
  const buffer = Buffer.alloc(14 + payload.length);
  buffer.writeInt32LE(10 + payload.length, 0);
  buffer.writeInt32LE(id, 4);
  buffer.writeInt32LE(type, 8);
  payload.copy(buffer, 12);
  return buffer;
}

function rconBatch(commands, timeoutMs = 12000) {
  const password = fs.readFileSync(RCON_PASSWORD_FILE, 'utf8').trim();
  return new Promise((resolve, reject) => {
    const socket = net.createConnection({ host: RCON_HOST, port: RCON_PORT });
    socket.setNoDelay(true);
    let received = Buffer.alloc(0);
    let authed = false;
    let finished = false;
    let idle;
    let currentIndex = 0;
    const timer = setTimeout(() => finish(new Error('RCON timeout')), timeoutMs);
    const answers = commands.map(() => '');
    const answered = new Set();
    function finish(error) {
      if (finished) return;
      finished = true;
      clearTimeout(timer);
      clearTimeout(idle);
      socket.destroy();
      if (error) reject(error);
      else resolve(answers.map((answer) => answer.replace(/\u00a7[0-9a-fk-orx]/gi, '').trim()));
    }
    socket.on('connect', () => socket.write(packet(101, 3, password)));
    socket.on('error', finish);
    socket.on('close', () => { if (!finished) finish(new Error(`RCON disconnected (${answered.size}/${commands.length})`)); });
    socket.on('data', (chunk) => {
      received = Buffer.concat([received, chunk]);
      if (received.length > 512 * 1024) return finish(new Error('RCON response too large'));
      while (received.length >= 4) {
        const size = received.readInt32LE(0);
        if (size < 10 || size > 512 * 1024) return finish(new Error('Invalid RCON packet'));
        if (received.length < size + 4) break;
        const id = received.readInt32LE(4);
        const type = received.readInt32LE(8);
        const text = received.subarray(12, size + 2).toString('utf8');
        if (process.env.RCON_DEBUG === '1') console.error('RCON packet', id, type, text.slice(0, 100));
        received = received.subarray(size + 4);
        if (id === -1) return finish(new Error('RCON authentication failed'));
        if (!authed && id === 101 && type === 2) {
          authed = true;
          socket.write(packet(102, 2, commands[0]));
        } else if (authed && id >= 102 && id < 102 + commands.length && type === 0) {
          const index = id - 102;
          answers[index] += text;
          answered.add(index);
          if (index === currentIndex && currentIndex + 1 < commands.length) {
            clearTimeout(idle);
            currentIndex += 1;
            idle = setTimeout(() => socket.write(packet(102 + currentIndex, 2, commands[currentIndex])), 100);
          } else if (answered.size === commands.length) {
            clearTimeout(idle);
            idle = setTimeout(() => finish(), 250);
          }
        }
      }
    });
  });
}

async function rcon(command, timeoutMs) { return (await rconBatch([command], timeoutMs))[0]; }

function panelReply(raw) {
  const marker = raw.indexOf('DCPLAYER:');
  if (marker < 0) throw new HttpError(409, 'La fiche détaillée sera disponible après le chargement de DuckCatWelcome.');
  let value;
  try { value = JSON.parse(raw.slice(marker + 'DCPLAYER:'.length).trim()); }
  catch { throw new HttpError(502, 'Réponse du jeu illisible. Réessaie.'); }
  const errors = {
    offline: [409, 'Ce joueur n’est plus connecté.'],
    changed: [409, 'Son inventaire a changé pendant que tu regardais. Actualise avant de modifier.'],
    range: [400, 'Quantité hors limites pour cet objet.'],
    invalid: [400, 'Objet ou emplacement invalide.'],
    syntax: [400, 'Action invalide.'],
    scenario: [409, SCENARIO_REFUSAL],
  };
  if (value.error) {
    const [status, message] = errors[value.error] || [502, 'Le jeu a refusé cette action.'];
    throw new HttpError(status, message);
  }
  return value;
}

const SCENARIO_REFUSAL = 'Ce joueur est dans Ground Zero : action bloquée pour respecter les règles du scénario.';
const APOCALYPSE_DIR = path.join('plugins', 'DuckCatApocalypse');

// Both snapshots use the same upper bounds as Paper. Never reuse positions from a stopped scenario.
function mapLayers(data, fresh, ageMs) {
  const active = fresh && data?.enabled !== false;
  // Only one flight can be active. Paper publishes a public position, never a passenger list.
  const flight = active && Array.isArray(data.extractions) ? data.extractions[0] : null;
  const extractions = [];
  if (flight && ageMs < 4000 && [flight.x, flight.y, flight.z].every(n => Number.isInteger(n) && Math.abs(n) <= 30000000)
      && typeof flight.label === 'string' && flight.label.trim() && flight.label.length <= 64 && flight.radius === 7
      && Number.isSafeInteger(flight.passengers) && flight.passengers > 0
      && Number.isInteger(flight.remainingSeconds) && flight.remainingSeconds <= 120 && flight.remainingSeconds * 1000 > ageMs) {
    const { x, y, z, label, radius, passengers, remainingSeconds } = flight;
    extractions.push({ x, y, z, label, radius, passengers, remainingSeconds });
  }
  const points = (field, limit, valid) => !active || !Array.isArray(data[field]) ? [] :
    data[field].slice(0, limit).filter(p => p && [p.x, p.y, p.z].every(Number.isFinite) &&
      typeof p.id === 'string' && p.id.length > 0 && p.id.length <= 128 && valid(p));
  return {
    extractions,
    infectedPositions: points('infectedPositions', 512, p => typeof p.type === 'string'),
    noiseZones: points('noiseZones', 64, p => (p.kind === 'noise' || p.kind === 'shot') &&
      Number.isFinite(p.radius) && p.radius > 0 && p.radius <= 1024 &&
      Number.isInteger(p.count) && p.count > 0 && Number.isFinite(p.remainingMs) &&
      p.remainingMs > ageMs && p.remainingMs <= 12000)
      .map(p => ({ ...p, remainingMs: p.remainingMs - ageMs })),
    activeSieges: points('activeSieges', 128, p => Number.isInteger(p.attackers) && p.attackers > 0),
    vehiclePositions: points('vehiclePositions', 256, p => typeof p.label === 'string' &&
      typeof p.model === 'string' && typeof p.occupied === 'boolean' && Number.isFinite(p.yaw)),
    supplyDrops: points('supplyDrops', 3, p => typeof p.landed === 'boolean' &&
      Number.isFinite(p.secondsLeft) && p.secondsLeft >= 0),
  };
}

// The small live feed is independent of the catalogue, journal and profile queries in status.json.
function apocalypseMap() {
  const data = readJsonFile(path.join(APOCALYPSE_DIR, 'live-map.json'), null);
  const age = Date.now() - data?.generatedAt;
  const fresh = age >= -1000 && age < 4000 && data.running === true && data.enabled === true &&
    typeof data.world === 'string' && Number.isInteger(data.epoch);
  if (!fresh) return { stale: true, survivorPositions: [], ...mapLayers(null, false, 0) };
  const ageMs = Math.max(0, age);
  return { stale: false, world: data.world, epoch: data.epoch, generatedAt: data.generatedAt,
    ageMs, ...mapLayers(data, true, ageMs),
    survivorPositions: Array.isArray(data.survivorPositions) ? data.survivorPositions.slice(0, 512)
      .filter(p => p && typeof p.name === 'string' && [p.x, p.y, p.z, p.yaw].every(Number.isFinite)) : [] };
}

// DuckCatApocalypse writes status.json every 5 s; older than 30 s means the server or the plugin is stopped.
function apocalypseStatus() {
  const status = readJsonFile(path.join(APOCALYPSE_DIR, 'status.json'), null);
  if (!status || typeof status !== 'object' || Array.isArray(status)) return { installed: false };
  if (Array.isArray(status.events))
    status.events = status.events.map(({ at, kind, text, id, signal }) => ({ at, kind, text, id, signal }));
  const age = Date.now() - Number(status.generatedAt || 0);
  const fresh = age > -60000 && age < 30000 && status.running !== false;
  let mapRenderedAt = null;
  try { mapRenderedAt = fs.statSync(path.join(MC_DATA_DIR, APOCALYPSE_DIR, 'map.png')).mtimeMs; } catch {}
  return { ...status, installed: true, stale: !fresh, ageSeconds: Math.round(age / 1000), mapRenderedAt,
    survivors: fresh && Array.isArray(status.survivors) ? status.survivors : [],
    ...mapLayers(status, fresh, Math.max(0, age)) };
}

// Poll a single profile at Paper's cadence without transferring the map, journal or item catalogue.
function monitorStatus(status, name) {
  if (!/^[A-Za-z0-9_]{3,16}$/.test(name)) throw new HttpError(400, 'Pseudo invalide.');
  const { installed, stale, enabled, world, epoch, ageSeconds, generatedAt, capabilities } = status;
  const view = { installed, stale, enabled, world, epoch, ageSeconds, generatedAt, capabilities,
    settings: { thirst: status.settings?.thirst }, survivors: [], bags: [] };
  if (!installed || stale || !enabled) return view;
  const matches = p => p?.name?.toLowerCase() === name.toLowerCase();
  const player = status.survivors.find(matches);
  if (player) {
    view.survivors.push(player);
    for (const hand of [player.mainHand, player.offHand]) {
      const vanilla = ITEM_CATALOG.meta[hand?.id];
      if (vanilla?.name) hand.name = vanilla.name;
    }
    if (player.team) for (const other of status.survivors) {
      if (other.team === player.team && !matches(other) && other.canAssist === true)
        view.survivors.push({ name: other.name, team: other.team, canAssist: true });
    }
  }
  if (Array.isArray(status.bags) && status.bags.length) {
    const uuid = player?.uuid || readJsonFile('whitelist.json', []).find(matches)?.uuid ||
      readJsonFile('ops.json', []).find(matches)?.uuid;
    view.bags = status.bags.filter(bag => bag?.id && bag.secondsLeft > 0 &&
      (uuid && bag.ownerUuid ? uuid === bag.ownerUuid : bag.owner?.toLowerCase() === name.toLowerCase()));
  }
  return view;
}

function scenarioSurvivor(player) {
  const status = apocalypseStatus();
  return status.installed && status.survivors.some((survivor) => String(survivor?.name || '').toLowerCase() === player.toLowerCase());
}

// A missing bridge or an offline player is left to the command itself.
async function refuseScenarioPlayer(player) {
  if (scenarioSurvivor(player)) throw new HttpError(409, SCENARIO_REFUSAL);
  let scenario = null;
  try { scenario = panelReply(await rcon(`dcpanel status ${player}`)).scenario; } catch {}
  if (scenario) throw new HttpError(409, SCENARIO_REFUSAL);
}

function panelSlot(value) {
  return /^(?:main:(?:[0-9]|[12][0-9]|3[0-5])|ender:(?:[0-9]|1[0-9]|2[0-6])|equipment:(?:head|chest|legs|feet|offhand))$/.test(value);
}

function panelRevision(value) { return /^(?:0|[a-f0-9]{1,8})$/.test(value); }

async function skinSource(url, maxBytes = 512 * 1024) {
  let response;
  try {
    response = await fetch(url, { headers: { 'User-Agent': 'DuckCatMineAdmin/1.0 (skin gallery)' }, signal: AbortSignal.timeout(8000) });
  } catch { throw new HttpError(502, 'La galerie de skins ne répond pas. Réessaie dans un instant.'); }
  if (!response.ok) throw new HttpError(response.status === 404 ? 404 : 502, 'Skin introuvable chez le fournisseur.');
  const chunks = [];
  let total = 0;
  for await (const chunk of response.body) {
    total += chunk.length;
    if (total > maxBytes) throw new HttpError(502, 'Réponse du fournisseur trop volumineuse.');
    chunks.push(chunk);
  }
  return { response, data: Buffer.concat(chunks) };
}

async function skinCatalog(query) {
  const key = query ? `search:${query}` : 'trending';
  const cached = skinCatalogCache.get(key);
  if (cached && cached.until > Date.now()) return cached.value;
  let value;
  if (query) {
    const raw = JSON.parse((await skinSource(`https://api.mineskin.org/v2/skins/?size=24&filter=${encodeURIComponent(query)}`)).data.toString('utf8'));
    if (!raw.success || !Array.isArray(raw.skins)) throw new HttpError(502, 'Réponse de la recherche de skins invalide.');
    value = {
      source: 'https://mineskin.org',
      skins: raw.skins.filter((skin) => /^[a-f0-9]{32}$/.test(skin.uuid || '') && /^[a-f0-9]{64}$/.test(skin.texture || ''))
        .map((skin) => ({ id: skin.uuid, hash: skin.texture, name: String(skin.name || '').slice(0, 50), source: 'mineskin' })),
    };
  } else {
    const raw = JSON.parse((await skinSource('https://craftdex.net/skins/trending.json')).data.toString('utf8'));
    if (!Array.isArray(raw)) throw new HttpError(502, 'Réponse de la galerie invalide.');
    value = {
      source: 'https://craftdex.net',
      skins: raw.filter((skin) => !skin.banned && /^[0-9a-f-]{36}$/i.test(skin.id || '') && /^[0-9a-f]{64}$/i.test(skin.hash || ''))
        .slice(0, 36).map((skin) => ({ id: skin.id, hash: skin.hash, slim: !!skin.slim, source: 'craftdex',
          creator: /^[A-Za-z0-9_]{3,16}$/.test(skin.first_player?.username || '') ? skin.first_player.username : '',
          players: Number(skin.players_count) || 0 })),
    };
  }
  if (skinCatalogCache.size > 40) skinCatalogCache.clear();
  skinCatalogCache.set(key, { until: Date.now() + 5 * 60 * 1000, value });
  return value;
}

function readJsonFile(filename, fallback) {
  try { return JSON.parse(fs.readFileSync(path.join(MC_DATA_DIR, filename), 'utf8')); }
  catch { return fallback; }
}

function gameVersion() {
  const manifest = readJsonFile('.papermc-manifest.json', {});
  const version = manifest?.minecraftVersion;
  return typeof version === 'string' && /^[0-9]+(?:\.[0-9]+){1,2}$/.test(version) ? version : null;
}

// Same bytes and order as the worker. Never expose Paper metadata to the browser.
function valIdentity() {
  const hash = crypto.createHash('sha256');
  try {
    for (const dimension of ['overworld', 'the_nether', 'the_end']) {
      const file = path.resolve(MC_DATA_DIR, 'world/dimensions/minecraft', dimension, 'data/paper/metadata.dat');
      const stat = fs.lstatSync(file);
      if (!stat.isFile() || stat.size < 1 || stat.size > 4096 || fs.realpathSync(file) !== file) return null;
      const bytes = fs.readFileSync(file);
      if (bytes.length !== stat.size) return null;
      hash.update(bytes);
    }
    return hash.digest('hex');
  } catch { return null; }
}

const logReader = new LogReader(path.join(MC_DATA_DIR, 'logs', 'latest.log'));
async function recentLog() { return (await logReader.read()).logs; }
async function recentChat() { return (await logReader.read()).messages; }

function mapStart() {
  if (/^#[a-z0-9_:-]+(?:\.[0-9]+)?[a-z0-9_:.-]*$/i.test(process.env.MAP_START || '')) return process.env.MAP_START;
  try {
    const config = fs.readFileSync(path.join(MC_DATA_DIR, 'plugins/DuckCatWelcome/config.yml'), 'utf8');
    const spawn = config.match(/^spawn:\s*\n((?:[ \t]+.*\n)+)/m)?.[1] || '';
    const value = key => spawn.match(new RegExp(`^\\s+${key}:\\s*([^\\s]+)`, 'm'))?.[1];
    const world = value('world'), xyz = ['x', 'y', 'z'].map(key => Number(value(key)));
    if (/^[a-z0-9_]+$/i.test(world || '') && xyz.every(Number.isFinite)) return `#${world}:${xyz.join(':')}:350:0:0:0:0:flat`;
  } catch {}
  return '#world:0:80:0:350:0:0:0:0:flat';
}

function mapPolicy() {
  try {
    const content = fs.readFileSync(path.join(MC_DATA_DIR, 'plugins/BlueMap/plugin.conf'), 'utf8');
    return content.match(/^player-render-limit:\s*1\s*$/m) ? 'idle' : 'live';
  } catch { return 'live'; }
}

const metadata = new SharedSnapshot(async () => {
  const queries = ['worldborder get', 'banlist players', 'plugins', ...GAME_RULES.map(name => `gamerule ${name}`)];
  const answers = await rconBatch(queries);
  const gamerules = {};
  GAME_RULES.forEach((name, index) => {
    const match = (answers[index + 3] || '').match(/currently set to (true|false|\d+)/i);
    if (match) gamerules[name] = match[1];
  });
  return { worldborder: answers[0], banlist: answers[1], plugins: answers[2], gamerules };
}, 60000);
const statusSnapshot = new SharedSnapshot(async () => {
  let answers = [], meta = metadata.value || {};
  try { answers = await rconBatch(['list', 'tps', 'mspt']); meta = await metadata.get(); } catch {}
  return {
    online: answers.length > 0, players: answers[0] || '', tps: answers[1] || '', mspt: answers[2] || '', ...meta,
    ops: readJsonFile('ops.json', []), whitelist: readJsonFile('whitelist.json', []),
    backups: backups(), backupLimit: 5, backupWarning: backupWarning(), properties: properties(), logs: await recentLog(), metrics: systemMetrics(),
    pending: pendingSettings(), scheduledRestart: scheduledJob('restart'), observedAt: new Date().toISOString(),
    address: process.env.MC_ADDRESS || new URL(ORIGIN).hostname, mapStart: mapStart(), mapPolicy: mapPolicy(),
    gameVersion: gameVersion(), valIdentity: valIdentity(),
  };
});
const eventClients = new Set();
function sendEvent(client, name, data) {
  if (client.res.destroyed || client.res.writableLength > 256 * 1024) { client.res.end(); eventClients.delete(client); return; }
  client.res.write(`event: ${name}\ndata: ${JSON.stringify(data)}\n\n`);
}
function broadcast(name, data) { for (const client of eventClients) sendEvent(client, name, data); }

function readPushSubscriptions() {
  try {
    const entries = JSON.parse(fs.readFileSync(PUSH_SUBSCRIPTIONS_FILE, 'utf8'));
    return Array.isArray(entries) ? entries : [];
  } catch (error) {
    if (error.code === 'ENOENT') return [];
    throw error;
  }
}

function writePushSubscriptions(entries) {
  const temp = `${PUSH_SUBSCRIPTIONS_FILE}.${process.pid}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(entries), { mode: 0o600 });
  fs.renameSync(temp, PUSH_SUBSCRIPTIONS_FILE);
}

async function pushClient() {
  if (!pushSetupPromise) pushSetupPromise = (async () => {
    const webPush = (await import('web-push')).default;
    let keys;
    try { keys = JSON.parse(fs.readFileSync(PUSH_KEYS_FILE, 'utf8')); }
    catch (error) {
      if (error.code !== 'ENOENT') throw error;
      keys = webPush.generateVAPIDKeys();
      try { fs.writeFileSync(PUSH_KEYS_FILE, JSON.stringify(keys), { flag: 'wx', mode: 0o600 }); }
      catch (writeError) {
        if (writeError.code !== 'EEXIST') throw writeError;
        keys = JSON.parse(fs.readFileSync(PUSH_KEYS_FILE, 'utf8'));
      }
    }
    webPush.setVapidDetails(process.env.VAPID_SUBJECT || (ORIGIN.startsWith('https://') ? ORIGIN : 'https://github.com/drslid/DuckCatMine'), keys.publicKey, keys.privateKey);
    return { webPush, publicKey: keys.publicKey };
  })();
  return pushSetupPromise;
}

function validPushSubscription(value) {
  if (!value || typeof value.keys?.p256dh !== 'string' || typeof value.keys?.auth !== 'string' || typeof value.endpoint !== 'string' || value.endpoint.length > 2048
      || !value.keys || typeof value.keys !== 'object') return false;
  let endpoint;
  try { endpoint = new URL(value.endpoint); } catch { return false; }
  return endpoint.protocol === 'https:' && !endpoint.username && !endpoint.password && (!endpoint.port || endpoint.port === '443')
    && (endpoint.hostname === 'fcm.googleapis.com' || endpoint.hostname === 'updates.push.services.mozilla.com'
      || endpoint.hostname.endsWith('.push.apple.com'))
    && /^[A-Za-z0-9_-]{40,200}$/.test(value.keys.p256dh || '')
    && /^[A-Za-z0-9_-]{16,80}$/.test(value.keys.auth || '');
}

async function sendPush(entry, payload) {
  const { webPush } = await pushClient();
  try {
    await webPush.sendNotification({ endpoint: entry.endpoint, keys: entry.keys }, JSON.stringify(payload), { TTL: 300 });
  } catch (error) {
    if (![404, 410].includes(error.statusCode)) throw error;
    writePushSubscriptions(readPushSubscriptions().filter((item) => item.endpoint !== entry.endpoint));
    return false;
  }
  return true;
}

// The marker is created on Paper when a one-time invitation is redeemed. Removing it
// revokes every paired device, even if a player later pairs again with the same UUID.
function grantActive(grant) {
  if (!validGrant(grant)) return false;
  try {
    return fs.readFileSync(path.join(MC_DATA_DIR, APOCALYPSE_DIR, 'radio-grants', grant.player), 'utf8') === grant.generation;
  } catch { return false; }
}

function activeSubscriptions(radio = false) {
  const users = readUsers();
  const entries = readPushSubscriptions().filter(entry => entry.player
    ? radio && grantActive(entry) : Object.hasOwn(users, entry.username) && !!users[entry.username].hash);
  if (radio && entries.some(entry => entry.username && entry.topics?.siege === 'team')) {
    // Offline owners may be missing from the plugin's name cache after a restart.
    const ids = new Map();
    for (const file of ['ops.json', 'whitelist.json']) {
      const profiles = readJsonFile(file, []);
      if (Array.isArray(profiles)) for (const profile of profiles) {
        if (typeof profile?.name === 'string' && profile.uuid) ids.set(profile.name.toLowerCase(), profile.uuid);
      }
    }
    for (const entry of entries) if (entry.username) entry.minecraftUuid = ids.get(entry.username.toLowerCase());
  }
  return entries;
}

function storeSubscription(subscription, identity, topics) {
  const entries = readPushSubscriptions();
  const same = entry => identity.player ? entry.player === identity.player : entry.username === identity.username;
  const prior = entries.find(entry => entry.endpoint === subscription.endpoint);
  if (prior && !same(prior) && (!prior.player || grantActive(prior)))
    throw new HttpError(409, 'Cet appareil est déjà associé à un autre compte. Retire d’abord son abonnement.');
  const next = entries.filter(entry => entry.endpoint !== subscription.endpoint);
  next.push({ ...identity, topics, endpoint: subscription.endpoint,
    keys: { p256dh: subscription.keys.p256dh, auth: subscription.keys.auth }, at: new Date().toISOString() });
  const own = next.filter(same);
  if (own.length > 8) next.splice(next.indexOf(own[0]), 1);
  writePushSubscriptions(next);
}

let radioFile;
function readRadio() {
  const filename = path.join(APOCALYPSE_DIR, 'status.json');
  let info;
  try { info = fs.statSync(path.join(MC_DATA_DIR, filename), { throwIfNoEntry: false }); }
  catch { return radioSnapshot(null, Date.now()); }
  if (!info) radioFile = null;
  else if (radioFile?.inode !== info.ino || radioFile.mtime !== info.mtimeMs) {
    const data = readJsonFile(filename, null);
    radioFile = { inode: info.ino, mtime: info.mtimeMs, data };
  }
  return radioSnapshot(radioFile?.data, Date.now());
}

const pushRadio = radioMonitor({ readEntries: () => activeSubscriptions(true), deliver: sendPush });
let previousRadio;
function refreshRadio() {
  const snapshot = readRadio();
  const version = JSON.stringify(snapshot.view);
  if (version === previousRadio) return;
  previousRadio = version;
  if (eventClients.size) broadcast('radio', snapshot.view);
  void pushRadio(snapshot, Date.now()).catch(() => console.error('Échec du traitement des alertes radio.'));
}

let lastPushChatId = '';
let pushMonitorBusy = false;
async function monitorPushChat() {
  if (pushMonitorBusy) return;
  pushMonitorBusy = true;
  try {
    const messages = await recentChat();
    const latest = messages.at(-1);
    if (!latest || latest.id === lastPushChatId) return;
    if (!lastPushChatId) { lastPushChatId = latest.id; return; }
    const previous = lastPushChatId.match(/^(\d+):(\d+)$/);
    const unseen = messages.filter((entry) => {
      const cursor = entry.id.match(/^(\d+):(\d+)$/);
      return !previous || cursor[1] !== previous[1] || Number(cursor[2]) > Number(previous[2]);
    }).slice(-20);
    lastPushChatId = latest.id;
    const subscriptions = activeSubscriptions().filter(entry => parseTopics(entry.topics)?.chat);
    for (const message of unseen.filter((entry) => entry.author !== 'Serveur')) {
      await Promise.allSettled(subscriptions.filter((entry) => entry.username !== message.author)
        .map((entry) => sendPush(entry, {
          title: 'Chat · DuckCatMine', body: `${message.author} : ${message.message}`.slice(0, 180),
          id: message.id, url: '/#chat',
        })));
    }
  } catch (error) { console.error('Notifications chat :', error); }
  finally { pushMonitorBusy = false; }
}

function backupScope(name) {
  if (typeof name !== 'string') return null;
  if (/^(world|manual|pre-restore)-[0-9-]+\.tar\.gz$/.test(name)) return 'server';
  return /^(?:terrain|pre-restore)-(val|zero)-[0-9-]+\.tar\.gz$/.exec(name)?.[1] || null;
}

function backups() {
  try {
    const seen = new Set();
    return fs.readdirSync(BACKUP_DIR)
      .filter(backupScope)
      .map((name) => {
        try {
          const stat = fs.lstatSync(path.join(BACKUP_DIR, name));
          return stat.isFile() && stat.size > 0 ? { name, scope: backupScope(name), size: stat.size, mtimeMs: stat.mtimeMs } : null;
        } catch (error) { if (error.code === 'ENOENT') return null; throw error; }
      })
      .filter(Boolean)
      .sort((a, b) => b.mtimeMs - a.mtimeMs || b.name.localeCompare(a.name))
      .map(({ name, scope, size, mtimeMs }) => {
        const canDelete = seen.has(scope);
        seen.add(scope);
        return { name, scope, size, at: new Date(mtimeMs).toISOString(), canDelete };
      });
  } catch { return []; }
}

function backupWarning() {
  try {
    const verified = JSON.parse(fs.readFileSync(path.join(JOBS_DIR, 'backup-verification.json'), 'utf8'));
    if (verified.ok || !Array.isArray(verified.identity)) return '';
    const [name, size, mtimeNs] = verified.identity[0] === 2 ? verified.identity.slice(1) : verified.identity;
    const { stat } = backupFile(name);
    return stat.size === size && Math.abs(stat.mtimeMs - mtimeNs / 1e6) < 1 ? verified.error : '';
  } catch { return ''; }
}

function pendingSettings() {
  try { return JSON.parse(fs.readFileSync(PENDING_FILE, 'utf8')); }
  catch (error) { if (error.code === 'ENOENT') return {}; throw error; }
}

function writePending(settings) {
  const temp = `${PENDING_FILE}.${process.pid}.tmp`;
  fs.writeFileSync(temp, JSON.stringify(settings, null, 2), { mode: 0o600 });
  fs.renameSync(temp, PENDING_FILE);
}

function enqueueJob(type, username, extra = {}) {
  // Keep the final check and atomic publication synchronous in the panel process.
  const duplicate = checkResetQueue(type, extra);
  if (duplicate) return duplicate;
  const id = crypto.randomBytes(16).toString('hex');
  const filename = path.join(JOBS_DIR, `${id}.request`);
  const temp = `${filename}.${process.pid}.tmp`;
  fs.writeFileSync(temp, JSON.stringify({ id, type, username, at: new Date().toISOString(), ...extra }), { mode: 0o600 });
  fs.renameSync(temp, filename);
  audit('job_queued', username, `${type}:${id}`);
  return id;
}

function jobStatus(id) {
  if (!/^[a-f0-9]{32}$/.test(id)) throw new HttpError(400, 'Identifiant invalide.');
  for (const suffix of ['done', 'running', 'request']) {
    try {
      const filename = path.join(JOBS_DIR, `${id}.${suffix}`);
      const raw = fs.readFileSync(filename, 'utf8');
      if (suffix === 'done') return { status: 'done', ...JSON.parse(raw) };
      return { status: suffix === 'request' ? 'queued' : 'running' };
    } catch (error) { if (error.code !== 'ENOENT') throw error; }
  }
  throw new HttpError(404, 'Opération introuvable.');
}

function* pendingJobs() {
  for (const name of fs.readdirSync(JOBS_DIR)) {
    if (!/^[a-f0-9]{32}\.(request|running)$/.test(name)) continue;
    const id = name.slice(0, 32);
    // The worker can rename a request while we scan the queue.
    for (const suffix of ['request', 'running']) {
      let job;
      try { job = JSON.parse(fs.readFileSync(path.join(JOBS_DIR, id + '.' + suffix), 'utf8')); }
      catch (error) { if (error.code === 'ENOENT') continue; }
      yield { id, job, status: suffix === 'running' ? 'running' : 'queued' };
      break;
    }
  }
}

function scheduledJob(type) {
  for (const { id, job, status } of pendingJobs()) if (job?.type === type) return { id, status };
  return null;
}

const RESET_CONFIRMATIONS = { 'val-reset': 'EFFACER VAL', 'zero-reset': 'EFFACER ZERO' };
let adminCommands = 0;

async function adminCommand(command, timeoutMs) {
  checkResetQueue('command');
  adminCommands++;
  try { return await rcon(command, timeoutMs); }
  finally { adminCommands--; }
}

function checkResetQueue(type, input) {
  if (Object.hasOwn(RESET_CONFIRMATIONS, type) && adminCommands)
    throw new HttpError(409, 'Attends la fin des commandes en cours avant de réinitialiser.');
  let duplicate = null;
  for (const { id, job } of pendingJobs()) {
    if (!job || job.id !== id || typeof job.type !== 'string')
      throw new HttpError(409, 'Impossible de vérifier les opérations en attente.');
    if (!Object.hasOwn(RESET_CONFIRMATIONS, type) && !Object.hasOwn(RESET_CONFIRMATIONS, job.type)) continue;
    if (type === job.type && (type === 'val-reset' ? job.identity === input.identity
      : job.world === input.world && job.epoch === input.epoch)) duplicate = id;
    else throw new HttpError(409, 'Une autre opération est en attente ou en cours. Attends sa fin avant de continuer.');
  }
  return duplicate;
}

function checkCity(input) {
  // Unlike the public snapshot, a missing survivor list must fail closed.
  const s = readJsonFile(path.join(APOCALYPSE_DIR, 'status.json'), null);
  const { world, epoch } = input;
  const reset = input.type === 'zero-reset';
  const now = Date.now();
  if (!Number.isSafeInteger(s?.generatedAt) || s.generatedAt > now || now - s.generatedAt >= 30000 ||
      s.running !== true || s.database !== true || s.generatedCity !== true || s.problem || s.configProblem ||
      !Array.isArray(s.capabilities) || !s.capabilities.includes('terrain-rebuild') || world !== s.world || epoch !== s.epoch ||
      typeof world !== 'string' || !/^[a-z0-9_-]+$/.test(world) || !Number.isSafeInteger(epoch) || epoch < 1 ||
      ['world', 'world_nether', 'world_the_nether', 'world_the_end', 'overworld', 'the_end', 'the_nether'].includes(world))
    throw new HttpError(409, 'Ville générée introuvable ou modifiée. Actualise le relevé.');
  if (typeof s.enabled !== 'boolean' || !Array.isArray(s.survivors) || s.survivors.length ||
      !Number.isSafeInteger(s.activeBags) || s.activeBags < 0 || s.mapRendering !== false ||
      ['running', 'paused'].includes(s.renovation?.state))
    throw new HttpError(409, 'Attends la sortie de tous les survivants et la fin des travaux de Ground Zero.');
  if (!reset && (s.enabled || s.activeBags !== 0))
    throw new HttpError(409, 'Récupère les sacs et ferme Ground Zero avant de reconstruire le terrain.');
  if (reset && s.classicProfilesHeld !== 0)
    throw new HttpError(409, 'Vérifie les inventaires du Val. Les survivants hors ligne doivent revenir avec /apoc leave avant de se déconnecter.');
}

function systemMetrics() {
  const result = {};
  try {
    const stat = fs.statfsSync(MC_DATA_DIR);
    result.diskTotal = stat.blocks * stat.bsize;
    result.diskFree = stat.bavail * stat.bsize;
  } catch {}
  try { Object.assign(result, JSON.parse(fs.readFileSync(path.join(JOBS_DIR, 'metrics.json'), 'utf8'))); }
  catch {}
  return result;
}

function backupFile(name, scope = backupScope(name)) {
  if (!scope || scope !== backupScope(name)) throw new HttpError(400, 'Sauvegarde incompatible avec le mode choisi.');
  const filename = path.join(BACKUP_DIR, name);
  let stat;
  try { stat = fs.lstatSync(filename); }
  catch (error) { if (error.code === 'ENOENT') throw new HttpError(404, 'Sauvegarde introuvable.'); throw error; }
  if (!stat.isFile() || !stat.size) throw new HttpError(404, 'Sauvegarde introuvable.');
  return { filename, stat };
}

if (process.argv[2] === 'rcon-test') {
  rcon('list').then((result) => { process.stdout.write(`${result}\n`); process.exit(0); })
    .catch((error) => { console.error(error); process.exit(1); });
  return;
}

if (process.argv[2] === 'batch-test') {
  rconBatch(process.argv.slice(3).length ? process.argv.slice(3) : ['list', 'tps', 'mspt', 'worldborder get', 'banlist players', 'plugins', ...GAME_RULES.map((name) => `gamerule ${name}`)]).then((results) => {
    process.stdout.write(`${JSON.stringify(results)}\n`);
    process.exit(0);
  }).catch((error) => { console.error(error); process.exit(1); });
  return;
}

function properties() {
  try {
    const wanted = new Set(['gamemode', 'difficulty', 'max-players', 'online-mode', 'white-list', 'enforce-whitelist', 'pvp', 'view-distance', 'simulation-distance', 'motd']);
    return Object.fromEntries(fs.readFileSync(path.join(MC_DATA_DIR, 'server.properties'), 'utf8')
      .split('\n').map((line) => line.trim()).filter((line) => line && !line.startsWith('#'))
      .map((line) => [line.slice(0, line.indexOf('=')), line.slice(line.indexOf('=') + 1)])
      .filter(([key]) => wanted.has(key)));
  } catch { return {}; }
}

const servePlugins = pluginRoutes({ jobs: JOBS_DIR, requireSession, requireCsrf, body, json, enqueueJob, audit, HttpError });
const serveResourcePack = require('./resource-pack').resourcePackRoute(path.join(__dirname,'public','packs'));

async function serve(req, res) {
  securityHeaders(res);
  const url = new URL(req.url, ORIGIN);
  if (serveResourcePack(req,res,url)) return;
  if (await servePlugins(req, res, url)) return;
  if (req.method === 'POST' && /^\/api\/(?:command|settings|jobs|map\/policy)$/.test(url.pathname)) {
    res.once('finish', () => { if (res.statusCode < 400) {
      if (url.pathname === '/api/command') metadata.invalidate();
      statusSnapshot.invalidate();
    } });
  }
  if (req.method === 'GET' && url.pathname === '/healthz') {
    return json(res, 200, { ok: true });
  }
  if (req.method === 'GET' && ['/', '/activate', '/map-picker.js'].includes(url.pathname)) {
    const file = url.pathname === '/map-picker.js' ? 'map-picker.js' : 'v2/index.html';
    const filename = path.join(__dirname, 'public', file);
    if (!fs.existsSync(filename)) return json(res, 503, {error:'Interface not built. Run npm ci && npm run build in admin/client.'});
    res.setHeader('Content-Type', file.endsWith('.js') ? 'application/javascript; charset=utf-8' : 'text/html; charset=utf-8');
    res.setHeader('Cache-Control', 'no-store');
    return fs.createReadStream(filename).pipe(res);
  }
  if (req.method === 'GET' && /^\/assets\/[a-zA-Z0-9_.-]+\.(?:js|css|woff2)$/.test(url.pathname)) {
    const filename = path.join(__dirname, 'public/v2/assets', path.basename(url.pathname));
    if (!fs.existsSync(filename)) throw new HttpError(404, 'Ressource introuvable.');
    res.setHeader('Content-Type', filename.endsWith('.js') ? 'application/javascript; charset=utf-8' : filename.endsWith('.woff2') ? 'font/woff2' : 'text/css; charset=utf-8');
    res.setHeader('Cache-Control', 'public, max-age=31536000, immutable');
    return fs.createReadStream(filename).pipe(res);
  }
  const publicAssets = {
    '/font-licenses.txt': ['v2/font-licenses.txt', 'text/plain; charset=utf-8'],
    '/val.webp': ['v2/val.webp', 'image/webp'],
    '/zero.webp': ['v2/zero.webp', 'image/webp'],
    '/logo.svg': ['logo.svg', 'image/svg+xml'],
    '/favicon-32.png': ['favicon-32.png', 'image/png'],
    '/apple-touch-icon.png': ['apple-touch-icon.png', 'image/png'],
    '/app-icon-192.png': ['app-icon-192.png', 'image/png'],
    '/app-icon-512.png': ['app-icon-512.png', 'image/png'],
    '/manifest.webmanifest': ['manifest.webmanifest', 'application/manifest+json'],
    '/sw.js': ['sw.js', 'application/javascript; charset=utf-8'],
  };
  if (req.method === 'GET' && publicAssets[url.pathname]) {
    const [file, type] = publicAssets[url.pathname];
    res.setHeader('Content-Type', type);
    if (file === 'sw.js') res.setHeader('Service-Worker-Allowed', '/');
    return fs.createReadStream(path.join(__dirname, 'public', file)).pipe(res);
  }
  if (req.method === 'GET' && /^\/icons\/[a-z0-9_]+\.png$/.test(url.pathname)) {
    const filename = path.join(__dirname, 'public', 'icons', path.basename(url.pathname));
    if (!fs.existsSync(filename)) throw new HttpError(404, 'Image introuvable.');
    res.setHeader('Content-Type', 'image/png');
    res.setHeader('Cache-Control', 'public, max-age=604800');
    return fs.createReadStream(filename).pipe(res);
  }
  if (req.method === 'GET' && (/^\/horror\/(spitter|jumper|crawler|stalker|bloated|breaker|abomination|nemesis|smiler|resonant|walker|pursuer|runner|howler|infected_wolf|infected_black_wolf|infected_livestock)\.svg$/.test(url.pathname) || /^\/weapons\/(pistol|shotgun|smg|rocket_launcher)\.svg$/.test(url.pathname))) {
    const filename=path.join(__dirname,'public',url.pathname.startsWith('/weapons/')?'weapons':'horror',path.basename(url.pathname));
    if (!fs.existsSync(filename)) throw new HttpError(404,'Image introuvable.');
    res.setHeader('Content-Type','image/svg+xml');
    res.setHeader('Cache-Control','public, max-age=604800');
    return fs.createReadStream(filename).pipe(res);
  }
  if (req.method === 'POST' && url.pathname === '/api/invite-info') {
    requireOrigin(req);
    throttle(`invite:${clientIp(req)}`);
    const { token } = await body(req);
    const hash = crypto.createHash('sha256').update(String(token || '')).digest('hex');
    const user = Object.entries(readUsers()).find(([, value]) => value.inviteHash === hash && value.inviteExpires > Date.now());
    if (!user) { throttle(`invite:${clientIp(req)}`, true); throw new HttpError(400, 'Lien invalide ou expiré.'); }
    return json(res, 200, { username: user[0] });
  }
  if (req.method === 'POST' && url.pathname === '/api/activate') {
    requireOrigin(req);
    throttle(`activate:${clientIp(req)}`);
    const { token, password } = await body(req);
    const hash = crypto.createHash('sha256').update(String(token || '')).digest('hex');
    const users = readUsers();
    const username = Object.keys(users).find((key) => users[key].inviteHash === hash && users[key].inviteExpires > Date.now());
    if (!username) { throttle(`activate:${clientIp(req)}`, true); throw new HttpError(400, 'Lien invalide ou expiré.'); }
    users[username] = await passwordRecordAsync(password);
    writeUsers(users);
    audit('account_activated', username);
    return json(res, 200, { ok: true, username });
  }
  if (req.method === 'POST' && url.pathname === '/api/login') {
    requireOrigin(req);
    const input = await body(req);
    const username = canonicalUser(input.username);
    const key = `login:${clientIp(req)}:${username || 'unknown'}`;
    throttle(key);
    if (!username || !(await checkPasswordAsync(input.password, readUsers()[username]))) {
      throttle(key, true);
      audit('login_failed', username || 'unknown');
      throw new HttpError(401, 'Pseudo ou mot de passe incorrect.');
    }
    failures.delete(key);
    const id = crypto.randomBytes(32).toString('hex');
    const csrf = crypto.randomBytes(24).toString('hex');
    sessions.set(id, { username, csrf, expires: Date.now() + 8 * 60 * 60 * 1000 });
    res.setHeader('Set-Cookie', cookieValue(id));
    audit('login', username);
    return json(res, 200, { username, csrf });
  }
  if (req.method === 'GET' && url.pathname === '/api/me') {
    const session = requireSession(req);
    return json(res, 200, { username: session.username, csrf: session.csrf });
  }
  if (req.method === 'POST' && url.pathname === '/api/logout') {
    const session = requireSession(req);
    requireCsrf(req, session);
    sessions.delete(session.id);
    res.setHeader('Set-Cookie', cookieValue('', 0));
    audit('logout', session.username);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'POST' && url.pathname === '/api/password') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const users = readUsers();
    if (!(await checkPasswordAsync(input.currentPassword, users[session.username]))) throw new HttpError(403, 'Mot de passe actuel incorrect.');
    users[session.username] = await passwordRecordAsync(input.newPassword);
    writeUsers(users);
    sessions.delete(session.id);
    res.setHeader('Set-Cookie', cookieValue('', 0));
    audit('password_changed', session.username);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'GET' && url.pathname === '/api/status') {
    requireSession(req);
    return json(res, 200, await statusSnapshot.get());
  }
  if (req.method === 'GET' && url.pathname === '/api/events') {
    const session = requireSession(req);
    if (eventClients.size >= 64 || [...eventClients].filter(c => c.session.id === session.id).length >= 4)
      throw new HttpError(429, 'Trop de connexions ouvertes.');
    res.writeHead(200, { 'Content-Type': 'text/event-stream', 'Cache-Control': 'no-cache, no-transform',
      'Connection': 'keep-alive', 'X-Accel-Buffering': 'no' });
    res.flushHeaders();
    const client = { res, session };
    eventClients.add(client);
    res.on('close', () => eventClients.delete(client));
    sendEvent(client, 'radio', readRadio().view);
    sendEvent(client, 'chat', { messages: await recentChat() });
    sendEvent(client, 'status', await statusSnapshot.get());
    return;
  }
  if (req.method === 'GET' && url.pathname === '/api/chat') {
    requireSession(req);
    return json(res, 200, { messages: await recentChat(), radio: readRadio().view });
  }
  if (req.method === 'POST' && url.pathname === '/api/chat/send') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { message: raw, mode } = await body(req);
    if (mode === 'broadcast') {
      const command = announcement(session.username, raw);
      if (!command) throw new HttpError(400, 'Annonce invalide (180 caractères maximum).');
      const radio = readRadio().view;
      if (!radio.available || radio.stale || !radio.enabled) throw new HttpError(409, 'La fréquence de Ground Zero est indisponible.');
      const reply = await rcon(command);
      const count = /(?:^|\s)DCAPO_BROADCAST:([1-9]\d*)$/.exec(reply)?.[1];
      if (!count || apocalypseFailure(reply)) {
        audit('broadcast_refused', session.username);
        throw new HttpError(409, 'Annonce non transmise. Vérifie la présence de survivants dans Ground Zero.');
      }
      audit('broadcast', session.username, count + ' destinataire(s)');
      return json(res, 200, { ok: true, result: `Annonce transmise à ${count} survivant${count === '1' ? '' : 's'}.` });
    }
    if (mode !== undefined && mode !== 'chat') throw new HttpError(400, 'Canal inconnu.');
    const message = String(raw || '').trim();
    if (!message || message.length > 180 || /[\r\n\0]/.test(message)) throw new HttpError(400, 'Message invalide (180 caractères maximum).');
    const result = await rcon(`say [Web:${session.username}] ${message}`);
    if (/unknown or incomplete command|unknown command|error/i.test(result)) throw new HttpError(409, result.slice(0, 300));
    audit('chat_web', session.username, `${message.length} caractères`);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'GET' && url.pathname === '/api/push/config') {
    const session = requireSession(req);
    const { publicKey } = await pushClient();
    audit('push_config', session.username);
    return json(res, 200, { publicKey });
  }
  if (req.method === 'GET' && url.pathname === '/api/push/player-config') {
    const { publicKey } = await pushClient();
    return json(res, 200, { publicKey });
  }
  if (req.method === 'POST' && url.pathname === '/api/push/preferences') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { endpoint } = await body(req);
    const entry = readPushSubscriptions().find(item => item.username === session.username && item.endpoint === endpoint);
    return json(res, 200, { topics: entry ? parseTopics(entry.topics) : null });
  }
  if (req.method === 'POST' && ['/api/push/subscribe', '/api/push/player-subscribe'].includes(url.pathname)) {
    const player = url.pathname.endsWith('/player-subscribe');
    const session = player ? null : requireSession(req);
    if (player) requireOrigin(req);
    else requireCsrf(req, session);
    const input = await body(req);
    const subscription = input?.subscription;
    const topics = parseTopics(input?.topics, player);
    if (!validPushSubscription(subscription) || !topics) throw new HttpError(400, 'Abonnement aux notifications invalide.');
    await pushClient();
    if (player) {
      const key = 'radio-pair:' + clientIp(req);
      throttle(key, true);
      if (typeof input.code !== 'string' || !/^[a-f0-9]{16}$/.test(input.code)) throw new HttpError(400, 'Code invalide.');
      const digest = crypto.createHash('sha256').update(input.code).digest('hex');
      const grant = parseGrant(await rcon('apocalypse admin radio-pair ' + digest));
      if (!grant || !grantActive(grant)) throw new HttpError(409, 'Code invalide ou expiré. Demande un nouveau code avec /apoc alertes.');
      failures.delete(key);
      storeSubscription(subscription, grant, topics);
      audit('push_player_subscribed', grant.player);
    } else {
      storeSubscription(subscription, { username: session.username }, topics);
      audit('push_subscribed', session.username);
    }
    return json(res, 200, { ok: true });
  }
  if (req.method === 'POST' && url.pathname === '/api/push/unsubscribe') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { endpoint } = await body(req);
    if (typeof endpoint !== 'string' || endpoint.length > 2048) throw new HttpError(400, 'Abonnement invalide.');
    writePushSubscriptions(readPushSubscriptions().filter((entry) => entry.username !== session.username || entry.endpoint !== endpoint));
    audit('push_unsubscribed', session.username);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'POST' && url.pathname === '/api/push/test') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { endpoint } = await body(req);
    const entry = readPushSubscriptions().find((item) => item.username === session.username && item.endpoint === endpoint);
    if (!entry) throw new HttpError(404, 'Active d’abord les notifications sur ce téléphone.');
    if (Date.now() - (pushTestCooldowns.get(session.username) || 0) < 15000) throw new HttpError(429, 'Attends 15 secondes avant un autre test.');
    pushTestCooldowns.set(session.username, Date.now());
    let delivered;
    try {
      delivered = await sendPush(entry, { title: 'DuckCatMine', body: 'Les notifications fonctionnent sur cet appareil.',
        id: `test:${Date.now()}`, url: parseTopics(entry.topics)?.chat ? '/#chat' : '/#radio' });
    } catch (error) {
      console.error('Test notification refusé :', error.statusCode || error.code || 'erreur inconnue');
      throw new HttpError(502, `Le service de notifications a refusé l’envoi (code ${error.statusCode || 'réseau'}).`);
    }
    if (!delivered) throw new HttpError(410, 'L’abonnement a expiré. Désactive puis réactive les notifications sur ce téléphone.');
    audit('push_test', session.username);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'GET' && /^\/api\/players\/[A-Za-z0-9_]{3,16}\/details$/.test(url.pathname)) {
    requireSession(req);
    const player = url.pathname.split('/')[3];
    const status = panelReply(await rcon(`dcpanel status ${player}`));
    const section = url.searchParams.get('section') || 'all';
    if (!['all', 'none', 'main', 'equipment', 'ender'].includes(section)) throw new HttpError(400, 'Section invalide.');
    const queries = [
      ...(['all', 'main'].includes(section) ? [0, 1, 2, 3].map(page => `dcpanel inventory ${player} main ${page}`) : []),
      ...(['all', 'equipment'].includes(section) ? [`dcpanel inventory ${player} equipment 0`] : []),
      ...(['all', 'ender'].includes(section) ? [0, 1, 2].map(page => `dcpanel inventory ${player} ender ${page}`) : []),
    ];
    const pages = queries.length ? (await rconBatch(queries, 20000)).map(panelReply) : [];
    const inventory = { main: [], equipment: [], ender: [] };
    for (const page of pages) {
      if (!inventory[page.section] || !Array.isArray(page.items)) throw new HttpError(502, 'Inventaire illisible.');
      inventory[page.section].push(...page.items);
    }
    return json(res, 200, { status, inventory });
  }
  if (req.method === 'POST' && url.pathname === '/api/players/live-action') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const operation = String(input.operation || '');
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player)) throw new HttpError(400, 'Joueur invalide.');
    let command;
    if (['heal', 'feed'].includes(operation)) command = `dcpanel ${operation} ${player}`;
    else if (operation === 'xp') {
      const levels = Number(input.levels);
      if (!Number.isInteger(levels) || levels < -1000 || levels > 1000) throw new HttpError(400, 'Niveaux invalides.');
      command = `dcpanel xp ${player} ${levels}`;
    } else if (['set', 'clear', 'amount', 'swap'].includes(operation)) {
      const slot = String(input.slot || '');
      const rev = String(input.rev || '');
      if (!panelSlot(slot) || !panelRevision(rev)) throw new HttpError(400, 'Emplacement invalide.');
      command = `dcpanel ${operation} ${player} ${slot} ${rev}`;
      if (operation === 'set') {
        const item = String(input.item || '');
        const count = Number(input.count);
        if (!ITEM_IDS.has(item) || !Number.isInteger(count) || count < 1 || count > 64) throw new HttpError(400, 'Choisis un objet valide et une quantité de 1 à 64.');
        command += ` ${item} ${count}`;
      } else if (operation === 'amount') {
        const count = Number(input.count);
        if (!Number.isInteger(count) || count < 1 || count > 64) throw new HttpError(400, 'Quantité invalide.');
        command += ` ${count}`;
      } else if (operation === 'swap') {
        const target = String(input.targetSlot || '');
        const targetRev = String(input.targetRev || '');
        if (!panelSlot(target) || !panelRevision(targetRev) || target === slot) throw new HttpError(400, 'Destination invalide.');
        command += ` ${target} ${targetRev}`;
      }
    } else throw new HttpError(400, 'Action invalide.');
    const result = panelReply(await rcon(command));
    audit('player_live_action', session.username, `${operation} ${player} ${String(input.slot || '')}`);
    return json(res, 200, result);
  }
  if (req.method === 'GET' && url.pathname === '/api/skins/catalog') {
    requireSession(req);
    const query = String(url.searchParams.get('query') ?? url.searchParams.get('tag') ?? '').toLowerCase().trim();
    if (query && !/^[a-z0-9 -]{2,32}$/.test(query)) throw new HttpError(400, 'Recherche invalide.');
    return json(res, 200, await skinCatalog(query));
  }
  if (req.method === 'GET' && /^\/api\/skins\/texture\/[a-f0-9]{64}$/.test(url.pathname)) {
    requireSession(req);
    const hash = url.pathname.slice('/api/skins/texture/'.length);
    const image = await skinSource(`https://textures.minecraft.net/texture/${hash}`, 64 * 1024);
    if (!image.data.subarray(0, 8).equals(Buffer.from('89504e470d0a1a0a', 'hex'))) throw new HttpError(502, 'Texture de skin invalide.');
    res.setHeader('Content-Type', 'image/png');
    res.setHeader('Cache-Control', 'private, max-age=86400');
    return res.end(image.data);
  }
  if (req.method === 'GET' && /^\/api\/skins\/player-image\/[A-Za-z0-9_]{3,16}$/.test(url.pathname)) {
    requireSession(req);
    const name = url.pathname.slice('/api/skins/player-image/'.length);
    const image = await skinSource(`https://api.mcskin.me/skin/${name}`, 64 * 1024);
    if (!image.data.subarray(0, 8).equals(Buffer.from('89504e470d0a1a0a', 'hex'))) throw new HttpError(502, 'Texture de skin invalide.');
    res.setHeader('Content-Type', 'image/png');
    res.setHeader('Cache-Control', 'private, max-age=300');
    return res.end(image.data);
  }
  if (req.method === 'GET' && url.pathname === '/api/items/catalog') {
    requireSession(req);
    return json(res, 200, ITEM_CATALOG);
  }
  if (req.method === 'GET' && url.pathname === '/api/custom-items') {
    requireSession(req);
    return json(res, 200, { items: customItems(), available: fs.existsSync(path.join(MC_DATA_DIR, 'plugins')) && fs.readdirSync(path.join(MC_DATA_DIR, 'plugins')).some(name => /^mcraft.*\.jar$/i.test(name)) });
  }
  if (req.method === 'GET' && url.pathname === '/api/map-auth') {
    requireSession(req);
    return json(res, 200, { ok: true });
  }
  if (req.method === 'POST' && url.pathname === '/api/map/policy') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { policy } = await body(req);
    if (!['idle', 'live'].includes(policy)) throw new HttpError(400, 'Politique de carte invalide.');
    return json(res, 202, { id: enqueueJob('map-policy', session.username, { policy }) });
  }
  if (req.method === 'GET' && url.pathname.startsWith('/api/backups/')) {
    requireSession(req);
    const name = decodeURIComponent(url.pathname.slice('/api/backups/'.length));
    const { filename, stat } = backupFile(name);
    res.statusCode = 200;
    res.setHeader('Content-Type', 'application/gzip');
    res.setHeader('Content-Length', stat.size);
    res.setHeader('Content-Disposition', `attachment; filename="${name}"`);
    return fs.createReadStream(filename).pipe(res);
  }
  if (req.method === 'GET' && url.pathname.startsWith('/api/jobs/')) {
    requireSession(req);
    return json(res, 200, jobStatus(url.pathname.slice('/api/jobs/'.length)));
  }
  if (req.method === 'POST' && url.pathname === '/api/settings') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(400, 'Réglages invalides.');
    const settings = {};
    for (const [key, value] of Object.entries(input)) {
      if (!SETTINGS[key]?.valid(value)) throw new HttpError(400, `Réglage invalide : ${key}.`);
      settings[key] = value;
    }
    if (!Object.keys(settings).length) throw new HttpError(400, 'Aucun réglage.');
    const merged = { ...pendingSettings(), ...settings };
    writePending(merged);
    audit('settings_staged', session.username, JSON.stringify(settings));
    return json(res, 200, { pending: merged });
  }
  if (req.method === 'POST' && url.pathname === '/api/jobs') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    if (!input || typeof input !== 'object' || Array.isArray(input)) throw new HttpError(400, 'Opération invalide.');
    const { scope = 'server' } = input;
    if (!['server', 'val', 'zero'].includes(scope) ||
        (scope !== 'server' && !['backup', 'restore', 'backup-delete'].includes(input.type))) {
      throw new HttpError(400, 'Mode de sauvegarde invalide.');
    }
    if (input.type === 'backup') {
      return json(res, 202, { id: enqueueJob('backup', session.username, { scope }) });
    }
    const reset = typeof input.type === 'string' && Object.hasOwn(RESET_CONFIRMATIONS, input.type);
    if (!reset && !['apply', 'restore', 'restart', 'backup-delete', 'terrain-rebuild'].includes(input.type))
      throw new HttpError(400, 'Opération inconnue.');
    if (!(await checkPasswordAsync(input.password, readUsers()[session.username]))) throw new HttpError(403, 'Mot de passe incorrect.');
    if (input.type === 'backup-delete') {
      if (input.confirm !== 'SUPPRIMER') throw new HttpError(400, 'Confirmation manquante.');
      const name = input.backup;
      const { stat } = backupFile(name, scope);
      if (!backups().find((backup) => backup.name === name)?.canDelete) throw new HttpError(409, 'La sauvegarde la plus récente est protégée.');
      return json(res, 202, { id: enqueueJob('backup-delete', session.username, {
        scope, backup: name, expected: { size: stat.size, mtimeMs: stat.mtimeMs },
      }) });
    }
    if (input.type === 'restart') return json(res, 202, { id: scheduledJob('restart')?.id || enqueueJob('restart', session.username) });
    if (input.type === 'terrain-rebuild' && input.confirm !== 'RECONSTRUIRE') throw new HttpError(400, 'Confirmation manquante.');
    if (reset) {
      if (input.confirm !== RESET_CONFIRMATIONS[input.type]) throw new HttpError(400, 'Confirmation manquante.');
      const id = checkResetQueue(input.type, input);
      if (id) return json(res, 202, { id });
    }
    const players = await rcon('list');
    if (!/^There are 0 of a max of \d+ players online:?$/.test(players.replace(/\x1b\[[0-9;]*m/g, '').trim()))
      throw new HttpError(409, 'Attends que tous les joueurs soient déconnectés.');
    if (input.type === 'val-reset') {
      const { identity } = input;
      if (typeof identity !== 'string' || !/^[a-f0-9]{64}$/.test(identity) || identity !== valIdentity())
        throw new HttpError(409, 'Le Val d’Aube a changé ou ses trois dimensions sont introuvables. Actualise le relevé.');
      return json(res, 202, { id: enqueueJob(input.type, session.username, { identity }) });
    }
    if (input.type === 'terrain-rebuild' || input.type === 'zero-reset') {
      checkCity(input);
      const { world, epoch } = input;
      if (!reset) {
        const previous = scheduledJob(input.type);
        if (previous) return json(res, 202, { id: previous.id });
      }
      return json(res, 202, { id: enqueueJob(input.type, session.username, { world, epoch }) });
    }
    if (input.type === 'apply') {
      const settings = pendingSettings();
      if (!Object.keys(settings).length) throw new HttpError(400, 'Aucun réglage en attente.');
      return json(res, 202, { id: enqueueJob('apply', session.username, { settings }) });
    }
    if (input.confirm !== 'RESTAURER') throw new HttpError(400, 'Confirmation manquante.');
    // The worker rechecks pending restores under this same guard before unlink.
    const guard = path.join(JOBS_DIR, '.restore-queue');
    try { fs.mkdirSync(guard, { mode: 0o700 }); }
    catch (error) {
      if (error.code === 'EEXIST') throw new HttpError(409, 'Archives en cours de mise à jour. Réessaie dans un instant.');
      throw error;
    }
    try {
      const { stat } = backupFile(input.backup, scope);
      return json(res, 202, { id: enqueueJob('restore', session.username, {
        scope, backup: input.backup, expected: { size: stat.size, mtimeMs: stat.mtimeMs },
      }) });
    } finally { fs.rmdirSync(guard); }
  }
  if (req.method === 'POST' && url.pathname === '/api/command') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const command = String(input.command || '').trim().replace(/^\//, '');
    if (!command || command.length > 240 || /[\r\n\0]/.test(command)) throw new HttpError(400, 'Commande invalide.');
    if (/^(reload|stop|restart|save-off)(\s|$)/i.test(command) || /^paper\s+reload(\s|$)/i.test(command)) {
      throw new HttpError(400, 'Cette commande exige un redémarrage ou risque de bloquer les sauvegardes.');
    }
    const result = await adminCommand(command);
    audit('command', session.username, command);
    return json(res, 200, { result });
  }
  if (req.method === 'POST' && url.pathname === '/api/items/give') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const item = String(input.item || '').trim().toLowerCase();
    const count = Number(input.count);
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !/^(?:minecraft:)?[a-z0-9_]+$/.test(item)
        || !Number.isInteger(count) || count < 1 || count > 64) {
      throw new HttpError(400, 'Pseudo, identifiant d’objet ou quantité invalide (1 à 64).');
    }
    await refuseScenarioPlayer(player);
    const command = `give ${player} ${item.includes(':') ? item : `minecraft:${item}`} ${count}`;
    const result = await rcon(command);
    audit('give_item', session.username, `${player} ${item} ${count}`);
    return json(res, 200, { result });
  }
  if (req.method === 'POST' && url.pathname === '/api/items/action') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const item = String(input.item || '').trim().toLowerCase();
    const id = item.includes(':') ? item : `minecraft:${item}`;
    const count = Number(input.count);
    const mode = input.mode;
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !ITEM_IDS.has(id)
        || !Number.isInteger(count) || count < 1 || count > 64 || !['give', 'drop'].includes(mode)) {
      throw new HttpError(400, 'Choisis un joueur, un objet du catalogue et une quantité de 1 à 64.');
    }
    await refuseScenarioPlayer(player);
    const command = mode === 'give' ? `give ${player} ${id} ${count}`
      : `execute at ${player} run summon item ^ ^1 ^2 {Item:{id:"${id}",count:${count}}}`;
    const result = await rcon(command);
    audit(`item_${mode}`, session.username, `${player} ${id} ${count}`);
    return json(res, 200, { result });
  }
  if (req.method === 'GET' && url.pathname === '/api/towers/catalog') {
    requireSession(req);
    let active = false;
    try { active = (await rcon('dctower')).includes('Usage : dctower'); } catch {}
    const presets = [
      { id: 'medieval', name: 'Bastion médiéval', style: 'Pierre et bois', width: 3, height: 6, length: 3, range: 32, source: 'preset', defensive: true },
      { id: 'fantasy', name: 'Tour arcanique', style: 'Améthyste et purpur', width: 3, height: 6, length: 3, range: 32, source: 'preset', defensive: true },
      { id: 'modern', name: 'Poste moderne', style: 'Fer et cuivre', width: 3, height: 6, length: 3, range: 32, source: 'preset', defensive: true },
    ];
    const personal = fs.readdirSync(TOWER_SCHEMATICS_DIR).filter((name) => /^[a-f0-9]{16}\.json$/.test(name))
      .map((name) => {
        try { return JSON.parse(fs.readFileSync(path.join(TOWER_SCHEMATICS_DIR, name), 'utf8')); }
        catch { return null; }
      }).filter((entry) => entry && /^[a-f0-9]{16}$/.test(entry.id) && fs.existsSync(path.join(TOWER_SCHEMATICS_DIR, `${entry.id}.schem`)))
      .map((entry) => ({ ...entry, defensive: false }));
    return json(res, 200, { active, towers: [...presets, ...personal] });
  }
  if (req.method === 'POST' && url.pathname === '/api/towers/upload') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req, 1450000);
    const filename = String(input.filename || '').trim();
    const encoded = String(input.data || '');
    if (!/^[^\\/\r\n\0]{1,80}\.schem$/i.test(filename) || !/^[A-Za-z0-9+/]+={0,2}$/.test(encoded))
      throw new HttpError(400, 'Choisis un fichier .schem valide.');
    const content = Buffer.from(encoded, 'base64');
    if (!content.length || content.length > 1024 * 1024 || content[0] !== 0x1f || content[1] !== 0x8b)
      throw new HttpError(400, 'Le .schem doit être compressé et faire au maximum 1 Mio.');
    if (!(await rcon('dctower')).includes('Usage : dctower'))
      throw new HttpError(503, 'Les constructions seront disponibles après la sauvegarde et la relance de Minecraft. La relance attend que les joueurs soient déconnectés.');
    const id = crypto.randomBytes(8).toString('hex');
    const file = path.join(TOWER_SCHEMATICS_DIR, `${id}.schem`);
    fs.writeFileSync(file, content, { flag: 'wx', mode: 0o600 });
    try {
      const response = await rcon(`dctower inspect ${id}`, 30000);
      const marker = response.indexOf('DCTOWER:');
      if (marker < 0 || response.slice(marker).includes('DCTOWER:Erreur')) throw new HttpError(409, response || 'Le plugin de construction sera actif après la relance du jeu.');
      const preview = JSON.parse(response.slice(marker + 8).trim());
      if (!Number.isInteger(preview.width) || !Number.isInteger(preview.height) || !Number.isInteger(preview.length)
          || !/^[.SWGLMB/]{271}$/.test(preview.preview || '')) throw new HttpError(502, 'Aperçu du .schem invalide.');
      const tower = { id, name: filename.slice(0, -6), style: 'Votre .schem', source: 'personal', defensive: false, ...preview };
      fs.writeFileSync(path.join(TOWER_SCHEMATICS_DIR, `${id}.json`), JSON.stringify(tower), { flag: 'wx', mode: 0o600 });
      audit('tower_uploaded', session.username, `${id} ${filename}`);
      return json(res, 201, { tower });
    } catch (error) { fs.unlinkSync(file); throw error; }
  }
  if (req.method === 'POST' && url.pathname === '/api/towers/place') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const id = String(input.id || '');
    const world = String(input.world || '');
    const x = Number(input.x), z = Number(input.z);
    const preset = ['medieval', 'fantasy', 'modern'].includes(id);
    const personal = /^[a-f0-9]{16}$/.test(id) && fs.existsSync(path.join(TOWER_SCHEMATICS_DIR, `${id}.json`));
    if ((!preset && !personal) || !MOB_WORLDS[world] || !Number.isInteger(x) || !Number.isInteger(z)
        || Math.abs(x) > 29999900 || Math.abs(z) > 29999900) throw new HttpError(400, 'Choisis une construction et un point valide sur la carte.');
    if (!(await rcon('dctower')).includes('Usage : dctower'))
      throw new HttpError(503, 'Les constructions seront disponibles après la sauvegarde et la relance de Minecraft. La relance attend que les joueurs soient déconnectés.');
    const result = await rcon(`dctower place ${id} ${world} ${x} ${z}`, 45000);
    if (!/DCTOWER:(?:Tour|Construction) posée/.test(result)) throw new HttpError(409, result || 'La pose de la construction a échoué.');
    audit('tower_placed', session.username, `${id} ${world} ${x} ${z}`);
    return json(res, 200, { result: result.slice(result.indexOf('DCTOWER:') + 8) });
  }
  if (req.method === 'POST' && url.pathname === '/api/towers/check') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const id = String(input.id || '');
    const world = String(input.world || '');
    const x = Number(input.x), z = Number(input.z);
    const preset = ['medieval', 'fantasy', 'modern'].includes(id);
    const personal = /^[a-f0-9]{16}$/.test(id) && fs.existsSync(path.join(TOWER_SCHEMATICS_DIR, `${id}.json`));
    if ((!preset && !personal) || !MOB_WORLDS[world] || !Number.isInteger(x) || !Number.isInteger(z)
        || Math.abs(x) > 29999900 || Math.abs(z) > 29999900) throw new HttpError(400, 'Choisis une construction et un point valide sur la carte.');
    const result = await rcon(`dctower check ${id} ${world} ${x} ${z}`, 45000);
    if (!result.includes('DCTOWER:Emplacement prêt')) throw new HttpError(409, result || 'Emplacement indisponible.');
    return json(res, 200, { result: result.slice(result.indexOf('DCTOWER:') + 8) });
  }
  if (req.method === 'POST' && url.pathname === '/api/mobs/spawn') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const { mob, world, x, z, count } = await body(req) ?? {};
    if (!MOB_IDS.has(mob) || typeof world !== 'string' || !Object.hasOwn(MOB_WORLDS, world) || !Number.isInteger(x) || !Number.isInteger(z)
        || Math.abs(x) > 29999900 || Math.abs(z) > 29999900 || !Number.isInteger(count) || count < 1 || count > 8) {
      throw new HttpError(400, 'Choisis une créature, un emplacement sur la carte et une quantité de 1 à 8.');
    }
    const offsets = [[0, 0], [2, 0], [-2, 0], [0, 2], [0, -2], [2, 2], [-2, 2], [2, -2]];
    const commands = offsets.slice(0, count).map(([dx, dz]) =>
      `execute in ${MOB_WORLDS[world]} positioned ${x + dx + 0.5} 0 ${z + dz + 0.5} positioned over motion_blocking_no_leaves run summon minecraft:${mob} ~ ~1 ~`);
    const results = await rconBatch(commands, 20000);
    const refused = results.filter(reply => !SUMMONED.test(reply.replace(/\x1b\[[0-9;]*m/g, '').trim()));
    const spawned = count - refused.length;
    audit('mob_spawn', session.username, `${mob} ${count} ${world} ${x} ${z} successful=${spawned}`);
    if (spawned === 0) throw new HttpError(409, summonFailure(refused[0]));
    const result = refused.length ? `Apparitions confirmées (${spawned} sur ${count}). ${summonFailure(refused[0])}`
      : spawned === 1 ? 'Une créature est apparue.' : `${spawned} créatures sont apparues.`;
    return json(res, 200, { spawned, requested: count, result });
  }
  if (req.method === 'POST' && url.pathname === '/api/custom-items') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const slug = String(input.slug || '').trim().toLowerCase();
    const name = String(input.name || '').trim();
    const lore = String(input.lore || '').trim();
    const item = String(input.item || '').trim().toLowerCase();
    if (!/^[a-z][a-z0-9_]{2,31}$/.test(slug) || name.length < 3 || name.length > 40 || lore.length > 100
        || /[<>\r\n\0]/.test(name + lore) || !ITEM_IDS.has(item)) {
      throw new HttpError(400, 'Identifiant, nom, description ou objet de base invalide.');
    }
    const id = `dc_${slug}`;
    const filename = path.join(CUSTOM_ITEMS_DIR, `${id}.yml`);
    const yaml = `id: ${id}\nmaterial: ${item.slice('minecraft:'.length).toUpperCase()}\ndisplay-name: ${JSON.stringify(name)}\nlore:\n  - ${JSON.stringify(lore || 'Objet DuckCatMine')}\nversion: 1\ntags: [duckcatmine]\n`;
    try { fs.writeFileSync(filename, yaml, { flag: 'wx', mode: 0o600 }); }
    catch (error) {
      if (error.code === 'EEXIST') throw new HttpError(409, 'Cet identifiant existe déjà.');
      throw error;
    }
    try {
      const result = await rcon('mcraft reload');
      if (/unknown command|not found|error|failed/i.test(result)) throw new HttpError(409, result);
      audit('custom_item_created', session.username, `${id} ${item}`);
      return json(res, 201, { id, result: result || 'Objet créé et catalogue rechargé.' });
    } catch (error) { fs.unlinkSync(filename); throw error; }
  }
  if (req.method === 'POST' && url.pathname === '/api/custom-items/give') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const id = String(input.id || '').trim();
    const player = String(input.player || '').trim();
    const count = Number(input.count);
    if (!customItems().some((item) => item.id === id) || !/^[A-Za-z0-9_]{3,16}$/.test(player)
        || !Number.isInteger(count) || count < 1 || count > 64) throw new HttpError(400, 'Objet, joueur ou quantité invalide.');
    await refuseScenarioPlayer(player);
    const result = await rcon(`mcraft give ${id} ${count} ${player}`);
    if (/unknown command|not found|not online|error|failed/i.test(result)) throw new HttpError(409, result);
    audit('custom_item_given', session.username, `${id} ${count} ${player}`);
    return json(res, 200, { result: result || 'Objet personnalisé donné.' });
  }
  if (req.method === 'POST' && url.pathname === '/api/trains/chest') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const model = String(input.model || '').trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !['loco', 'loco_anim', 'carr', 'carg', 'carb'].includes(model)) {
      throw new HttpError(400, 'Joueur ou modèle de train invalide.');
    }
    await refuseScenarioPlayer(player);
    const result = await rcon(`train chest give ${player} --finite --locked --train ${model}`);
    if (/unknown command|failed to find|not found|no player/i.test(result)) throw new HttpError(409, result);
    audit('train_chest', session.username, `${player} ${model}`);
    return json(res, 200, { result: result || 'Coffre de train donné.' });
  }
  if (req.method === 'POST' && url.pathname === '/api/skins/apply') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const skin = String(input.skin || '').trim();
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !/^[A-Za-z0-9_]{3,16}$/.test(skin)) {
      throw new HttpError(400, 'Joueur ou pseudo du skin invalide.');
    }
    const result = await rcon(`skin set ${skin} ${player}`);
    if (/unknown command|failed to find|not found|no player|invalid skin/i.test(result)) throw new HttpError(409, result);
    audit('skin_apply', session.username, `${player} ${skin}`);
    return json(res, 200, { result: result || 'Changement de skin demandé. Patiente quelques secondes.' });
  }
  if (req.method === 'POST' && url.pathname === '/api/skins/apply-gallery') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const player = String(input.player || '').trim();
    const id = String(input.id || '').trim();
    const source = String(input.source || 'craftdex');
    if (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !['craftdex', 'mineskin'].includes(source) ||
      !(source === 'craftdex' ? /^[a-f0-9-]{36}$/.test(id) : /^[a-f0-9]{32}$/.test(id))) throw new HttpError(400, 'Joueur ou skin invalide.');
    const plugins = await rcon('plugins');
    if (!plugins.includes('SkinsRestorer')) throw new HttpError(409, 'SkinsRestorer sera disponible après la relance programmée du jeu.');
    const detail = JSON.parse((await skinSource(source === 'craftdex'
      ? `https://craftdex.net/skins/${id}.json`
      : `https://api.mineskin.org/v2/skins/${id}`, 256 * 1024)).data.toString('utf8'));
    const hash = source === 'craftdex' ? detail.hash : detail.skin?.texture?.hash?.skin;
    const variant = source === 'craftdex' ? (detail.slim ? 'slim' : 'classic') : (detail.skin?.variant === 'slim' ? 'slim' : 'classic');
    if ((source === 'craftdex' && (detail.banned || detail.id !== id)) ||
      (source === 'mineskin' && (!detail.success || detail.skin?.uuid !== id || detail.skin?.visibility !== 'public')) ||
      !/^[a-f0-9]{64}$/.test(hash || '') || !['slim', 'classic'].includes(variant)) throw new HttpError(409, 'Ce skin n’est plus disponible.');
    const name = `dc_${id.replaceAll('-', '').slice(0, 12)}`;
    const created = await rcon(`sr createcustom ${name} "https://textures.minecraft.net/texture/${hash}" ${variant}`, 45000);
    if (/unknown command|error|failed|invalid|cannot|could not/i.test(created)) throw new HttpError(409, created.slice(0, 300));
    const result = await rcon(`skin set ${name} ${player}`);
    if (/unknown command|error|failed|not found|invalid|no player/i.test(result)) throw new HttpError(409, result.slice(0, 300) || 'Le skin a été créé, mais son application a échoué.');
    audit('skin_gallery_apply', session.username, `${player} ${source}:${id}`);
    return json(res, 200, { result: result || `Skin appliqué à ${player}.` });
  }
  if (req.method === 'GET' && url.pathname === '/api/apocalypse') {
    requireSession(req);
    const status = apocalypseStatus();
    const monitor = url.searchParams.get('monitor');
    return json(res, 200, monitor === null ? status : monitorStatus(status, monitor));
  }
  if (req.method === 'GET' && url.pathname === '/api/apocalypse/live') {
    requireSession(req);
    return json(res, 200, apocalypseMap());
  }
  if (req.method === 'GET' && url.pathname === '/api/apocalypse/map.png') {
    requireSession(req);
    const filename = path.join(MC_DATA_DIR, APOCALYPSE_DIR, 'map.png');
    let stat;
    try { stat = fs.statSync(filename); } catch { throw new HttpError(404, 'Aucune carte : lance un rendu.'); }
    if (!stat.isFile() || stat.size > 64 * 1024 * 1024) throw new HttpError(404, 'Carte indisponible.');
    res.setHeader('Content-Type', 'image/png');
    res.setHeader('Cache-Control', 'private, no-cache');
    return fs.createReadStream(filename).pipe(res);
  }
  if (req.method === 'POST' && url.pathname === '/api/apocalypse/action') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const { command, detail } = apocalypseCommand(input, apocalypseStatus(), session.username);
    const result = await adminCommand(command, 60000);
    const refused = apocalypseFailure(result);
    if (refused) {
      // Some RCON errors echo the entire command, including a private transmission.
      audit(`apocalypse_${input.action}_refused`, session.username, input.action === 'radio' ? detail : `${detail} ${refused}`.slice(0, 500));
      throw new HttpError(409, input.action === 'radio' ? 'Message radio non transmis. Vérifie la présence du survivant.' : refused.slice(0, 1000));
    }
    audit(`apocalypse_${input.action}`, session.username, detail);
    return json(res, 200, {
      acknowledgedAt: Date.now(),
      pending: result.match(/DCAPO_PENDING:([a-f0-9-]{36})/)?.[1],
      result: result.replace(/☣\s*/g, '').trim().slice(0, 8000),
    });
  }
  if (req.method === 'POST' && url.pathname === '/api/events') {
    const session = requireSession(req);
    requireCsrf(req, session);
    const input = await body(req);
    const kind = String(input.kind || '');
    if (!['loot', 'horde', 'stop', 'speed'].includes(kind)) throw new HttpError(400, 'Événement inconnu.');
    const list = await rcon('list');
    const names = (list.match(/players online:\s*(.*)$/i)?.[1] || '').split(',').map((name) => name.trim()).filter(Boolean);
    if (kind !== 'stop' && !names.length) throw new HttpError(409, 'Aucun joueur connecté.');
    const player = String(input.player || '').trim();
    if (['loot', 'horde'].includes(kind) && (!/^[A-Za-z0-9_]{3,16}$/.test(player) || !names.includes(player))) {
      throw new HttpError(400, 'Choisis un joueur connecté.');
    }
    if (['loot', 'horde'].includes(kind)) await refuseScenarioPlayer(player);
    if (kind !== 'stop' && Date.now() < (eventCooldowns.get(kind) || 0)) {
      throw new HttpError(429, 'Attends quelques secondes avant de relancer cet événement.');
    }
    let commands;
    if (kind === 'loot') {
      const item = String(input.item || '').trim().toLowerCase();
      const count = Number(input.count);
      if (!ITEM_IDS.has(item) || !Number.isInteger(count) || count < 1 || count > 8) {
        throw new HttpError(400, 'Choisis un objet du catalogue et une quantité de 1 à 8.');
      }
      const offsets = [[-2, 2], [0, 3], [2, 2], [-1, 4], [1, 4], [-3, 3], [3, 3], [0, 5]];
      commands = offsets.slice(0, count).map(([x, z]) =>
        `execute at ${player} run summon item ^${x} ^3 ^${z} {Item:{id:"${item}",count:1}}`);
    } else if (kind === 'horde') {
      commands = [[-4, 4], [4, 4], [-4, -4], [4, -4]].map(([x, z]) =>
        `execute at ${player} run summon minecraft:zombie ^${x} ^ ^${z} {Tags:["duckcatmine_event"]}`);
    } else if (kind === 'speed') {
      commands = ['effect give @a minecraft:speed 60 1 true', 'say Défi vitesse : 60 secondes !'];
    } else {
      commands = ['kill @e[tag=duckcatmine_event]'];
    }
    if (kind !== 'stop') eventCooldowns.set(kind, Date.now() + (kind === 'horde' ? 60_000 : 20_000));
    try {
      const results = await rconBatch(commands);
      if (results.some((value) => /unknown command|incorrect argument|expected whitespace/i.test(value))) {
        throw new HttpError(409, results.join(' ').slice(0, 300));
      }
      audit(`event_${kind}`, session.username, kind === 'loot' ? `${player} ${input.item} ${input.count}` : player);
      return json(res, 200, { result: ({ loot: 'Pluie d’objets lancée.', horde: 'Quatre zombies invoqués. Le bouton Arrêter les retire.', speed: 'Défi vitesse lancé pour 60 secondes.', stop: 'Monstres de l’événement retirés.' })[kind] });
    } catch (error) {
      if (kind !== 'stop') eventCooldowns.delete(kind);
      throw error;
    }
  }
  throw new HttpError(404, 'Introuvable.');
}

http.createServer((req, res) => {
  serve(req, res).catch((error) => {
    if (res.headersSent) return res.destroy();
    securityHeaders(res);
    const status = error instanceof HttpError ? error.status : 500;
    if (status === 500) console.error(error);
    json(res, status, { error: status === 500 ? 'Erreur interne.' : error.message });
  });
}).listen(PORT, '0.0.0.0', () => console.log(`DuckCatMine admin listening on ${PORT}`));

let lastChatEventId = '';
let eventTickBusy = false;
setInterval(async () => {
  if (eventTickBusy) return;
  eventTickBusy = true;
  try {
    for (const client of eventClients) {
      if (!sessions.has(client.session.id) || client.session.expires <= Date.now()) { client.res.end(); eventClients.delete(client); }
    }
    refreshRadio();
    const messages = await recentChat();
    const id = messages.at(-1)?.id || '';
    if (id !== lastChatEventId) { lastChatEventId = id; broadcast('chat', { messages }); }
    void monitorPushChat();
  } catch (error) { console.error('Event stream:', error.message); }
  finally { eventTickBusy = false; }
}, 1000).unref();
setInterval(async () => {
  if (!eventClients.size) return;
  try { broadcast('status', await statusSnapshot.get()); } catch {}
}, 5000).unref();
setInterval(() => {
  for (const client of eventClients) client.res.write(': keepalive\n\n');
}, 15000).unref();
