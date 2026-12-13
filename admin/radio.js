'use strict';

const signals = new Set(['extraction', 'zombie', 'generator', 'eclipse', 'alarm', 'siege', 'drop', 'broadcast']);
const uuid = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const chatOnly = { chat: true, drop: false, siege: 'off' };

// Old subscriptions only opted in to chat. A player pairing must never inherit admin privileges.
function parseTopics(input, player = false) {
  if (input === undefined && !player) return { ...chatOnly };
  if (typeof input?.chat !== 'boolean' || typeof input.drop !== 'boolean'
      || !['off', 'team', 'all'].includes(input.siege) || (player && (input.chat || input.siege === 'all'))
      || (!input.chat && !input.drop && input.siege === 'off')) return null;
  return { chat: input.chat, drop: input.drop, siege: input.siege };
}

function parseGrant(reply) {
  const match = /(?:^|\s)DCAPO_PAIR:([a-f0-9-]+):([a-f0-9-]+)$/.exec(reply);
  if (!match || reply.includes('DCAPO_ERROR')) return null;
  const grant = { player: match[1], generation: match[2] };
  return validGrant(grant) ? grant : null;
}

function validGrant({ player, generation }) {
  return typeof player === 'string' && uuid.test(player) && typeof generation === 'string' && uuid.test(generation);
}

function announcement(author, message) {
  if (typeof author !== 'string' || !/^[A-Za-z0-9_]{3,16}$/.test(author) || typeof message !== 'string'
      || !message.trim() || Array.from(message).length > 180 || /[§\p{Cc}\p{Cf}\p{Cs}\p{Zl}\p{Zp}]/u.test(message)) return null;
  return 'apocalypse admin broadcast ' + author + ' ' + Buffer.from(message.trim()).toString('base64url');
}

function radioSnapshot(status, now) {
  const available = Array.isArray(status?.capabilities) && status.capabilities.includes('emergency-radio');
  const elapsed = now - status?.generatedAt;
  const stale = !(elapsed >= -60000 && elapsed < 30000 && status?.running === true);
  const enabled = status?.enabled === true;
  const rows = available && Array.isArray(status.events) ? status.events.slice(0, 60).filter(row =>
    signals.has(row?.signal) && uuid.test(row.id) && Number.isSafeInteger(row.at) && typeof row.text === 'string') : [];
  // Recipient lists are server-side routing data, not part of an SSE or HTTP payload.
  const events = rows.map(({ id, at, signal, text }) => ({ id, at, signal, text }));
  return { view: { available, stale, enabled, events }, rows };
}

function wants(entry, event) {
  const topics = parseTopics(entry.topics, !!entry.player);
  if (!topics || Date.parse(entry.at) > event.at) return false;
  if (event.signal === 'drop') return topics.drop;
  if (event.signal !== 'siege' || topics.siege === 'off') return false;
  if (!entry.player && topics.siege === 'all') return true;
  const id = entry.player || entry.minecraftUuid;
  if (id) return Array.isArray(event.recipients) && event.recipients.includes(id);
  return Array.isArray(event.recipientNames) &&
    event.recipientNames.some(name => typeof name === 'string' && name.toLowerCase() === entry.username.toLowerCase());
}

// Consume IDs before network I/O. Restarting the process, stale snapshots and reconnects
// must not replay old attacks. Paper already groups successive hits on the same base.
function radioMonitor({ readEntries, deliver, started = Date.now() }) {
  const seen = new Set();
  return async function processSnapshot({ view, rows }, now) {
    const pending = [];
    for (const row of rows.slice().reverse()) {
      if (seen.has(row.id)) continue;
      seen.add(row.id);
      if (!view.available || view.stale || !view.enabled) continue;
      if (row.at < started || row.at > now + 5000 || now - row.at > 30000) continue;
      if (row.signal === 'siege' || row.signal === 'drop') pending.push(row);
    }
    while (seen.size > 240) seen.delete(seen.values().next().value);
    for (const event of pending) {
      const entries = readEntries().filter(entry => wants(entry, event));
      const title = event.signal === 'siege' ? 'Siège · Ground Zero' : 'Largage · Ground Zero';
      const payload = { title, body: event.text.slice(0, 180), id: 'radio:' + event.id, url: '/#radio' };
      await Promise.allSettled(entries.map(entry => deliver(entry, payload)));
    }
  };
}

module.exports = { parseTopics, parseGrant, validGrant, announcement, radioSnapshot, radioMonitor };
