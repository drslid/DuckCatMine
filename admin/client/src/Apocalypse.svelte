<script lang="ts">
  import type { BagFocus } from './biometrics';
  import { nemesisLabel } from './bestiary';
  import { barDrinks } from './bar-drinks';
  import { activeWave, increase, lastWave, threatLevel, threatLimit, wavePreview } from './threat';
  import { onMount, tick } from 'svelte';
  import { api, demo, fold, iconUrl, asset } from './api';
  import { modal } from './modal';
  import Icon from './Icon.svelte';
  import GroundZeroSky from './GroundZeroSky.svelte';
  import GroundZeroAtmosphere from './GroundZeroAtmosphere.svelte';
  import GroundZeroCold from './GroundZeroCold.svelte';
  import GroundZeroWatch from './GroundZeroWatch.svelte';
  import EstuaryChart from './EstuaryChart.svelte';
  import GroundZeroAtlas from './GroundZeroAtlas.svelte';
  import GroundZeroJournal from './GroundZeroJournal.svelte';
  import GroundZeroRules from './GroundZeroRules.svelte';
  import Items from './Items.svelte';
  import GroundZeroBestiary from './GroundZeroBestiary.svelte';
  import GroundZeroMaintenance from './GroundZeroMaintenance.svelte';
  import GroundZeroMap from './GroundZeroMap.svelte';
  import GroundZeroRadar from './GroundZeroRadar.svelte';
  import GroundZeroInfection from './GroundZeroInfection.svelte';
  import { infectionLabel, locateBag, mapView } from './ground-zero-live';
  import NewGame from './NewGame.svelte';
  import GroundZeroMetro from './GroundZeroMetro.svelte';
  import { metroPlan, metroView, rebuildIssue, SEWER_Y, sewerPoint } from './metro';
  let {
    toast,
    username = '',
    openPlayer,
    focus,
    openMaintenance = () => {},
    policy = 'idle',
  }: {
    toast: (message: string, error?: boolean) => void;
    username?: string;
    openPlayer: (name: string) => void;
    focus?: BagFocus | { player: string };
    openMaintenance?: () => void;
    policy?: string;
  } = $props();
  let status = $state<any>(null),
    tab = $state('map'),
    busy = $state(''),
    loadError = $state('');
  let selected = $state(''),
    search = $state(''),
    itemId = $state('antidote'),
    count = $state(1);
  let intent = $state<any>(null),
    confirmText = $state(''),
    report = $state<string[]>([]);
  let context = $state<HTMLElement>();
  let mapPanel = $state<HTMLElement>();
  let comparison = $state<{targetId?: string; weaponId?: string}>();
  let catalogue = $state<HTMLDetailsElement>();
  let destination = $state('');
  let selection = $state<any>(null),
    teleportJob = $state(''),
    teleportAt = 0;
  let lightMap = $state(true);
  let overview = $state(false);
  let showMetro = $state(demo);
  const beds = $derived(status?.capabilities?.includes('bed-spawns'));
  const plan = $derived(metroPlan(status));
  const sliceY = $derived(lightMap && status?.mapRenderedAt ? status.map?.sliceY ?? null : undefined);
  const sewerCut = $derived(status?.generatedCity && sliceY === SEWER_Y);
  const metro = $derived(showMetro && !sewerCut ? plan : null);
  const rebuildKey = 'duckcatmine.groundzero.rebuild';
  let rebuildJob = $state('');
  let rebuildMessage = $state('');
  let rebuildFailed = $state(false);
  let showPlaces = $state(demo);
  let showRescue = $state(true);
  let showNoise = $state(true);
  let showSieges = $state(true);
  let showVehicles = $state(true);
  let outageMinutes = $state(10);
  let showRules = $state(false),
    showBestiary = $state(false);
  let rulesPanel = $state<ReturnType<typeof GroundZeroRules>>();
  let weatherPending = $state(false);
  const cold = $derived(
    status?.capabilities?.includes('cold-front') && !status.stale
      ? status.cold
      : null,
  );
  const sky = $derived(
    status?.capabilities?.includes('atmosphere') && !status.stale
      ? status.atmosphere
      : null,
  );
  const obsoleteWeather = $derived.by(() => {
    if (intent?.action === 'cold')
      return cold?.phase !== intent.phase ||
        (intent.value === 'start' && (!status.enabled || (sky && sky.phase !== 'idle')));
    if (intent?.action === 'atmosphere')
      return sky?.phase !== intent.phase || sky?.kind !== intent.kind ||
        (intent.value !== 'stop' && (!status.enabled || (cold && cold.phase !== 'idle'))) ||
        (intent.value === 'migration' && !sky?.canMarch);
    return false;
  });
  let now = $state(Date.now()),
    received = $state(Date.now());
  let clock = $derived.by(() => {
    if (!Number.isFinite(status?.time?.ticks))
      return status?.time?.night ? 'Nuit' : '';
    const minutes = (Math.floor((status.time.ticks * 60) / 1000) + 360) % 1440;
    return (
      String(Math.floor(minutes / 60)).padStart(2, '0') +
      ' h ' +
      String(minutes % 60).padStart(2, '0')
    );
  });
  let phaseLeft = $derived(remaining(status?.threat?.secondsLeft));
  const wave = $derived(activeWave(status?.threat));
  function remaining(seconds: number, paused = false) {
    if (!Number.isFinite(seconds)) return '—';
    const elapsed = open && !paused
      ? Math.max(0, Math.floor((now - received) / 1000))
      : 0;
    const value = Math.max(0, seconds - elapsed);
    return Math.floor(value / 60) + ':' + String(value % 60).padStart(2, '0');
  }
  function changeTab(id: string) {
    tab = id;
    if (id === 'rules') showRules = true;
    if (id === 'bestiary') showBestiary = true;
  }
  async function openWeatherSettings(key: 'atmosphere' | 'cold-front') {
    changeTab('rules');
    await tick();
    rulesPanel?.showWeatherSettings(key);
  }
  function pickSignal(p: any) {
    lightMap = true;
    overview = false;
    choosePoint({ x: p.x, z: p.z, world: status.world, label: p.label, bagId: p.bagId });
  }
  const sections = [
    { id: 'map', label: 'Carte', icon: 'map' },
    { id: 'rules', label: 'Règles', icon: 'settings' },
    { id: 'bestiary', label: 'Bestiaire', icon: 'skull' },
    { id: 'journal', label: 'Journal', icon: 'chat' },
    { id: 'maintenance', label: 'Gestion', icon: 'shield' },
  ];
  let showInfected = $state(demo);
  let frame = $state.raw<any>(null);
  let fetchingFrame = false;
  const liveMap = $derived(!!status?.capabilities?.includes('live-map'));
  const mapStatus = $derived(mapView(status, frame, now));
  const atlasStatus = $derived(lightMap ? metroView(mapStatus, plan) : mapStatus);
  const pickedPoint = $derived(selection?.bagId ? locateBag(mapStatus, selection) : selection);
  const radarPlayer = $derived(mapStatus.survivors?.find((p: any) => p.name === selected));
  const gauges = $derived(radarPlayer?.inVehicle ? radarPlayer.gauges : null);
  const litres = new Intl.NumberFormat('fr-FR', { maximumFractionDigits: 1 });
  let infectedPositions = $derived<any[]>(
    atlasStatus.infectedPositions || [],
  );
  function toggleInfected() {
    showInfected = !showInfected;
    try {
      localStorage.setItem(
        'duckcatmine.groundzero.infected',
        String(showInfected),
      );
    } catch {}
  }
  let loading = false,
    disposed = false,
    settingsAcknowledgedAt = 0,
    refreshAfter = 0;
  const phases: Record<string, string> = {
    calm: 'Calme',
    signs: 'Indices',
    pressure: 'Pression',
    peak: 'Horde',
    relief: 'Répit',
  };
  const oldIcons: Record<string, string> = {
    antidote: 'experience_bottle',
    scrap: 'iron_nugget',
    cloth: 'white_carpet',
    tape: 'gray_dye',
    spring: 'tripwire_hook',
    gun_parts: 'netherite_scrap',
    casings: 'gold_nugget',
    propellant: 'gunpowder',
    alcohol: 'honey_bottle',
    syringe: 'end_rod',
    serum: 'dragon_breath',
    inhibitor: 'prismarine_crystals',
    bandage: 'paper',
    club: 'wooden_shovel',
    blade: 'stone_sword',
    spear: 'stone_spear',
    heavy_club: 'mace',
    pistol: 'crossbow',
    ammo: 'copper_nugget',
    decoy: 'note_block',
    sonic_decoy: 'bell',
    smoke_flare: 'soul_lantern',
    snare: 'cobweb',
    workshop: 'smithing_table',
    medical_station: 'brewing_stand',
    barricade: 'dark_oak_fence',
    barricade_reinforced: 'waxed_weathered_copper_grate',
    spike_trap: 'pointed_dripstone',
    beacon: 'lodestone',
    generator: 'blast_furnace',
    fortify_kit: 'oak_trapdoor',
    power_kit: 'copper_bulb',
    vault_kit: 'trial_key',
    pipe_bomb: 'tnt',
    molotov: 'splash_potion',
    fire_axe: 'iron_axe',
    bow: 'bow',
    arrow: 'arrow',
    jerrycan: 'bucket',
    repair_kit: 'red_shulker_box',
  };
  let survivors = $derived<any[]>(status?.survivors || []);
  let bites = $derived(
    survivors
      .filter((s) => s.infectionSeconds != null)
      .sort((a, b) => a.infectionSeconds - b.infectionSeconds),
  );
  let myself = $derived(
    survivors.find((s) => s.name.toLowerCase() === username.toLowerCase()),
  );
  let survivor = $derived(survivors.find((s) => s.name === selected));
  let destinations = $derived(survivors.filter((s) => s.name !== selected));
  $effect(() => {
    if (!destinations.some((s) => s.name === destination))
      destination = destinations[0]?.name || '';
  });
  let map = $derived(status?.map);
  let items = $derived<any[]>(
    (status?.items || []).filter((item: any) =>
      fold(item.name + ' ' + item.id + (barDrinks.has(item.id) ? ' boisson alcool bar restaurant ivresse' : '')).includes(fold(search)),
    ),
  );
  let chosenItem = $derived(
    (status?.items || []).find((item: any) => item.id === itemId),
  );
  let maxGift = $derived(chosenItem?.maxStack ?? 64);
  let open = $derived(!!status?.enabled && !status?.stale);
  let reset = $state<NewGame>();
  let resetting = $state(false);

  async function loadFrame() {
    if (disposed || document.hidden || tab !== 'map' || !open || !liveMap || fetchingFrame) return;
    fetchingFrame = true;
    const started = Date.now();
    try {
      const sample = await api('/api/apocalypse/live', 'GET', undefined, AbortSignal.timeout(3000));
      if (!disposed) frame = { ...sample, receivedAt: started };
    } catch {
      // mapView drops the last good sample after four seconds, independently of the slower journal.
    } finally {
      fetchingFrame = false;
    }
  }

  async function load() {
    if (loading || disposed) return;
    loading = true;
    try {
      const next = await api('/api/apocalypse');
      if (disposed) return;
      loadError = '';
      if (!next.stale && next.generatedAt && next.generatedAt <= refreshAfter)
        return;
      weatherPending = false;
      const initial = !status;
      if (overview && !status?.mapRenderedAt && next.mapRenderedAt) overview = false;
      const worldChanged = initial || status.world !== next.world || status.epoch !== next.epoch;
      if (!initial && worldChanged) {
        selection = null;
        if (['teleport-point', 'terrain-rebuild'].includes(intent?.action)) intent = null;
      }
      if (initial) outageMinutes = next.settings?.['outage-minutes'] ?? 10;
      // Paper may have written a new snapshot between the last poll and
      // the command. Keep live positions but never undo an acknowledged edit.
      status =
        settingsAcknowledgedAt && next.generatedAt <= settingsAcknowledgedAt
          ? { ...next, settings: status.settings }
          : next;
      now = Date.now();
      received = now - Math.max(0, Number(next.ageSeconds || 0)) * 1000;
      if (!open || !liveMap) frame = null;
      else if (!frame || frame.epoch !== next.epoch || frame.world !== next.world) void loadFrame();

      if (worldChanged) {
        lightMap = !!(next.map && next.mapRenderedAt) || !next.blueMap?.available;
        overview = !next.mapRenderedAt && !!next.express?.length;
      }
      if (!next.stale && !next.survivors?.some((s: any) => s.name === selected))
        selected = '';
      if (initial && focus) {
        if ('bagId' in focus) {
          if (locateBag(next, focus)) {
            selection = focus;
            await tick();
            mapPanel?.scrollIntoView({ block: 'start' });
          } else toast('Ce sac n’est plus localisable dans cette ville.', true);
        } else if (open && next.survivors.some((p: any) => p.name === focus.player)) {
          choose(focus.player);
          await tick();
          if (catalogue) {
            catalogue.open = true;
            catalogue.scrollIntoView({ block: 'center' });
          }
        } else toast('Ce joueur n’est plus dans Ground Zero.', true);
      }
      if (teleportJob) {
        const receipt = next.teleports?.find((r: any) => r.id === teleportJob);
        if (receipt && receipt.state !== 'pending') {
          toast(receipt.message, receipt.state !== 'done');
          teleportJob = '';
        } else if (next.stale || Date.now() - teleportAt > 25000) {
          toast(
            'Déplacement non confirmé. Vérifie ta position en jeu avant de réessayer.',
            true,
          );
          teleportJob = '';
        }
      }
      loadError = '';
    } catch (e) {
      loadError = e.message;
      if (status)
        status = {
          ...status,
          stale: true,
          survivors: [],
          infectedPositions: [],
        };
    } finally {
      loading = false;
    }
  }
  onMount(() => {
    disposed = false;
    try {
      showInfected = demo || localStorage.getItem('duckcatmine.groundzero.infected') === 'true';
      if (!demo) {
        const job = sessionStorage.getItem(rebuildKey);
        if (job && /^[a-f0-9]{32}$/.test(job)) void trackRebuild(job);
      }
    } catch {}
    load();
    const timer = setInterval(() => {
      if (!document.hidden) load();
    }, 5000);
    const tick = setInterval(() => {
      now = Date.now();
      void loadFrame();
      if (status && !status.stale && now - received > 30000)
        status = {
          ...status,
          stale: true,
          ageSeconds: Math.floor((now - received) / 1000),
          survivors: [],
          infectedPositions: [],
        };
    }, 1000);
    const visible = () => {
      if (!document.hidden) {
        now = Date.now();
        void loadFrame();
        void load();
      }
    };
    document.addEventListener('visibilitychange', visible);
    return () => {
      disposed = true;
      clearInterval(timer);
      clearInterval(tick);
      document.removeEventListener('visibilitychange', visible);
    };
  });
  function ask(value: any) {
    intent = value;
    confirmText = '';
  }
  async function trackRebuild(id: string) {
    rebuildJob = id;
    busy = 'terrain-rebuild';
    rebuildFailed = false;
    try { if (!demo) sessionStorage.setItem(rebuildKey, id); } catch {}
    while (!disposed) {
      try {
        const job = await api('/api/jobs/' + id, 'GET', undefined, AbortSignal.timeout(8000));
        if (disposed) return;
        if (job.status === 'done') {
          rebuildFailed = !job.ok;
          rebuildMessage = job.message || job.error;
          rebuildJob = busy = '';
          try { sessionStorage.removeItem(rebuildKey); } catch {}
          void load();
          return;
        }
        rebuildMessage = job.status === 'queued' ? 'Reconstruction en attente…'
          : 'Sauvegarde et reconstruction de Ground Zero en cours. Minecraft va redémarrer.';
      } catch (error) {
        if (error.message === 'Opération introuvable.') {
          rebuildFailed = true;
          rebuildMessage = 'Suivi introuvable. Vérifie la génération et les sauvegardes avant de réessayer.';
          rebuildJob = busy = '';
          try { sessionStorage.removeItem(rebuildKey); } catch {}
          return;
        }
        rebuildMessage = error.message + ' Nouvelle vérification en cours…';
      }
      await new Promise(resolve => setTimeout(resolve, 3000));
    }
  }
  async function rebuild(form: HTMLFormElement) {
    if (busy || resetting || rebuildIssue(status) || confirmText !== 'RECONSTRUIRE') return;
    busy = 'terrain-rebuild';
    try {
      const { id } = await api('/api/jobs', 'POST', {
        type: 'terrain-rebuild', ...intent.value, confirm: confirmText,
        password: new FormData(form).get('password'),
      });
      intent = null;
      void trackRebuild(id);
    } catch (error) {
      busy = '';
      toast(error.message, true);
    }
  }
  async function act(action: string, value?: any, confirmation?: string) {
    if (busy || status?.stale ||
        resetting ||
        (['cold', 'atmosphere'].includes(action) && (weatherPending || obsoleteWeather))) return false;
    busy = action;
    try {
      const result = await api('/api/apocalypse/action', 'POST', {
        action,
        value,
        confirmation,
      });
      const text = String(result.result || '').trim();
      if (result.pending) {
        teleportJob = result.pending;
        teleportAt = Date.now();
        toast('Préparation du point choisi…');
      } else if (['status', 'settings', 'selftest'].includes(action))
        report = text.split('\n').filter(Boolean);
      else
        toast(
          text.split('\n').filter(Boolean).at(-1) ||
            'Commande transmise. Le panneau va s’actualiser.',
        );
      refreshAfter = Math.max(refreshAfter, Number(status?.generatedAt || 0));
      if (['cold', 'atmosphere'].includes(action)) {
        refreshAfter = Math.max(refreshAfter, Number(result.acknowledgedAt || 0));
        weatherPending = true;
      }
      if (action === 'set' || action === 'preset')
        settingsAcknowledgedAt = result.acknowledgedAt ?? 0;
      if (action === 'set')
        status = {
          ...status,
          settings: { ...status.settings, [value.key]: value.value },
        };
      if (action === 'preset' && status.presets?.[value])
        status = {
          ...status,
          settings: { ...status.settings, ...status.presets[value].values },
        };
      if (action === 'enable' || action === 'disable')
        status = { ...status, enabled: action === 'enable' };
      if (action === 'map') {
        lightMap = true;
        overview = false;
        if (value?.slice === plan?.y && plan) showMetro = true;
        changeTab('map');
      }
      if (action === 'pvp' || action === 'destruction')
        status = { ...status, rules: { ...status.rules, [action]: value } };
      if (action === 'threat') {
        refreshAfter = Math.max(refreshAfter, Number(result.acknowledgedAt || 0));
        const change = threatLimit(status.threat) === lastWave ? wavePreview(value) : { level: value };
        status = { ...status, threat: { ...status.threat, ...change } };
      }
      intent = null;
      load();
      return true;
    } catch (e) {
      toast(e.message, true);
      if (['status', 'settings', 'selftest'].includes(action))
        report = [e.message];
      return false;
    } finally {
      busy = '';
    }
  }
  function duration(seconds: number) {
    const s = Math.max(0, Math.floor(seconds || 0));
    return s >= 3600
      ? `${Math.floor(s / 3600)} h ${Math.floor((s % 3600) / 60)} min`
      : `${Math.floor(s / 60)} min ${String(s % 60).padStart(2, '0')}`;
  }
  function choose(name: string) {
    if (selected !== name) {
      count = 1;
      itemId = 'antidote';
      search = '';
      outageMinutes = status.settings?.['outage-minutes'] ?? 10;
    }
    tab = 'map';
    selected = name;
    selection = null;
    if (name) reveal(status.survivors?.find((p: any) => p.name === name));
    requestAnimationFrame(() => {
      if (window.innerWidth <= 1000)
        context?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    });
  }
  function reveal(point: any) {
    if (!point) return;
    if (status.mapRenderedAt) overview = false;
    if (status.blueMap?.available && !demo && (!map || !status.mapRenderedAt ||
        point.x < map.minX || point.z < map.minZ || point.x >= map.minX + map.size || point.z >= map.minZ + map.size)) {
      overview = false;
      lightMap = false;
    }
  }
  function choosePoint(point: any) {
    reveal(point);
    selection = point?.bagId ? { bagId: point.bagId, world: point.world, epoch: status.epoch } : point;
    if (point) selected = '';
    requestAnimationFrame(() => {
      if (window.innerWidth <= 1000)
        context?.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
    });
  }
  function itemIcon(item: any) {
    const bottle = barDrinks.get(item.id);
    if (bottle) return bottle;
    if (
      status?.weaponModels &&
      ['pistol', 'shotgun', 'smg', 'rocket_launcher'].includes(item.id)
    )
      return asset(`weapons/${item.id}.svg`);
    return iconUrl(item.icon || `minecraft:${oldIcons[item.id] || 'paper'}`);
  }
