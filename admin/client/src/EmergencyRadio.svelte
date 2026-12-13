<script lang="ts">
  import { onMount } from 'svelte';
  import { api, demo, fold } from './api';
  import { signals, radioBlock, broadcastLimit, validateBroadcast, type Radio, type Signal } from './emergency-radio';
  import Icon from './Icon.svelte';
  let { radio, active, toast, category = $bindable('') }: {
    radio?: Radio;
    category?: Signal | '';
    active: boolean;
    toast: (message: string, error?: boolean) => void;
  } = $props();

  const time = new Intl.DateTimeFormat('fr', { hour: '2-digit', minute: '2-digit', second: '2-digit' });
  let query = $state('');
  let text = $state('');
  let busy = $state(false);
  let feed: HTMLDivElement;
  let scrolled = $state(false);
  const blocked = $derived(radioBlock(radio));
  const status = $derived(!radio ? 'Connexion…' : !radio.available ? 'Indisponible' : radio.stale ? 'Hors ligne'
    : !radio.enabled ? 'En pause' : demo ? 'Démo' : 'En direct');
  const draft = $derived(validateBroadcast(text));
  const search = $derived(fold(query.trim()));
  const visible = $derived((radio?.events ?? []).filter(({signal, text}) =>
    Object.hasOwn(signals, signal) && (!category || signal === category)
      && fold(signals[signal].label + ' ' + text).includes(search)));

  function latest() {
    if (feed) feed.scrollTop = 0;
  }
  function reset() {
    query = '';
    category = '';
    latest();
  }
  $effect(() => {
    // Open the unfiltered feed for notification clicks, without losing the draft.
    if (!active) reset();
  });
  onMount(() => {
    // When the feed is already open, a push click must also reveal a filtered-out siege or drop.
    function reveal(event: MessageEvent) {
      if (event.data?.type === 'open-radio') reset();
    }
    navigator.serviceWorker?.addEventListener('message', reveal);
    return () => navigator.serviceWorker?.removeEventListener('message', reveal);
  });
  async function send(event: SubmitEvent) {
    event.preventDefault();
    if (!active || busy || blocked || !draft.length || draft.error) return;
    busy = true;
    try {
      const reply = await api('/api/chat/send', 'POST', { message: text.trim(), mode: 'broadcast' });
      text = '';
      reset();
      toast(reply.result || 'Annonce diffusée dans Ground Zero.');
    } catch (error) {
      toast(error.message, true);
    } finally {
      busy = false;
    }
  }
</script>

