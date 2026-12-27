<script lang="ts">
  import { demo } from './api';
  import { entrance, mapIntent, metroColor, metroLines, metroPins, metroTransfers, SEWER_Y, type Metro } from './metro';

  let {
    plan, express = [], world, sliceY, disabled, showMetro = $bindable(), ask, choosePoint,
  }: {
    plan: Metro;
    express?: { name: string; district: string; x: number; z: number }[];
    world: string;
    sliceY: number | null | undefined;
    disabled: boolean;
    showMetro: boolean;
    ask: (intent: ReturnType<typeof mapIntent>) => void;
    choosePoint: (point: ReturnType<typeof entrance>) => void;
  } = $props();
  const lines = $derived(metroLines(plan));
  const transfers = $derived(metroTransfers(plan));
  let selected = $state('M1');
  const route = $derived(lines.find(l => l.line === selected) ?? plan);
  const links = $derived(transfers.flatMap(({ from, to }) => from.line === route.line ? [{ from, to }]
    : to.line === route.line ? [{ from: to, to: from }] : []));
  const sectors = { M2: 'Centre', M3: 'Nord', M4: 'Ouest', M5: 'Sud et est' };
  const levels = $derived([
    { name: 'Surface', y: null },
    { name: 'Égouts', y: SEWER_Y },
    { name: 'Métro', y: plan.y },
  ]);
</script>

