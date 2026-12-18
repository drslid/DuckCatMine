<script lang="ts">
  import { asset, iconUrl } from './api';
  import { activeArchetypes, monsters, resonantReach } from './bestiary';
  import { activeWave, atWave, rewards } from './threat';
  import {
    ingredientName,
    simulate,
    simulationTarget,
    type WeaponLab,
    type Item,
    type Stats,
  } from './weapon-lab';

  let {
    status,
    meta,
    targetId,
    weaponId,
  }: {
    status: any;
    meta: Record<string, { name: string }>;
    targetId: string;
    weaponId: string;
  } = $props();

  const stations = {
    workbench: 'Établi',
    workshop: 'Atelier mécanique',
    medical: 'Poste médical',
  };
  const labels = {
    BULLET: 'Tir',
    EXPLOSION: 'Explosion',
    MELEE: 'Mêlée',
    ARROW: 'Archerie',
  };
  const lab: WeaponLab = $derived(status.weaponLab);
  const items: Record<string, Item> = $derived(
    Object.fromEntries((status.items ?? []).map((i: Item) => [i.id, i])),
  );
  const types = $derived(activeArchetypes(status));
  const wave = $derived(activeWave(status.threat));
  const bonus = $derived(wave ? rewards(wave.wave).damagePercent : 0);
  const options = $derived(
    Object.keys(lab.weapons).sort((a, b) =>
      name(a).localeCompare(name(b), 'fr'),
    ),
  );
  const number = new Intl.NumberFormat('fr', { maximumFractionDigits: 2 });
  function fmt(value: number) {
    return Number.isFinite(value) ? number.format(value) : '—';
  }
  function name(id: string) {
    return items[id]?.name || id;
  }
  function image(id: string) {
    return ['pistol', 'shotgun', 'rocket_launcher', 'smg'].includes(id)
      ? asset('weapons/' + id + '.svg')
      : iconUrl(items[id]?.icon || 'minecraft:paper');
  }

  let first = $state('');
  let second = $state('');
  let chosen = $state('');
  let attacks = $state(1);
  let crouched = $state(false);
  let impacts = $state(8);
  const left = $derived(
    [first, weaponId, 'pistol', ...options].find((id) => options.includes(id)),
  );
  const right = $derived(
    [second, 'shotgun', ...options].find(
      (id) => id !== left && options.includes(id),
    ),
  );
  const creature = $derived(
    types.find((t) => t.id === (chosen || targetId || 'walker')) ?? types[0],
  );
  const target = $derived(
    simulationTarget(
      atWave(creature ?? { id: '', name: '' }, wave),
      status.nemesis,
      status.stale,
    ),
  );
  const pellets = $derived(
    Math.max(lab.weapons[left].pellets, lab.weapons[right].pellets),
  );
  const columns = $derived(
    [left, right].map((id) => {
      const stats = lab.weapons[id];
      const hits = stats.pellets > 1 ? Math.min(stats.pellets, impacts) : 1;
      return { id, stats, result: simulate(stats, target, attacks, hits, bonus) };
    }),
  );

  const rows: [string, (stats: Stats) => string][] = [
    [
      'Dégâts bruts',
      (s) =>
        s.damage == null
          ? 'Variables'
          : (s.pellets > 1 ? s.pellets + ' × ' : '') + fmt(s.damage) + ' PV',
    ],
    ['Cadence', (s) => (s.rate == null ? 'Variable' : fmt(s.rate) + ' / s')],
    ['Recul vertical', (s) => fmt(crouched ? s.crouchRecoil : s.recoil) + '°'],
    ['Bruit', (s) => (s.noise === 0 ? 'Silencieux' : fmt(s.noise) + ' blocs')],
    ['Munitions', (s) => (s.ammo ? name(s.ammo) : 'Aucune')],
    ['Capacité', (s) => (s.capacity ? fmt(s.capacity) : '—')],
    ['Recharge', (s) => (s.reloadMs ? fmt(s.reloadMs / 1000) + ' s' : '—')],
  ];
</script>

