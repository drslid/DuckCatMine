<script lang="ts">
  import Icon from './Icon.svelte';
  let { status, management, pending, countdown, ask, manage, settings }: {
    status: any;
    management: boolean;
    pending: boolean;
    countdown: string;
    ask: (intent: any) => void;
    manage: () => void;
    settings: () => void;
  } = $props();

  const sky = $derived(status.atmosphere);
  const idle = $derived(sky.phase === 'idle');
  const warning = $derived(sky.phase === 'warning');
  const occupied = $derived(status.cold && status.cold.phase !== 'idle');
  const events = [
    { id: 'eclipse', label: 'Nuit d’éclipse', detail: 'Nuit et brouillard dehors. Visibilité normale dans les bâtiments et le métro. Garde une lampe pour les tunnels sombres.' },
    { id: 'rain', label: 'Pluie contaminée', detail: 'Un toit ou un véhicule protège de la pluie. L’eau à ciel ouvert reste contaminée.' },
    { id: 'migration', label: 'Horde migratoire', detail: '32 Errants traversent la ville. Le bruit et la lumière les attirent.' },
  ];
  const march = $derived(sky.kind === 'migration' && !warning);
  function confirm(event?: typeof events[number]) {
    const stop = warning ? 'Annuler le préavis' : 'Arrêter l’événement';
    ask({
      action: 'atmosphere',
      value: event?.id ?? 'stop',
      phase: sky.phase,
      kind: sky.kind,
      title: event ? 'Annoncer « ' + event.label + ' » ?' : stop + ' ?',
      description: event
        ? 'Les survivants auront 20 secondes pour se préparer. ' + event.detail
        : warning ? 'L’alerte disparaîtra immédiatement.'
          : march ? 'La colonne disparaîtra. Les Errants déjà sortis des rangs resteront en ville.'
          : sky.kind === 'rain' ? 'La pluie cessera. L’eau déjà prélevée devra toujours être purifiée.'
          : 'La visibilité extérieure et les lampadaires reviendront à leur état normal.',
    });
  }
</script>

