<script lang="ts">
  import { onMount } from 'svelte';
  import { asset, api } from './api';
  import { compactMemory } from './health.js';
  import Icon from './Icon.svelte';
  import Sprite from './Sprite.svelte';

  let {
    status,
    online,
    health,
    navigate,
    openPlayer,
    installed,
    toast,
    connected,
  }: {
    status: any;
    online: string[];
    health: any;
    navigate: (page: string, sub?: string) => void;
    openPlayer: (name: string) => void;
    installed: boolean;
    toast: (text: string, error?: boolean) => void;
    connected: boolean;
  } = $props();

  let city = $state<any>(null);
  let copied = $state(false);
  let reset: ReturnType<typeof setTimeout>;
  const live = $derived(
    status.online && (connected || health.level !== 'unknown'),
  );
  const known = $derived(
    live && (!installed || (city?.installed && !city.stale)),
  );
  const names = $derived(
    new Set<string>((city?.survivors || []).map((s: any) => s.name)),
  );
  const inCity = $derived(online.filter((p) => names.has(p)));
  const scopes = $derived(
    installed ? ['server', 'val', 'zero'] : ['server', 'val'],
  );
  const titles = {
    val: 'Val d’Aube',
    zero: 'Ground Zero',
    server: 'Serveur complet',
  };
  const date = new Intl.DateTimeFormat('fr-FR', {
    day: 'numeric',
    month: 'short',
    hour: '2-digit',
    minute: '2-digit',
  });
  const metrics = $derived([
    {
      icon: 'player',
      title: 'Joueurs en ligne',
      value: live ? online.length : '—',
      suffix: '/ ' + (status.properties?.['max-players'] || '—'),
    },
    {
      icon: 'heart',
      title: 'Fluidité',
      value:
        live && health.tps != null
          ? health.tps.toLocaleString('fr', { maximumFractionDigits: 1 })
          : '—',
      suffix: 'TPS',
    },
    {
      icon: 'bolt',
      title: 'Processeur',
      value: live && health.cpu != null ? Math.round(health.cpu) : '—',
      suffix: '%',
    },
    {
      icon: 'crystal',
      title: 'Mémoire',
      value: live ? compactMemory(health.used) : '—',
      suffix: '/ ' + compactMemory(health.limit) + ' Gio',
    },
  ]);
  const address = $derived(status.address || location.hostname);
  async function copy() {
    try {
      await navigator.clipboard.writeText(address);
      copied = true;
      clearTimeout(reset);
      reset = setTimeout(() => (copied = false), 2100);
    } catch {
      toast('Copie manuelle de l’adresse ' + address);
    }
  }
  onMount(() => {
    let stopped = false;
    let timer: ReturnType<typeof setTimeout>;
    async function read() {
      if (stopped) return;
      if (installed && !document.hidden) {
        try {
          const data = await api('/api/apocalypse');
          if (!stopped) city = data;
        } catch {
          city = null;
        }
      }
      if (!stopped) timer = setTimeout(read, 8000);
    }
    read();
    return () => {
      stopped = true;
      clearTimeout(timer);
      clearTimeout(reset);
    };
  });
</script>

