'use strict';

// Keep command construction separate from HTTP and RCON. Every token is validated here.
const SETTINGS = {
  atmosphere: ['boolean'], 'rain-seconds': ['integer', 30, 600], 'eclipse-seconds': ['integer', 30, 600],
  'cold-front': ['boolean'], 'cold-interval': ['integer', 5, 240], 'cold-duration': ['integer', 1, 10],
  economy: ['boolean'], outages: ['boolean'], 'outage-interval': ['integer', 5, 1440],
  'outage-minutes': ['integer', 1, 240], 'generator-litres': ['integer', 1, 50],
  'fuel-price': ['integer', 0, 100], 'ration-price': ['integer', 0, 1000],
  'water-price': ['integer', 0, 1000], 'rescue-bounty': ['integer', 0, 10000],
  'infection-seconds': ['integer', 10, 600], 'bite-multiplier': ['decimal', 0, 3],
  'medical-boost': ['decimal', .25, 10], 'bag-seconds': ['integer', 30, 3600],
  'protection-seconds': ['integer', 0, 120], spawning: ['boolean'],
  density: ['decimal', .25, 5], 'per-tick': ['integer', 1, 5],
  'global-cap': ['integer', 0, 400], 'night-bonus': ['integer', 0, 16],
  'threat-per-hour': ['decimal', 0, 100], fauna: ['boolean'],
  'search-seconds': ['decimal', 2, 120], 'pack-radius': ['decimal', 0, 128],
  'walk-noise': ['decimal', 0, 64],
  'sprint-noise': ['decimal', 0, 64], 'break-noise': ['decimal', 0, 64], 'place-noise': ['decimal', 0, 64],
  'fauna-share': ['decimal', 0, .6], 'fauna-chance': ['decimal', 0, 1],
  vehicles: ['boolean'], 'city-chance': ['decimal', 0, 1],
  'leave-seconds': ['integer', 0, 120], intro: ['boolean'], 'team-size': ['integer', 2, 16],
  'indoor-chance': ['decimal', 0, 1],
  thirst: ['boolean'], 'thirst-minutes': ['decimal', 5, 600], 'tool-chance': ['decimal', 0, 1],
  'supply-drops': ['boolean'], 'drop-min-minutes': ['decimal', 1, 240], 'drop-max-minutes': ['decimal', 1, 240],
  'drop-lifetime': ['decimal', 1, 120], boss: ['boolean'], 'boss-every-waves': ['integer', 1, 200],
  survivors: ['boolean'], 'survivor-minutes': ['decimal', 1, 600], horses: ['boolean'],
};
const MOB_KINDS=['walker','pursuer','runner','howler','breaker','abomination','spitter','jumper','crawler','stalker','bloated','infected_wolf','infected_black_wolf','infected_livestock','nemesis','smiler','resonant'];
for(const id of MOB_KINDS){
  for(const [field,min,max] of [['health',1,1024],['damage',0,100],['speed',.05,.6],['armor',0,20],['scale',.4,2],['siege-power',0,500],['bite-chance',0,1]]) {
    if (id === 'resonant' && (field === 'speed' || field === 'siege-power')) continue;
    SETTINGS[`mob-${id}-${field}`]=['decimal',min,max];
  }
  if (id === 'resonant') continue;
  SETTINGS[`mob-${id}-max-alive`]=['integer',0,50];
  if(!id.startsWith('infected_'))SETTINGS[`mob-${id}-spawn-weight`]=['decimal',0,5];
}
for(const [id,field,min,max] of [
  ['spitter','acid-damage',0,20],['spitter','acid-range',4,32],['spitter','acid-cooldown-seconds',1,60],
  ['jumper','jump-range',4,24],['jumper','jump-cooldown-seconds',1,60],
  ...['runner','stalker'].flatMap(id=>[[id,'sprint-speed',.1,.6],[id,'sprint-seconds',.5,10],[id,'cooldown-seconds',1,60]]),
  ['bloated','gas-radius',.5,4],['bloated','gas-damage',0,10],['bloated','gas-seconds',1,8],
  ['abomination','slam-damage',0,50],['abomination','slam-radius',1,8],['abomination','slam-cooldown-seconds',2,60]
])SETTINGS[`mob-${id}-${field}`]=['decimal',min,max];

