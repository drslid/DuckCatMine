<script lang="ts">
  import { demo } from './api';
  import { entrance, mapIntent, metroPins, type Metro } from './metro';

  let {
    plan, world, cut, disabled, showMetro = $bindable(), ask, choosePoint,
  }: {
    plan: Metro;
    world: string;
    cut: boolean;
    disabled: boolean;
    showMetro: boolean;
    ask: (intent: ReturnType<typeof mapIntent>) => void;
    choosePoint: (point: ReturnType<typeof entrance>) => void;
  } = $props();
  const lines = $derived(plan.loop ? [plan, plan.loop] : [plan]);
</script>

<section class="metro-strip" aria-label="Métro de Ground Zero">
  <button class="route" aria-pressed={showMetro} onclick={() => (showMetro = !showMetro)}>
    <b>M1</b>{#if plan.loop}<b class="loop">M2</b>{/if} Métro
  </button>
  <span>{metroPins(plan).length} stations prévues</span>
  <button class="secondary" {disabled}
    onclick={() => ask(mapIntent(demo && cut ? 320 : 640, cut ? undefined : plan.y))}
    >{cut ? 'Revenir en surface' : 'Coupe Y ' + plan.y}</button>
  {#if showMetro}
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
        <p>Le panneau du quai indique le prochain passage et sa direction. À l’ouverture des portes, tu as <strong>10 secondes</strong>
          pour monter avec un clic droit sur une porte libre. Accroupis-toi à l’arrêt pour descendre.</p>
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
  .metro-strip .route {
    background: var(--input);
    color: var(--muted);
    border: 1px solid var(--border);
  }
  .metro-strip .route[aria-pressed='true'] {
    color: #88d5ff;
    border-color: #88d5ff70;
    background: #88d5ff10;
  }
  .loop { --line: var(--metro-m2); }
  b {
    background: var(--line);
    color: #102435;
    padding: 2px 6px;
    border-radius: 999px;
  }
  .metro-strip .secondary {
    margin-left: auto;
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
