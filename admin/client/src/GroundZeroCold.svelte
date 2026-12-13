<script lang="ts">
  import Icon from './Icon.svelte';

  let {
    status,
    management,
    countdown,
    pending,
    busy,
    ask,
    manage,
    settings,
  }: {
    status: any;
    management: boolean;
    countdown: string;
    pending: boolean;
    busy: string;
    ask: (intent: {
      action: string;
      value: string;
      phase: string;
      title: string;
      description: string;
    }) => void;
    manage: () => void;
    settings: () => void;
  } = $props();

  const cold = $derived(status.cold);
  const idle = $derived(cold.phase === 'idle');
  const warning = $derived(cold.phase === 'warning');
  const paused = $derived(cold.paused || !status.enabled);
  const duration = $derived(cold.durationMinutes ?? 3);
  const action = $derived(
    idle
      ? 'Lancer la vague'
      : warning
        ? 'Annuler l’alerte'
        : 'Arrêter la vague',
  );

  function confirm() {
    ask({
      action: 'cold',
      value: idle ? 'start' : 'stop',
      phase: cold.phase,
      title: idle
        ? 'Lancer une vague de froid ?'
        : warning
          ? 'Annuler l’alerte au froid ?'
          : 'Arrêter la vague de froid ?',
      description: idle
        ? `Les survivants auront 30 secondes pour se mettre à l’abri avant ${duration} min de froid. Le décompte démarre même si la ville est vide.`
        : (warning
            ? 'La vague annoncée sera annulée.'
            : 'Le froid cessera immédiatement.') +
          (cold.automatic ? ' Les prochaines vagues restent programmées.' : ''),
    });
  }
</script>

<section
  class="front"
  class:management
  class:warning
  aria-labelledby="gz-cold-phase"
>
  <svg
    width="26"
    height="26"
    viewBox="0 0 15 15"
    fill="currentColor"
    shape-rendering="crispEdges"
    aria-hidden="true"
  >
    {#each [0, 90, 180, 270] as rotation}
      <path
        transform={`rotate(${rotation} 7.5 7.5)`}
        d="M7 0h1v7H7zM5 1h1v1H5zM6 2h1v1H6zM9 1h1v1H9zM8 2h1v1H8zM3 3h2v2H3zM5 5h1v1H5zM6 6h1v1H6z"
      />
    {/each}
  </svg>
  <div class="forecast">
    <h2 id="gz-cold-phase" aria-live="polite">
      {idle
        ? 'Vagues de froid'
        : warning
          ? 'Vague de froid en approche'
          : 'Vague de froid en cours'}
    </h2>
    <div class="time">
      {#if cold.secondsLeft > 0}
        {idle ? 'Prochaine alerte dans' : warning ? 'Arrivée dans' : 'Fin dans'}
        <span role="timer">{countdown}</span>
        {#if paused}
          · En pause{/if}
      {:else if idle}
        {cold.automatic ? 'En attente de survivants' : 'Déclenchement manuel'}
      {/if}
    </div>
  </div>
  {#if management}
    <div class="actions">
      {#if status.settingsCatalog?.some((item: any) => item.key === 'cold-front')}
        <button class="quiet" onclick={settings}
          ><Icon name="settings" size={15} />Réglages du froid</button
        >
      {/if}
      <button
        class="secondary"
        disabled={!!busy ||
          pending ||
          (idle && (!status.enabled || !status.world || (status.atmosphere && status.atmosphere.phase !== 'idle')))}
        onclick={confirm}
        >{pending || busy === 'cold' ? 'Actualisation…' : action}</button
      >
    </div>
    <div class="details">
      <p>
        <strong>{cold.automatic ? 'Automatique' : 'Manuel'}</strong>
        {#if cold.automatic && status.settings?.['cold-interval']}
          · Intervalle de {status.settings['cold-interval']} min de présence en ville
        {/if}
        · Préavis de 30 s · Prochaine vague de {duration} min
        {#if cold.nativeFrostbite}
          · Variante Frostbite disponible{/if}
      </p>
      <p>
        Le refuge, un toit, une pièce d’armure en cuir ou un feu de camp allumé
        à 3 blocs ou moins protègent du froid. À 100 % d’exposition, les
        claquements de dents attirent les infectés.
      </p>
      {#if idle && !status.enabled}<p>
          Ouvre Ground Zero pour déclencher une vague.
        </p>{/if}
    </div>
  {:else}
    <p class="advice">Cherche un toit, un feu ou le refuge.</p>
    <button class="quiet" aria-label="Gérer la vague de froid" onclick={manage}>
      Gérer <Icon name="chevron" size={15} />
    </button>
  {/if}
</section>

<style>
  .front {
    --ice: #a4e4ff;
    display: flex;
    gap: 8px 14px;
    align-items: center;
    flex-wrap: wrap;
    margin-bottom: 15px;
    padding: 10px 16px;
    border-radius: 12px;
    border: 1px solid #749fc15c;
    background:
      linear-gradient(105deg, #40779d44, transparent 75%), var(--surface2);
    color: var(--ice);
    font-size: 13px;
  }
  .warning {
    --ice: #ffd094;
    border-color: #ffbe7066;
  }
  .front > svg {
    flex-shrink: 0;
  }
  .forecast,
  .actions {
    display: flex;
    flex-wrap: wrap;
    align-items: baseline;
    gap: 3px 12px;
  }
  .forecast {
    flex: 1 1 260px;
  }
  h2 {
    color: inherit;
    font-size: 15px;
  }
  .time {
    color: var(--text);
  }
  [role='timer'] {
    font-weight: 700;
    font-variant-numeric: tabular-nums;
  }
  p {
    margin: 0;
    color: var(--soft);
  }
  .management {
    padding-block: 14px;
  }
  .actions {
    align-items: center;
  }
  button {
    font-size: 13px;
  }
  .quiet {
    gap: 5px;
    color: var(--ice);
    padding-inline: 5px;
  }
  .details {
    flex-basis: 100%;
    font-size: 12px;
    line-height: 1.6;
  }
  .details strong {
    color: var(--text);
  }
  .details p + p {
    margin-top: 4px;
  }
  @media (max-width: 910px) {
    .advice {
      display: none;
    }
  }
  @media (max-width: 660px) {
    .front {
      gap: 7px;
      padding: 10px;
      font-size: 12px;
    }
    .front > svg {
      width: 20px;
    }
    h2 {
      font-size: 14px;
    }
    .forecast {
      flex: 1 1 0;
      min-width: 0;
      display: block;
    }
    .actions {
      flex-basis: 100%;
      justify-content: space-between;
      order: 1;
    }
    .actions button {
      font-size: 12px;
      padding-inline: 7px;
    }
  }
</style>
