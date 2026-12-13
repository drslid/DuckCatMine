<script module lang="ts">
  type Topics = { chat: boolean; drop: boolean; siege: 'off' | 'team' | 'all' };
  let demoPreferences: Topics | null = null;
</script>

<script lang="ts">
  import { onMount } from 'svelte';
  import { api, demo } from './api';
  import Icon from './Icon.svelte';
  let {
    toast,
    playerCode,
  }: {
    toast: (message: string, error?: boolean) => void;
    playerCode?: string;
  } = $props();

  // An empty code is the public screen opened from an installed PWA.
  const player = $derived(playerCode !== undefined);
  const standalone =
    matchMedia('(display-mode: standalone)').matches ||
    (navigator as any).standalone;
  const ios =
    /iPad|iPhone|iPod/.test(navigator.userAgent) ||
    (navigator.platform === 'MacIntel' && navigator.maxTouchPoints > 1);
  const unsupported = demo
    ? ''
    : ios && !standalone
      ? 'Dans Safari, utilise Partager puis Sur l’écran d’accueil. Ouvre ensuite l’icône DuckCatMine.'
      : !window.isSecureContext
        ? 'Une connexion HTTPS est nécessaire pour les notifications.'
        : !(
              'serviceWorker' in navigator &&
              'Notification' in window &&
              'PushManager' in window
            )
          ? 'Ce navigateur ne propose pas les notifications web.'
          : Notification.permission === 'denied'
            ? 'Autorise les notifications dans les réglages du navigateur, puis recharge la page.'
            : '';

  let registration: ServiceWorkerRegistration;
  let subscription: PushSubscription;
  let saved = $state<Topics | null>(null);
  let draft = $state<Topics>({ chat: false, drop: false, siege: 'off' });
  let input = $state('');
  let editingCode = $state(false);
  let busy = $state(false);
  let ready = $state(false);
  let error = $state('');
  const code = $derived(
    ((editingCode ? input : playerCode) || '')
      .replace(/[\s-]/g, '')
      .toLowerCase(),
  );
  const validCode = $derived(!player || /^[a-f0-9]{16}$/.test(code));
  const selected = $derived(draft.chat || draft.drop || draft.siege !== 'off');
  const changed = $derived(
    !saved ||
      saved.chat !== draft.chat ||
      saved.drop !== draft.drop ||
      saved.siege !== draft.siege,
  );
  const complete = $derived(player && !!saved);

  function load(topics: Topics | null) {
    saved = topics;
    draft = topics
      ? { ...topics }
      : player
        ? { chat: false, drop: true, siege: 'team' }
        : { chat: true, drop: false, siege: 'off' };
    ready = true;
  }
  async function inspect() {
    if (unsupported) return;
    if (demo) return load(player ? null : demoPreferences);
    error = '';
    busy = true;
    try {
      await navigator.serviceWorker.register('/sw.js');
      registration = await navigator.serviceWorker.ready;
      subscription = await registration.pushManager.getSubscription();
      // The endpoint may exist for another account, or have been removed on the server.
      if (subscription && !player && Notification.permission === 'granted') {
        const { topics } = await api('/api/push/preferences', 'POST', {
          endpoint: subscription.endpoint,
        });
        load(topics);
      } else load(null);
    } catch (e) {
      error = e.message;
    } finally {
      busy = false;
    }
  }

  async function save() {
    if (busy || !ready || !selected || !validCode || complete) return;
    busy = true;
    error = '';
    try {
      const topics: Topics = player
        ? {
            chat: false,
            drop: draft.drop,
            siege: draft.siege === 'team' ? 'team' : 'off',
          }
        : { ...draft };
      if (demo) {
        if (!player) demoPreferences = topics;
      } else {
        const permission =
          Notification.permission === 'granted'
            ? 'granted'
            : await Notification.requestPermission();
        if (permission !== 'granted')
          throw new Error(
            'Autorise les notifications dans les réglages du navigateur.',
          );
        if (!subscription) {
          const { publicKey } = await api(
            player ? '/api/push/player-config' : '/api/push/config',
          );
          const raw = atob(publicKey.replace(/-/g, '+').replace(/_/g, '/'));
          subscription = await registration.pushManager.subscribe({
            userVisibleOnly: true,
            applicationServerKey: Uint8Array.from(raw, (c) => c.charCodeAt(0)),
          });
        }
        await api(
          player ? '/api/push/player-subscribe' : '/api/push/subscribe',
          'POST',
          {
            subscription: subscription.toJSON(),
            topics,
            ...(player ? { code } : {}),
          },
        );
      }
      load(topics);
      input = '';
      if (!player)
        toast(
          demo
            ? 'Abonnement simulé dans la démo.'
            : 'Notifications enregistrées sur cet appareil.',
        );
    } catch (e) {
      error = e.message;
      if (player) editingCode = true;
    } finally {
      busy = false;
    }
  }

  async function disable() {
    busy = true;
    error = '';
    try {
      if (demo) demoPreferences = null;
      else {
        await api('/api/push/unsubscribe', 'POST', {
          endpoint: subscription.endpoint,
        });
        await subscription.unsubscribe();
        subscription = null;
      }
      load(null);
      toast(
        demo
          ? 'Simulation arrêtée.'
          : 'Notifications désactivées sur cet appareil.',
      );
    } catch (e) {
      error = e.message;
    } finally {
      busy = false;
    }
  }

  async function test(local = false) {
    busy = true;
    error = '';
    try {
      if (demo) {
        const sample =
          saved.siege !== 'off'
            ? 'Avant-poste assiégé'
            : saved.drop
              ? 'Ravitaillement au sol'
              : 'Nouveau message du chat';
        toast('Simulation · ' + sample);
      } else if (local) {
        await registration.showNotification('DuckCatMine', {
          body: 'L’affichage des notifications fonctionne.',
          icon: '/app-icon-192.png',
          data: { url: saved.chat ? '/#chat' : '/#radio' },
        });
        toast('Notification locale demandée.');
      } else {
        await api('/api/push/test', 'POST', {
          endpoint: subscription.endpoint,
        });
        toast('Notification transmise au service de cet appareil.');
      }
    } catch (e) {
      error = e.message;
    } finally {
      busy = false;
    }
  }
  onMount(() => {
    editingCode = !playerCode || !validCode;
    void inspect();
  });