<section class="band" hidden={!active} aria-label="Fréquence radio d’urgence">
  <header>
    <div class="station">
      <svg viewBox="0 0 62 32" width="79" aria-hidden="true" shape-rendering="crispEdges">
        <path fill="#583544" d="M0 29h3v-8h5v-6h5v9h4v-4h3v7h20v-6h5v-3h4v-4h5v10h4v4h4v4H0z"/>
        <path fill="#dd705b" d="M5 23h2v2H5zm5-5h1v2h-1zm40 1h2v1h-2zm-6 7h3v1h-3z"/>
        <path fill="#e6c6bf" d="M18 30h3v-4h2v-6h2v-6h2v-4h2v5h2v5h2v6h2v4h3v2H18zm7-10h6v-2h-6zm1 3v2h4v-2zm-2 6h8v-2h-8z" fill-rule="evenodd"/>
        <path fill="#ff755f" d="M26 5h4v5h-4zM15 4h2v7h-2zm2-3h2v3h-2zm0 10h2v3h-2zm4-6h2v5h-2zm12 0h2v5h-2zm6-1h2v7h-2zm-2-3h2v3h-2zm0 10h2v3h-2z"/>
        <path fill="#ffefbc" d="M27 6h2v2h-2z"/>
      </svg>
      <h2>Ground Zero</h2>
      <span class:offline={!!blocked} role="status">{status}</span>
    </div>
    <div class="filters chat-compose">
      <label>
        <Icon name="search" size={16} />
        <input type="search" aria-label="Rechercher un signal" bind:value={query}
          oninput={latest} placeholder="Chercher…" />
      </label>
      <select aria-label="Filtrer par événement" bind:value={category} onchange={latest}>
        <option value="">Tous les signaux</option>
        {#each Object.entries(signals) as [id, info]}
          <option value={id}>{info.label}</option>
        {/each}
      </select>
    </div>
  </header>

  <div class="timeline">
    <div class="signals" role="log" aria-label="Journal des signaux" aria-relevant="additions" bind:this={feed} onscroll={() => scrolled = feed.scrollTop > 100}>
      {#each visible as event (event.id)}
        {@const info = signals[event.signal]}
        <div class="signal" style:--tone={info.color} class:announcement={event.signal === 'broadcast'}>
          <span><Icon name={info.icon} size={19} /></span>
          <strong>{info.label}</strong>
          <time datetime={new Date(event.at).toISOString()} title={new Date(event.at).toLocaleString('fr')}>
            {time.format(event.at)}
          </time>
          <p>{event.text}</p>
        </div>
      {:else}
        <div class="silence">
          <Icon name="sound" size={24} />
          {#if search || category}
            <p>Aucun signal ne correspond à ces filtres.</p>
            <button class="secondary" onclick={reset}>Effacer les filtres</button>
          {:else}
            <p>Aucun signal reçu.</p>
          {/if}
        </div>
      {/each}
    </div>
    {#if scrolled}
      <button class="latest" onclick={latest}>Derniers signaux ↑</button>
    {/if}
  </div>

  <form class="chat-compose broadcast" onsubmit={send}>
    <div id="broadcast-help" class:problem={!!draft.error || !!blocked}>
      <span role="status">{draft.error || blocked || (demo
        ? 'Démo sans envoi en jeu.'
        : 'Tous les survivants de Ground Zero entendront l’alerte.')}</span>
      <span>{draft.length}/{broadcastLimit}</span>
    </div>
    <input aria-label="Annonce radio pour Ground Zero" aria-describedby="broadcast-help"
      aria-invalid={!!draft.error} bind:value={text} placeholder="Annonce…" required
      disabled={busy || !!blocked} autocomplete="off" enterkeyhint="send" />
    <button class="primary" disabled={busy || !!blocked || !!draft.error || !draft.length}>
      <Icon name="sound" size={17} />{busy ? 'Envoi…' : 'Broadcast Radio'}
    </button>
  </form>
</section>

<style>
  .band {
    --surface: #231d27;
    --input: #1b151f;
    --border: #47343f;
    --muted: #c2abb6;
    --accent: #ff887b;
    --hover: #3b2b35;
    --soft: #eddae0;
    --text: #fff3ef;
    flex: 1;
    min-height: 0;
    display: flex;
    flex-direction: column;
    background: var(--surface);
    color: var(--text);
  }
  .band[hidden] { display: none; }
  header {
    display: flex;
    flex-wrap: wrap;
    justify-content: space-between;
    align-items: center;
    background: linear-gradient(115deg, #432533, var(--surface) 52%);
    border-bottom: 1px solid var(--border);
    gap: 12px;
    padding: 14px 18px;
  }
  .station, .filters { display: flex; align-items: center; gap: 12px; }
  .station h2 { font: 30px/1 var(--pixel); }
  .station span { display: flex; align-items: center; gap: 6px; color: var(--positive); font-size: 12px; font-weight: 700; }
  .station .offline { color: var(--muted); }
  .station span::before { content: ''; width: 7px; height: 7px; background: currentColor; box-shadow: 0 0 0 3px #ffffff0f; }
  .filters {
    flex: 1 1 320px;
    max-width: 470px;
    min-width: 0;
    background: transparent;
    border: 0;
    padding: 0;
  }
  .filters label { position: relative; flex: 1; min-width: 0; justify-content: center; }
  .filters :global(svg) { position: absolute; left: 10px; color: var(--muted); pointer-events: none; }
  .filters input { padding-left: 32px; font-weight: 400; }
  select { width: 165px; }
  .timeline { position: relative; flex: 1; min-height: 0; }
  .signals {
    height: 100%;
    overflow-y: auto;
    overscroll-behavior: contain;
    scrollbar-gutter: stable;
    background: var(--input);
  }
  .signal {
    display: grid;
    grid-template-columns: 35px 130px 1fr auto;
    align-items: center;
    column-gap: 12px;
    padding: 10px 20px;
    border-bottom: 1px solid #ffffff0f;
    border-left: 3px solid var(--tone);
    color: var(--tone);
  }
  .signal.announcement { background: #ff887b0e; }
  .signal span {
    display: grid;
    place-items: center;
    height: 35px;
    background: color-mix(in srgb, currentColor 11%, transparent);
    border-radius: 9px;
  }
  .signal strong { font-size: 13px; }
  .signal time {
    grid-area: 1 / -2;
    font-variant-numeric: tabular-nums;
    color: var(--muted);
    font-size: 12px;
  }
  .signal p { color: var(--soft); overflow-wrap: anywhere; }
  .signal.announcement p { font-weight: 700; color: var(--text); }
  .latest {
    position: absolute;
    top: 8px;
    left: 50%;
    translate: -50%;
    white-space: nowrap;
    background: var(--surface);
    border: 1px solid var(--border);
    box-shadow: 0 4px 12px #0006;
    font-size: 12px;
  }
  .silence {
    min-height: 100%;
    text-align: center;
    display: grid;
    justify-items: center;
    align-content: center;
    gap: 8px;
    color: var(--muted);
    padding: 16px;
  }
  .broadcast { display: grid; grid-template-columns: 1fr auto; gap: 8px 10px; }
  #broadcast-help {
    grid-column: 1/-1;
    display: flex;
    justify-content: space-between;
    gap: 12px;
    font-size: 12px;
    color: var(--soft);
    font-variant-numeric: tabular-nums;
  }
  #broadcast-help.problem { color: var(--accent); }
  .broadcast .primary { width: auto; font-size: 13px; }
  .broadcast .primary:hover:not(:disabled) { background: #ffad95; }
  @container (max-width: 710px) {
    header { padding: 10px; gap: 8px; }
    .filters { max-width: none; }
    .station { flex: 1 0 100%; gap: 8px; }
    .station h2 { font-size: 26px; }
    .station span { margin-left: auto; margin-right: 5px; }
    .station svg { width: 52px; }
    .signal {
      grid-template-columns: 32px 1fr auto;
      gap: 2px 10px;
      padding: 10px 12px;
      align-items: start;
    }
    .signal span { grid-row: span 2; height: 32px; }
    .signal p { grid-column: 2/-1; font-size: 13px; }
    .signal time { font-size: 11px; }
    .filters input, .broadcast input { font-size: 16px; }
    .filters select { width: min(48%, 165px); padding: 8px 4px; font-size: 13px; }
  }
  @container (max-width: 420px) {
    .filters { gap: 6px; }
    .filters input { padding-right: 2px; }
    .broadcast { gap: 6px; }
    .broadcast .primary { font-size: 12px; padding: 6px; gap: 5px; }
    #broadcast-help { font-size: 11px; }
  }
  :global([data-chat-keyboard='true']) .station,
  :global([data-chat-keyboard='true']) header:not(:focus-within),
  :global([data-chat-keyboard='true']) header:focus-within ~ form { display: none; }
</style>