<section class="metro-strip" aria-label="Niveaux et accès souterrains de Ground Zero">
  <div class="levels" role="group" aria-label="Niveau de la carte 2D">
    {#each levels as level}
      <button aria-pressed={sliceY === level.y} disabled={disabled || sliceY === level.y}
        onclick={() => ask(mapIntent(demo && level.y === null ? 320 : 640, level.y ?? undefined))}>
        {level.name}{#if level.y !== null}<span>Y {level.y}</span>{/if}
      </button>
    {/each}
  </div>
  {#if sliceY === SEWER_Y}
    <ul class="map-key" aria-label="Légende des égouts">
      <li style:--swatch="#318eff">Eau</li>
      <li style:--swatch="#ffe377">Échelles et sorties</li>
      {#each lines as line}
        <li style:--swatch={metroColor(line)}>Accès {line.line}</li>
      {/each}
      <li style:--swatch="#ff87cc">Réserves</li>
    </ul>
    <span>En jeu, <strong>/apoc gps egout</strong> indique la bouche d’égout la plus proche.</span>
  {:else}
    <button class="route" aria-pressed={showMetro} onclick={() => (showMetro = !showMetro)}>
      {#each lines as line}<b style:--line={metroColor(line)}>{line.line}</b>{/each} Tracé du métro
    </button>
    <span>{metroPins(plan).length} entrées · {metroPins(plan, true).length} arrêts prévus</span>
    {#if plan.loop && sliceY === plan.y}
      <ul class="map-key" aria-label="Distributeurs du métro et tarifs">
        <li style:--swatch="#48c8ff">Eau 4 $</li>
        <li style:--swatch="#a6e64a">Ration 7 $</li>
        <li style:--swatch="#ff83aa">Dépannage 7–12 $</li>
        <li style:--swatch="#ff00ff">Butin rare 8 $ le lot</li>
      </ul>
    {/if}
  {/if}
  {#if sliceY !== SEWER_Y && showMetro}
    <details>
      <summary>Plan et accès{transfers.length === 1 ? ' · 1 correspondance'
        : transfers.length ? ' · ' + transfers.length + ' correspondances' : ''}</summary>
      <p>Choisis une station pour repérer son entrée en surface. Les anciens quartiers peuvent encore manquer de voies ou de quais.</p>
      {#if lines.length > 1}
        <div class="selector" role="group" aria-label="Ligne de métro">
          {#each lines as line}
            <button style:--line={metroColor(line)} aria-pressed={route.line === line.line}
              onclick={() => selected = line.line}>{line.line}</button>
          {/each}
        </div>
      {/if}
      <div class="line" style:--line={metroColor(route)}>
        <strong>{route.line} · {route.line === 'M1' ? route.stations[0].name + ' ↔ ' + route.stations.at(-1)?.name
          : sectors[route.line] + ' · Boucle dans les deux sens'}</strong>
        <ol class="stations">
          {#each route.stations as station}
            <li><button class="quiet" onclick={() => choosePoint(entrance(station, world, route.line))}>
              {station.name} <span>X {station.entryX} · Z {station.entryZ}</span>
              {#each links.filter(link => link.from.station === station) as { to }}
                <span style:color={to.color}>↔ {to.line} {to.station.name !== station.name ? to.station.name : ''}</span>
              {/each}
            </button></li>
          {/each}
        </ol>
        <p>En jeu, <strong>/apoc gps metro {route.line}</strong> indique la station la plus proche sur cette ligne.
          {#if links.length}Les pointillés blancs indiquent les correspondances à pied.{/if}</p>
      </div>
      {#if plan.loop}
        <p>L’escalier mène à un <strong>quai extérieur</strong>. Passe sous les voies pour rejoindre l’autre.
          Si l’ancien escalier gêne l’accès, l’afficheur indique le <strong>quai central</strong>.</p>
        <p>Chaque station neuve ou rénovée compte neuf places. Le banc qui remplace le guichet vitré donne sur une allée de trois blocs. Fais un
          <strong>clic droit à main vide</strong> pour t’asseoir. Accroupis-toi pour te lever.</p>
        <p>Sur le quai, utilise <strong>/apoc gps eau</strong> pour trouver une bouteille ou
          <strong>/apoc gps marché</strong> pour voir les offres des trois machines <strong>KIOSQUE</strong>.
          Le distributeur rose propose un bandage à 7 $, un fumigène lumineux à 10 $ et de l’adrénaline à 12 $.</p>
        <p>Pour les lots à 8 $, cherche l’enseigne <strong>BUTIN RARE</strong>.
          Fais un clic droit sur un distributeur pour consulter ton solde, puis un clic gauche sur l’article pour payer.
          Chaque machine renouvelle son stock partagé après 25 min de jeu actif par défaut.</p>
        <p>Les portes des deux voitures s’ouvrent uniquement du côté indiqué. Tu as <strong>10 secondes</strong> pour monter
          ou descendre à pied, sans cliquer. Deux signaux sonores annoncent la fermeture.</p>
        <p>Tu peux marcher dans ta voiture pendant le trajet. Les deux voitures sont séparées.
          Aux terminus de la M1, tout le monde descend.</p>
      {/if}
      <p>En jeu, <strong>/apoc metro</strong> donne les indications du réseau. Le bruit des rames attire les infectés.</p>
    </details>
  {/if}
  {#if express.length}
    <details class="express">
      <summary>Express · Estuaire <span>{express.length} stations</span></summary>
      <p>Choisis un arrêt pour le situer. En jeu, tape <code>/apoc metro express</code> près du métro ou clique sur une borne. Reste sur place pendant 8 secondes.</p>
      <div class="terminals">
        {#each express as station}
          <button onclick={() => choosePoint({world,x:station.x,z:station.z,label:'Express · '+station.name})}>
            <strong>{station.name}</strong>
            <small>{station.district}</small>
            <span>{station.x} / {station.z}</span>
          </button>
        {/each}
      </div>
    </details>
  {/if}
</section>

<style>
  .express { margin-top:.8rem; border-inline-start:3px solid #68d8cf; padding:.45rem .85rem; background:#0b242952; }
  .express summary { cursor:pointer; font-weight:750; }
  .express summary span { color:#80dcd6; padding-left:.75em; font-weight:500; }
  .express p { font-size:.88rem; line-height:1.55; }
  .terminals { display:grid; grid-template-columns:repeat(auto-fit,minmax(min(145px,100%),1fr)); gap:.4rem; }
  .terminals button { display:grid; justify-items:start; text-align:left; height:auto; gap:.2rem; padding:.7rem; }
  .terminals small { opacity:.85; }
  .terminals span { font: .78rem monospace; color:#80dcd6; }

  .metro-strip {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 7px;
    margin-bottom: 12px;
    font-size: 12px;
    color: var(--muted);
  }
  .metro-strip button {
    padding: 6px 9px;
    font-size: 12px;
    min-height: 34px;
  }
  .levels {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    flex-basis: 100%;
    gap: 4px;
  }
  .levels button, .metro-strip .route {
    background: var(--input);
    color: var(--muted);
    border: 1px solid var(--border);
  }
  .levels button {
    min-width: 0;
    flex-wrap: wrap;
    gap: 2px 6px;
    padding-inline: 3px;
  }
  .levels span {
    white-space: nowrap;
    font-weight: 500;
    font-size: 11px;
  }
  .levels button[aria-pressed='true'], .metro-strip .route[aria-pressed='true'] {
    color: #88d5ff;
    border-color: #88d5ff70;
    background: #88d5ff10;
    opacity: 1;
    cursor: default;
  }
  .metro-strip .route[aria-pressed='true'] { cursor: pointer; }
  .map-key {
    display: flex;
    flex-wrap: wrap;
    gap: 5px 14px;
    flex-basis: 100%;
    margin: 3px 0;
    padding: 0;
    list-style: none;
  }
  .map-key li {
    display: flex;
    align-items: center;
    gap: 5px;
  }
  .map-key li::before {
    content: '';
    width: 9px;
    height: 9px;
    background: var(--swatch);
    box-shadow: inset 0 -2px #0003;
  }
  @media (max-width: 540px) {
    .levels button {
      flex-direction: column;
      min-height: 44px;
    }
  }
  .selector { display: flex; gap: 5px; margin: 12px 0; }
  .selector button {
    flex: 1;
    color: var(--line);
    border: 1px solid var(--line);
    background: var(--input);
    min-height: 40px;
  }
  .selector button[aria-pressed='true'] { background: var(--line); color: #102435; }
  .metro-strip .route { flex-wrap: wrap; gap: 4px; }
  b {
    background: var(--line);
    color: #102435;
    padding: 2px 6px;
    border-radius: 999px;
  }
  .metro-strip details {
    flex-basis: 100%;
    min-width: 0;
  }
  .metro-strip summary {
    color: #88d5ff;
    cursor: pointer;
    font-size: 12px;
  }
  .stations {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(min(103px, 100%), 1fr));
    gap: 5px;
    margin: 8px 0 14px;
    padding: 0;
    list-style: none;
  }
  .line strong { color: var(--line); }
  .stations button {
    flex-direction: column;
    height: 100%;
    width: 100%;
    padding-inline: 4px;
    gap: 3px;
    color: var(--line);
    border-top: 2px solid var(--line);
    background: var(--input);
  }
  .stations span { color: var(--muted); font-size: 11px; }
</style>