</script>

<section class="notifications" aria-label="Notifications de cet appareil">
  {#if unsupported}
    <p>{unsupported}</p>
  {:else if complete}
    <div class="state on" role="status">
      <Icon name="check" size={18} />
      {demo ? 'Abonnement simulé.' : 'Alertes activées sur cet appareil.'}
    </div>
    <p>
      {saved.siege === 'team' && saved.drop
        ? 'Tu recevras les alertes de siège de ton équipe et les largages.'
        : saved.drop
          ? 'Tu recevras les alertes de largage.'
          : 'Tu recevras les alertes de siège de ton équipe.'}
    </p>
    <p>
      Pour ajouter un appareil ou modifier tes choix, demande un nouveau code
      avec <code>/apoc alertes</code>.
    </p>
  {:else if ready}
    <div class="state" class:on={!!saved} role="status">
      <Icon name="bell" size={17} />
      {demo
        ? 'Démo · aucune notification réelle'
        : saved
          ? 'Actives sur cet appareil'
          : 'Choisis tes alertes sur cet appareil'}
    </div>
    <form
      onsubmit={(e) => {
        e.preventDefault();
        void save();
      }}
    >
      {#if player && editingCode}
        <label>
          Code personnel à usage unique
          <input
            type="text"
            autocomplete="one-time-code"
            autocapitalize="off"
            spellcheck="false"
            maxlength="35"
            placeholder="0000 0000 0000 0000"
            bind:value={input}
            disabled={busy}
            aria-invalid={!!input && !validCode}
          />
          <small
            >Dans Minecraft, tape <code>/apoc alertes</code>. Le code de 16
            caractères est valable 10 minutes. Garde-le privé.</small
          >
          {#if input && !validCode}
            <small class="invalid" role="status"
              >Saisis 16 chiffres ou lettres de A à F.</small
            >
          {/if}
        </label>
      {/if}
      {#if !player}
        <label class="choice">
          <Icon name="chat" size={19} />
          <span>Chat<small>Messages des autres joueurs</small></span>
          <input type="checkbox" disabled={busy} bind:checked={draft.chat} />
        </label>
      {/if}
      <label class="choice">
        <Icon name="box" size={19} />
        <span>Largages<small>Quand la caisse touche le sol</small></span>
        <input type="checkbox" disabled={busy} bind:checked={draft.drop} />
      </label>
      {#if player}
        <label class="choice">
          <Icon name="siege" size={19} />
          <span
            >Sièges<small>Tes avant-postes et ceux de ton équipe</small></span
          >
          <input
            type="checkbox"
            disabled={busy}
            checked={draft.siege === 'team'}
            onchange={(e) =>
              (draft.siege = e.currentTarget.checked ? 'team' : 'off')}
          />
        </label>
      {:else}
        <label class="choice">
          <Icon name="siege" size={19} />
          <span>Sièges des avant-postes</span>
          <select disabled={busy} bind:value={draft.siege}>
            <option value="off">Désactivés</option>
            <option value="team">Mes bases et mon équipe</option>
            <option value="all">Tous les sièges</option>
          </select>
        </label>
      {/if}
      {#if !selected}<small role="status"
          >Choisis au moins une alerte{saved
            ? ' ou désactive les notifications'
            : ''}.</small
        >{/if}
      <button
        type="submit"
        class="primary"
        disabled={!selected || !validCode || busy || !changed}
      >
        {busy
          ? 'En cours…'
          : saved
            ? changed
              ? 'Enregistrer mes choix'
              : 'Choix enregistrés'
            : demo
              ? 'Simuler l’abonnement'
              : 'Activer les notifications'}
      </button>
    </form>
    {#if saved}
      <div class="actions">
        <button class="secondary" disabled={busy} onclick={() => test()}
          >{demo ? 'Simuler une alerte' : 'Tester l’envoi'}</button
        >
        {#if !demo}<button
            class="quiet"
            disabled={busy}
            onclick={() => test(true)}>Tester l’affichage</button
          >{/if}
        <button class="quiet" disabled={busy} onclick={disable}
          >Désactiver</button
        >
      </div>
    {/if}
  {:else if busy}
    <p role="status">Vérification de cet appareil…</p>
  {/if}
  {#if error}
    <div role="alert" class="error">{error}</div>
    {#if !ready}<button class="secondary" onclick={inspect} disabled={busy}
        >Réessayer</button
      >{/if}
  {/if}
  {#if player}
    <small
      >Coupe les alertes ici dans les réglages du navigateur. En jeu,
      <code>/apoc alertes stop</code> les coupe sur tous tes appareils.</small
    >
  {/if}
</section>

<style>
  .notifications {
    display: grid;
    min-width: 0;
    gap: 12px;
    margin-bottom: 16px;
    overflow-wrap: anywhere;
  }
  .state {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 13px;
    color: var(--soft);
  }
  .state.on {
    color: var(--positive);
  }
  .notifications p {
    color: var(--soft);
    margin: 0;
  }
  .notifications small {
    display: block;
    font-size: 12px;
    color: var(--muted);
    font-weight: 500;
  }
  .notifications .invalid {
    color: #ffac97;
  }
  code {
    color: var(--accent);
  }
  form {
    gap: 8px;
    min-width: 0;
  }
  .choice {
    display: grid;
    grid-template-columns: auto minmax(0, 1fr) auto;
    align-items: center;
    cursor: pointer;
    gap: 8px 12px;
    background: var(--input);
    padding: 11px 12px;
    border-radius: 12px;
    border: 1px solid var(--border);
    font-size: 14px;
    color: var(--text);
  }
  .choice:has(input:checked) {
    border-color: color-mix(in srgb, var(--positive) 50%, var(--border));
  }
  .choice :global(svg) {
    color: var(--accent);
  }
  input[type='checkbox'] {
    width: 21px;
    min-height: 21px;
    margin: 0;
    accent-color: var(--positive);
    cursor: pointer;
  }
  select {
    grid-column: 1 / -1;
    background: var(--surface2);
    cursor: pointer;
  }
  .actions {
    display: flex;
    flex-wrap: wrap;
    gap: 5px;
  }
  button {
    min-height: 44px;
  }
  .actions button {
    flex: 1 1 auto;
    padding: 7px;
    font-size: 13px;
  }
</style>
