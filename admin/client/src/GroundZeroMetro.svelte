<script lang="ts">
  import { demo } from './api';
  import { entrance, mapIntent, metroPins, SEWER_Y, type Metro } from './metro';

  let {
    plan, world, sliceY, disabled, showMetro = $bindable(), ask, choosePoint,
  }: {
    plan: Metro;
    world: string;
    sliceY: number | null | undefined;
    disabled: boolean;
    showMetro: boolean;
    ask: (intent: ReturnType<typeof mapIntent>) => void;
    choosePoint: (point: ReturnType<typeof entrance>) => void;
  } = $props();
  const lines = $derived(plan.loop ? [plan, plan.loop] : [plan]);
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
      <li style:--swatch="#ff8225">Accès M1</li>
      {#if plan.loop}<li style:--swatch="#16f4f4">Accès M2</li>{/if}
      <li style:--swatch="#ff87cc">Réserves</li>
    </ul>
    <span>En jeu, <strong>/apoc gps egout</strong> indique la bouche d’égout la plus proche.</span>
  {:else}
    <button class="route" aria-pressed={showMetro} onclick={() => (showMetro = !showMetro)}>
      <b>M1</b>{#if plan.loop}<b class="loop">M2</b>{/if} Tracé du métro
    </button>
    <span>{metroPins(plan).length} entrées · {metroPins(plan, true).length} stations prévues</span>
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
      <summary>Plan et accès{plan.loop ? ' · Correspondance à République' : ''}</summary>
      <p>Choisis une station pour repérer son entrée en surface. Les anciens quartiers peuvent encore manquer de voies ou de quais.</p>
      {#each lines as route}
        <div class="line" class:loop={route.line === 'M2'}>
          <strong><b>{route.line}</b>
            {route.line === 'M2' ? 'Boucle dans les deux sens' : route.stations[0].name + ' ↔ ' + route.stations.at(-1)?.name}
          </strong>
          <ol class="stations">
            {#each route.stations as station}
              <li><button class="quiet" onclick={() => choosePoint(entrance(station, world, route.line))}>
                {station.name} <span>X {station.entryX} · Z {station.entryZ}</span>
              </button></li>
            {/each}
          </ol>
        </div>
      {/each}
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
</section>

<style>
  .metro-strip {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 7px;
    margin-bottom: 12px;
    font-size: 12px;
    color: var(--muted);
    --line: var(--metro-m1);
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
  .loop { --line: var(--metro-m2); }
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
    width: 100%;
    padding-inline: 4px;
    gap: 3px;
    color: var(--line);
    border-top: 2px solid var(--line);
    background: var(--input);
  }
  .stations span { color: var(--muted); font-size: 11px; }
</style>