{#snippet recipe(id: string)}
  {#each lab.recipes[id] ?? [] as craft}
    <strong
      >{stations[craft.station] || craft.station}
      {craft.amount > 1 ? '× ' + craft.amount : ''}</strong
    >
    <ul>
      {#each Object.entries(craft.ingredients) as [key, count]}
        <li><b>{count}×</b> {ingredientName(key, items, meta)}</li>
      {/each}
    </ul>
  {:else}
    <span>Aucune recette enregistrée.</span>
  {/each}
{/snippet}

<section class="lab" aria-label="Simulateur de dégâts">
  {#if status.stale}
    <p class="notice" role="status">
      Derniers réglages connus. Les PV en cours et la résistance de Némésis sont
      indisponibles.
    </p>
  {/if}
  <div class="columns">
    {#each columns as col, index}
      <div class="choice" class:alternative={index === 1}>
        <div class="art">
          <small>{index ? 'B' : 'A'} · {labels[col.stats.kind]}</small>
          <img src={image(col.id)} alt="" />
        </div>
        <select
          aria-label={index ? 'Arme B' : 'Arme A'}
          value={col.id}
          onchange={(e) => {
            if (index) second = e.currentTarget.value;
            else first = e.currentTarget.value;
          }}
        >
          {#each options as id}
            <option value={id} disabled={id === (index ? left : right)}
              >{name(id)}</option
            >
          {/each}
        </select>
      </div>
    {/each}
  </div>

  <div class="simulation">
    <div class="controls">
      <label class="target">
        {#if monsters[creature?.id]}<img
            src={asset('horror/' + creature.id + '.svg')}
            alt=""
          />{/if}
        <span
          >Cible · {fmt(target.health)} PV {target.liveHealth
            ? 'en jeu'
            : 'max.'}
          <select
            aria-label="Cible"
            value={creature?.id}
            onchange={(e) => (chosen = e.currentTarget.value)}
          >
            {#each types as mob}<option value={mob.id}>{mob.name}</option
              >{/each}
          </select>
        </span>
      </label>
      <label
        >Attaques · {attacks}
        <input
          aria-label="Nombre d’attaques"
          type="range"
          min="1"
          max="20"
          bind:value={attacks}
        />
      </label>
      {#if pellets > 1}
        <label
          >Impacts par tir · {impacts}/{pellets}
          <input
            aria-label="Impacts par tir"
            type="range"
            min="0"
            max={pellets}
            bind:value={impacts}
          />
        </label>
      {/if}
    </div>
    {#if target.resistance}
      <div class="resistance">Résistance active · {target.resistance}</div>
    {/if}
    <div class="columns" role="status" aria-atomic="true">
      {#each columns as { result }, index}
        <div class="prediction" class:alternative={index === 1}>
          {#if result}
            <strong>{fmt(result.damage)} <span>de dégâts</span></strong>
            <div class="track">
              <div
                style:width={target.health
                  ? (100 * result.remaining) / target.health + '%'
                  : '0%'}
              ></div>
            </div>
            <span
              >{fmt(result.remaining)} PV restants{result.multiplier < 1
                ? ' · résistance appliquée'
                : ''}</span
            >
          {:else}
            <strong>Variable</strong>
            <span>Dépend de la charge de l’arc.</span>
          {/if}
        </div>
      {/each}
    </div>
    <p>
      {#if wave}
        {wave.wave ? 'Vague ' + wave.wave : 'Avant la première vague'} · Bonus de dégâts des survivants +{bonus} %.
      {/if}
      Dégâts théoriques avant armure, compétences et invulnérabilité temporaire. Coups
      à pleine puissance, explosion au centre. Cadence hors recharge.
    </p>
  </div>

  <label class="stance"
    ><input type="checkbox" bind:checked={crouched} /> Recul en position accroupie</label
  >
  <table aria-label="Caractéristiques des deux armes">
    <thead
      ><tr><th>{name(left)}</th><th>Mesure</th><th>{name(right)}</th></tr
      ></thead
    >
    <tbody>
      {#each rows as [title, value]}
        <tr
          ><td>{value(columns[0].stats)}</td><th scope="row">{title}</th><td
            >{value(columns[1].stats)}</td
          ></tr
        >
      {/each}
      {#if creature?.id === 'resonant'}
        <tr>
          <td>{fmt(resonantReach(columns[0].stats.noise))} blocs</td>
          <th scope="row">Ouïe du Résonant</th>
          <td>{fmt(resonantReach(columns[1].stats.noise))} blocs</td>
        </tr>
      {/if}
    </tbody>
  </table>
  <details open>
    <summary>Recettes de fabrication</summary>
    <div class="columns">
      {#each columns as { id, stats }, index}
        <div class="recipe" class:alternative={index === 1}>
          <h4>{name(id)}</h4>
          {@render recipe(id)}
          {#if stats.ammo}
            <h4>{name(stats.ammo)}</h4>
            {@render recipe(stats.ammo)}
          {/if}
        </div>
      {/each}
    </div>
  </details>
</section>

<style>
  .lab {
    --a: #83e3d2;
    --b: #ffad86;
    --color: var(--a);
    container-type: inline-size;
    font-variant-numeric: tabular-nums;
    color: var(--text);
    font-size: 13px;
    min-width: 0;
    overflow-wrap: anywhere;
  }
  .columns {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 12px;
  }
  .alternative {
    --color: var(--b);
  }
  .choice,
  .recipe,
  .simulation {
    background: var(--input);
    border: 1px solid var(--border);
    border-radius: 12px;
    min-width: 0;
  }
  .choice {
    padding: 8px;
    border-top: 2px solid var(--color);
  }
  .art {
    display: grid;
    place-items: center;
    position: relative;
    background:
      radial-gradient(
        ellipse,
        color-mix(in srgb, var(--color) 13%, transparent),
        transparent 70%
      ),
      linear-gradient(#ffffff07 1px, transparent 1px) center / 16px 16px,
      linear-gradient(90deg, #ffffff07 1px, transparent 1px) center / 16px 16px;
  }
  .art small {
    position: absolute;
    top: 0;
    left: 3px;
    color: var(--color);
    font-weight: 800;
    text-transform: uppercase;
    letter-spacing: 0.06em;
  }
  .art img {
    height: 85px;
    width: min(62%, 140px);
    object-fit: contain;
    image-rendering: pixelated;
    filter: drop-shadow(0 6px 1px #0005);
  }
  select {
    width: 100%;
    min-width: 0;
    background-color: var(--surface2);
    color: var(--text);
    font-weight: 700;
    font-size: 14px;
    padding: 7px;
  }
  .choice select {
    color: var(--color);
  }
  .simulation {
    padding: 12px;
    margin: 12px 0;
  }
  .controls {
    display: flex;
    gap: 16px;
  }
  .controls label {
    font-size: 12px;
    display: grid;
    flex: 1 1 0;
    gap: 5px;
    min-width: 0;
    margin: 0;
    color: var(--soft);
  }
  .controls .target {
    grid-template-columns: auto minmax(0, 1fr);
    align-items: center;
    flex: 1.65 1 0;
    gap: 4px;
  }
  .target img {
    width: 48px;
    height: 60px;
    object-fit: contain;
  }
  .target span {
    display: grid;
    gap: 5px;
    grid-column: -2;
  }
  .lab input {
    accent-color: var(--accent);
  }
  input[type='range'] {
    background: none;
    padding: 0;
    width: 100%;
    cursor: pointer;
    margin: 0;
    border: 0;
  }
  .resistance {
    margin-top: 8px;
    text-align: center;
    font-weight: 700;
    color: var(--accent);
  }
  .prediction {
    margin-top: 12px;
    text-align: center;
  }
  .prediction strong {
    display: block;
    color: var(--color);
    font: 30px/0.95 var(--pixel);
  }
  .prediction span {
    font:
      500 12px 'DM Sans',
      sans-serif;
  }
  .prediction strong span {
    font-weight: 700;
  }
  .track {
    margin: 7px 0;
    height: 9px;
    position: relative;
    background: var(--surface3);
  }
  .track::after {
    content: '';
    position: absolute;
    inset: 0;
    background: linear-gradient(90deg, transparent 90%, var(--input) 90%) 0 0/5%
      100%;
  }
  .track div {
    height: 100%;
    background: var(--color);
    transition: width 180ms;
  }
  @media (prefers-reduced-motion: reduce) {
    .track div {
      transition: none;
    }
  }
  .simulation p {
    color: var(--muted);
    font-size: 12px;
    line-height: 1.4;
    margin: 10px 0 0;
  }
  .stance {
    display: flex;
    flex-direction: row;
    justify-content: center;
    align-items: center;
    gap: 8px;
    margin: 0 0 8px;
    cursor: pointer;
    font-size: 13px;
  }
  .stance input {
    margin: 0;
    min-height: 16px;
    width: 16px;
    height: 16px;
  }
  table {
    width: 100%;
    border-collapse: collapse;
    table-layout: fixed;
  }
  tr:nth-child(odd) {
    background: var(--input);
  }
  td,
  th {
    text-align: center;
    border: 0;
    padding: 6px 3px;
    font-size: 13px;
    font-weight: 700;
  }
  th:nth-child(2) {
    width: 30%;
    font-weight: 500;
    font-size: 12px;
    color: var(--soft);
  }
  thead th:first-child {
    color: var(--a);
  }
  thead th:last-child {
    color: var(--b);
  }
  details {
    margin-top: 8px;
  }
  summary {
    padding: 10px 0;
    font-size: 15px;
    font-weight: 700;
    cursor: pointer;
  }
  .recipe {
    padding: 14px;
    font-size: 13px;
  }
  .recipe h4 {
    color: var(--color);
    font-size: 15px;
    margin: 0 0 4px;
  }
  .recipe h4:not(:first-child) {
    padding-top: 12px;
    margin-top: 12px;
    border-top: 1px solid var(--border);
  }
  .recipe strong {
    color: var(--muted);
    font-size: 12px;
  }
  ul {
    padding: 0;
    margin: 8px 0 0;
    list-style: none;
  }
  li {
    display: flex;
    gap: 6px;
    padding: 2px 0;
  }
  li b {
    color: var(--color);
    min-width: 2em;
  }
  @container (max-width: 520px) {
    .columns {
      gap: 6px;
    }
    .art img {
      height: 70px;
      padding-top: 10px;
    }
    .simulation,
    .recipe {
      padding: 8px;
    }
    .choice {
      padding: 4px;
    }
    .controls {
      flex-wrap: wrap;
      gap: 8px;
    }
    .controls .target {
      flex: 1 0 100%;
    }
    .controls label {
      font-size: 11px;
    }
    .choice select,
    td,
    th,
    .recipe,
    .recipe h4 {
      font-size: 12px;
    }
    .choice select {
      padding: 5px 1px;
    }
    .prediction span {
      display: block;
    }
    th:nth-child(2) {
      font-size: 11px;
    }
    li {
      gap: 2px;
    }
  }
</style>
