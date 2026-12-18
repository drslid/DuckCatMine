<script lang="ts">
  import { onMount } from 'svelte';
  import { asset, demo, fold } from './api';
  import Icon from './Icon.svelte';
  import {
    activeArchetypes,
    coreStats,
    formatStat,
    monsters,
    nemesisReport,
    resonantDelay,
    resonantHearing,
    resonantPopulation,
    spawnBlock,
    spawnPlayers,
    specialStat,
  } from './bestiary';
  import GroundZeroField from './GroundZeroField.svelte';
  import { activeWave, atWave } from './threat';
  import type { Setting, Values } from './ground-zero-settings';

  let { status, busy, act, compare }: any = $props();
  let selected = $state('spitter');
  let picker: HTMLElement;
  let draft = $state<Values>({});
  let query = $state('');
  let filter = $state('all');
  const pending = $derived(Object.keys(draft));
  const available = $derived(
    !!status.capabilities?.includes('infected-tuning'),
  );
  const disabled = $derived(!!busy || status.stale || !available);
  const search = $derived(fold(query.trim()));
  const types = $derived(activeArchetypes(status));
  const hunters = $derived(resonantPopulation(status));
  const hunterDelay = $derived(resonantDelay(status));
  const catalog = $derived((status.settingsCatalog ?? []) as Setting[]);
  const kinds = $derived(
    types.map((type) => {
      const { id, name: label } = type;
      const model = monsters[id];
      const role = model?.role || 'Infecté';
      return {
        id,
        label,
        type,
        role,
        count: id === 'resonant' && hunters ? hunters.count : Number(status.infected?.[id] || 0),
        pending: pending.filter((key) => key.startsWith('mob-' + id + '-'))
          .length,
        keywords: fold([id, label, model?.name, role].join(' ')),
      };
    }),
  );
  const present = $derived(kinds.filter((kind) => kind.count > 0).length);
  const visible = $derived(
    kinds.filter(
      (kind) =>
        (filter === 'all' ||
          (filter === 'present' ? kind.count > 0 : kind.pending > 0)) &&
        kind.keywords.includes(search),
    ),
  );
  const chosen = $derived(
    visible.find((kind) => kind.id === selected) || visible[0],
  );
  const info = $derived(monsters[chosen?.id]);
  const kindId = $derived(chosen?.id);
  const special = $derived(specialStat(kindId, status.settings));
  const hearing = $derived(kindId === 'resonant' ? resonantHearing(status.settings) : []);
  const globalCap = $derived(
    status.settings?.['global-cap'] ?? status.rules?.globalCap,
  );
  const players = $derived(spawnPlayers(status));
  let player = $state('');
  const blocked = $derived(
    spawnBlock(status, kindId) ||
      (!players.length && 'Aucun survivant disponible pour le test.'),
  );
  const canSpawn = $derived(!busy && !blocked && players.includes(player));
  $effect(() => {
    // A changed filter can select another creature. Never carry the previous
    // target over to a different creature or substitute a new survivor.
    kindId;
    player = '';
  });
  $effect(() => {
    if (player && (blocked || !players.includes(player))) player = '';
  });
  function spawn() {
    if (canSpawn) act('spawn', { player, kind: kindId });
  }
  const wave = $derived(activeWave(status.threat));
  const effective = $derived(chosen && atWave(chosen.type, wave));
  const stats = $derived(
    coreStats.map(({ key, label }) => ({
      field: `mob-${chosen?.id}-${key}`,
      label: kindId === 'resonant' && key === 'speed' ? 'Marche' : label,
      value: chosen?.type[key],
      scaled: effective?.[key],
    })),
  );
  const fields = $derived(
    catalog.filter((field) => field.key.startsWith('mob-' + chosen?.id + '-')),
  );
  const basics = [
    ...coreStats.map((stat) => stat.key),
    'spawn-weight',
    'bite-chance',
    'max-alive',
  ];
  const basic = $derived(
    fields.filter((field) =>
      basics.includes(field.key.slice(('mob-' + chosen?.id + '-').length)),
    ),
  );
  const advanced = $derived(fields.filter((field) => !basic.includes(field)));
  const advancedDrafts = $derived(
    advanced.filter((field) => Object.hasOwn(draft, field.key)).length,
  );

  $effect(() => {
    for (const key of pending)
      if (draft[key] !== undefined && draft[key] === status.settings?.[key])
        delete draft[key];
    if (filter === 'drafts' && !pending.length) filter = 'all';
    if (chosen && chosen.id !== selected) selected = chosen.id;
  });
  function keepVisible() {
    const button = picker?.querySelector('button[aria-pressed="true"]');
    if (!button || !picker.clientWidth) return;
    const a = button.getBoundingClientRect(),
      b = picker.getBoundingClientRect();
    if (picker.scrollWidth > picker.clientWidth) {
      picker.scrollLeft += a.left - b.left - (picker.clientWidth - a.width) / 2;
    } else if (a.top < b.top || a.bottom > b.bottom) {
      picker.scrollTop += a.top - b.top - (picker.clientHeight - a.height) / 2;
    }
  }
  $effect(() => {
    selected;
    const frame = requestAnimationFrame(keepVisible);
    return () => cancelAnimationFrame(frame);
  });
  onMount(() => {
    const observer = new ResizeObserver(keepVisible);
    observer.observe(picker);
    return () => observer.disconnect();
  });
