<script lang="ts">
  import Icon from './Icon.svelte';
  import { infectionLabel, validPercent } from './ground-zero-live';

  let { player, countdown, thirst }: {
    player: { infectionSeconds: number; infectionPercent?: number; infectionStage?: string };
    countdown: string;
    thirst: boolean;
  } = $props();

  const label = $derived(infectionLabel(player));
  const percent = $derived(player.infectionPercent);
  const stages = $derived([
    { at: 25, effect: thirst ? 'Fièvre · Soif doublée' : 'Fièvre · Soif désactivée' },
    { at: 50, effect: 'Toux audible à 24 blocs' },
    { at: 80, effect: 'Hallucinations · Vitesse +15 %' },
    { at: 100, effect: 'Zombification' },
  ]);
</script>

{#if !validPercent(percent)}
  <p class="notice error">
    <Icon name="heart" size={16} />Infection · {countdown} pour finir l’antidote.
  </p>
{:else}
  <section class="infection" aria-label="Progression de l’infection">
    <header>
      <strong><Icon name="heart" size={16} />Infection</strong>
      <b>{label}</b>
    </header>
    <progress max="100" value={percent} aria-label="Infection" aria-valuetext={label}></progress>
    <ul>
      {#each stages as stage}
        <li class:active={percent >= stage.at}>
          <span>{stage.at} %</span>{stage.effect}
        </li>
      {/each}
    </ul>
    <footer>
      {#if percent === 100}Infection terminale
      {:else}<time>{countdown}</time> pour finir l’antidote{/if}
    </footer>
  </section>
{/if}

<style>
  .infection {
    --pulse: #ff9186;
    display: grid;
    gap: 10px;
    margin-bottom: 12px;
    padding: 12px;
    border-radius: 10px;
    border: 1px solid #ff918655;
    background: linear-gradient(110deg, #58273560, #291e29);
    font-size: 12px;
    color: #ffe4df;
    font-variant-numeric: tabular-nums;
  }
  header, strong, footer {
    display: flex;
    align-items: center;
    flex-wrap: wrap;
    gap: 5px;
  }
  header { justify-content: space-between; font-size: 13px; }
  b, strong, time { color: var(--pulse); }
  progress {
    appearance: none;
    width: 100%;
    height: 8px;
    border: 0;
    background: #65424f;
    color: var(--pulse);
    mask-image: repeating-linear-gradient(to right,#000 0 calc(5% - 2px),transparent calc(5% - 2px) 5%);
  }
  progress::-webkit-progress-bar { background: transparent; }
  progress::-webkit-progress-value { background: currentColor; }
  progress::-moz-progress-bar { background: currentColor; }
  ul { display: grid; gap: 5px; list-style: none; padding: 0; margin: 0; }
  li { display: grid; grid-template-columns: 44px 1fr; gap: 6px; color: #c3abb6; align-items: baseline; }
  li.active { color: #fff3f0; }
  li span { text-align: center; padding: 1px; border-radius: 4px; font-size: 11px; }
  li.active span { background: #883b44; font-weight: 700; }
  footer { padding-top: 8px; border-top: 1px solid #ff91862e; }
  time { font: bold 15px monospace; }
</style>