function makeApocalypseCommands(HttpError) {
  const fail = (message, status = 400) => { throw new HttpError(status, message); };
  const number = (value, min, max, integer = false) => {
    if (typeof value !== 'number' || !Number.isFinite(value) || value < min || value > max || (integer && !Number.isInteger(value)))
      fail(`Valeur ${integer ? 'entière ' : ''}entre ${min} et ${max} attendue.`);
    return value;
  };
  const confirmation = (input, expected) => {
    if (input.confirmation !== expected) fail(`Confirmation requise : ${expected}.`);
  };
  const participant = (name, status) => {
    if (typeof name !== 'string' || !/^[A-Za-z0-9_]{3,16}$/.test(name)) fail('Pseudo invalide.');
    const survivor = status.survivors?.find(p => p.name === name);
    if (!survivor) fail('Ce survivant n’est plus présent dans Ground Zero.', 409);
    return survivor;
  };
  const target = (name, status, outside = false) => {
    const survivor = participant(name, status);
    if (outside && survivor.inRefuge) fail('Ce survivant est à l’abri dans le refuge.', 409);
    return survivor.name;
  };
  const available = (name, status) => {
    const survivor = participant(name, status);
    if (survivor.canAssist !== true) fail(`${name} ne peut pas recevoir d’assistance pour le moment.`, 409);
    return survivor;
  };
  function command(input, status, username) {
    if (!input || typeof input !== 'object' || Array.isArray(input)) fail('Action invalide.');
    const action = input.action, value = input.value;
    // Validate the action before the availability check, so unknown tokens never reach RCON.
    const simple = ['status', 'settings', 'enable', 'disable', 'selftest', 'reload'];
    const assistance = ['cure', 'rally', 'radio'];
    const known = [...simple, ...assistance, 'cold', 'atmosphere', 'outage', 'pvp', 'destruction', 'threat', 'horde', 'spawn', 'map', 'set', 'preset', 'give', 'evacuate', 'upgrade', 'lives-reset', 'world-create', 'world-bind', 'world-recreate', 'teleport', 'teleport-point', 'renovate', 'departure-start', 'departure-cancel', 'nemesis', 'drop', 'survivor'];
    if (!known.includes(action)) fail('Action inconnue.');
    if (!status?.installed || status.stale) fail('Ground Zero ne répond pas. Attends la fin du démarrage.', 409);
    const result = (suffix, detail = '') => ({ command: `apocalypse admin ${suffix}`, detail });
    if (assistance.includes(action)) {
      if (!status.running || !status.enabled || !status.capabilities?.includes('biometrics'))
        fail('Assistance indisponible dans Ground Zero.', 409);
      const player = available(input.player, status);
      if (action === 'cure') {
        if (!Number.isInteger(player.infectionSeconds) || player.infectionSeconds <= 0)
          fail('Aucune infection à soigner.', 409);
        return result(`cure ${player.name}`, player.name);
      }
      if (action === 'rally') {
        const beside = available(input.beside, status);
        if (beside === player) fail('Choisis un autre survivant.');
        if (!player.team || player.team !== beside.team) fail('Ces joueurs ne sont pas coéquipiers.', 409);
        return result(`rally ${player.name} ${beside.name}`, `${player.name} -> ${beside.name}`);
      }
      const message = input.message;
      if (typeof message !== 'string' || message.length > 160 || !message.trim() ||
          /[§\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]/u.test(message))
        fail('Écris un message de 1 à 160 caractères sur une ligne, sans code de mise en forme.');
      // One opaque argument for RCON. The web and in-game audit records contain only the recipient.
      return result(`radio ${player.name} ${Buffer.from(message.trim()).toString('base64url')}`, player.name);
    }
    if (action === 'atmosphere') {
      if (!['eclipse', 'rain', 'migration', 'stop'].includes(value)) fail('Événement inconnu.');
      const sky = status.atmosphere;
      if (!status.capabilities?.includes('atmosphere') || !sky) fail('Événements indisponibles.', 409);
      if (value === 'stop') {
        if (!['warning', 'active'].includes(sky.phase)) fail('Aucun événement en cours.', 409);
      } else {
        if (!status.enabled || sky.phase !== 'idle' || (status.cold && status.cold.phase !== 'idle'))
          fail('Ground Zero doit être ouvert et sans alerte en cours.', 409);
        if (value === 'migration' && !sky.canMarch) fail('Aucune traversée disponible.', 409);
      }
      return result(`meteo ${value}`, value);
    }
    if (action === 'cold') {
      if (!['start', 'stop'].includes(value)) fail('Commande météo inconnue.');
      if (!status.capabilities?.includes('cold-front') || !status.cold) fail('Vague de froid indisponible.', 409);
      if (value === 'start' && (!status.enabled || status.cold.phase !== 'idle' ||
          (status.atmosphere && status.atmosphere.phase !== 'idle')))
        fail('Ground Zero doit être ouvert et sans alerte en cours.', 409);
      if (value === 'stop' && !['warning', 'active'].includes(status.cold.phase)) fail('Aucune vague de froid en cours.', 409);
      return result(`froid ${value}`, value);
    }
    if (action.startsWith('departure-')) {
      if (!status.capabilities?.includes('departure')) fail('Mets le plugin Ground Zero à jour pour gérer les départs groupés.', 409);
      if (action === 'departure-start' && (!status.departure?.members?.length || status.departure.phase !== 'waiting'))
        fail('Aucun groupe en attente de départ.', 409);
      return result(`departure ${action === 'departure-start' ? 'start' : 'cancel'}`, 'départ groupé');
    }
    if (action === 'renovate') {
      if (!status.capabilities?.includes('city-renovation')) fail('Mets le plugin Ground Zero à jour pour rénover la ville.', 409);
      if (status.survivors?.length && status.renovationBlocked !== false) fail('Les joueurs doivent rejoindre un quartier préservé ou quitter Ground Zero avant la rénovation.', 409);
      if (['running', 'paused'].includes(status.renovation?.state)) fail('Une rénovation est déjà en cours.', 409);
      confirmation(input, 'RENOVER');
      const x = number(value?.x, -30000000, 30000000, true), z = number(value?.z, -30000000, 30000000, true);
      const radius = number(value?.radius, 16, 768, true);
      return result(`renovate ${x} ${z} ${radius} confirm`, `${x} ${z} r=${radius}`);
    }
    if (action === 'teleport-point') {
      if (!status.capabilities?.includes('map-teleport')) fail('Mets le plugin Ground Zero à jour pour te téléporter sur la carte.', 409);
      const me = status.survivors?.find(p => p.name.toLowerCase() === String(username || '').toLowerCase());
      const player = target(me?.name, status);
      if (value?.world !== status.world) fail('Choisis un point dans Ground Zero.');
      const x = number(value.x, -30000000, 30000000, true), z = number(value.z, -30000000, 30000000, true);
      const y = value.y == null ? 'surface' : number(value.y, -2048, 2048, true);
      return result(`teleport-point ${player} ${x} ${y} ${z}`, `${player} -> ${x} ${y} ${z}`);
    }
    if (action === 'teleport') {
      if (!status.capabilities?.includes('teleport')) fail('Mets le plugin Ground Zero à jour pour déplacer les survivants.', 409);
      const player = target(value?.player, status), beside = target(value?.target, status);
      if (player === beside) fail('Choisis un autre survivant.');
      return result(`teleport ${player} ${beside}`, `${player} -> ${beside}`);
    }
    if (simple.includes(action)) return result(action);
    if (action === 'pvp' || action === 'destruction') {
      if (typeof value !== 'boolean') fail('Valeur oui/non attendue.');
      return result(`${action} ${value ? 'on' : 'off'}`, String(value));
    }
    if (action === 'threat') {
      // Old servers only support levels up to 50. Never round up into another wave.
      const max = status.threat?.maxLevel === 200 ? 200 : 50;
      const level = (Math.floor(number(value, 1, max) * 10) / 10).toFixed(1);
      return result(`threat ${level}`, level);
    }
    if (action === 'horde' || action === 'evacuate') {
      const player = target(value, status, action === 'horde');
      return result(`${action} ${player}`, player);
    }
    if (action === 'spawn') {
      if (!status.running || !status.enabled || !status.capabilities?.includes('bestiary-spawn'))
        fail('Les apparitions du bestiaire sont indisponibles dans Ground Zero.', 409);
      const kind = value?.kind;
      if (!MOB_KINDS.includes(kind)) fail('Créature inconnue.');
      if (!status.archetypes?.some(a => a.id === kind)) fail('Cette créature est absente du bestiaire actif.', 409);
      const player = available(value.player, status);
      if (player.inRefuge !== false) fail('Choisis un survivant hors du Refuge.', 409);
      const rules = status.settings;
      if (rules?.spawning === false || (!['nemesis', 'resonant'].includes(kind) && rules?.[`mob-${kind}-spawn-weight`] === 0)
          || (kind.startsWith('infected_') && rules?.fauna === false) || (kind === 'nemesis' && rules?.boss === false))
        fail('Les règles de Ground Zero désactivent cette apparition.', 409);
      if (kind === 'nemesis' && (status.nemesis?.alive || status.nemesis?.incoming))
        fail('Némésis est déjà en chasse ou en chemin.', 409);
      if (kind === 'resonant') {
        const { alive, count, active, cooldownSeconds } = status.resonant ?? {};
        // Older plugins enforce one living hunter. Only the new census permits overlapping encounters.
        const available = count === undefined
          ? alive === false && !(status.infected?.resonant > 0)
          : Number.isSafeInteger(count) && Number.isSafeInteger(active) && active >= 0 && active <= count && alive === (count > 0);
        if (!available || cooldownSeconds !== 0) fail('La prochaine apparition du Résonant est indisponible.', 409);
      }
      if ((status.infectedTotal ?? 0) + Number(!!status.nemesis?.incoming) >= (rules?.['global-cap'] ?? status.rules?.globalCap))
        fail('Le plafond global des infectés est atteint.', 409);
      const limit = rules?.[`mob-${kind}-max-alive`];
      if (kind !== 'resonant' && limit > 0 && status.infected?.[kind] >= limit) fail('Le plafond de cette espèce est atteint.', 409);
      return result(`spawn ${player.name} ${kind}`, `${player.name} ${kind}`);
    }
    if (action === 'nemesis' || action === 'drop' || action === 'survivor') {
      if (!status.capabilities?.includes(action === 'drop' ? 'supply-drops' : action === 'nemesis' ? 'nemesis' : 'survivors'))
        fail('Mets le plugin Ground Zero à jour pour cette action.', 409);
      const player = target(value, status, true);
      return result(`${action} ${player}`, player);
    }
    if (action === 'outage') {
      if (!status.capabilities?.includes('power-grid') || !status.enabled || !status.settings?.economy)
        fail('Le réseau électrique de Ground Zero est indisponible.', 409);
      const player = target(value?.player, status, true);
      const duration = value.minutes === 'stop' ? 'stop' : number(value.minutes, 1, 240, true);
      if (duration !== 'stop' && !status.settings.outages) fail('Active les pannes de quartier dans les règles.', 409);
      return result(`outage ${player} ${duration}`, `${player} ${duration}`);
    }
    if (action === 'map') {
      const radius = number(typeof value === 'object' && value ? value.radius : value, 32, status.express?.length ? 2400 : 1536, true);
      const slice = value && typeof value === 'object' && value.slice != null ? number(value.slice, -2048, 2048, true) : null;
      return result(`map ${radius}${slice == null ? '' : ` ${slice}`}`, `${radius}${slice == null ? '' : ` y=${slice}`}`);
    }
    if (action === 'set') {
      if (typeof value?.key !== 'string') fail('Réglage inconnu.');
      const beds = status.capabilities?.includes('bed-spawns');
      // Keep old servers editable while rejecting a setting from a different plugin revision.
      const legacyBed = value.key === 'bed-respawn' && !beds && typeof status.settings?.['bed-respawn'] === 'boolean';
      if (!legacyBed && !Object.hasOwn(SETTINGS, value.key)) fail('Réglage inconnu.');
      if (value.key === 'tool-chance' && !beds) fail('Cette version ne propose pas de réveil avec un outil.', 409);
      const setting = legacyBed ? ['boolean'] : SETTINGS[value.key];
      let text;
      if (setting[0] === 'boolean') {
        if (typeof value.value !== 'boolean') fail('Valeur oui/non attendue.');
        text = value.value ? 'true' : 'false';
      } else {
        const max = value.key === 'boss-every-waves' && status.threat?.maxLevel !== 200 ? 100 : setting[2];
        text = String(number(value.value, setting[1], max, setting[0] === 'integer'));
      }
      return result(`set ${value.key} ${text}`, `${value.key}=${text}`);
    }
    if (action === 'preset') {
      if (!['relaxed', 'normal', 'nightmare'].includes(value)) fail('Préréglage inconnu.');
      return result(`preset ${value}`, value);
    }
    if (action === 'give') {
      const player = target(value?.player, status);
      const item = status.items?.find(entry => entry.id === value.item);
      if (typeof value.item !== 'string' || !/^[a-z][a-z0-9_]{0,47}$/.test(value.item) || !item)
        fail('Choisis un objet du catalogue Ground Zero.');
      const max = item.maxStack == null ? 64 : number(item.maxStack, 1, 64, true);
      const count = number(value.count, 1, max, true);
      return result(`give ${player} ${value.item} ${count}`, `${player} ${value.item} x${count}`);
    }
    if (action === 'upgrade') {
      const radius = number(value, 16, 512, true);
      confirmation(input, 'ACTUALISER');
      return result(`upgrade ${radius}`, `centre rayon=${radius}`);
    }
    if (action === 'lives-reset') {
      confirmation(input, 'RECOMMENCER');
      if (status.survivors?.length) fail('Fais d’abord sortir tous les survivants de Ground Zero.', 409);
      return result('lives reset confirm', 'nouvelle partie');
    }
    if (action === 'world-create') {
      confirmation(input, 'CREER');
      if (status.world) fail('Un monde est déjà associé à Ground Zero.', 409);
      return result('world create');
    }
    if (action === 'world-bind') {
      const world = value;
      if (typeof world !== 'string' || !/^[A-Za-z0-9_-]{1,48}$/.test(world)
          || ['world', 'world_nether', 'world_the_nether', 'world_the_end', 'overworld', 'the_nether', 'the_end'].includes(world.toLowerCase()))
        fail('Choisis un monde dédié chargé, distinct des mondes de survie habituels.');
      confirmation(input, world);
      if (status.world) fail('Un monde est déjà associé à Ground Zero.', 409);
      return result(`world bind ${world} confirm`, world);
    }
    confirmation(input, 'RECREER');
    if (status.world || !status.problem) fail('La recréation est réservée à un monde associé devenu absent.', 409);
    return result('world recreate confirm');
  }
  return { command };
}

function failure(output) {
  const lines = String(output || '').replace(/§./g, '').replace(/☣\s*/g, '').trim().split('\n').map(line => line.trim());
  const explicit = lines.find(line => line.includes('DCAPO_ERROR:'));
  if (explicit) return explicit.slice(explicit.indexOf('DCAPO_ERROR:') + 'DCAPO_ERROR:'.length).trim();
  // Compatibility with older plugins, whose console replies did not carry a machine-readable marker.
  return lines.find(line => /unknown (?:or incomplete )?command|incorrect argument|réservé aux administrateurs|^ÉCHEC|^Configuration refusée|^Réglage inconnu|^Valeur invalide|^Préréglage inconnu|^Le joueur doit|^Sortie impossible|^Un monde est déjà|^Aucun monde associé|^Monde non chargé|^Ce monde ne peut|^Le monde .* existe|^Création du monde impossible|^Chargement du monde .* impossible|^.*est dans Ground Zero : attends|^.*impossible.*(sauvegarde|base de données)/i.test(line)) || null;
}

module.exports = { makeApocalypseCommands, failure, SETTINGS };