</script>

<div class="bestiary-layout">
  <aside class="card roster">
    <div class="filter">
      <Icon name="search" size={18} />
      <input
        type="search"
        placeholder="Trouver un infecté"
        aria-label="Rechercher un infecté ou un rôle"
        bind:value={query}
      />
    </div>
    <div class="filters">
      <button aria-pressed={filter === 'all'} onclick={() => (filter = 'all')}
        >Tous · {types.length}</button
      >
      <button
        aria-pressed={filter === 'present'}
        onclick={() => (filter = 'present')}>Présents · {present}</button
      >
    </div>
    <nav bind:this={picker} aria-label="Choisir un type d’infecté">
      {#each visible as kind (kind.id)}
        <button
          aria-pressed={chosen?.id === kind.id}
          class:modified={kind.pending > 0}
          onclick={() => (selected = kind.id)}
        >
          {#if monsters[kind.id]?.model}
            <img
              src={asset('horror/' + kind.id + '.svg')}
              alt=""
              width="50"
              height="50"
              loading="lazy"
            />
          {:else}
            <span class="fallback"
              ><Icon
                name={kind.id.startsWith('infected_') ? 'paw' : 'skull'}
                size={28}
              /></span
            >
          {/if}
          <span>
            <strong>{kind.label}</strong>
            <small
              >{kind.pending
                ? kind.pending === 1
                  ? '1 brouillon'
                  : kind.pending + ' brouillons'
                : kind.role}</small
            >
          </span>
          <span
            class:populated={kind.count > 0}
            class="count"
            aria-label={kind.count + ' en jeu'}>{kind.count}</span
          >
        </button>
      {/each}
    </nav>
    {#if !visible.length}
      <p class="muted" role="status">
        {search
          ? 'Aucun infecté trouvé.'
          : filter === 'present'
            ? 'Aucun infecté en jeu.'
            : 'Aucune créature disponible.'}
      </p>
      {#if search || filter !== 'all'}<button
          class="secondary full"
          onclick={() => {
            query = '';
            filter = 'all';
          }}>Afficher tout</button
        >{/if}
    {/if}
  </aside>
  <div class="editor">
    {#if pending.length}
      <div class="unsaved">
        <span role="status"
          >{pending.length} réglage{pending.length > 1
            ? 's non enregistrés'
            : ' non enregistré'}</span
        >
        <button
          aria-pressed={filter === 'drafts'}
          onclick={() => {
            query = '';
            filter = filter === 'drafts' ? 'all' : 'drafts';
          }}
          >{filter === 'drafts'
            ? 'Tout afficher'
            : 'Voir les brouillons'}</button
        >
        <button disabled={!!busy} onclick={() => (draft = {})}
          >Tout annuler</button
        >
      </div>
    {/if}
    {#if chosen}
      <article class="card">
        <div class="hero">
          <div class="portrait">
            {#if info?.model}
              <img
                src={asset('horror/' + chosen.id + '.svg')}
                alt=""
                width="146"
                height="146"
              />
            {:else}
              <Icon
                name={chosen.id.startsWith('infected_') ? 'paw' : 'skull'}
                size={64}
              />
            {/if}
          </div>
          <div class="profile">
            <span class="role">{chosen.role}</span>
            <h2>{chosen.label}</h2>
            <p>{info?.note || ''}</p>
            <div class="population">
              <strong>{chosen.count} {kindId === 'resonant' && hunters ? 'en vie' : 'en jeu'}</strong>
              {#if kindId === 'resonant'}
                {#if hunters && hunters.count > 0}
                  <span>{hunters.active} en zone active · {hunters.count - hunters.active} hors zone</span>
                {/if}
                {#if hunterDelay}
                  <span>{status.enabled ? 'Délai restant' : 'En pause'} · {hunterDelay}</span>
                {:else if hunters && hunterDelay === ''}
                  <span>Délai écoulé</span>
                {/if}
              {:else if status.settings?.['mob-' + chosen.id + '-max-alive']}
                <span
                  >Limite de {status.settings[
                    'mob-' + chosen.id + '-max-alive'
                  ]}</span
                >
              {:else if globalCap != null}
                <span>Plafond global de {globalCap}</span>
              {/if}
              {#if special}<span>{special}</span>{/if}
            </div>
          </div>
        </div>
        {#if info}
          <dl class="tactics">
            <div>
              <dt><Icon name="shield" size={16} />Point faible</dt>
              <dd>{info.weakness}</dd>
            </div>
            <div>
              <dt><Icon name="sound" size={16} />Bruit</dt>
              <dd>{info.noise}</dd>
            </div>
            <div>
              <dt><Icon name="sun" size={16} />Lumière</dt>
              <dd>{info.light}</dd>
            </div>
          </dl>
        {/if}
        {#if kindId === 'nemesis'}
          <p class="adaptation" role="status">
            <strong>Résistance actuelle</strong>
            <span>{nemesisReport(status)}</span>
          </p>
        {:else if hearing.length}
          <table class="hearing">
            <caption>Portée des pas sans bottes silencieuses</caption>
            <thead>
              <tr>
                <th scope="col">Allure</th>
                <th scope="col">Sol dur</th>
                <th scope="col">Herbe ou sable</th>
              </tr>
            </thead>
            <tbody>
              {#each hearing as { label, reach, softReach }}
                <tr>
                  <th scope="row">{label}</th>
                  {#each [reach, softReach] as distance}
                    <td>
                      {formatStat(distance)} {distance > 1 ? 'blocs' : 'bloc'}
                      <div><i style:width={distance / 160 * 100 + '%'}></i></div>
                    </td>
                  {/each}
                </tr>
              {/each}
            </tbody>
          </table>
        {/if}
        {#if stats.some((stat) => stat.value !== undefined)}
          <div class="stat-heading">
            <h3>{wave ? (wave.wave ? 'Vague ' + wave.wave : 'Avant la première vague') : 'Attributs de base'}</h3>
            <span class:warning={status.stale}
              >{status.stale
                ? 'Dernier relevé'
                : demo
                  ? 'Démonstration'
                  : 'Configuration active'}</span
            >
            {#if status.capabilities?.includes('weapon-lab')}
              <button class="secondary" onclick={() => compare(kindId)}>
                Comparer les armes <Icon name="arrow" size={16} />
              </button>
            {/if}
          </div>
          <dl class="stats">
            {#each stats as stat (stat.field)}
              <div>
                <dt>{stat.label}</dt>
                <dd>
                  {#if stat.scaled !== stat.value}
                    {stat.scaled.toLocaleString('fr', { maximumFractionDigits: 2 })}
                    <small>Base {formatStat(stat.value)}</small>
                  {:else}
                    {formatStat(stat.value)}
                  {/if}
                </dd>
              </div>
            {/each}
          </dl>
          {#if stats.some((stat) => stat.value === undefined)}
            <p class="muted">Un tiret indique une valeur absente du relevé.</p>
          {/if}
        {:else}
          <p class="muted">Aucun attribut transmis pour cette créature.</p>
        {/if}
        <section class="spawn" aria-label="Apparition de test">
          <div class="target">
            <label>
              {status.refuge ? 'Joueur hors du Refuge' : 'Joueur de référence'}
              <select
                bind:value={player}
                disabled={!!busy || !!blocked}
                aria-describedby="spawn-info"
              >
                <option value="">Choisir un joueur</option>
                {#each players as name}
                  <option value={name}>{name}</option>
                {/each}
              </select>
            </label>
            <button
              class="primary"
              onclick={spawn}
              disabled={!canSpawn}
              aria-describedby="spawn-info"
            >
              <Icon name="pin" size={17} />Spawner près d’un joueur
            </button>
          </div>
          <p id="spawn-info" role="status" class:warning={!!blocked}>
            {#if blocked}
              {blocked}
            {:else}
              {demo ? 'Test simulé' : 'Apparition en jeu'} · {chosen.label} à
              {kindId === 'nemesis' ? '80–120' : '12–28'} blocs du joueur
              {player || 'choisi'}.
              {#if kindId === 'resonant' && hunters}Ce test relance le délai de 10 min.{/if}
            {/if}
          </p>
        </section>
        {#if !available}
          <p class="warning">
            Cette version du plugin ne permet pas de modifier les infectés.
          </p>
        {:else if !fields.length}
          <p class="warning">
            Le serveur n’a pas encore envoyé les réglages de cette créature.
          </p>
        {:else}
          <h3>Modifier les attributs de base</h3>
          <p class="muted">
            Les changements prennent effet dès l’enregistrement.
            {#if kindId === 'resonant'}
              La vitesse de charge dépend du réglage de vitesse du loup noir.
            {:else}
              La fréquence et la limite s’appliquent aux prochaines apparitions.
            {/if}
          </p>
          <div class="fields">
            {#each basic as field (field.key)}
              {@const stat = stats.find((s) => s.field === field.key)}
              <GroundZeroField
                {field}
                current={stat ? stat.value : status.settings?.[field.key]}
                bind:draft
                {disabled}
                {act}
              />
            {/each}
          </div>
          {#if advanced.length}
            <details
              class="advanced"
              open={filter === 'drafts' && advancedDrafts > 0}
            >
              <summary>
                Résistance et capacités spéciales
                {#if advancedDrafts}<span class="warning"
                    >{advancedDrafts} en attente</span
                  >{/if}
                <Icon name="chevron" size={17} />
              </summary>
              <div class="fields">
                {#each advanced as field (field.key)}
                  <GroundZeroField
                    {field}
                    current={status.settings?.[field.key]}
                    bind:draft
                    {disabled}
                    {act}
                  />
                {/each}
              </div>
            </details>
          {/if}
        {/if}
      </article>
    {/if}
    {#if kindId === 'resonant' && hunters}
      <p class="hint">
        Toutes les 10 minutes de jeu, un bruit de survivant peut attirer un nouveau Résonant.
        Le silence éloigne les précédents, qui peuvent revenir. Seule leur mort réduit leur nombre.
      </p>
    {:else if kindId !== 'resonant' && status.rules?.minSpawnDistance != null && status.rules?.maxSpawnDistance != null}
      <p class="hint">
        Les apparitions naturelles ont lieu entre {status.rules
          .minSpawnDistance} et {status.rules.maxSpawnDistance} blocs des survivants.
        {#if status.rules.despawnDistance}Ils disparaissent quand aucun joueur
          ne se trouve à moins de {status.rules.despawnDistance} blocs.{/if}
      </p>
    {/if}
  </div>
</div>

<style>
  .bestiary-layout {
    display: grid;
    grid-template-columns: 272px minmax(0, 1fr);
    gap: 16px;
    align-items: start;
  }
  .roster {
    min-width: 0;
    padding: 13px;
  }
  .filter {
    position: relative;
    display: flex;
    align-items: center;
  }
  .filter :global(svg) {
    position: absolute;
    left: 12px;
    color: var(--muted);
    pointer-events: none;
  }
  .filter input {
    padding-left: 38px;
  }
  .filters {
    display: grid;
    grid-template-columns: 1fr 1.3fr;
    gap: 4px;
    padding: 10px 0;
  }
  .filters button,
  .unsaved button {
    font-size: 12px;
    color: var(--soft);
    padding: 7px;
  }
  .filters button[aria-pressed='true'],
  .unsaved button[aria-pressed='true'] {
    color: var(--accent);
    background: var(--surface2);
    font-weight: 600;
  }
  nav {
    display: grid;
    gap: 4px;
    max-height: 610px;
    overflow: auto;
    scrollbar-width: thin;
    padding: 3px;
  }
  nav button {
    display: grid;
    grid-template-columns: 50px minmax(0, 1fr) auto;
    gap: 7px;
    text-align: left;
    align-items: center;
    min-width: 0;
    padding: 7px 5px;
  }
  nav button:focus-visible {
    outline-offset: 0;
  }
  nav button[aria-pressed='true'] {
    border-color: var(--accent);
    background: color-mix(in srgb, var(--accent) 10%, var(--surface));
  }
  nav img,
  .fallback {
    width: 50px;
    height: 50px;
    display: grid;
    place-items: center;
    object-fit: contain;
  }
  nav strong {
    display: block;
    font-size: 13px;
    overflow-wrap: anywhere;
    line-height: 1.35;
  }
  nav small {
    color: var(--muted);
    font-size: 11px;
  }
  .count {
    min-width: 23px;
    font-size: 12px;
    font-weight: 600;
    color: var(--muted);
    text-align: center;
    font-variant-numeric: tabular-nums;
  }
  .count.populated {
    color: var(--accent);
  }
  .editor {
    min-width: 0;
    container-type: inline-size;
  }
  .hero {
    display: grid;
    grid-template-columns: 154px minmax(0, 1fr);
    gap: 22px;
    align-items: center;
    margin-bottom: 24px;
  }
  .portrait {
    position: relative;
    display: grid;
    place-items: center;
    aspect-ratio: 1;
    border-radius: 14px;
    overflow: hidden;
    background-color: var(--input);
    background-image:
      radial-gradient(
        circle,
        color-mix(in srgb, var(--accent) 18%, transparent) 0%,
        transparent 73%
      ),
      linear-gradient(to right, #71e6db0d 1px, transparent 1px),
      linear-gradient(to bottom, #71e6db0d 1px, transparent 1px);
    background-size:
      100% 100%,
      19px 19px,
      19px 19px;
  }
  .portrait img {
    width: 95%;
    height: 95%;
    object-fit: contain;
    filter: drop-shadow(0 6px 6px #0005);
  }
  .role {
    font-size: 11px;
    font-weight: 650;
    letter-spacing: 1.4px;
    text-transform: uppercase;
    color: var(--accent);
  }
  h2 {
    margin-top: 4px;
    font-size: 23px;
  }
  p {
    font-size: 13px;
    line-height: 1.55;
    color: var(--soft);
    margin: 7px 0 12px;
  }
  .population {
    display: flex;
    flex-wrap: wrap;
    column-gap: 13px;
    color: var(--muted);
    font-size: 12px;
  }
  .population strong {
    color: var(--text);
  }
  .tactics {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 18px;
    margin: 0 0 18px;
    padding-top: 16px;
    border-top: 1px solid var(--border);
  }
  .tactics dt {
    display: flex;
    align-items: center;
    gap: 7px;
    font-weight: 650;
    font-size: 13px;
  }
  .tactics dt :global(svg) {
    color: var(--accent);
  }
  .tactics dd {
    margin: 5px 0 0;
    color: var(--soft);
    font-size: 13px;
  }
  .adaptation {
    display: flex;
    flex-wrap: wrap;
    gap: 4px 12px;
    justify-content: space-between;
    margin-bottom: 18px;
    padding: 8px 12px;
    color: var(--amber, #ffbe70);
    background: var(--input);
    border-left: 3px solid currentColor;
    font-variant-numeric: tabular-nums;
  }
  .hearing {
    width: 100%;
    table-layout: fixed;
    border-spacing: 12px 8px;
    text-align: left;
    overflow-wrap: anywhere;
    margin-bottom: 18px;
    background: var(--input);
    color: var(--soft);
    font-size: 13px;
    font-variant-numeric: tabular-nums;
  }
  .hearing caption {
    background: var(--input);
    padding: 10px 12px 0;
    font-weight: 650;
    color: var(--text);
  }
  .hearing thead th {
    color: var(--muted);
    vertical-align: bottom;
  }
  .hearing th:first-child {
    width: 4em;
  }
  .hearing div {
    margin-top: 3px;
    background: var(--border);
  }
  .hearing i {
    display: block;
    height: 5px;
    background: var(--amber, #ffbe70);
  }
  .hearing td:last-child i {
    background: var(--positive);
  }
  .stat-heading {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 4px 12px;
    font-size: 12px;
    color: var(--muted);
  }
  .stat-heading h3 {
    color: var(--text);
  }
  .stat-heading button {
    color: var(--text);
    margin-left: auto;
  }
  .stats {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    margin: 10px 0 22px;
    padding: 14px 0;
    border-radius: 12px;
    background: var(--input);
    text-align: center;
  }
  .stats div + div {
    border-left: 1px solid var(--border);
  }
  .stats dt {
    color: var(--soft);
    font-size: 12px;
  }
  .stats dd {
    margin: 3px 4px 0;
    font-size: clamp(18px, 4cqi, 25px);
    line-height: 1.2;
    font-weight: 700;
    font-variant-numeric: tabular-nums;
    color: var(--accent);
    overflow-wrap: anywhere;
  }
  .stats small {
    display: block;
    color: var(--muted);
    font-size: 12px;
    font-weight: 500;
    margin-top: 5px;
  }
  .spawn {
    border-bottom: 1px solid var(--border);
    padding-bottom: 16px;
    margin-bottom: 18px;
  }
  .target {
    display: grid;
    grid-template-columns: minmax(0, 1fr) auto;
    gap: 12px;
    align-items: end;
  }
  .target select,
  .target button {
    min-height: 44px;
    font-size: 13px;
  }
  .spawn p {
    font-size: 12px;
    margin: 7px 0 0;
  }
  .fields {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    column-gap: 24px;
  }
  .advanced {
    border-top: 1px solid var(--border);
  }
  .advanced summary {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 10px;
    cursor: pointer;
    padding: 16px 0 0;
    font-size: 14px;
    font-weight: 600;
    list-style: none;
  }
  .advanced[open] summary {
    padding-bottom: 14px;
  }
  .advanced[open] summary :global(svg) {
    transform: rotate(90deg);
  }
  .advanced summary :global(svg) {
    flex: none;
  }
  .hint {
    color: var(--muted);
    margin: 14px 6px;
    font-size: 12px;
  }
  .modified small,
  .unsaved,
  .warning {
    color: var(--amber, #ffbe70);
  }
  .unsaved {
    display: flex;
    flex-wrap: wrap;
    align-items: center;
    gap: 6px;
    padding: 6px 0 12px;
    font-size: 13px;
  }
  .unsaved span {
    margin-right: auto;
  }
  @media (max-width: 860px) {
    .bestiary-layout {
      grid-template-columns: minmax(0, 1fr);
      gap: 12px;
    }
    .roster {
      display: grid;
      grid-template-columns: minmax(0, 1fr) 225px;
      gap: 10px;
    }
    .filters {
      padding: 0;
    }
    nav {
      grid-column: 1/-1;
      display: flex;
      max-width: 100%;
      overflow-x: auto;
      padding-bottom: 7px;
      scroll-snap-type: x proximity;
    }
    nav button {
      flex: 0 0 215px;
      scroll-snap-align: start;
    }
    .roster p {
      grid-column: 1/-1;
      margin: 0;
    }
  }
  @media (max-width: 550px) {
    .roster {
      grid-template-columns: minmax(0, 1fr);
      padding: 11px;
      gap: 6px;
    }
    .editor .card {
      padding: 16px;
    }
  }
  @container (max-width:605px) {
    .fields,
    .tactics {
      grid-template-columns: minmax(0, 1fr);
    }
    .tactics {
      gap: 10px;
    }
    .tactics dd {
      margin: 2px 0 0 23px;
    }
    .hero {
      grid-template-columns: 108px minmax(0, 1fr);
      gap: 15px;
    }
    h2 {
      font-size: 20px;
    }
  }
  @container (max-width:490px) {
    .target {
      grid-template-columns: minmax(0, 1fr);
      gap: 8px;
    }
    .stat-heading button {
      width: 100%;
      margin-top: 6px;
    }
  }
  @container (max-width:400px) {
    .hero {
      grid-template-columns: 80px minmax(0, 1fr);
      gap: 0 12px;
    }
    .profile {
      display: contents;
    }
    .portrait {
      grid-row: 1 / 3;
    }
    .role {
      align-self: end;
    }
    .hero p,
    .population {
      grid-column: 1 / -1;
    }
    .hero p {
      font-size: 12px;
    }
    h2 {
      align-self: start;
      font-size: 18px;
    }
  }
</style>
