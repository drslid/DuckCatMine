<script lang="ts">
  import { modal } from './modal';
  import { untrack } from 'svelte';
  import { remaining, sampleAge, type BagFocus, type Monitor } from './biometrics';
  import SurvivalMonitor from './SurvivalMonitor.svelte';
  import { api, command, iconUrl } from './api';
  import Icon from './Icon.svelte';
  import SkinFigure from './SkinFigure.svelte';
  let {
    name,
    online,
    op = false,
    apocalypseInstalled,
    openGround,
    toast,
  }: {
    name: string; online: boolean; op?: boolean; toast: any;
    apocalypseInstalled: boolean;
    openGround: (focus: BagFocus | { player: string }) => void;
  } = $props();
  let tab = $state('profile'),
    details = $state<any>(null),
    error = $state(''),
    loading = $state(false),
    busy = $state(false),
    inv = $state('main'),
    slot = $state<any>(null),
    amount = $state(1),
    moving = $state<any>(null),
    choosingItem = $state(false),
    xp = $state(1),
    target = $state(''),
    gamemode = $state('survival'),
    roleConfirm = $state(false),
    reason = $state('');
  let Items = $state<any>(null),
    Skins = $state<any>(null),
    sequence = 0;
  let entries = $derived(details?.inventory?.[inv] || []);
  async function load() {
    if (!online) return;
    const id = ++sequence;
    loading = true;
    error = '';
    try {
      const result = await api(
        `/api/players/${name}/details?section=${tab === 'inventory' ? inv : 'none'}`,
      );
      if (id === sequence) {
        details = result;
        gamemode = result.status.gamemode;
        slot = null;
      }
    } catch (e) {
      if (id === sequence) error = e.message;
    } finally {
      if (id === sequence) loading = false;
    }
  }
  async function chooseTab(value) {
    tab = value;
    slot = null;
    moving = null;
    if (value === 'objects') Items = (await import('./Items.svelte')).default;
    else if (value === 'skins')
      Skins = (await import('./Skins.svelte')).default;
    else await load();
  }
  async function act(operation, extra = {}) {
    busy = true;
    try {
      await api('/api/players/live-action', 'POST', {
        player: name,
        operation,
        ...extra,
      });
      toast(`Modification appliquée à ${name}.`);
      await load();
    } catch (e) {
      toast(e.message, true);
      await load();
    } finally {
      busy = false;
    }
  }
  async function run(value) {
    busy = true;
    try {
      const r = await command(value);
      toast(r.result || 'Modification appliquée.');
      await load();
    } catch (e) {
      toast(e.message, true);
    } finally {
      busy = false;
    }
  }
  async function chooseSlot(item) {
    if (moving) {
      const from = moving;
      moving = null;
      if (from.slot !== item.slot)
        await act('swap', {
          slot: from.slot,
          rev: from.rev,
          targetSlot: item.slot,
          targetRev: item.rev,
        });
    } else {
      slot = item;
      amount = item.amount || 1;
    }
  }
  let header = $state<HTMLElement>();
  let revealed = false;
  let sample = $state.raw<Monitor | null>(null);
  let received = $state(0), now = $state(Date.now()), unavailable = $state(false);
  let request: AbortController | undefined;
  const age = $derived(sampleAge(sample, received, now));
  const fresh = $derived(age < 30 && !unavailable);
  const record = $derived(sample?.survivors?.find(p => p.name.toLowerCase() === name.toLowerCase()));
  const survivor = $derived(online && fresh ? record : null);
  const scenario = $derived(online && (!!record || !!details?.status?.scenario));
  const bags = $derived(fresh ? (sample?.bags ?? []).filter(b => remaining(b.secondsLeft, age) > 0) : []);

  // Mobile puts the roster above the profile. Wait for measurements before scrolling, once per selection.
  $effect(() => {
    if (revealed || !header || (apocalypseInstalled && !sample && !unavailable)) return;
    revealed = true;
    if (window.innerWidth <= 760) header.scrollIntoView({ block: 'start' });
  });

  async function poll() {
    if (!apocalypseInstalled || document.hidden) return;
    request?.abort();
    const current = request = new AbortController();
    const started = Date.now();
    try {
      const reading = await api('/api/apocalypse?monitor=' + encodeURIComponent(name), 'GET', undefined,
        AbortSignal.any([current.signal, AbortSignal.timeout(6000)]));
      if (current.signal.aborted) return;
      const previous = record;
      sample = reading;
      received = started;
      now = Date.now();
      unavailable = false;
      // Refresh the vanilla bridge only on a profile transition, never on every monitor tick.
      if (online && !reading.stale && previous && !record && !loading) void load();
    } catch {
      if (!current.signal.aborted) unavailable = true;
    } finally {
      if (request === current) request = undefined;
    }
  }

  $effect(() => {
    if (online) untrack(() => void load());
    else {
      ++sequence;
      details = null;
      slot = moving = null;
      choosingItem = loading = false;
      error = '';
      tab = 'profile';
    }
  });
  $effect(() => {
    if (!apocalypseInstalled) return;
    const resume = () => {
      now = Date.now();
      if (!document.hidden) void poll();
    };
    untrack(resume);
    const refresh = setInterval(() => { if (!request) void poll(); }, 5000);
    const clock = setInterval(() => { if (!document.hidden) now = Date.now(); }, 1000);
    document.addEventListener('visibilitychange', resume);
    return () => {
      request?.abort();
      document.removeEventListener('visibilitychange', resume);
      clearInterval(refresh);
      clearInterval(clock);
    };
  });