<div class="board">
  <header>
    <h1>Tableau de bord</h1>
    <button
      class="address"
      onclick={copy}
      aria-label={'Copier l’adresse ' + address}
      title="Copier l’adresse du serveur"
    >
      <span>{copied ? 'Adresse copiée' : address}</span><Icon
        name={copied ? 'check' : 'copy'}
        size={16}
      />
    </button>
  </header>
  <div class="lands" class:solo={!installed}>
    {#each installed ? ['val', 'zero'] : ['val'] as key}
      {@const zero = key === 'zero'}
      {@const count = zero ? inCity.length : online.length - inCity.length}
      <article class="realm" class:zero>
        <img src={asset(key + '.webp')} alt="" fetchpriority="high" />
        <div class="flag">
          <i class:on={known && (!zero || city?.enabled)}
          ></i>{!status.observedAt
            ? 'Connexion…'
            : !live
              ? 'Hors ligne'
              : !known
                ? 'À vérifier'
                : zero && !city?.enabled
                  ? 'En pause'
                  : zero
                    ? 'Survie horrifique'
                    : 'Survie classique'}
        </div>
        <div class="place">
          <h2>{titles[key]}</h2>
          <div class="realm-info">
            <Icon name="users" size={17} />{known ? count : '—'}
            {zero ? 'survivant' : 'joueur'}{known && count > 1 ? 's' : ''}
            <i></i>
            {#if zero}<Icon name="skull" size={16} />{known
                ? (city?.infectedTotal ?? 0)
                : '—'} infectés
            {:else}<Icon name="map" size={16} />3 dimensions{/if}
          </div>
          <div class="realm-links">
            <button
              class="enter"
              onclick={() => navigate(zero ? 'apocalypse' : 'world')}
              aria-label={'Gérer ' + titles[key]}
              >Gérer <Icon name="arrow" size={17} /></button
            >
            <button
              class="vault"
              onclick={() => navigate('backups', key)}
              aria-label={'Sauvegardes de ' + titles[key]}
              ><Sprite name="chest" size={21} />Sauvegardes</button
            >
          </div>
        </div>
      </article>
    {/each}
  </div>
  <div class="vitals">
    {#each metrics as metric, i}
      <button
        onclick={() =>
          i === 0 ? navigate('players') : navigate('settings', 'performance')}
      >
        <Sprite name={metric.icon} size={29} player="Alex" />
        <span
          ><small>{metric.title}</small><strong
            >{metric.value} <em>{metric.suffix}</em></strong
          ></span
        >
      </button>
    {/each}
  </div>
  <div class="columns">
    <article class="card">
      <div class="title">
        <h2>Joueurs en ligne</h2>
        <button onclick={() => navigate('players')}
          >Tous les joueurs <Icon name="arrow" size={15} /></button
        >
      </div>
      {#if live && online.length}
        {#each online as p}
          <button class="entry" onclick={() => openPlayer(p)}
            ><Sprite name="player" player={p} size={32} /><b>{p}</b>
            <span class:red={known && names.has(p)}
              >{known
                ? names.has(p)
                  ? titles.zero
                  : titles.val
                : 'En ligne'}</span
            ><Icon name="chevron" size={16} /></button
          >
        {/each}
      {:else}
        <div class="off">
          <img src={asset('logo.svg')} alt="" width="42" height="42" />
          <div>
            <b>{live ? 'Aucun joueur connecté' : 'Présences indisponibles'}</b>
            <small
              >{live
                ? 'Invite un ami depuis la liste des joueurs.'
                : 'En attente de la réponse du serveur.'}</small
            >
          </div>
        </div>
      {/if}
    </article>
    <article class="card">
      <div class="title">
        <h2>Dernières sauvegardes</h2>
        <button onclick={() => navigate('backups')}
          >Historique <Icon name="arrow" size={15} /></button
        >
      </div>
      {#if status.backupWarning}<p class="error">{status.backupWarning}</p>{/if}
      {#each scopes as scope}
        {@const last = status.backups?.find(
          (s: any) => (s.scope || 'server') === scope,
        )}
        <button class="entry" onclick={() => navigate('backups', scope)}>
          <Sprite name={scope === 'server' ? 'chest' : scope} size={25} /><b
            >{titles[scope]}</b
          >
          <span
            >{last ? date.format(new Date(last.at)) : 'Créer une copie'}</span
          ><Icon name="chevron" size={16} />
        </button>
      {/each}
    </article>
  </div>
</div>

<style>
  .board {
    display: grid;
    gap: 22px;
    grid-template-columns: 100%;
  }
  header,
  .title,
  .realm-links,
  .realm-info,
  .flag,
  .entry,
  .off,
  .address {
    display: flex;
    align-items: center;
  }
  header,
  .title {
    justify-content: space-between;
    gap: 10px;
    flex-wrap: wrap;
  }
  h1 {
    font-size: clamp(26px, 2.4vw, 36px);
    font-weight: 780;
    letter-spacing: -0.045em;
  }
  .address {
    max-width: 100%;
    border: 1px solid var(--border);
    font-size: 13px;
    font-weight: 600;
    gap: 13px;
    color: var(--soft);
    background: var(--surface);
    padding: 8px 13px;
  }
  .address span {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
    user-select: all;
  }
  .address :global(svg) {
    color: var(--accent);
  }
  .lands,
  .columns {
    display: grid;
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: 20px;
  }
  .solo {
    grid-template-columns: 100%;
  }
  .realm {
    position: relative;
    isolation: isolate;
    overflow: hidden;
    border-radius: 17px;
    background: #19322f;
    display: flex;
    flex-direction: column;
    justify-content: space-between;
    min-height: clamp(315px, 24.5vw, 397px);
    --realm: #85f3bd;
    --glow: #43bc8b;
    --base: #0a1a1f;
  }
  .zero {
    --realm: #ff8b7b;
    --glow: #de4d52;
    --base: #200e19;
    background: #361521;
  }
  .realm img,
  .realm:after,
  .realm:before {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
  }
  .realm img {
    object-fit: cover;
    object-position: 53% center;
    z-index: -3;
    transition: transform 0.65s ease;
  }
  .realm:after {
    content: '';
    border-radius: inherit;
    box-shadow: inset 0 0 0 1px #fff3;
  }
  .realm:before {
    content: '';
    z-index: -1;
    background:
      linear-gradient(
        0deg,
        var(--base) 1%,
        color-mix(in srgb, var(--base) 83%, transparent) 25%,
        transparent 65%
      ),
      linear-gradient(40deg, #060d18b8, transparent 58%);
  }
  @media (prefers-reduced-motion: no-preference) and (hover: hover) {
    .realm:has(.enter:hover) img {
      transform: scale(1.045);
    }
  }
  .flag {
    margin: 18px;
    align-self: start;
    gap: 8px;
    font-size: 12px;
    line-height: 1;
    font-weight: 680;
    letter-spacing: 0.01em;
    color: white;
    background: #060d19cb;
    border: 1px solid #ffffff36;
    border-radius: 7px;
    padding: 9px 11px;
    backdrop-filter: blur(8px);
  }
  .flag i {
    width: 7px;
    height: 7px;
    border-radius: 50%;
    background: #c9bdd0;
  }
  .flag .on {
    background: var(--realm);
    box-shadow: 0 0 8px var(--glow);
  }
  .place {
    padding: 0 clamp(18px, 2vw, 30px) 25px;
    color: white;
  }
  .place h2 {
    font: 400 clamp(50px, 4.7vw, 72px)/0.95 var(--pixel);
    letter-spacing: 0.005em;
    text-shadow:
      0 0.06em #0e1624,
      0 3px 14px #040817b3;
  }
  .realm-info {
    gap: 7px;
    font-size: 13px;
    font-weight: 620;
    line-height: 20px;
    margin-top: 8px;
    text-shadow: 0 2px 6px #000;
  }
  .realm-info i {
    height: 13px;
    width: 1px;
    background: #fff6;
    margin: 0 6px;
  }
  .realm-info :global(svg) {
    color: var(--realm);
  }
  .realm-links {
    gap: 10px;
    margin-top: 22px;
  }
  .realm-links button {
    font-size: 14px;
    font-weight: 760;
    min-height: 42px;
    border-radius: 8px;
  }
  .enter {
    background: var(--realm);
    color: #111b26;
    gap: 16px;
    padding: 8px 21px;
    box-shadow:
      inset 0 2px #ffffff45,
      0 3px color-mix(in srgb, var(--glow) 70%, black);
  }
  .vault {
    color: white;
    background: #1015248a;
    border-color: #ffffff48;
  }
  .enter:hover:not(:disabled) {
    background: color-mix(in srgb, var(--realm) 80%, white);
  }
  .vault:hover:not(:disabled) {
    background: #233248;
  }
  .vitals {
    display: grid;
    grid-template-columns: repeat(4, 1fr);
    background: var(--surface);
    padding: 15px 0;
    border-radius: 14px;
    border: 1px solid var(--border);
  }
  .vitals button {
    position: relative;
    gap: 17px;
    justify-content: flex-start;
    text-align: left;
    padding: 4px clamp(15px, 2vw, 32px);
  }
  .vitals button + button:before {
    content: '';
    position: absolute;
    left: 0;
    height: 72%;
    border-left: 1px solid var(--border);
  }
  .vitals small,
  .off small {
    display: block;
    color: var(--muted);
    font-size: 13px;
    font-weight: 530;
  }
  .vitals strong {
    display: block;
    font-size: 24px;
    line-height: 1.28;
    margin-top: 3px;
    letter-spacing: -0.8px;
    font-weight: 740;
    font-variant-numeric: tabular-nums;
  }
  em {
    font-size: 15px;
    font-style: normal;
    color: var(--muted);
    letter-spacing: 0;
    font-weight: 500;
  }
  .card {
    padding: 15px 23px 10px;
  }
  .title {
    margin-bottom: 6px;
    gap: 4px;
  }
  .title button {
    color: var(--accent);
    font-weight: 620;
    font-size: 12px;
    padding: 5px 0;
  }
  .entry {
    width: 100%;
    gap: 13px;
    padding: 10px 0;
    min-height: 53px;
    border-top: 1px solid var(--border);
    border-radius: 0;
    font-size: 14px;
  }
  .entry b {
    font-weight: 630;
    overflow-wrap: anywhere;
    min-width: 0;
    text-align: left;
  }
  .entry span {
    margin-left: auto;
    color: var(--muted);
    font-size: 13px;
    text-align: right;
  }
  .entry :global(svg:last-child) {
    color: var(--muted);
  }
  .entry span.red {
    color: #ffa097;
  }
  .off {
    min-height: 135px;
    justify-content: center;
    gap: 16px;
  }
  .off small {
    margin-top: 5px;
  }
  @media (max-width: 1110px) {
    .realm-links button {
      font-size: 13px;
      padding: 8px 13px;
    }
    .vitals button {
      gap: 10px;
      padding: 5px 11px;
    }
    .vitals small {
      font-size: 12px;
    }
    .vitals strong {
      font-size: 20px;
    }
    em {
      font-size: 13px;
    }
    .card {
      padding: 13px 15px;
    }
    .entry {
      gap: 8px;
    }
    .entry span {
      font-size: 12px;
    }
  }
  @media (max-width: 735px) {
    .board,
    .lands,
    .columns {
      gap: 15px;
    }
    .lands,
    .columns {
      grid-template-columns: 100%;
    }
    .vitals {
      grid-template-columns: repeat(2, 1fr);
      padding: 8px 0;
      row-gap: 4px;
    }
    .vitals button:nth-child(odd):before {
      content: none;
    }
    .realm {
      min-height: 255px;
    }
    .flag {
      margin: 13px;
      font-size: 11px;
    }
    .place {
      padding: 0 17px 18px;
    }
    .realm-links {
      margin-top: 16px;
    }
    .realm-info {
      margin-top: 5px;
    }
    .address {
      font-size: 12px;
      padding: 6px 10px;
      min-height: 34px;
    }
    .off {
      min-height: 95px;
    }
  }
  @media (max-width: 390px) {
    .realm-links button {
      padding: 6px 10px;
      gap: 7px;
    }
    .vitals button {
      gap: 6px;
      padding: 6px;
    }
    .vitals button :global(svg) {
      width: 21px;
    }
    .entry {
      font-size: 13px;
    }
    .realm-info {
      font-size: 12px;
      gap: 5px;
    }
    em {
      font-size: 11px;
    }
  }
</style>
