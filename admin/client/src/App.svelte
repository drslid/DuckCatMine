<script lang="ts">
  import type { BagFocus } from './biometrics';
  import { modal } from './modal';
  import { onMount, tick, untrack } from 'svelte';
  import { api, setCsrf, demo, fold, asset } from './api';
  import Icon from './Icon.svelte';
  import type { Radio } from './emergency-radio';
  import Chat from './Chat.svelte';
  import { chatViewport } from './chat-viewport';
  import Health from './Health.svelte';
  import Dashboard from './Dashboard.svelte';
  import Sprite from './Sprite.svelte';
  let eclipse = $state(location.hash === '#apocalypse');
  let scope = $state('server');
  import { serverHealth } from './health.js';
  let healthClock = $state(Date.now());
  let user = $state(''),
    loading = $state(true),
    username = $state(''),
    password = $state(''),
    confirmation = $state(''),
    authError = $state(''),
    authBusy = $state(false),
    activation = $state(''),
    activated = $state(false);
  let radio = $state<Radio>();
  let radioOpen = $state(false);
  let playerCode = $state<string>();
  let section = $state('home'),
    status = $state<any>({}),
    messages = $state<any[]>([]),
    connected = $state(false),
    notice = $state(''),
    noticeError = $state(false),
    chatOpen = $state(false),
    unread = $state(0),
    readId = '',
    chatInitialized = false,
    selectedPlayer = $state(''),
    newPlayer = $state(''),
    palette = $state(false),
    query = $state(''),
    notifications = $state(false),
    installPrompt: any = null;
  let health = $derived(serverHealth(status, healthClock));
  let World = $state<any>(null),
    Player = $state<any>(null),
    Settings = $state<any>(null),
    Apocalypse = $state<any>(null),
    apocalypseInstalled = $state(false),
    Notifications = $state<any>(null),
    settingsInitial = $state('game');
  let source: EventSource,
    fallback,
    noticeTimer,
    demoTimer,
    paletteInput = $state<HTMLInputElement>();
  let nav = $derived([
    ['home', 'home', 'Accueil'],
    ['world', 'map', 'Val d’Aube'],
    ...(apocalypseInstalled ? [['apocalypse', 'skull', 'Ground Zero']] : []),
    ['players', 'users', 'Joueurs'],
    ['chat', 'chat', 'Chat'],
    ['backups', 'save', 'Sauvegardes'],
    ['settings', 'settings', 'Réglages'],
  ]);
  const actions = [
    ['Joueurs et permissions', 'players'],
    ['Inventaire, objets et skins', 'players'],
    ['Val d’Aube · Carte et positions', 'world'],
    ['Importer une construction', 'world', 'build'],
    ['Faire apparaître une créature', 'world', 'mobs'],
    ['Val d’Aube · Heure et météo', 'world', 'rules'],
    ['Ground Zero : mode survie zombie', 'apocalypse'],
    ['Chat de la partie', 'chat'],
    ['Fréquence radio d’urgence', 'radio'],
    ['Sauvegardes du serveur', 'backups'],
    ['Sauvegardes de Val d’Aube', 'backups', 'val'],
    ['Sauvegardes de Ground Zero', 'backups', 'zero'],
    ['Extensions, catalogue et import .jar', 'settings', 'plugins'],
    ['Consommation et performances', 'settings', 'performance'],
    ['Console Minecraft', 'settings', 'console'],
  ];
  let online = $derived(
    (status.players?.match(/players online:\s*(.*)$/i)?.[1] || '')
      .split(',')
      .map((p) => p.trim())
      .filter(Boolean),
  );
  let people = $derived([
    ...new Set([
      ...online,
      ...(status.whitelist || []).map((p) => p.name),
      ...(status.ops || []).map((p) => p.name),
    ]),
  ] as string[]);
  let results = $derived(
    actions.filter(
      (a) =>
        (apocalypseInstalled || (a[1] !== 'apocalypse' && a[1] !== 'radio' && a[2] !== 'zero')) &&
        fold(a[0]).includes(fold(query)),
    ),
  );
  let groundFocus = $state<BagFocus | { player: string }>();
  let worldTab = $state('explore');
  function openPlayer(name: string) {
    selectedPlayer = name;
    navigate('players');
  }
  function toast(message, error = false) {
    notice = message;
    noticeError = error;
    clearTimeout(noticeTimer);
    noticeTimer = setTimeout(() => (notice = ''), 6500);
  }
  function markRead() {
    if (document.hidden) return;
    readId = messages.at(-1)?.id || readId;
    unread = 0;
    try {
      localStorage.setItem(`duckcatmine.chat.read.${user}`, readId);
    } catch {}
    document.title = 'DuckCatMine';
    (navigator as any).clearAppBadge?.().catch(() => {});
  }
  function receiveChat(data) {
    if (data.radio) receiveRadio(data.radio);
    messages = data.messages || [];
    if (!chatInitialized) {
      chatInitialized = true;
      if (!readId) readId = messages.at(-1)?.id || '';
    }
    if ((section === 'chat' && !radioOpen) || chatOpen) {
      markRead();
      return;
    }
    const last = messages.findIndex((m) => m.id === readId);
    unread = last >= 0 ? messages.length - last - 1 : messages.length;
    document.title = unread ? `(${unread}) DuckCatMine` : 'DuckCatMine';
  }
  function receiveRadio(reading: Radio) {
    radio = reading;
    if (reading.available) apocalypseInstalled = true;
  }
  $effect(() => {
    if (!user || section !== 'chat') return;
    history.replaceState(null, '', location.pathname + (radioOpen ? '#radio' : '#chat'));
    if (!radioOpen) untrack(markRead);
    else if (!unread) (navigator as any).clearAppBadge?.().catch(() => {});
  });
  async function refresh() {
    try {
      status = await api('/api/status');
    } catch (e) {
      if (e.message === 'Connexion requise.') signOut();
      else toast(e.message, true);
    }
  }
  function clearConnection() {
    source?.close();
    clearInterval(fallback);
    clearInterval(demoTimer);
    connected = false;
  }
  function signOut() {
    clearConnection();
    user = '';
    status = {};
    selectedPlayer = '';
    apocalypseInstalled = false;
    setCsrf();
    chatOpen = radioOpen = notifications = false;
    radio = undefined;
    messages = [];
    unread = 0;
    password = '';
    document.title = 'DuckCatMine';
  }
  async function begin(account) {
    setCsrf(account.csrf);
    try {
      readId = localStorage.getItem(`duckcatmine.chat.read.${account.username}`) || '';
    } catch {}
    chatInitialized = false;
    try {
      apocalypseInstalled = !!(await api('/api/apocalypse')).installed;
    } catch {}
    const [page, sub] = location.hash.slice(1).split('/');
    await navigate(page === 'radio' || nav.some(([id]) => id === page) ? page : 'home', sub);
    user = account.username;
    if (demo) {
      status = await api('/api/status');
      receiveChat(await api('/api/chat'));
      connected = true;
      demoTimer = setInterval(async () => {
        receiveChat(await api('/api/chat'));
        status = await api('/api/status');
      }, 1000);
      return;
    }
    source = new EventSource('/api/events');
    source.addEventListener('status', (e) => {
      status = JSON.parse((e as MessageEvent).data);
    });
    source.addEventListener('radio', (e) =>
      receiveRadio(JSON.parse((e as MessageEvent).data)),
    );
    source.addEventListener('chat', (e) =>
      receiveChat(JSON.parse((e as MessageEvent).data)),
    );
    source.onopen = () => {
      connected = true;
      clearInterval(fallback);
      fallback = null;
    };
    source.onerror = () => {
      connected = false;
      if (radio) radio.stale = true;
      if (!fallback)
        fallback = setInterval(async () => {
          try {
            await api('/api/me');
            await refresh();
            receiveChat(await api('/api/chat'));
          } catch (e) {
            if (radio) radio.stale = true;
            if (e.message === 'Connexion requise.') signOut();
          }
        }, 10000);
    };
  }
  async function navigate(value, sub = 'game') {
    radioOpen = value === 'radio';
    if (radioOpen) value = 'chat';
    if (value !== 'apocalypse') groundFocus = undefined;
    section = value;
    palette = false;
    query = '';
    chatOpen = false;
    if (value === 'world')
      worldTab = ['rules', 'mobs', 'build'].includes(sub) ? sub : 'explore';
    if (value === 'world' && !World)
      World = (await import('./World.svelte')).default;
    if (value === 'players' && !Player)
      Player = (await import('./Player.svelte')).default;
    if (value === 'apocalypse' && !Apocalypse)
      Apocalypse = (await import('./Apocalypse.svelte')).default;
    if (value === 'backups')
      scope = ['val', 'zero'].includes(sub) ? sub : 'server';
    if (value === 'settings' || value === 'backups') {
      settingsInitial =
        value === 'backups'
          ? 'backups'
          : ['performance', 'plugins', 'console', 'backups', 'game'].includes(
                sub,
              )
            ? sub
            : 'game';
      if (!Settings) Settings = (await import('./Settings.svelte')).default;
    }
    if (value === 'chat' && !radioOpen) markRead();
    history.replaceState(
      null,
      '',
      `${location.pathname}${value === 'home' ? '' : '#' + value + (value === 'backups' && scope !== 'server' ? '/' + scope : '')}`,
    );
    window.scrollTo({ top: 0 });
  }
  async function login(e) {
    e.preventDefault();
    authBusy = true;
    authError = '';
    try {
      if (activation) {
        if (password !== confirmation)
          throw new Error('Les deux mots de passe doivent être identiques.');
        await api('/api/activate', 'POST', { token: activation, password });
        activation = '';
        activated = true;
        password = '';
        confirmation = '';
        history.replaceState(null, '', '/');
      } else {
        await begin(await api('/api/login', 'POST', { username, password }));
        password = '';
      }
    } catch (e) {
      authError = e.message;
    } finally {
      authBusy = false;
    }
  }
  async function logout() {
    try {
      await api('/api/logout', 'POST');
    } finally {
      signOut();
    }
  }
  async function allowPlayer(e) {
    e.preventDefault();
    try {
      await api('/api/command', 'POST', {
        command: `whitelist add ${newPlayer}`,
      });
      toast(`${newPlayer} peut rejoindre le serveur.`);
      newPlayer = '';
      await refresh();
    } catch (e) {
      toast(e.message, true);
    }
  }
  async function openNotifications() {
    playerCode = undefined;
    await showAlerts();
  }
  async function playerAlerts(code = '') {
    playerCode = code;
    await showAlerts();
  }
  async function showAlerts() {
    Notifications = (await import('./Notifications.svelte')).default;
    notifications = true;
  }
  async function install() {
    if (installPrompt) {
      installPrompt.prompt();
      await installPrompt.userChoice;
      installPrompt = null;
    } else
      toast(
        /iPad|iPhone|iPod/.test(navigator.userAgent)
          ? 'Dans Safari : Partager → Sur l’écran d’accueil.'
          : 'Dans le menu du navigateur, choisis « Installer l’application ».',
      );
  }
  onMount(() => {
    const healthTimer = setInterval(() => (healthClock = Date.now()), 15000);
    let cancelled = false;
    const setup = async () => {
      try {
        const token = new URLSearchParams(location.hash.slice(1)).get('token');
        if (location.pathname === '/activate' && token) {
          activation = token;
          const info = await api('/api/invite-info', 'POST', { token });
          username = info.username;
          history.replaceState(null, '', '/activate');
        } else {
          const pairing = location.hash.match(/^#radio-subscribe=([a-fA-F0-9]{16})$/);
          if (!demo && pairing) {
            history.replaceState(null, '', location.pathname);
            await playerAlerts(pairing[1]);
            return;
          }
          const account = await api('/api/me');
          if (!cancelled) await begin(account);
        }
      } catch (e) {
        if (activation) authError = e.message;
        else if (!cancelled && location.hash === '#radio') await playerAlerts();
      } finally {
        loading = false;
      }
    };
    setup();
    if (!demo && 'serviceWorker' in navigator) {
      navigator.serviceWorker.register('/sw.js').catch(() => {});
    }
    const pushMessage = (e) => {
      if (e.data?.type === 'open-chat' && user) navigate('chat');
      if (e.data?.type === 'open-radio') {
        if (user) {
          notifications = false;
          navigate('radio');
        } else if (!activation) {
          history.replaceState(null, '', location.pathname + '#radio');
          void playerAlerts();
        }
      }
    };
    navigator.serviceWorker?.addEventListener('message', pushMessage);
    const key = (e) => {
      if (e.key === 'Escape') {
        palette = false;
        notifications = false;
        chatOpen = false;
      }
      if (user && (e.ctrlKey || e.metaKey) && e.key === 'k') {
        e.preventDefault();
        palette = true;
        tick().then(() => paletteInput?.focus());
      }
    };
    const visibility = () => {
      if (!document.hidden && ((section === 'chat' && !radioOpen) || chatOpen)) markRead();
    };
    const prompt = (e) => {
      e.preventDefault();
      installPrompt = e;
    };
    window.addEventListener('beforeinstallprompt', prompt);
    document.addEventListener('keydown', key);
    document.addEventListener('visibilitychange', visibility);
    return () => {
      cancelled = true;
      clearInterval(healthTimer);
      clearConnection();
      clearTimeout(noticeTimer);
      document.removeEventListener('keydown', key);
      document.removeEventListener('visibilitychange', visibility);
      window.removeEventListener('beforeinstallprompt', prompt);
      navigator.serviceWorker?.removeEventListener('message', pushMessage);
    };
  });
</script>

{#if loading}<div class="loading-screen">
    <div class="brand">
      <img src={asset('logo.svg')} alt="" /><span>DuckCatMine</span>
    </div>
    <p class="muted">Un instant, on prépare ton espace…</p>
  </div>
{:else if !user}
  <main class="gate" class:eclipse>
    <div class="vista">
      <img
        src={asset(eclipse ? 'zero.webp' : 'val.webp')}
        alt=""
        fetchpriority="high"
      />
      <div class="brand"><img src={asset('logo.svg')} alt="" />DuckCatMine</div>
      <div class="scene">
        <h1>{eclipse ? 'Ground Zero' : 'Val d’Aube'}</h1>
        <p>
          {eclipse
            ? 'Derrière les fenêtres de l’hôpital, une radio grésille encore.'
            : 'Au pied des montagnes, le village s’éveille.'}
        </p>
        <div class="switcher" role="group" aria-label="Choisir le paysage">
          <button aria-pressed={!eclipse} onclick={() => (eclipse = false)}
            ><Sprite name="val" size={23} />Val d’Aube</button
          >
          <button aria-pressed={eclipse} onclick={() => (eclipse = true)}
            ><Sprite name="zero" size={21} />Ground Zero</button
          >
        </div>
      </div>
    </div>
    <section class="auth-form">
      <img
        class="mascot"
        alt=""
        src={asset('logo.svg')}
        width="64"
        height="64"
      />
      <h2>{activation ? 'Bienvenue, ' + username : 'Connexion'}</h2>
      <p class="muted">
        {activation
          ? 'Choisis ton mot de passe pour activer ton compte.'
          : 'Retrouve tes mondes et ton équipe.'}
      </p>
      {#if activated}<p class="success">
          Compte activé. Tu peux te connecter.
        </p>{/if}
      <form onsubmit={login}>
        {#if !activation}<label
            >Pseudo Minecraft<input
              autocomplete="username"
              bind:value={username}
              required
              placeholder="Ton pseudo"
            /></label
          >{/if}<label
          >Mot de passe<input
            type="password"
            autocomplete={activation ? 'new-password' : 'current-password'}
            bind:value={password}
            required
            minlength={activation ? 12 : undefined}
            maxlength="128"
          /></label
        >{#if activation}<label
            >Confirmer le mot de passe<input
              type="password"
              autocomplete="new-password"
              bind:value={confirmation}
              required
              minlength="12"
            /></label
          >{/if}{#if authError}<p class="error" role="alert">
            {authError}
          </p>{/if}<button class="primary full" disabled={authBusy}
          >{authBusy
            ? 'Un instant…'
            : activation
              ? 'Activer mon compte'
              : 'Se connecter'}<Icon name="arrow" /></button
        >
      </form>
      <button class="quiet full" onclick={install}
        ><Icon name="home" />Installer sur mon téléphone</button
      >
      {#if !activation}
        <button class="secondary full" onclick={() => playerAlerts()}><Icon name="bell" size={16}/>Alertes joueur</button>
      {/if}
      <small class="muted">Accès réservé aux membres autorisés.</small>
    </section>
  </main>
{:else}<div
    class="app-shell"
    class:ground-zero-active={section === 'apocalypse'}
    class:chat-active={section === 'chat'}
    use:chatViewport
  >
    <aside class="sidebar">
      <a
        class="brand"
        href="./"
        onclick={(e) => {
          e.preventDefault();
          navigate('home');
        }}><img src={asset('logo.svg')} alt="" /><span>DuckCatMine</span></a
      ><button
        class="search-trigger"
        onclick={() => {
          palette = true;
          tick().then(() => paletteInput?.focus());
        }}
        ><Icon name="search" /><span>Rechercher</span><kbd>Ctrl K</kbd></button
      >
      <nav aria-label="Navigation principale">
        {#each nav as [id, icon, label]}
          {#if id === 'world'}<small>Mondes</small
            >{:else if id === 'players'}<small>Serveur</small>{/if}
          <button
            aria-current={section === id ? 'page' : undefined}
            class:active={section === id}
            onclick={() => navigate(id)}
            >{#if id === 'world' || id === 'apocalypse'}<Sprite
                name={id === 'world' ? 'val' : 'zero'}
                size={21}
              />{:else}<Icon name={icon} />{/if}<span>{label}</span
            >{#if id === 'chat' && unread}<b class="badge"
                >{unread > 99 ? '99+' : unread}</b
              >{/if}</button
          >{/each}
      </nav>
      <div class="sidebar-bottom">
        <span class="connection" class:live={connected}></span><small
          >{connected ? 'Connecté en direct' : 'Reconnexion…'}</small
        >
        <div class="sidebar-account">
          <span class="account-avatar"
            ><Sprite name="player" player={user} size={26} /></span
          ><strong>{user}</strong><button
            class="icon-button"
            aria-label="Se déconnecter"
            onclick={logout}><Icon name="logout" size={17} /></button
          >
        </div>
      </div>
    </aside>
    <div class="main-shell">
      <header class="app-header">
        <a
          class="brand mobile-brand"
          href="./"
          onclick={(e) => {
            e.preventDefault();
            navigate('home');
          }}><img src={asset('logo.svg')} alt="" /><span>DuckCatMine</span></a
        ><span class="desktop-title"
          ><i class="connection" class:live={status.online && connected}></i>
          {status.online
            ? connected
              ? 'Serveur en ligne'
              : 'Reconnexion…'
            : status.observedAt
              ? 'Serveur hors ligne'
              : 'Connexion…'}
          {#if status.gameVersion}<small
              >Minecraft Java {status.gameVersion}</small
            >{/if}
        </span>
        <div class="spacer"></div>
        {#if demo}<span class="demo-badge">Démo</span>{/if}
        <Health
          {health}
          open={() => navigate('settings', 'performance')}
        /><button
          class="icon-button"
          aria-label="Rechercher une action"
          onclick={() => {
            palette = true;
            tick().then(() => paletteInput?.focus());
          }}><Icon name="search" /></button
        ><button
          class="icon-button"
          aria-label="Notifications et installation"
          onclick={openNotifications}><Icon name="bell" /></button
        >
      </header>
      <main
        class="page-content"
        class:chat-view={section === 'chat'}
        id="main-content"
      >
        {#if section === 'home'}
          <Dashboard
            {online}
            {status}
            {toast}
            {navigate}
            {connected}
            {health}
            {openPlayer}
            installed={apocalypseInstalled}
          />
        {:else if section === 'backups' && Settings}
          <Settings
            {status}
            {toast}
            {apocalypseInstalled}
            initial="backups"
            standalone
            initialScope={scope}
            selectScope={(key: string) => navigate('backups', key)}
          />
        {:else if section === 'players'}<div class="section-heading">
            <div>
              <h1>Joueurs</h1>
            </div>
            <span class="pill">{online.length} en ligne</span>
          </div>
          <div class="players-workspace">
            <aside class="card player-list">
              <h2>Les membres</h2>
              {#each people as p}<button
                  class:active={selectedPlayer === p}
                  onclick={() => (selectedPlayer = p)}
                  ><span class="account-avatar">{p.slice(0, 2)}</span><span
                    ><strong>{p}</strong><small
                      >{online.includes(p) ? 'En ligne' : 'Hors ligne'}</small
                    ></span
                  ><Icon name="chevron" size={16} /></button
                >{/each}
              <details class="disclosure">
                <summary>Inviter un joueur à la partie</summary>
                <form onsubmit={allowPlayer}>
                  <label
                    >Pseudo Minecraft<input
                      bind:value={newPlayer}
                      pattern={'[A-Za-z0-9_]{3,16}'}
                      maxlength="16"
                      required
                      placeholder="Pseudo exact"
                    /></label
                  ><button class="primary full">Autoriser</button>
                </form>
              </details>
            </aside>
            <article class="card player-card">
              {#if selectedPlayer && Player}{#key selectedPlayer}<Player
                    name={selectedPlayer}
                    {apocalypseInstalled}
                    openGround={(focus) => {
                      groundFocus = focus;
                      navigate('apocalypse');
                    }}
                    online={online.includes(selectedPlayer)}
                    op={(status.ops || []).some(
                      (p) => p.name === selectedPlayer,
                    )}
                    {toast}
                  />{/key}{:else}<div class="empty large">
                  <span class="action-icon"
                    ><Icon name="users" size={30} /></span
                  >
                  <h2>Choisis un joueur.</h2>
                  <p>
                    Son inventaire, ses objets, ses skins et ses permissions
                    seront réunis ici.
                  </p>
                  {#if people.length}<button
                      class="secondary"
                      onclick={() => (selectedPlayer = people[0])}
                      >Voir {people[0]}</button
                    >{/if}
                </div>{/if}
            </article>
          </div>
        {:else if section === 'world' && World}{#key worldTab}<World
              players={online}
              initial={worldTab}
              {status}
              {refresh}
              openBackups={() => navigate('backups', 'val')}
              start={status.mapStart}
              policy={status.mapPolicy}
              {openPlayer}
              {toast}
            />{/key}
        {:else if section === 'apocalypse' && Apocalypse}<Apocalypse
            username={user}
            focus={groundFocus}
            {toast}
            policy={status.mapPolicy}
            openMaintenance={() => navigate('backups', 'zero')}
            {openPlayer}
          />
        {:else if section === 'chat'}<div class="section-heading">
            <div>
              <h1>Chat</h1>
            </div>
            <button class="secondary" onclick={openNotifications}
              ><Icon name="bell" />Notifications</button
            >
          </div>
          <article class="card chat-page">
            <Chat {messages} {user} {toast} {radio} {apocalypseInstalled} {unread} bind:radioOpen />
          </article>
          {#if !radioOpen}<p class="muted chat-help">
            Les messages envoyés ici apparaissent dans Minecraft avec ton pseudo
            et la mention Web.
          </p>{/if}
        {:else if section === 'settings' && Settings}{#key settingsInitial}<Settings
              {status}
              {toast}
              {apocalypseInstalled}
              initial={settingsInitial}
            />{/key}
        {:else}<p class="muted">Ouverture de cet espace…</p>{/if}
      </main>
    </div>
    <nav class="mobile-nav" aria-label="Navigation mobile">
      {#each nav as [id, icon, label]}<button
          aria-current={section === id ? 'page' : undefined}
          aria-label={label}
          class:active={section === id}
          onclick={() => navigate(id)}
          >{#if id === 'world' || id === 'apocalypse'}<Sprite
              name={id === 'world' ? 'val' : 'zero'}
              size={21}
            />{:else}<Icon name={icon} />{/if}<span
            >{{ world: 'Val', apocalypse: 'Zero', backups: 'Copies' }[id] ||
              label}</span
          >{#if id === 'chat' && unread}<b class="badge"
              >{unread > 99 ? '99+' : unread}</b
            >{/if}</button
        >{/each}
    </nav>
    {#if section !== 'chat'}{#if chatOpen}<aside
          class="chat-drawer"
          aria-label="Chat permanent"
        >
          <div class="chat-drawer-heading">
            <span class="connection live"></span><strong
              >Chat de la partie</strong
            ><button class="quiet push-right" onclick={() => navigate('chat')}
              >Agrandir</button
            ><button
              class="icon-button"
              aria-label="Fermer le chat"
              onclick={() => (chatOpen = false)}><Icon name="close" /></button
            >
          </div>
          <Chat {messages} {user} {toast} compact />
        </aside>{:else}<button
          class="chat-launcher"
          aria-label={unread
            ? `${unread} nouveaux messages. Ouvrir le chat`
            : 'Ouvrir le chat'}
          onclick={() => {
            chatOpen = true;
            markRead();
          }}
          ><Icon name="chat" /><span
            >{unread
              ? `${unread} nouveau${unread > 1 ? 'x' : ''} message${unread > 1 ? 's' : ''}`
              : 'Chat de la partie'}</span
          >{#if unread}<b class="badge">{unread > 99 ? '99+' : unread}</b
            >{:else}<i class="connection live"></i>{/if}</button
        >{/if}{/if}
  </div>{/if}
{#if notice}<div
    class="toast"
    class:error={noticeError}
    role={noticeError ? 'alert' : 'status'}
  >
    <Icon name={noticeError ? 'bell' : 'check'} /><span>{notice}</span><button
      class="icon-button"
      aria-label="Fermer le message"
      onclick={() => (notice = '')}><Icon name="close" size={16} /></button
    >
  </div>{/if}
{#if palette}<div class="modal-backdrop" role="presentation">
    <div
      class="modal command-palette"
      use:modal={{ close: () => (palette = false) }}
      role="dialog"
      aria-modal="true"
      aria-label="Rechercher une action"
      tabindex="-1"
    >
      <div class="catalog-search">
        <Icon name="search" /><input
          bind:this={paletteInput}
          bind:value={query}
          placeholder="Qu’est-ce que tu veux faire ?"
          aria-label="Rechercher une action"
        /><button
          class="icon-button"
          aria-label="Fermer la recherche"
          onclick={() => (palette = false)}><Icon name="close" /></button
        >
      </div>
      {#each results as action}<button
          onclick={() => navigate(action[1], action[2])}
          ><span>{action[0]}</span><Icon name="arrow" size={16} /></button
        >{/each}{#if !results.length}<p class="empty">
          Aucune action trouvée.
        </p>{/if}
    </div>
  </div>{/if}
{#if notifications && Notifications}<div
    class="modal-backdrop"
    role="presentation"
  >
    <div
      class="modal"
      use:modal={{ close: () => (notifications = false) }}
      role="dialog"
      aria-modal="true"
      aria-label={playerCode === undefined ? 'Notifications et installation' : 'Alertes joueur'}
      tabindex="-1"
    >
      <div class="modal-heading">
        <h2>{playerCode === undefined ? 'Garder le lien' : 'Alertes joueur'}</h2>
        <button
          class="icon-button"
          aria-label="Fermer"
          onclick={() => (notifications = false)}><Icon name="close" /></button
        >
      </div>
      {#key playerCode}<Notifications {toast} {playerCode} />{/key}
      <details class="disclosure">
        <summary>Installer sur mon téléphone</summary>
        <p>
          Ajoute DuckCatMine à ton écran d’accueil pour le retrouver comme une
          application.
        </p>
        <button class="secondary" onclick={install}>Comment installer</button>
      </details>
      {#if user}
        <button class="quiet full" onclick={logout}><Icon name="logout" />Se déconnecter</button>
      {/if}
    </div>
  </div>{/if}