</script>

<div class="player-header" bind:this={header} class:monitoring={survivor && tab === 'profile'}>
  {#if !survivor || tab !== 'profile'}<div class="player-portrait">
    <SkinFigure src={`/api/skins/player-image/${name}`} />
  </div>{/if}
  <div class="identity">
    <p class="eyebrow">{online ? 'EN LIGNE' : 'HORS LIGNE'}</p>
    <h2>{name}</h2>
    <span class="pill"
      >{details?.status.op || op ? 'Administrateur Minecraft' : 'Joueur'}</span
    >
  </div>
  {#if survivor}
    <span class="location"><Icon name="pin" size={16} />
      <span>{survivor.sector}<small>X {survivor.x} · Y {survivor.y} · Z {survivor.z}</small></span>
    </span>
  {/if}
  <button
    class="icon-button push-right"
    title="Actualiser le joueur"
    onclick={() => { void load(); void poll(); }}
    disabled={loading || (!online && !apocalypseInstalled)}><Icon name="refresh" /></button
  >
</div>
<div class="segments player-tabs">
  {#each [['profile', 'Profil'], ['inventory', 'Inventaire'], ['objects', 'Objets'], ['skins', 'Skins']] as [id, label]}<button
      class:active={tab === id}
      disabled={!online && id !== 'profile' || id === 'objects' && scenario && !survivor}
      onclick={() => chooseTab(id)}>{label}</button
    >{/each}
</div>
{#if error}<div class="error" role="alert">
    {error}<button class="quiet" onclick={load}>Réessayer</button>
  </div>{/if}
{#if loading}<p class="muted" role="status">Lecture du joueur…</p>{/if}
{#if tab === 'profile'}
  {#if survivor}
    <SurvivalMonitor player={survivor} status={sample} {age} {toast} refresh={poll} />
  {:else if scenario}
    <p class="notice" role="status">Relevé de survie indisponible. Les interventions sont suspendues.</p>
  {:else if details?.status}<div class="player-vitals">
      <div>
        <Icon name="heart" /><strong
          >{Math.ceil(details.status.health / 2)}<small>
            / {Math.ceil(details.status.maxHealth / 2)}</small
          ></strong
        ><span>Cœurs</span>
      </div>
      <div>
        <Icon name="box" /><strong
          >{details.status.food}<small> / 20</small></strong
        ><span>Faim</span>
      </div>
      <div>
        <Icon name="shield" /><strong>{details.status.level}</strong><span
          >Niveau</span
        >
      </div>
    </div>
    <div class="inline wrap">
      <button class="secondary" disabled={busy} onclick={() => act('heal')}
        ><Icon name="heart" />Soigner</button
      ><button class="secondary" disabled={busy} onclick={() => act('feed')}
        >Nourrir</button
      ><button class="secondary" onclick={() => chooseTab('objects')}
        ><Icon name="box" />Donner un objet</button
      >
    </div>
    <div class="form-grid">
      <label
        >Mode de jeu<select bind:value={gamemode}
          ><option value="survival">Survie</option><option value="creative"
            >Créatif</option
          ><option value="adventure">Aventure</option><option value="spectator"
            >Spectateur</option
          ></select
        ></label
      ><button
        class="secondary align-end"
        disabled={busy}
        onclick={() => run(`gamemode ${gamemode} ${name}`)}>Appliquer</button
      >
    </div>
    <details class="disclosure">
      <summary>Expérience et téléportation</summary>
      <div class="inline">
        <label
          >Niveaux d’XP<input
            type="number"
            min="-1000"
            max="1000"
            bind:value={xp}
          /></label
        ><button
          class="secondary align-end"
          disabled={busy}
          onclick={() => act('xp', { levels: xp })}>Ajouter / retirer</button
        >
      </div>
      <form
        class="inline"
        onsubmit={(e) => {
          e.preventDefault();
          run(`tp ${name} ${target}`);
        }}
      >
        <input
          aria-label="Joueur de destination"
          bind:value={target}
          placeholder="Vers quel joueur ?"
          required
          pattern={'[A-Za-z0-9_]{3,16}'}
        /><button class="secondary">Téléporter</button>
      </form>
      <small class="muted"
        >Position : {details.status.world} · {details.status.x}, {details.status
          .y}, {details.status.z}</small
      >
    </details>{:else if !online}<p class="empty">
      Ce joueur est déconnecté. Il peut rejoindre la partie pour modifier son
      inventaire ou son apparence.
    </p>{/if}
  {#if !online && (unavailable || sample?.stale)}
    <p class="notice" role="status">Localisation des sacs indisponible. Ground Zero ne répond pas.</p>
  {/if}
  {#each bags as bag (bag.id)}
    <div class="recovery" class:guarded={bag.guarded}>
      <Icon name={bag.guarded ? 'skull' : 'bag'} size={24}/>
      <div>
        <strong>{bag.guarded ? 'Sac porté par un Revenant' : 'Sac au sol'} · {bag.items} objet{bag.items > 1 ? 's' : ''}</strong>
        <small>X {bag.x}{bag.y == null ? '' : ' · Y ' + bag.y} · Z {bag.z} · {remaining(bag.secondsLeft, age)} s restantes</small>
      </div>
      <button class="secondary" onclick={() => openGround({world: sample.world, epoch: sample.epoch, bagId: bag.id})}>
        <Icon name="map" size={16}/>Localiser le cadavre/sac
      </button>
    </div>
  {/each}
  <details class="disclosure">
    <summary>Permissions et accès</summary>
    <p>Les droits administrateur donnent accès aux commandes Minecraft.</p>
    {#if roleConfirm}<div class="confirmation">
        <p>{op ? 'Retirer' : 'Donner'} les droits administrateur de {name} ?</p>
        <div class="inline">
          <button
            class="primary"
            disabled={busy}
            onclick={async () => {
              await run(`${op ? 'deop' : 'op'} ${name}`);
              roleConfirm = false;
            }}>Confirmer</button
          ><button class="quiet" onclick={() => (roleConfirm = false)}
            >Annuler</button
          >
        </div>
      </div>{:else}<button
        class="secondary"
        onclick={() => (roleConfirm = true)}
        ><Icon name="shield" />{op
          ? 'Retirer les droits admin'
          : 'Passer administrateur'}</button
      >{/if}
    <div class="inline wrap">
      <button class="quiet" onclick={() => run(`whitelist add ${name}`)}
        >Autoriser sur le serveur</button
      ><button
        class="quiet"
        onclick={() => {
          if (confirm(`Retirer ${name} de la liste blanche ?`))
            run(`whitelist remove ${name}`);
        }}>Retirer de la liste blanche</button
      >
    </div>
    <details class="disclosure">
      <summary>Modération</summary><input
        aria-label="Motif de modération"
        maxlength="80"
        bind:value={reason}
        placeholder="Motif (facultatif)"
      />
      <div class="inline wrap">
        <button class="secondary" onclick={() => run(`kick ${name}`)}
          >Expulser</button
        ><button
          class="danger"
          onclick={() => {
            if (confirm(`Bannir ${name} ?`))
              run(`ban ${name}${reason ? ' ' + reason : ''}`);
          }}>Bannir</button
        ><button class="quiet" onclick={() => run(`pardon ${name}`)}
          >Débannir</button
        >
      </div>
    </details>
  </details>
{:else if tab === 'inventory'}
  <div class="segments">
    {#each [['main', 'Sac'], ['equipment', 'Équipement'], ['ender', 'Ender chest']] as [id, label]}<button
        class:active={inv === id}
        onclick={() => {
          inv = id;
          moving = null;
          load();
        }}>{label}</button
      >{/each}
  </div>
  <p class="muted">
    {scenario ? 'Inventaire Ground Zero en lecture seule.' : moving
      ? 'Choisis la case de destination pour déplacer ou échanger l’objet.'
      : 'Choisis une case pour modifier son contenu.'}
  </p>
  <div class="inventory-grid" class:equipment={inv === 'equipment'}>
    {#each inv === 'main' ? [...entries.slice(9), ...entries.slice(0, 9)] : entries as item}<button
        class="inventory-slot"
        class:selected={slot?.slot === item.slot}
        disabled={busy || scenario}
        aria-label={`${item.slot} : ${item.name || item.id || 'Vide'}`}
        title={`${item.slot} : ${item.name || item.id || 'Vide'}`}
        onclick={() => chooseSlot(item)}
        >{#if item.id}<img
            src={iconUrl(item.id)}
            alt={item.name || item.id}
          />{#if item.amount > 1}<b>{item.amount}</b>{/if}{:else}<span
            class="slot-empty">·</span
          >{/if}</button
      >{/each}
  </div>
  {#if slot && !scenario}<div class="slot-editor">
      <strong>{slot.name || slot.id || 'Case vide'}</strong>
      <div class="inline wrap">
        <label
          >Quantité<input
            type="number"
            min="1"
            max="64"
            bind:value={amount}
          /></label
        ><button
          class="secondary align-end"
          disabled={!slot.id || busy}
          onclick={() =>
            act('amount', { slot: slot.slot, rev: slot.rev, count: amount })}
          >Modifier</button
        ><button
          class="secondary align-end"
          onclick={async () => {
            Items = (await import('./Items.svelte')).default;
            choosingItem = true;
          }}>Choisir un objet</button
        ><button
          class="quiet align-end"
          disabled={!slot.id || busy}
          onclick={() => {
            moving = slot;
            slot = null;
          }}>Déplacer</button
        ><button
          class="danger align-end"
          disabled={!slot.id || busy}
          onclick={() => {
            if (confirm('Retirer cet objet de l’inventaire ?'))
              act('clear', { slot: slot.slot, rev: slot.rev });
          }}>Retirer</button
        >
      </div>
    </div>{/if}
{:else if tab === 'objects' && Items}
  {#if scenario}
    <div class="inline wrap">
      <h3>Comparer les armes</h3>
      <button class="secondary" disabled={!survivor} onclick={() => openGround({player: name})}>Donner un objet Ground Zero</button>
    </div>
  {/if}
  <Items player={name} {toast} {scenario} {apocalypseInstalled} />
{:else if tab === 'skins' && Skins}{#key scenario}<Skins player={name} {toast} {scenario} />{/key}
{/if}
{#if choosingItem && Items && !scenario}<div class="modal-backdrop" role="presentation">
    <div
      class="modal wide"
      use:modal={{ close: () => (choosingItem = false) }}
      role="dialog"
      aria-modal="true"
      aria-label="Choisir un objet pour cette case"
      tabindex="-1"
    >
      <div class="modal-heading">
        <h2>Choisir un objet</h2>
        <button
          class="icon-button"
          aria-label="Fermer le catalogue"
          onclick={() => (choosingItem = false)}><Icon name="close" /></button
        >
      </div>
      <Items
        {toast}
        select={async (id) => {
          choosingItem = false;
          await act('set', {
            slot: slot.slot,
            rev: slot.rev,
            item: id,
            count: amount,
          });
        }}
      />
    </div>
  </div>{/if}

<style>
  .player-header { flex-wrap: wrap; row-gap: 6px; }
  .player-header.monitoring { margin-bottom: 14px; }
  .monitoring .identity { display: flex; flex-wrap: wrap; gap: 5px 12px; align-items: center; min-width: 0; }
  .monitoring .eyebrow { color: var(--positive); margin: 0; }
  .monitoring h2 { order: -1; margin: 0; font: 36px/.95 var(--pixel); }
  .location, .recovery { display: flex; align-items: center; gap: 10px; }
  .location { color: var(--soft); font-size: 13px; margin-left: auto; }
  .location + button { margin-left: 0; }
  .location small, .recovery small { display: block; color: var(--muted); font-variant-numeric: tabular-nums; }
  .recovery { margin-block: 14px; background: var(--input); padding: 14px; border-left: 3px solid var(--accent); flex-wrap: wrap; }
  .guarded { border-color: #ff887f; color: #ffaaa1; }
  .recovery button { margin-left: auto; }
  .inventory-slot:disabled { opacity: 1; }
  @media(max-width: 760px) {
    .player-header { scroll-margin-top: 124px; }
    .monitoring h2 { font-size: clamp(24px, 7.5vw, 34px); }
    .location { order: 2; width: 100%; }
    .location small { display: inline; margin-left: 10px; }
    .location + button { margin-left: auto; }
    .monitoring .identity { max-width: calc(100% - 50px); }
    .monitoring .pill { display: none; }
    .recovery button { width: 100%; }
    .recovery { font-size: 12px; }
    .player-header.monitoring + .player-tabs { margin-bottom: 12px; }
  }
</style>