</script>

<header class="gz-heading">
  <GroundZeroSky night={status?.time?.night} />
  <div class="identity">
    <div class="clockline">
      <span class="state" class:live={open}
        >{status?.stale
          ? 'Hors ligne'
          : open
            ? 'En direct'
            : status?.installed
              ? 'En pause'
              : 'Ground Zero'}</span
      >
      {#if status?.time}
        <Icon name={status.time.night ? 'moon' : 'sun'} size={15} />
        Jour {status.time.day + 1}{clock ? ' · ' + clock : ''}
      {/if}
    </div>
    <h1>Ground Zero</h1>
    {#if status?.installed && !status.stale}
      <div class="totals">
        <span
          ><Icon name="users" size={16} />
          {survivors.length} survivant{survivors.length > 1 ? 's' : ''}</span
        >
        <span
          ><Icon name="skull" size={16} />
          {status.infectedTotal ?? 0} infectés</span
        >
        <span
          >{(status.activePreset &&
            status.presets?.[status.activePreset]?.label) ||
            'Sur mesure'}</span
        >
      </div>
    {/if}
  </div>
  {#if status?.installed}<div class="header-actions">
      <button
        class="gz-copy"
        onclick={openMaintenance}
        aria-label="Sauvegardes de Ground Zero"
        ><Icon name="save" size={17} /><span>Sauvegardes</span></button
      >
      <button class="secondary" disabled={!!busy || resetting} onclick={() => reset?.show()}>
        <Icon name="refresh" size={16} />Nouvelle partie
      </button>
      <button
        class={status.enabled ? 'secondary' : 'primary'}
        disabled={!!busy || resetting || status.stale || (!status.enabled && !status.world)}
        onclick={() =>
          status.enabled
            ? ask({
                action: 'disable',
                title: 'Mettre Ground Zero en pause',
                description:
                  'Les survivants présents retrouvent leur survie habituelle. Leurs vies sont sauvegardées et les horloges sont figées.',
              })
            : act('enable')}
        ><Icon
          name={status.enabled ? 'moon' : 'sun'}
          size={16}
        />{status.enabled ? 'Pause' : 'Ouvrir'}</button
      >
    </div>{/if}
</header>
<NewGame mode="zero" {status} bind:this={reset} bind:pending={resetting}
  refresh={() => { frame = selection = null; void load(); }} />

{#if rebuildMessage}
  <div class="notice rebuild" class:error={rebuildFailed} role="status">
    {rebuildMessage}
    {#if !rebuildJob}
      <button class="quiet" onclick={() => (rebuildMessage = '')}>Fermer</button>
    {/if}
  </div>
{/if}
{#if loadError}<p class="notice error" role="alert">
    {loadError} <button class="quiet" onclick={load}>Réessayer</button>
  </p>{/if}
{#if !status}<p class="muted">Lecture de la partie…</p>
{:else if !status.installed}<article class="card empty large">
    <Icon name="skull" size={34} />
    <h2>Ground Zero n’est pas installé</h2>
    <p>
      Ajoute l’extension DuckCatApocalypse, puis crée son monde dédié depuis
      cette page.
    </p>
  </article>
{:else}
  {#if status.stale && !rebuildJob}<p class="notice" role="status">
      Le scénario ne répond plus depuis {duration(status.ageSeconds)}. Les
      actions seront disponibles à son retour.
    </p>{/if}
  {#if !rebuildJob && (status.problem || status.configProblem)}<p
      class="notice error"
      role="alert"
    >
      {status.problem || status.configProblem}
    </p>{/if}
  <nav class="gz-tabs" aria-label="Administration Ground Zero">
    {#each sections as section}
      <button
        class:active={tab === section.id}
        aria-pressed={tab === section.id}
        onclick={() => changeTab(section.id)}
      >
        <Icon name={section.icon} size={17} />{section.label}
      </button>
    {/each}
  </nav>

  {#if sky && (tab === 'maintenance' || sky.phase !== 'idle')}
    <GroundZeroAtmosphere
      {status}
      {ask}
      management={tab === 'maintenance'}
      pending={weatherPending || !!busy}
      countdown={remaining(sky.secondsLeft)}
      manage={() => changeTab('maintenance')}
      settings={() => openWeatherSettings('atmosphere')}
    />
  {/if}
  {#if cold && (tab === 'maintenance' || cold.phase !== 'idle')}
    <GroundZeroCold
      {status}
      {ask}
      {busy}
      management={tab === 'maintenance'}
      pending={weatherPending}
      countdown={remaining(cold.secondsLeft, cold.paused)}
      manage={() => changeTab('maintenance')}
      settings={() => openWeatherSettings('cold-front')}
    />
  {/if}
  {#if showRules}<div hidden={tab !== 'rules'}>
      <GroundZeroRules bind:this={rulesPanel} {status} {busy} {act} {ask} />
    </div>{/if}
  {#if showBestiary}<div hidden={tab !== 'bestiary'}>
      <GroundZeroBestiary {status} {busy} {act} compare={(targetId: string) => comparison = {targetId}} />
    </div>{/if}
  {#if tab === 'maintenance'}
    <GroundZeroMaintenance
      {status}
      {busy}
      {report}
      {act}
      {ask}
      {openMaintenance}
    />
  {:else if tab === 'journal'}
    <GroundZeroJournal {status} {choose} />
  {:else if tab === 'map'}
    {#if !status.stale && status.threat}
      <div class="pressure" class:critical={status.threat.phase === 'peak'}>
        <div class="level">
          <Icon name="skull" size={18} />
          {#if wave}
            <strong>{wave.wave ? 'Vague ' + wave.wave : 'Préparation'}</strong>
          {:else}
            <strong>Menace {threatLevel(status.threat.level).toLocaleString('fr')}</strong>
          {/if}
          {#if wave?.wave !== 0}<span>/ {threatLimit(status.threat)}</span>{/if}
          <meter
            min="0"
            max={threatLimit(status.threat)}
            value={wave?.wave ?? status.threat.level}
            aria-label={wave ? 'Vague actuelle' : 'Niveau de menace'}
          ></meter>
        </div>
        {#if wave}
          <div class="boosts">
            Infectés <strong>PV {increase(wave.healthMultiplier)}</strong> ·
            <strong>Dégâts {increase(wave.damageMultiplier)}</strong>
          </div>
        {/if}
        <div class="phase">
          <strong>{phases[status.threat.phase] || 'Phase inconnue'}</strong>
          <time>{phaseLeft}</time>
          {#if !wave}<span>· {status.threat.hordes ?? 0} hordes</span>{/if}
        </div>
        {#if bites.length}
          <button class="urgent" onclick={() => choose(bites[0].name)}
            ><Icon name="heart" size={16} />
            {bites[0].name} · {infectionLabel(bites[0])} · {remaining(bites[0].infectionSeconds)}
            {#if bites.length > 1}
              +{bites.length - 1}{/if}<Icon name="chevron" size={15} />
          </button>
        {:else}
          <button class="quiet" onclick={async () => {
            changeTab('rules');
            await tick();
            rulesPanel?.showThreat();
          }}
            >Régler la menace <Icon name="chevron" size={14} /></button
          >
        {/if}
      </div>
    {/if}
    <div class="gz-workspace" bind:this={mapPanel}>
      <div class="map-stack">
        <article class="card map-card">
          <div class="map-line">
            <h2>Carte de la ville</h2>
            <div class="inline">
              {#if liveMap && open}
                <span class="cadence" class:offline={mapStatus.stale}>
                  {mapStatus.stale ? 'En attente' : 'Direct · 1 s'}
                </span>
              {/if}
              {#if status.express?.length && status.mapRenderedAt}
                <button class="secondary" aria-pressed={overview} onclick={() => { overview = !overview; lightMap = true; }}>
                  {overview ? 'Retour en 2D' : 'Plan complet'}
                </button>
              {/if}
              {#if status.blueMap?.available && !demo}
                <button
                  class="secondary"
                  disabled={!lightMap && !status.mapRenderedAt && !status.express?.length}
                  onclick={() => {
                    lightMap = overview ? false : !lightMap;
                    overview = lightMap && !status.mapRenderedAt && !!status.express?.length;
                    selection = null;
                  }}>{overview || lightMap ? 'Vue 3D' : 'Vue 2D'}</button
                >
              {/if}
              <button
                class="icon-button"
                aria-label="Options de rendu de la carte"
                onclick={() => changeTab('maintenance')}
                ><Icon name="settings" size={18} /></button
              >
            </div>
          </div>
          <div class="layers" class:live={liveMap} role="group" aria-label="Calques de la carte et du sonar">
            <button
              aria-pressed={showInfected}
              disabled={!status.capabilities?.includes('infected-map')}
              onclick={toggleInfected}
            >
              <Icon name="skull" size={15} /> Infectés · {infectedPositions.length}
            </button>
            <button
              aria-pressed={showRescue}
              onclick={() => (showRescue = !showRescue)}
              ><Icon name="box" size={15} /> Secours</button
            >
            <button
              aria-pressed={showPlaces}
              onclick={() => (showPlaces = !showPlaces)}
              ><Icon name="pin" size={15} /> Lieux</button
            >
            {#if liveMap}
              <button class="sound" aria-pressed={showNoise} onclick={() => (showNoise = !showNoise)}
                title="Bruits et tirs des 12 dernières secondes"><Icon name="sound" size={16} /> Bruit · {atlasStatus.noiseZones.length}</button>
              <button class="sieges" aria-pressed={showSieges} onclick={() => (showSieges = !showSieges)}
                title="Blocs actuellement attaqués"><Icon name="siege" size={16} /> Sièges · {atlasStatus.activeSieges.length}</button>
              <button aria-pressed={showVehicles} onclick={() => (showVehicles = !showVehicles)}
                title="Véhicules chargés"><Icon name="car" size={16} /> Véhicules · {atlasStatus.vehiclePositions.length}</button>
            {/if}
          </div>
          {#if plan}
            <GroundZeroMetro
              express={status.express || []}
              {plan}
              bind:showMetro
              {ask}
              {choosePoint}
              world={status.world}
              {sliceY}
              disabled={!!busy || status.stale || status.mapRendering}
            />
          {/if}
          {#if status.mapRendering}
            <p class="notice" role="status">Calcul de la carte 2D en cours…</p>
          {:else if lightMap && map?.sliceY != null}
            <p class="slice">Coupe Y {map.sliceY}{demo ? ' · démonstration' : ''}
              {#if sewerCut} · Repères de Y 55 à 58
              {:else if plan?.y === map.sliceY} · Repères à ±3 blocs{plan.transfers?.length ? ' et dans les correspondances' : ''}
                · {demo ? 'Tracé théorique' : 'Rails relevés · Accès et passages prévus'}{/if}</p>
          {/if}
          {#if overview && status.express?.length}
            <p class="notice">Plan des quartiers · {status.express.length > 16 ? '15 360' : '4 800'} blocs. Les bâtiments et les positions en direct sont sur les vues de terrain.</p>
            <EstuaryChart {plan} stops={status.express} locate={(s) => {
              choosePoint({world:status.world,x:s.x,z:s.z,label:s.name});
              if (status.blueMap?.available && !demo) { overview = false; lightMap = false; }
            }} />
            {#if !status.mapRenderedAt}
              <button class="secondary" onclick={() => changeTab('maintenance')}>Préparer l’image 2D</button>
            {/if}
          {:else if status.blueMap?.available && !lightMap && !demo}
            {#if policy === 'idle'}<p class="notice">Le rendu 3D attend la déconnexion des joueurs. Les marqueurs continuent de bouger.</p>{/if}
            {#key status.epoch}
            <GroundZeroMap
              {metro}
              {pickedPoint}
              status={mapStatus}
              {showNoise}
              {showSieges}
              {showVehicles}
              {selected}
              {showInfected}
              {showPlaces}
              {showRescue}
              onSelect={choose}
              onPoint={choosePoint}
            />
            {/key}
          {:else if map && status.mapRenderedAt}
            {#if status.express?.length && map.size < (status.express.length > 16 ? 15360 : 4800)}
              <p class="notice">Rendu partiel de {map.size.toLocaleString('fr-FR')} blocs de côté · <button class="secondary" onclick={() => overview=true}>Voir tous les quartiers</button></p>
            {/if}
            <GroundZeroAtlas
              {metro}
              initialZoom={focus && 'bagId' in focus && selection?.bagId === focus.bagId ? 2 : 1}
              status={atlasStatus}
              {showNoise}
              {showSieges}
              {showVehicles}
              {selected}
              pickedPoint={sewerCut && !sewerPoint(pickedPoint) ? null : pickedPoint}
              {showInfected}
              {showPlaces}
              {showRescue}
              onSelect={choose}
              onPoint={choosePoint}
            />
            <div class="caption">
              <span>{mapStatus.stale ? 'Positions indisponibles' : liveMap
                ? (showNoise ? 'Bruits sur 12 s · cercle = portée' : 'Positions toutes les secondes')
                : 'Positions toutes les 5 s'}</span>
              <span
                >Terrain du {new Date(status.mapRenderedAt).toLocaleString(
                  'fr-FR',
                )}</span
              >
            </div>
          {:else}
            <div class="map-empty">
              <Icon name="map" size={36} />
              <h3>Carte en attente de rendu</h3>
              <button
                class="secondary"
                disabled={status.stale || !status.world}
                onclick={() => changeTab('maintenance')}
                >Préparer la carte</button
              >
            </div>
          {/if}
        </article>
        {#if status.capabilities?.includes('departure')}
          <article class="card departure-card">
            <div>
              <h2><Icon name="users" size={18} />{beds ? 'Départ simultané' : 'Départ ensemble'}</h2>
              <p class="muted small">
                {status.departure?.members?.length
                  ? status.departure.members.join(' · ')
                  : 'Dans le jeu : /apocalypse join → Attendre le groupe.'}
              </p>
              {#if status.departure?.members?.length}<p class="muted small">
                  {status.departure.target} · {status.departure.phase ===
                  'waiting'
                    ? 'En attente'
                    : status.departure.phase === 'preparing'
                      ? (beds ? 'Recherche de chambres libres…' : 'Préparation du point de départ…')
                      : 'Compte à rebours commun en cours'}
                </p>{/if}
            </div>
            {#if status.departure?.members?.length}<div class="inline">
                <button
                  class="primary"
                  disabled={!!busy ||
                    status.stale ||
                    status.departure.phase !== 'waiting'}
                  onclick={() =>
                    ask({
                      action: 'departure-start',
                      title: 'Lancer le groupe',
                      description: `Départ de ${status.departure.members.join(', ')} après un compte à rebours commun de 5 secondes.${beds ? ' Les joueurs se réveilleront dans des chambres séparées et pourront se retrouver au GPS.' : ''} Les inventaires habituels sont conservés à part.`,
                    })}><Icon name="arrow" size={16} />Départ · 5 s</button
                >
                <button
                  class="secondary"
                  disabled={!!busy || status.stale}
                  onclick={() =>
                    ask({
                      action: 'departure-cancel',
                      title: 'Annuler le départ',
                      description:
                        'Retirer les participants de la salle d’attente, sans modifier leurs inventaires.',
                    })}>Annuler</button
                >
              </div>{/if}
          </article>
        {/if}
      </div>
      <aside
        class="card gz-context"
        bind:this={context}
        aria-label="Actions sur le survivant"
      >
        {#if pickedPoint}
          <div class="card-heading">
            <h2>{pickedPoint.label || 'Point sur la carte'}</h2>
            <button
              class="icon-button"
              aria-label="Fermer le point"
              onclick={() => (selection = null)}
              ><Icon name="close" size={16} /></button
            >
          </div>
          <p class="muted small">
            X {pickedPoint.x} · {pickedPoint.y == null
              ? 'Surface'
              : `Y ${pickedPoint.y}`} · Z {pickedPoint.z}
          </p>
          {#if pickedPoint.bag}
            {@const bag = pickedPoint.bag}
            <section class="recovery" class:guarded={bag.guarded} aria-label="Récupération du sac">
              <strong><Icon name={bag.guarded ? 'skull' : 'bag'} size={17} />
                {bag.items} objet{bag.items > 1 ? 's' : ''} · {remaining(bag.secondsLeft)} avant disparition</strong>
              {#if bag.guarded}
                <p>Élimine le Revenant pour faire tomber le sac de {bag.owner}.</p>
              {/if}
              <p>Clic droit à proximité. Les nouveaux sacs à dos sont accessibles à tous les survivants pendant 10 minutes. Les anciens dépôts restent privés.</p>
            </section>
          {/if}
          <p class="muted small">
            Rejoins ce point avec ton personnage. Le sol sera vérifié avant le
            déplacement.
          </p>
          <button
            class="primary"
            disabled={!!busy ||
              !!teleportJob ||
              !myself ||
              !open ||
              !status.capabilities?.includes('map-teleport')}
            onclick={() =>
              ask({
                action: 'teleport-point',
                value: { world: pickedPoint.world, x: pickedPoint.x, y: pickedPoint.y, z: pickedPoint.z },
                title: 'Se téléporter ici',
                description: `Déplacer ${myself?.name || username} au point ${pickedPoint.x} · ${pickedPoint.z}. Ton inventaire et ta progression sont conservés.`,
              })}
          >
            <Icon name="pin" size={16} />{teleportJob
              ? 'Préparation…'
              : 'Me téléporter ici'}</button
          >
          {#if !myself}<p class="notice">
              Connecte-toi à Minecraft avec le même pseudo que ton compte web et
              entre dans Ground Zero.
            </p>{/if}
          {#if !status.capabilities?.includes('map-teleport')}<p
              class="muted small"
            >
              Disponible après activation de la mise à jour du plugin.
            </p>{/if}
        {:else if survivor}
          <div class="card-heading">
            <div class="person-heading">
              <span class="account-avatar">{survivor.name.slice(0, 2)}</span>
              <div>
                <h2>{survivor.name}</h2>
                <small class="muted"
                  >{survivor.inRefuge
                    ? 'Au refuge'
                    : survivor.sector || 'En exploration'}</small
                >
              </div>
            </div>
            <button
              class="icon-button"
              aria-label="Fermer la sélection"
              onclick={() => (selected = '')}
              ><Icon name="close" size={16} /></button
            >
          </div>

          <div class="survivor-facts">
            <span
              ><Icon name="heart" size={15} />{survivor.health ?? '—'} / {survivor.maxHealth ?? 20} PV</span
            ><span>{duration(survivor.lifeSeconds)}</span><span
              >{survivor.points ?? 0} points</span
            >
          </div>
          {#if survivor.skills?.vitality != null && survivor.skills?.strength != null}
            <p class="muted small">
              Vitalité {survivor.skills.vitality} · Force {survivor.skills.strength}
            </p>
          {/if}
          {#if survivor.water != null}
            <p class="hydration">
              Eau {survivor.water} %
              <progress
                max="100"
                value={survivor.water}
                aria-label="Hydratation"
              ></progress>
              {#if !gauges && (radarPlayer?.inVehicle ?? survivor.inVehicle)}
                · En véhicule{/if}
            </p>
          {/if}
          {#if gauges}
            <section class="cockpit" aria-label="État du véhicule">
              <div>
                <b><Icon name="car" size={18} /> {gauges.model}</b>
                <strong>{gauges.kmh} km/h</strong>
              </div>
              <label class:low={gauges.fuel < gauges.capacity * .2}>
                <span>Essence <b>{gauges.fuel > 0 && gauges.fuel < .1 ? '<0,1' : litres.format(gauges.fuel)} / {litres.format(gauges.capacity)} L</b></span>
                <progress max={gauges.capacity} value={gauges.fuel} aria-label="Essence"></progress>
              </label>
              <label class:low={gauges.engine < 30}>
                <span>Véhicule <b>{gauges.engine} %</b></span>
                <progress max="100" value={gauges.engine} aria-label="Intégrité du véhicule"></progress>
              </label>
              <small><Icon name="sound" size={15} /> Bruit du moteur · {gauges.noise} blocs</small>
              {#if gauges.attached > 0}
                <aside>
                  <b>{gauges.attached === 1 ? '1 infecté accroché' : gauges.attached + ' infectés accrochés'}</b>
                  Frein à main avec <kbd>Saut</kbd>
                </aside>
              {:else if gauges.engine === 0 || gauges.fuel === 0}
                <aside>{gauges.engine === 0 ? 'Véhicule immobilisé · Kit ou ferraille' : 'Réservoir vide · Jerrican requis'}</aside>
              {/if}
            </section>
          {/if}
          {#if sky?.kind === 'rain' && sky.phase === 'active' && survivor.rainExposure != null}
            {@const aboard = radarPlayer?.inVehicle ?? survivor.inVehicle}
            <div class="exposure" class:frozen={!aboard && survivor.rainExposure >= 100}>
              <span>Pluie contaminée <strong>{survivor.rainExposure} %</strong></span>
              <progress max="100" value={survivor.rainExposure} aria-label="Exposition à la pluie"></progress>
              {#if aboard}
                <small>À l’abri dans le véhicule.</small>
              {:else if survivor.rainExposure >= 100}
                Dégâts à ciel ouvert.
              {/if}
            </div>
          {/if}
          {#if cold?.phase === 'active' && survivor.cold}
            {@const exposure = survivor.cold.exposure}
            <div class="exposure" class:frozen={exposure >= 100}>
              <span>Exposition au froid <strong>{exposure} %</strong></span>
              <progress max="100" value={exposure} aria-label="Exposition au froid"></progress>
              <small>
                {survivor.cold.protection || 'Sans protection'}
                {#if exposure >= 100} · Les claquements de dents attirent les infectés.{/if}
              </small>
            </div>
          {/if}
          {#if survivor.infectionSeconds != null}
            <GroundZeroInfection player={survivor} countdown={remaining(survivor.infectionSeconds)}
              thirst={status.settings?.thirst !== false} />
            {#if survivor.infectionPercent !== 100 && status.items?.some((i: any) => i.id === 'antidote')}
              <button
                class="primary help"
                disabled={!!busy || !open}
                onclick={() =>
                  ask({
                    action: 'give',
                    value: {
                      player: survivor.name,
                      item: 'antidote',
                      count: 1,
                    },
                    title: 'Donner un antidote',
                    description: `Ajouter un antidote à l’inventaire de ${survivor.name} ? Il faudra encore le boire en jeu.`,
                  })}><Icon name="heart" size={16} />Donner un antidote</button
              >
            {/if}
          {/if}
          <details class="equipment">
            <summary>Sonar et position{radarPlayer ? ' · X ' + radarPlayer.x + ' Z ' + radarPlayer.z : ''}</summary>
            {#if radarPlayer}
              <GroundZeroRadar status={mapStatus} player={radarPlayer} {showNoise} {showSieges} {showVehicles} {showRescue} {showInfected} />
            {:else}
              <p>En attente de la position de {survivor.name}.</p>
            {/if}
          </details>
          {#if survivor.team}<p class="muted small">
              Équipe · {survivor.team}
            </p>{/if}
          <details class="equipment" bind:this={catalogue}>
            <summary>Donner un objet</summary>
            <p class="muted small">
              Don administrateur identifié dans le journal.
            </p>
            {#if status.weaponLab}
              <button class="secondary" onclick={() => comparison = {weaponId: itemId}}>Comparer les armes</button>
            {/if}
            <label class="item-search"
              ><Icon name="search" size={16} /><input
                aria-label="Chercher un objet Ground Zero"
                placeholder="Antidote, arme, matériel…"
                bind:value={search}
              /></label
            >
            <div class="gz-items" aria-label="Catalogue Ground Zero">
              {#each items as item (item.id)}<button
                  class:chosen={itemId === item.id}
                  aria-pressed={itemId === item.id}
                  title={item.name}
                  onclick={() => {
                    itemId = item.id;
                    count = Math.min(count || 1, item.maxStack ?? 64);
                  }}
                >
                  <img
                    src={itemIcon(item)}
                    alt=""
                    loading="lazy"
                    width="32"
                    height="32"
                  /><span>{item.name}</span></button
                >{/each}
            </div>
            {#if !items.length}<p class="muted small">
                Aucun objet correspondant.
              </p>{/if}
            {#if barDrinks.has(itemId) && items.some((item) => item.id === itemId)}
              <p class="muted small">
                {itemId === 'beer' ? 'Hydratation +25 points, la moitié d’une bouteille d’eau.' : 'Ne désaltère pas.'}
                Dégâts reçus réduits de 50 % pendant les 60 s d’ivresse.
                Une autre bouteille relance la minute sans cumuler la réduction. Le lait met fin à l’effet.
              </p>
            {/if}
            <form
              class="give-form"
              onsubmit={(e) => {
                e.preventDefault();
                ask({
                  action: 'give',
                  value: { player: survivor.name, item: itemId, count },
                  title: 'Confirmer le don',
                  description: `Donner ${count} × ${chosenItem?.name || itemId} à ${survivor.name}. Le don sera tracé.`,
                });
              }}
            >
              <label
                >Quantité (max. {maxGift})<input
                  type="number"
                  min="1"
                  max={maxGift}
                  bind:value={count}
                  required
                /></label
              ><button
                class="primary"
                disabled={!!busy ||
                  !open ||
                  !chosenItem ||
                  !items.some((i) => i.id === itemId)}
                ><Icon name="box" size={16} />Donner</button
              >
            </form>
          </details>
          {#if status.capabilities?.includes('power-grid') && status.settings?.economy}
            <details class="equipment">
              <summary
                >{survivor.powerOff
                  ? 'Quartier en panne'
                  : 'Courant du quartier'}</summary
              >
              {#if !survivor.powerOff}
                <label
                  >Durée de la panne (min)<input
                    type="number"
                    min="1"
                    max="240"
                    required
                    bind:value={outageMinutes}
                  /></label
                >
              {/if}
              <button
                class="secondary"
                disabled={!!busy ||
                  !open ||
                  survivor.inRefuge ||
                  (!survivor.powerOff &&
                    (!status.settings.outages ||
                      !Number.isInteger(outageMinutes) ||
                      outageMinutes < 1 ||
                      outageMinutes > 240))}
                onclick={() =>
                  ask({
                    action: 'outage',
                    value: {
                      player: survivor.name,
                      minutes: survivor.powerOff ? 'stop' : outageMinutes,
                    },
                    title: survivor.powerOff
                      ? 'Rétablir le courant'
                      : 'Couper le courant',
                    description: `Dans le quartier où se trouve ${survivor.name} au moment de la confirmation, les lampadaires, les pompes et les distributeurs ${survivor.powerOff ? 'seront réactivés.' : 'seront arrêtés pendant ' + outageMinutes + ' min.'}`,
                    danger: !survivor.powerOff,
                  })}
              >
                {survivor.powerOff
                  ? 'Rétablir le courant'
                  : 'Déclencher la panne'}
              </button>
              {#if survivor.inRefuge || !status.settings.outages}<p
                  class="muted small"
                >
                  {survivor.inRefuge
                    ? 'Le refuge est protégé.'
                    : 'Les pannes sont désactivées dans les règles.'}
                </p>{/if}
            </details>
          {/if}
          <div class="survivor-actions">
            {#if status.capabilities?.includes('teleport')}
              <form
                class="rendezvous"
                onsubmit={(e) => {
                  e.preventDefault();
                  ask({
                    action: 'teleport',
                    value: { player: survivor.name, target: destination },
                    title: 'Rejoindre un survivant',
                    description: `Déplacer ${survivor.name} à un emplacement sûr près de ${destination}. L’inventaire, les points et les infections sont conservés. Le déplacement sera tracé.`,
                  });
                }}
              >
                <label
                  >Déplacer {survivor.name} près de<select
                    aria-label="Survivant à rejoindre"
                    bind:value={destination}
                    disabled={!destinations.length || !!busy || status.stale}
                  >
                    {#each destinations as target}<option value={target.name}
                        >{target.name}</option
                      >{/each}
                  </select></label
                >
                <button
                  class="secondary"
                  disabled={!destination || !!busy || status.stale}
                  ><Icon name="pin" size={16} />Rejoindre ce joueur</button
                >
                {#if !destinations.length}<small class="muted"
                    >Un autre survivant doit être présent dans Ground Zero.</small
                  >{/if}
              </form>
            {/if}
            <button
              class="secondary"
              disabled={!!busy || !open || survivor.inRefuge}
              onclick={() =>
                ask({
                  action: 'horde',
                  value: survivor.name,
                  title: 'Envoyer une horde',
                  description: `Envoyer les infectés vers ${survivor.name}. Cette action rend sa situation plus dangereuse.`,
                  danger: true,
                })}><Icon name="skull" size={16} />Envoyer une horde</button
            >
            {#if status.capabilities?.includes('supply-drops')}<button
                class="secondary"
                disabled={!!busy ||
                  !open ||
                  survivor.inRefuge ||
                  status.supplyDrops?.length >= 3}
                onclick={() =>
                  ask({
                    action: 'drop',
                    value: survivor.name,
                    title: 'Largage de ravitaillement',
                    description: `Annoncer à la radio une caisse de vivres et d’armes près de ${survivor.name}. Elle disparaît si personne ne l’ouvre à temps.`,
                  })}><Icon name="box" size={16} />Larguer une caisse</button
              >{/if}
            {#if status.capabilities?.includes('survivors')}<button
                class="secondary"
                disabled={!!busy || !open || survivor.inRefuge}
                onclick={() =>
                  ask({
                    action: 'survivor',
                    value: survivor.name,
                    title: 'Appel d’un survivant',
                    description: `Un survivant appelle à l’aide à 40–90 blocs de ${survivor.name}. Certains sont déjà mordus.`,
                  })}><Icon name="users" size={16} />Survivant à sauver</button
              >{/if}
            {#if status.capabilities?.includes('nemesis')}<button
                class="secondary"
                disabled={!!busy ||
                  !open ||
                  survivor.inRefuge ||
                  status.nemesis?.incoming ||
                  status.nemesis?.alive}
                onclick={() =>
                  ask({
                    action: 'nemesis',
                    value: survivor.name,
                    title: 'Faire venir le Némésis',
                    description: `Némésis apparaît entre 80 et 120 blocs de ${survivor.name}. Il suit les bruits et peut tuer en un coup.`,
                    danger: true,
                  })}><Icon name="skull" size={16} />Némésis</button
              >{/if}
            <button
              class="secondary"
              disabled={!!busy || status.stale}
              onclick={() =>
                ask({
                  action: 'evacuate',
                  value: survivor.name,
                  title: 'Évacuer le survivant',
                  description: `Ramener ${survivor.name} dans sa survie habituelle. Sa vie Ground Zero est sauvegardée pour son retour.`,
                })}
              ><Icon name="logout" size={16} />Évacuer vers la survie</button
            >
            <button class="quiet" onclick={() => openPlayer(survivor.name)}
              ><Icon name="users" size={16} />Fiche du joueur</button
            >
          </div>
        {:else}
          <GroundZeroWatch
            status={mapStatus}
            {choose}
            point={pickSignal}
            journal={() => changeTab('journal')}
            {remaining}
          />
        {/if}
      </aside>
    </div>
    {#if status.capabilities?.some( (c: string) => ['supply-drops', 'survivors', 'nemesis'].includes(c) ) && !status.stale}
      <article class="card survival-card">
        {#if status.capabilities.includes('supply-drops')}
          <section>
            <h2><Icon name="box" size={17} />Ravitaillement</h2>
            <p>
              {!status.settings?.['supply-drops']
                ? 'Largages désactivés'
                : status.nextSupplyDropSeconds >= 0
                  ? 'Prochain largage dans ' +
                    remaining(status.nextSupplyDropSeconds)
                  : 'En attente de survivants'}
            </p>
          </section>
        {/if}
        {#if status.capabilities.includes('nemesis')}
          <section>
            <h2><Icon name="skull" size={17} />Némésis</h2>
            <p>
              {status.nemesis?.alive
                ? 'En chasse · ' + nemesisLabel(status.nemesis)
                : status.nemesis?.incoming
                  ? 'Arrivée en préparation'
                  : status.settings?.boss === false
                    ? 'Apparitions désactivées'
                    : 'Prochaine apparition dans ' +
                      (status.nemesis?.nextIn ?? '—') +
                      ' vague(s)'}
            </p>
          </section>
        {/if}
        {#if status.capabilities.includes('survivors')}
          <section>
            <h2><Icon name="users" size={17} />Civils en fuite</h2>
            {#each status.survivorNpcs || [] as npc}
              <p>
                {npc.name} · {(
                  {
                    engineer: 'ingénieur',
                    scientist: 'scientifique',
                    guard: 'garde',
                    explorer: 'explorateur',
                    cook: 'cuisinier',
                  } as any
                )[npc.role] || npc.role}
                · {npc.state === 'infected'
                  ? 'mordu'
                  : 'en fuite'}
              </p>
            {:else}<p>Aucun appel en cours</p>{/each}
          </section>
        {/if}
      </article>
    {/if}
  {/if}
{/if}

{#if comparison}
  <div class="modal-backdrop" role="presentation">
    <div class="modal wide" use:modal={{close: () => comparison = undefined}}
      role="dialog" aria-modal="true" aria-labelledby="compare-title" tabindex="-1">
      <div class="modal-heading">
        <h2 id="compare-title">Comparer les armes</h2>
        <button class="icon-button" aria-label="Fermer le comparateur"
          onclick={() => comparison = undefined}><Icon name="close" /></button>
      </div>
      <Items {toast} {status} {...comparison} />
    </div>
  </div>
{/if}
{#if intent}<div class="modal-backdrop" role="presentation">
    <div
      class="modal"
      use:modal={{
        close: () => {
          if (!busy) intent = null;
        },
      }}
      role="dialog"
      aria-modal="true"
      aria-labelledby="gz-confirm-title"
      tabindex="-1"
    >
      <div class="modal-heading">
        <h2 id="gz-confirm-title">{intent.title}</h2>
        <button
          class="icon-button"
          aria-label="Fermer la confirmation"
          disabled={!!busy}
          onclick={() => (intent = null)}><Icon name="close" /></button
        >
      </div>
      <p>{intent.description}</p>
      {#if obsoleteWeather}
        <p role="status">La situation a changé. Ferme cette fenêtre pour voir la météo actuelle.</p>
      {/if}
      <form
        onsubmit={(e) => {
          e.preventDefault();
          if (intent.action === 'terrain-rebuild') return void rebuild(e.currentTarget);
          if (!intent.required || confirmText === intent.required)
            act(intent.action, intent.value, intent.required);
        }}
      >
        {#if intent.action === 'terrain-rebuild'}
          <label>{demo ? 'Code de démonstration (demo)' : 'Mot de passe du panneau'}
            <input name="password" type="password" autocomplete="current-password" required />
          </label>
          {#if rebuildIssue(status)}<p role="alert">{rebuildIssue(status)}</p>{/if}
        {/if}
        {#if intent.required}<label
            >Tape {intent.required} pour confirmer<input
              bind:value={confirmText}
              autocomplete="off"
              autocapitalize="off"
              spellcheck="false"
              required
            /></label
          >{/if}
        <div class="confirmation-actions">
          <button
            type="button"
            class="secondary"
            disabled={!!busy}
            onclick={() => (intent = null)}>Annuler</button
          ><button
            class={intent.danger ? 'danger' : 'primary'}
            disabled={!!busy ||
              status?.stale ||
              (intent.action === 'terrain-rebuild' && !!rebuildIssue(status)) ||
              obsoleteWeather ||
              (!!intent.required && confirmText !== intent.required)}
            >{busy ? 'Application…' : 'Confirmer'}</button
          >
        </div>
      </form>
    </div>
  </div>{/if}

<style>
  .notice.rebuild {
    overflow-wrap: anywhere;
  }
  .slice {
    color: #88d5ff;
    font-size: 12px;
  }
  .header-actions {
    display: flex;
    gap: 8px;
  }
  @media (max-width: 900px) {
    .gz-copy span {
      display: none;
    }
    .header-actions {
      gap: 4px;
    }
    .header-actions .gz-copy {
      padding: 6px;
      min-width: 32px;
    }
  }
  @media (max-width: 420px) {
    .header-actions .gz-copy {
      display: none;
    }
  }
  .departure-card {
    display: flex;
    align-items: center;
    justify-content: space-between;
    gap: 14px;
    margin: 0 0 14px;
  }
  .departure-card h2 {
    display: flex;
    align-items: center;
    gap: 8px;
    font-size: 14px;
  }
  .departure-card p {
    margin: 5px 0 0;
    overflow-wrap: anywhere;
  }
  .rendezvous {
    display: grid;
    gap: 9px;
    padding-bottom: 14px;
    border-bottom: 1px solid var(--border);
  }
  .rendezvous label {
    display: grid;
    gap: 7px;
    overflow-wrap: anywhere;
  }
  .rendezvous select {
    width: 100%;
    min-width: 0;
  }
  @media (max-width: 600px) {
    .departure-card {
      align-items: stretch;
      flex-direction: column;
    }
    .rendezvous select {
      font-size: 16px;
    }
  }
  .notice {
    display: flex;
    gap: 8px;
    align-items: center;
    padding: 11px 13px;
    margin: 0 0 14px;
    font-size: 12px;
    border: 1px solid var(--border);
    border-radius: 10px;
    background: var(--surface2);
    color: var(--soft);
  }
  .notice.error {
    color: #f3ab99;
    border-color: #805446;
  }
  .notice :global(svg) {
    flex-shrink: 0;
  }
  .small {
    font-size: 11px;
    line-height: 1.6;
  }
  .map-empty {
    display: grid;
    justify-items: center;
    align-content: center;
    min-height: 300px;
    text-align: center;
    color: var(--muted);
    gap: 9px;
    background: var(--surface2);
    border-radius: 12px;
    padding: 24px;
  }
  .map-empty h3 {
    color: var(--text);
  }
  .gz-context {
    scroll-margin: 90px 0;
  }
  .recovery {
    display: grid;
    gap: 7px;
    padding: 12px;
    border-radius: 9px;
    margin: 14px 0;
    background: #e5b3ff0d;
    border: 1px solid #e5b3ff40;
    font-size: 13px;
    line-height: 1.45;
  }
  .recovery p { margin: 0; }
  .recovery strong { display: flex; align-items: center; gap: 6px; color: #f9cdff; }
  .recovery.guarded { background: #ff688014; border-color: #ff9aaf66; }
  .recovery.guarded strong { color: #ff9aaf; }
  .person-heading {
    display: flex;
    gap: 8px;
    align-items: center;
    min-width: 0;
  }
  .person-heading h2 {
    overflow-wrap: anywhere;
    font-size: 14px;
  }
  .person-heading small {
    font-size: 10px;
  }
  .survivor-facts {
    display: flex;
    gap: 10px;
    flex-wrap: wrap;
    font-size: 11px;
    color: var(--soft);
    margin: 14px 0;
  }
  .survivor-facts span {
    display: flex;
    align-items: center;
    gap: 4px;
  }
  h3 {
    font-size: 12px;
    margin: 17px 0 6px;
  }
  .equipment .item-search {
    display: flex;
    flex-direction: row;
    align-items: center;
    gap: 5px;
    background: var(--surface2);
    border: 1px solid var(--border);
    border-radius: 9px;
    padding: 0 9px;
  }
  .item-search input {
    border: 0;
    padding-left: 3px;
    width: 100%;
    min-width: 0;
    background: transparent;
  }
  .gz-items {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 6px;
    max-height: 250px;
    overflow: auto;
    margin: 10px 0;
    padding: 2px;
  }
  .gz-items button {
    display: grid;
    justify-items: center;
    gap: 6px;
    padding: 9px 4px;
    background: var(--surface2);
    border-radius: 9px;
  }
  .gz-items button.chosen {
    border-color: var(--accent);
    background: #8ea87022;
  }
  .gz-items img {
    image-rendering: pixelated;
    object-fit: contain;
  }
  .gz-items span {
    font-size: 10px;
    line-height: 1.3;
    text-align: center;
    overflow-wrap: anywhere;
  }
  .give-form {
    display: grid;
    grid-template-columns: min(120px, 48%) minmax(0, 1fr);
    gap: 8px;
    align-items: end;
  }
  .give-form input {
    width: 100%;
    min-width: 0;
  }
  .give-form button {
    justify-content: center;
    margin-bottom: 8px;
  }
  .survivor-actions {
    display: grid;
    gap: 8px;
    margin-top: 17px;
    padding-top: 14px;
    border-top: 1px solid var(--border);
  }
  .survivor-actions button {
    justify-content: flex-start;
    font-size: 11px;
  }
  .gz-heading {
    position: relative;
    isolation: isolate;
    border-radius: 16px;
    display: flex;
    align-items: center;
    justify-content: space-between;
    overflow: hidden;
    background: #271925;
    border: 1px solid #573941;
    padding: 23px 26px;
    min-height: 170px;
    flex-wrap: wrap;
    gap: 12px;
  }
  .identity,
  .header-actions {
    z-index: 1;
    position: relative;
  }
  .identity {
    color: #f5fcfc;
    text-shadow: 0 1px 5px #0e222c99;
  }
  .identity h1 {
    font: 400 clamp(46px, 5vw, 68px)/1 var(--pixel);
    font-weight: 400;
    letter-spacing: 0.01em;
    line-height: 1.04;
    margin: 10px 0 12px;
  }
  .clockline,
  .totals,
  .totals span,
  .map-line,
  .layers,
  .pressure,
  .pressure > div,
  .survival-card h2,
  .gz-tabs,
  .level,
  .caption,
  .hydration {
    display: flex;
    align-items: center;
    gap: 8px;
  }
  .clockline,
  .totals {
    font-size: 12px;
    font-weight: 550;
  }
  .state.live {
    color: #78f3d9;
  }
  .state.live::before {
    content: '';
    display: inline-block;
    width: 7px;
    height: 7px;
    background: currentColor;
    border-radius: 100%;
    margin-right: 7px;
  }
  .state {
    margin-right: 6px;
    color: #ffbe70;
  }
  .totals {
    gap: 16px;
  }
  .totals span {
    gap: 6px;
  }
  .header-actions button {
    background: #1d111de6;
    border-color: #aec6ca75;
    color: var(--text);
    min-height: 42px;
  }
  .gz-tabs {
    border-bottom: 1px solid var(--border);
    gap: 10px;
    margin: 12px 0 17px;
  }
  .gz-tabs button {
    font-size: 13px;
    font-weight: 600;
    gap: 8px;
    padding: 13px 15px;
    color: var(--muted);
    border-radius: 0;
    border-bottom: 3px solid transparent;
  }
  .gz-tabs .active {
    color: var(--accent);
    border-bottom-color: currentColor;
  }
  .pressure {
    gap: 12px 24px;
    flex-wrap: wrap;
    justify-content: space-between;
    font-size: 13px;
    margin: 0 0 18px;
    font-variant-numeric: tabular-nums;
    color: var(--muted);
  }
  .pressure strong {
    font-weight: 650;
    color: var(--text);
  }
  .phase strong,
  .level :global(svg) {
    color: #ffbe70;
  }
  .critical strong {
    color: #ff857e;
  }
  .phase time {
    color: var(--text);
  }
  meter {
    background: #24404c;
    height: 7px;
    border: 0;
    border-radius: 4px;
    width: clamp(80px, 11vw, 175px);
    overflow: hidden;
    appearance: none;
  }
  meter::-webkit-meter-bar {
    background: #294853;
    border: 0;
    height: 7px;
  }
  meter::-webkit-meter-optimum-value {
    background: #ffbe70;
  }
  meter::-moz-meter-bar {
    background: #ffbe70;
  }
  .urgent {
    background: #ff857e12;
    color: #ffaba2;
    border: 1px solid #ff857e66;
    padding: 8px 12px;
    font-size: 12px;
    font-weight: 650;
  }
  .pressure .quiet {
    color: var(--accent);
    font-size: 12px;
  }
  .gz-workspace {
    scroll-margin-top: 110px;
    display: grid;
    grid-template-columns: minmax(0, 1fr) minmax(312px, 32%);
    gap: 18px;
    align-items: start;
  }
  .map-stack,
  .gz-context {
    min-width: 0;
  }
  .gz-context {
    padding: 18px 20px;
    max-height: calc(100dvh - 106px);
    overflow-y: auto;
    scrollbar-width: thin;
    position: sticky;
    top: 88px;
  }
  .map-card {
    padding: 16px;
  }
  .map-line,
  .caption {
    justify-content: space-between;
  }
  .map-line h2 {
    font-size: 17px;
  }
  .map-line button {
    font-size: 12px;
    padding: 6px 9px;
  }
  .layers {
    gap: 7px;
    margin: 6px 0 14px;
    flex-wrap: wrap;
  }
  .cadence {
    font-size: 11px;
    color: var(--accent);
    white-space: nowrap;
  }
  .cadence.offline { color: var(--muted); }
  .layers.live {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
  }
  .layers.live button {
    justify-content: center;
    min-height: 36px;
    font-variant-numeric: tabular-nums;
    padding-inline: 3px;
  }
  .layers button {
    font-size: 12px;
    color: var(--muted);
    padding: 7px 10px;
    background: var(--input);
    border: 1px solid var(--border);
    border-radius: 9px;
  }
  .layers button[aria-pressed='true'] {
    color: #83ead8;
    border-color: #59e0c250;
    background: #59e0c20d;
  }
  .layers button:nth-child(2)[aria-pressed='true'] {
    color: #aff79a;
    border-color: #93df8055;
    background: #91da5c0b;
  }
  .layers button.sound[aria-pressed='true'] {
    color: #ffcd7a;
    border-color: #efb45170;
    background: #efb45110;
  }
  .layers button.sieges[aria-pressed='true'],
  .layers button:first-child[aria-pressed='true'] {
    color: #ffaca6;
    border-color: #ff807855;
    background: #ff80780b;
  }
  .caption {
    color: var(--muted);
    font-size: 11px;
    flex-wrap: wrap;
    margin-top: 12px;
  }
  .departure-card,
  .survival-card {
    margin: 16px 0 0;
    padding: 16px 18px;
  }
  .survival-card {
    display: grid;
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 18px;
  }
  .survival-card h2 {
    font-size: 14px;
  }
  .survival-card p {
    color: var(--muted);
    font-size: 12px;
    margin: 5px 0 0;
    overflow-wrap: anywhere;
  }
  .equipment {
    padding: 13px 0;
    border-top: 1px solid var(--border);
  }
  .equipment summary {
    cursor: pointer;
    font-size: 13px;
    font-weight: 600;
  }
  .equipment[open] summary {
    margin-bottom: 10px;
  }
  .equipment label {
    display: grid;
    gap: 5px;
    margin: 8px 0;
  }
  .equipment input {
    min-width: 0;
    width: 100%;
  }
  .help {
    margin-bottom: 12px;
  }
  .hydration {
    font-size: 12px;
    color: #afdfff;
  }
  .hydration progress {
    width: 80px;
    height: 10px;
    accent-color: #79d4fc;
  }
  .cockpit {
    display: grid;
    gap: 10px;
    margin-bottom: 14px;
    padding: 12px;
    color: #d7edeb;
    border: 1px solid #335451;
    border-radius: 6px;
    background: linear-gradient(125deg,#142827,#111919);
    font-variant-numeric: tabular-nums;
    font-size: 12px;
  }
  .cockpit div, .cockpit span, .cockpit small, .cockpit div b {
    display: flex;
    align-items: center;
    gap: 6px;
  }
  .cockpit div, .cockpit span {
    justify-content: space-between;
    flex-wrap: wrap;
  }
  .cockpit div b {
    color: #89eed6;
    text-transform: capitalize;
  }
  .cockpit strong {
    font: bold 15px monospace;
  }
  .cockpit label {
    display: grid;
    gap: 5px;
    font-size: inherit;
    color: inherit;
  }
  .cockpit progress {
    appearance: none;
    display: block;
    width: 100%;
    height: 7px;
    border: 0;
    background: #394642;
    color: #69e2c4;
    mask-image: repeating-linear-gradient(to right,#000 0 calc(5% - 2px),transparent calc(5% - 2px) 5%);
  }
  .cockpit progress::-webkit-progress-bar { background: transparent; }
  .cockpit progress::-webkit-progress-value { background: currentColor; }
  .cockpit progress::-moz-progress-bar { background: currentColor; }
  .cockpit .low, .cockpit aside {
    color: #ffd393;
  }
  .cockpit .low progress {
    color: #ffb764;
  }
  .cockpit small {
    color: #b7cfca;
    font-size: 11px;
  }
  .cockpit aside {
    padding: 7px 10px;
    background: #342119;
    border-left: 3px solid #ff9859;
    line-height: 1.65;
  }
  .cockpit aside b {
    display: block;
  }
  .cockpit kbd {
    padding: 1px 5px;
    border: 1px solid #9c7156;
    border-radius: 3px;
  }
  .exposure {
    display: grid;
    gap: 5px;
    color: #a4e4ff;
    margin-bottom: 14px;
    font-size: 12px;
  }
  .exposure span {
    display: flex;
    justify-content: space-between;
  }
  .exposure progress {
    width: 100%;
    height: 9px;
    accent-color: currentColor;
  }
  .frozen {
    color: #ffbe70;
  }
  .survivor-actions {
    margin-top: 0;
  }
  @media (max-width: 1120px) {
    .gz-workspace {
      gap: 12px;
      grid-template-columns: minmax(0, 1fr) 292px;
    }
    .gz-context,
    .map-card {
      padding: 14px;
    }
    .gz-tabs {
      gap: 3px;
    }
    .gz-tabs button {
      padding-inline: 10px;
    }
  }
  @media (max-width: 1000px) {
    .gz-workspace {
      grid-template-columns: minmax(0, 1fr);
    }
    .gz-context {
      max-height: none;
      position: static;
      scroll-margin-top: 114px;
    }
    .gz-context:has(.person-heading) {
      grid-row: 1;
    }
    .gz-workspace:has(.recovery) .map-stack {
      display: contents;
    }
    .gz-workspace:has(.recovery) .departure-card {
      order: 1;
      margin-top: 0;
    }
    .survival-card {
      grid-template-columns: 1fr;
    }
    .totals span:last-child {
      display: none;
    }
  }
  @media (max-width: 680px) {
    .gz-heading {
      min-height: 121px;
      padding: 16px 13px;
    }
    .gz-heading::after {
      content: '';
      position: absolute;
      inset: 0;
      background: linear-gradient(90deg, #260e184f, transparent 90%);
    }
    .identity h1 {
      font-size: 38px;
    }
    .clockline,
    .totals {
      font-size: 11px;
      gap: 7px;
    }
    .header-actions {
      flex-shrink: 0;
      flex-wrap: wrap;
    }
    .header-actions button {
      font-size: 11px;
      padding: 7px 9px;
      min-height: 38px;
      gap: 5px;
    }
    .gz-tabs {
      display: grid;
      grid-template-columns: repeat(5, minmax(0, 1fr));
      margin: 6px 0 11px;
    }
    .gz-tabs button {
      flex-direction: column;
      gap: 4px;
      padding: 9px 0;
      font-size: 11px;
    }
    .pressure {
      font-size: 12px;
      gap: 8px;
      margin-bottom: 12px;
    }
    .pressure > div {
      gap: 5px;
    }
    .pressure .boosts {
      order: 1;
      width: 100%;
    }
    .phase span {
      display: none;
    }
    .pressure .quiet,
    .urgent {
      order: 2;
      justify-content: center;
      min-height: 38px;
      width: 100%;
      padding-block: 5px;
    }
    .layers {
      display: grid;
      grid-template-columns: 1.3fr 1fr 1fr;
      gap: 4px;
      margin-top: 8px;
    }
    .layers button {
      font-size: 11px;
      padding: 6px 2px;
      gap: 4px;
      min-height: 38px;
    }
    .map-line h2 {
      font-size: 15px;
    }
    .map-card {
      padding: 10px;
    }
    .caption {
      font-size: 10px;
    }
    .equipment input,
    .rendezvous select {
      font-size: 16px;
    }
  }
  @media (max-width: 390px) {
    meter {
      width: 55px;
    }
    .gz-tabs button {
      font-size: 10px;
    }
    .layers button :global(svg) {
      display: none;
    }
    .totals {
      gap: 5px;
    }
    .totals span {
      font-size: 10px;
    }
    .header-actions :global(svg) {
      display: none;
    }
  }
</style>
