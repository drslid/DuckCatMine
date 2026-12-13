<script lang="ts">
  import { fold } from './api';
  import Icon from './Icon.svelte';

  let { status, choose }: { status: any; choose: (name: string) => void } =
    $props();

  type Entry = { at: number; kind: string; text: string };
  type Team = { name: string; members: string[] };
  type Player = {
    name: string;
    alive?: boolean;
    points: number;
    kills?: number;
    lifeSeconds?: number;
    careerPoints?: number;
    bestSurvivalSeconds?: number;
  };

  const kinds: Record<string, [string, string]> = {
    join: ['Arrivée', 'users'],
    leave: ['Sortie', 'logout'],
    departure: ['Départ groupé', 'arrow'],
    bite: ['Morsure', 'heart'],
    infection: ['Eau contaminée', 'heart'],
    carrier: ['Revenant', 'skull'],
    cure: ['Guérison', 'heart'],
    death: ['Décès', 'skull'],
    boss: ['Némésis', 'skull'],
    horde: ['Horde', 'skull'],
    explosion: ['Explosion', 'bell'],
    fauna: ['Faune', 'paw'],
    survivor: ['Rescapé', 'users'],
    drop: ['Ravitaillement', 'box'],
    extraction: ['Extraction', 'extraction'],
    atmosphere: ['Météo', 'cloud'],
    cold: ['Vague de froid', 'cloud'],
    site: ['Découverte', 'pin'],
    treasure: ['Trésor', 'map'],
    economy: ['Électricité', 'cpu'],
    generator: ['Générateur', 'cpu'],
    alarm: ['Alarme', 'bell'],
    siege: ['Siège', 'siege'],
    broadcast: ['Annonce radio', 'sound'],
    maintenance: ['Maintenance', 'build'],
    admin: ['Administration', 'shield'],
  };
  const labels = {
    points: 'Points',
    kills: 'Éliminations',
    lifeSeconds: 'Survie en cours',
    careerPoints: 'Points cumulés',
    bestSurvivalSeconds: 'Record de survie',
  };
  type Metric = keyof typeof labels;
  const number = new Intl.NumberFormat('fr-FR');
  const timestamp = new Intl.DateTimeFormat('fr-FR', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
  const alerts = new Set(['alarm', 'siege', 'generator', 'bite', 'infection', 'carrier', 'atmosphere', 'cold', 'death', 'explosion', 'horde', 'boss']);
  const finds = new Set(['drop', 'extraction', 'treasure', 'site', 'economy', 'survivor']);
  const pageSize = 8;
  let query = $state('');
  let kind = $state('');
  let limit = $state(pageSize);
  let metric = $state<Metric>('points');

  const events = $derived<Entry[]>(status.events ?? []);
  const teams = $derived<Team[]>(status.teams ?? []);
  const players = $derived<Player[]>(status.leaderboard ?? []);
  const present = $derived(
    new Set<string>(
      status.stale ? [] : (status.survivors ?? []).map((s: Player) => s.name),
    ),
  );
  const search = $derived(fold(query.trim()));
  const matches = $derived(
    events.filter((e) =>
      fold(e.text + ' ' + typeLabel(e.kind)).includes(search),
    ),
  );
  // Keep the selected type available even when it leaves the rolling log.
  const filters = $derived.by(() => {
    const counts = new Map<string, number>();
    if (kind) counts.set(kind, 0);
    for (const e of events) counts.set(e.kind, 0);
    for (const e of matches) counts.set(e.kind, counts.get(e.kind) + 1);
    return [...counts].sort(([a], [b]) =>
      typeLabel(a).localeCompare(typeLabel(b), 'fr'),
    );
  });
  const visible = $derived(matches.filter((e) => !kind || e.kind === kind));
  const metrics = $derived(
    (Object.keys(labels) as Metric[]).filter(
      (key) =>
        key === 'points' || players.some((player) => player[key] != null),
    ),
  );
  const ranked = $derived(
    [...players].sort(
      (a, b) =>
        (b[metric] ?? -1) - (a[metric] ?? -1) ||
        (b.points ?? 0) - (a.points ?? 0) ||
        a.name.localeCompare(b.name, 'fr'),
    ),
  );

  function typeLabel(value: string) {
    return kinds[value]?.[0] || value || 'Événement';
  }

  function display(player: Player, key: Metric) {
    const value = player[key];
    if (value == null || (key === 'lifeSeconds' && player.alive === false))
      return '—';
    if (!key.endsWith('Seconds')) return number.format(value);
    const minutes = Math.floor(value / 60);
    if (!minutes) return value + ' s';
    if (minutes < 60)
      return minutes + ' min ' + String(value % 60).padStart(2, '0') + ' s';
    return (
      Math.floor(minutes / 60) + ' h ' + String(minutes % 60).padStart(2, '0')
    );
  }
</script>

{#snippet playerName(name: string)}
  {#if present.has(name)}
    <button
      type="button"
      class="locate"
      aria-label={`Voir ${name} sur la carte`}
      title="Voir sur la carte"
      onclick={() => choose(name)}
    >
      <Icon name="pin" size={15} />{name}
    </button>
  {:else}
    <strong>{name}</strong>
  {/if}
{/snippet}

<div class="journal-layout">
  <section class="card log" aria-labelledby="gz-log">
    <header>
      <h2 id="gz-log"><Icon name="chat" size={19} />Journal de la partie</h2>
      <span role="status">{visible.length} sur {events.length}</span>
    </header>
    <div class="filters">
      <label>
        <Icon name="search" size={17} />
        <input
          type="search"
          aria-label="Rechercher dans le journal"
          placeholder="Joueur, lieu, événement…"
          bind:value={query}
          oninput={() => (limit = pageSize)}
        />
      </label>
      <select
        aria-label="Type d’événement"
        bind:value={kind}
        onchange={() => (limit = pageSize)}
      >
        <option value="">Tous les types ({matches.length})</option>
        {#each filters as [value, count] (value)}
          <option {value}>{typeLabel(value)} ({count})</option>
        {/each}
      </select>
    </div>

    {#if visible.length}
      <ol
        class="timeline"
        aria-label="Événements du plus récent au plus ancien"
      >
        {#each visible.slice(0, limit) as entry}
          <li
            class:urgent={alerts.has(entry.kind)}
            class:warm={finds.has(entry.kind)}
          >
            <span class="symbol"
              ><Icon name={kinds[entry.kind]?.[1] || 'bell'} size={17} /></span
            >
            <div>
              <div class="metadata">
                <strong>{typeLabel(entry.kind)}</strong>
                <time datetime={new Date(entry.at).toISOString()}
                  >{timestamp.format(entry.at)}</time
                >
              </div>
              <p>{entry.text}</p>
            </div>
          </li>
        {/each}
      </ol>
      {#if visible.length > limit}
        <button
          type="button"
          class="secondary more"
          onclick={() => (limit += pageSize)}
        >
          Afficher les événements précédents ({visible.length - limit})
        </button>
      {/if}
      <p class="note">
        Le journal conserve les 60 derniers événements depuis le démarrage du
        serveur.
      </p>
    {:else if query || kind}
      <div class="empty">
        <p>Aucun événement ne correspond à ces filtres.</p>
        <button
          type="button"
          class="secondary"
          onclick={() => {
            query = '';
            kind = '';
            limit = pageSize;
          }}
        >
          Effacer les filtres
        </button>
      </div>
    {:else}
      <p class="empty">
        Les arrivées, les découvertes et les alertes apparaîtront ici.
      </p>
    {/if}
  </section>

  <div class="side">
    <section class="card" aria-labelledby="gz-ranking">
      <header>
        <h2 id="gz-ranking"><Icon name="shield" size={19} />Classement</h2>
        {#if players.length && metrics.length > 1}
          <select
            aria-label="Trier le classement par ordre décroissant"
            bind:value={metric}
          >
            {#each metrics as key}
              <option value={key}>{labels[key]}</option>
            {/each}
          </select>
        {/if}
      </header>
      {#if players.length}
        <ol class="ranking">
          {#each ranked as player, index}
            <li>
              <div class="player">
                <span class="position" aria-hidden="true">{index + 1}</span>
                {@render playerName(player.name)}
                <span class="score"
                  >{display(player, metric)}
                  {#if metric === 'points' || metric === 'careerPoints'}
                    &nbsp;pts{/if}
                </span>
              </div>
              {#if metrics.length > 1}
                <dl>
                  {#each metrics.filter((key) => key !== metric) as key}
                    <div>
                      <dt>{labels[key]}</dt>
                      <dd>{display(player, key)}</dd>
                    </div>
                  {/each}
                </dl>
              {/if}
            </li>
          {/each}
        </ol>
        <p class="note">
          Le serveur affiche jusqu’à 10 profils.
          {#if present.size}Choisis un nom marqué d’une épingle pour le situer
            sur la carte.{/if}
        </p>
      {:else}
        <p class="empty">
          La première vie dans Ground Zero ouvrira le classement.
        </p>
      {/if}
    </section>

    <section class="card" aria-labelledby="gz-teams">
      <header>
        <h2 id="gz-teams"><Icon name="users" size={19} />Équipes</h2>
        <span>{teams.length}</span>
      </header>
      {#each teams as team}
        <div class="team">
          <div class="metadata">
            <h3>{team.name}</h3>
            {#if !status.stale}
              <span
                >{team.members.filter((name) => present.has(name)).length} sur {team
                  .members.length} en jeu</span
              >
            {/if}
          </div>
          <ul>
            {#each team.members as name, index}
              <li>
                {@render playerName(name)}
                {#if !index}<span class="leader">Chef</span>{/if}
              </li>
            {/each}
          </ul>
        </div>
      {:else}
        <p class="empty">Aucune équipe formée pour le moment.</p>
      {/each}
    </section>
  </div>
</div>

<style>
  .journal-layout,
  .side {
    display: grid;
    gap: 16px;
    align-items: start;
    min-width: 0;
    font-variant-numeric: tabular-nums;
    overflow-wrap: anywhere;
  }
  .journal-layout {
    grid-template-columns: minmax(0, 1.15fr) minmax(0, 1fr);
  }
  header,
  h2,
  .metadata,
  .player,
  .team li,
  .team ul {
    display: flex;
    align-items: center;
    gap: 9px;
    flex-wrap: wrap;
  }
  header,
  .metadata {
    justify-content: space-between;
  }
  header {
    margin-bottom: 16px;
  }
  h2 :global(svg),
  .score {
    color: var(--accent);
  }
  header span,
  .metadata span,
  time,
  .note,
  dt {
    color: var(--muted);
    font-size: 12px;
  }
  .log {
    container-type: inline-size;
  }
  .filters {
    display: grid;
    grid-template-columns: minmax(0, 1fr) minmax(150px, 40%);
    gap: 10px;
  }
  label {
    position: relative;
  }
  label :global(svg) {
    position: absolute;
    left: 12px;
    top: 50%;
    transform: translateY(-50%);
    color: var(--muted);
    pointer-events: none;
  }
  input {
    padding-left: 37px;
    font-weight: 400;
  }
  select,
  input {
    font-size: 13px;
  }
  header select {
    width: auto;
    max-width: 100%;
    min-height: 38px;
    padding: 7px 10px;
  }
  ol,
  ul,
  dl,
  dd,
  p {
    margin: 0;
    padding: 0;
    list-style: none;
  }
  .timeline {
    margin-top: 20px;
  }
  .timeline li {
    position: relative;
    display: grid;
    grid-template-columns: 34px minmax(0, 1fr);
    gap: 12px;
    padding-bottom: 22px;
    --ink: var(--accent);
  }
  .timeline li:not(:last-child)::after {
    content: '';
    position: absolute;
    inset: 37px auto 3px 16px;
    width: 1px;
    background: var(--border);
  }
  .timeline .urgent {
    --ink: #ff8078;
  }
  .timeline .warm {
    --ink: #ffbe70;
  }
  .symbol {
    width: 34px;
    height: 34px;
    display: grid;
    place-items: center;
    color: var(--ink);
    border-radius: 50%;
    background: color-mix(in srgb, var(--ink) 12%, transparent);
  }
  .metadata strong {
    color: var(--ink);
    font-size: 13px;
  }
  .metadata {
    gap: 3px 10px;
  }
  .timeline p {
    font-size: 14px;
    margin-top: 3px;
  }
  .more {
    width: 100%;
  }
  .note {
    margin-top: 12px;
  }
  .empty {
    color: var(--muted);
    padding: 22px 4px;
    text-align: center;
  }
  .empty button {
    margin-top: 12px;
  }
  .ranking li,
  .team {
    border-top: 1px solid var(--border);
    padding: 12px 0;
  }
  .ranking li:last-child,
  .team:last-child {
    padding-bottom: 0;
  }
  .player {
    min-height: 38px;
  }
  .position {
    color: var(--muted);
    font-weight: 700;
    width: 20px;
    text-align: center;
  }
  .ranking li:first-child .position,
  .leader {
    color: #ffbe70;
  }
  .score {
    margin-left: auto;
    font-size: 15px;
    font-weight: 700;
  }
  .locate {
    min-height: 38px;
    padding: 5px 8px;
    gap: 5px;
    font-weight: 650;
    color: var(--accent);
    background: color-mix(in srgb, var(--accent) 9%, transparent);
  }
  dl {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(150px, 100%), 1fr));
    gap: 4px 20px;
    margin: 6px 0 0 29px;
    font-size: 12px;
  }
  dl div {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    gap: 0 6px;
  }
  .team ul {
    margin-top: 10px;
    gap: 8px 18px;
    font-size: 13px;
  }
  .leader {
    font-size: 11px;
  }
  @media (max-width: 980px) {
    .journal-layout {
      grid-template-columns: minmax(0, 1fr);
    }
  }
  @container (max-width: 425px) {
    .filters {
      grid-template-columns: minmax(0, 1fr);
    }
  }
  @media (max-width: 600px) {
    .card {
      padding: 16px;
    }
    header select {
      width: 100%;
    }
    input,
    select {
      font-size: 16px;
      min-height: 44px;
    }
    .locate {
      min-height: 44px;
    }
    dl {
      margin-left: 0;
      gap: 4px 12px;
    }
    .timeline li {
      gap: 10px;
    }
  }
</style>
