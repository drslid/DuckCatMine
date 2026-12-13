<script lang="ts">
  import { demo } from './api';
  import { entrance, mapIntent, type Metro } from './metro';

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
</script>

<section class="metro-strip" aria-label="Métro de Ground Zero">
  <button class="route" aria-pressed={showMetro} onclick={() => (showMetro = !showMetro)}>
    <b>{plan.line}</b> Métro
  </button>
  <span>Tracé prévu · {plan.stations.length} stations</span>
  <button class="secondary" {disabled}
    onclick={() => ask(mapIntent(demo && cut ? 320 : 640, cut ? undefined : plan.y))}
    >{cut ? 'Revenir en surface' : 'Coupe Y ' + plan.y}</button>
  {#if showMetro}
    <details>
      <summary>{plan.stations[0].name} → {plan.stations.at(-1)?.name}</summary>
      <p>Les anciens quartiers peuvent encore être dépourvus de métro. Sélectionne une station pour repérer son entrée en surface.</p>
      <p>En jeu, <strong>/apoc metro</strong> indique la marquise la plus proche.
        Au quai, actionne le levier bleu vers l’ouest ou orange vers l’est. La rame attire les infectés.</p>
      <div class="stations">
        {#each plan.stations as station}
          <button class="quiet" onclick={() => choosePoint(entrance(station, world, plan.line))}>
            {station.name} <span>X {station.entryX} · Z {station.entryZ}</span>
          </button>
        {/each}
      </div>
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
  .route b {
    background: #88d5ff;
    color: #102435;
    padding: 2px 6px;
    border-radius: 999px;
  }
  .metro-strip .secondary {
    margin-left: auto;
  }
  .metro-strip details {
    flex-basis: 100%;
  }
  .metro-strip summary {
    color: #88d5ff;
    cursor: pointer;
    font-size: 12px;
  }
  .stations {
    display: grid;
    grid-template-columns: repeat(auto-fit, minmax(96px, 1fr));
    gap: 5px;
  }
  .stations button {
    flex-direction: column;
    padding-inline: 4px;
    gap: 3px;
    color: #88d5ff;
    background: var(--input);
  }
  .stations span { color: var(--muted); font-size: 11px; }
</style>