{#snippet panorama(kind: string)}
  <svg viewBox="0 0 112 32" preserveAspectRatio="xMidYMid slice" shape-rendering="crispEdges" aria-hidden="true">
    <path d="M0 0H112V32H0Z" fill="currentColor" opacity=".19" />
    <path d="M0 7H112V32H0Z" fill="currentColor" opacity=".15" />
    <path d="M0 13H112V32H0Z" fill="currentColor" opacity=".3" />
    <path d="M0 19H112V32H0Z" fill="currentColor" opacity=".4" />
    {#if kind === 'rain'}
      <path d="M0 0H112V6H87V8H72V5H51V9H38V7H16V10H0Z" fill="#101e26"/>
      <path d="M61 1H67V4H64V7H61V11H66V13H63V16H60V19H57V16H59V13H54V10H57V7H59V4H61Z" fill="#dbffbf"/>
    {:else}
      <path d="M50 4H62V6H65V9H67V20H65V23H62V25H50V23H47V20H45V9H47V6H50Z" fill="#fff3cd"/>
      {#if kind === 'eclipse'}
        <path d="M51 4H61V6H64V9H66V19H64V22H61V24H51V22H48V19H46V9H48V6H51Z" fill="#181327"/>
        <path d="M16 5H17V6H16ZM33 8H34V9H33ZM73 5H74V6H73ZM89 12H90V13H89Z" fill="white"/>
      {/if}
    {/if}
    <path d="M0 15H20V11H24V9H32V18H37V16H42V23H74V12H81V10H84V15H90V18H112V32H0Z" fill="#171526" opacity=".56"/>
    <path d="M0 11H9V14H14V21H18V13H23V22H28V17H35V25H78V20H83V23H87V16H94V7H99V4H100V7H105V18H112V32H0Z" fill="#10101a"/>
    <path d="M4 15H6V17H4ZM9 20H11V22H9ZM20 16H21V18H20ZM31 20H33V22H31ZM96 11H98V13H96ZM101 16H103V18H101ZM96 19H98V21H96Z" fill="currentColor"/>
    {#if kind === 'migration'}
      {#each [36,46,54,62,70] as x, i}
        <g transform={'translate(' + x + ' ' + (i % 2 ? 17 : 13) + ')'} fill="#100e16">
          <path d="M0 0H5V5H4V6H8V8H4V13H0V5H1V4H0Z"/>
          <path d="M3 2H5V3H3Z" fill="#ffb57d"/>
        </g>
      {/each}
    {:else if kind === 'rain'}
      {#each Array(48) as _, i}
        <path d="M0 0H1V3H0Z" transform={'translate(' + (i * 17 % 112) + ' ' + (i * 7 % 27) + ')'} fill="#c6ffce" opacity=".72"/>
      {/each}
    {:else}
      <path d="M0 18H42V20H83V22H13V21H0ZM54 25H91V24H112V28H54Z" fill="#d2c2ff" opacity=".45"/>
    {/if}
    <path d="M0 30H112V32H0Z" fill="currentColor" opacity=".4"/>
  </svg>
{/snippet}

<section class="weather" class:live={!idle} data-kind={sky.kind} aria-label="Événements atmosphériques">
  {#if idle}
    <header>
      <h2>Événements atmosphériques</h2>
      <button class="quiet" onclick={settings}><Icon name="settings" size={16}/>Réglages météo</button>
    </header>
    <p>{!status.enabled ? 'Ouvre Ground Zero pour annoncer un événement.'
      : occupied ? 'Termine la vague de froid avant de lancer une autre alerte.'
      : (sky.automatic ? 'Tirage automatique en phase d’indices.' : 'Déclenchement manuel.') + ' Préavis de 20 secondes.'}</p>
    <div class="choices">
      {#each events as event}
        {@const blocked = event.id === 'migration' && !sky.canMarch}
        <button data-kind={event.id} aria-label={'Annoncer ' + event.label}
          disabled={pending || !status.enabled || occupied || blocked} onclick={() => confirm(event)}>
          {@render panorama(event.id)}
          <span>
            <strong>{event.label}</strong>
            <b>{event.id === 'migration' ? (sky.routeLength || 1200).toLocaleString('fr') + ' blocs' : status.settings?.[event.id + '-seconds'] + ' s'}</b>
          </span>
          <small>{blocked && !occupied && status.enabled
            ? (status.extractions?.length ? 'Attends la fin de l’extraction pour lancer une migration.'
              : 'Il faut un survivant près d’une avenue praticable et 32 places d’Errants libres.')
            : event.detail}</small>
        </button>
      {/each}
    </div>
  {:else}
    {@render panorama(sky.kind)}
    <div class="report">
      <header>
        <h2 aria-live="polite">{sky.label}</h2>
        {#if march}
          <b>{sky.progress} % · {sky.count} en marche</b>
        {:else}
          <b>{warning ? 'Début dans' : 'Fin dans'} <span role="timer">{countdown}</span></b>
        {/if}
      </header>
      {#if march}
        <div class="route">{sky.route}<progress max="100" value={sky.progress} aria-label="Progression de la horde"></progress></div>
      {/if}
      <p>{sky.hint}</p>
    </div>
    {#if management}
      <button class="secondary" disabled={pending} onclick={() => confirm()}>{warning ? 'Annuler le préavis' : 'Arrêter l’événement'}</button>
    {:else}
      <button class="quiet" onclick={manage}>Gérer <Icon name="arrow" size={16}/></button>
    {/if}
  {/if}
</section>

<style>
  .weather {
    background: var(--surface2);
    border: 1px solid #988c9b50;
    border-radius: 12px;
    margin-bottom: 15px;
    padding: 14px 16px 16px;
    color: var(--text);
    font-size: 13px;
    container-type: inline-size;
  }
  header, .choices button span, .route, .live {
    display: flex;
    align-items: center;
    gap: 6px 12px;
    flex-wrap: wrap;
  }
  header, .choices button span { justify-content: space-between; }
  h2 { margin: 0; font-size: 17px; color: var(--text); }
  p { color: var(--soft); margin: 4px 0 0; line-height: 1.45; }
  [data-kind='migration'] { --tone: #ffa174; }
  [data-kind='eclipse'] { --tone: #c1a8ff; }
  [data-kind='rain'] { --tone: #86e7b0; }
  .choices {
    margin-top: 12px;
    display: grid;
    gap: 12px;
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .choices button {
    display: flex;
    flex-direction: column;
    text-align: left;
    white-space: normal;
    gap: 6px;
    align-items: stretch;
    justify-content: flex-start;
    border-radius: 8px;
    border: 1px solid color-mix(in srgb, var(--tone) 35%, transparent);
    background: #100f17;
    overflow: hidden;
    padding: 0 0 12px;
    color: var(--tone);
  }
  .choices button:disabled { opacity: .76; }
  .choices button:enabled:hover, .choices button:focus-visible { border-color: var(--tone); background: #211e28; }
  .choices button span, small { margin-inline: 12px; }
  .choices button span { margin-top: 4px; font-size: 15px; }
  small { font-size: 13px; font-weight: 400; line-height: 1.45; color: #d3ced8; }
  svg { display: block; width: 100%; aspect-ratio: 112 / 32; color: var(--tone); }
  .live { padding: 12px 16px; border-color: color-mix(in srgb, var(--tone) 48%, transparent); }
  .live svg { width: 164px; border-radius: 4px; }
  .live header { justify-content: flex-start; }
  .report { flex: 1 1 300px; }
  b { font-size: 13px; color: var(--tone); font-variant-numeric: tabular-nums; }
  .route { margin-top: 5px; }
  progress { accent-color: var(--tone); flex: 1 1 80px; height: 6px; min-width: 0; }
  @container (max-width: 660px) {
    .choices { grid-template-columns: 1fr; gap: 8px; }
    .choices button { padding-bottom: 9px; gap: 2px; }
    .choices button svg { height: 62px; }
    .live svg { width: 100%; max-height: 64px; }
  }
</style>
