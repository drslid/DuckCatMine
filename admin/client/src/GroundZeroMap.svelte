<script lang="ts">
  import { cityCenter } from './ground-zero-atlas';
  import { entrance, metroPins, type Metro } from './metro';
  import { onMount, untrack } from 'svelte';
  import Icon from './Icon.svelte';
  let {
    status,
    selected = '',
    pickedPoint,
    onSelect,
    onPoint = () => {},
    showInfected = true,
    showPlaces = true,
    showRescue = true,
    showNoise = true,
    showSieges = true,
    showVehicles = true,
    metro = null,
  }: {
    status: any;
    selected?: string;
    pickedPoint?: { bagId?: string; x: number; y?: number; z: number };
    onSelect: (name: string) => void;
    onPoint?: (point: any) => void;
    showInfected?: boolean;
    showPlaces?: boolean;
    showRescue?: boolean;
    showNoise?: boolean;
    showSieges?: boolean;
    showVehicles?: boolean;
    metro?: Metro | null;
  } = $props();
  let frame = $state<HTMLIFrameElement>();
  let connected = $state<HTMLIFrameElement>();
  let ready = $derived(!!frame && frame === connected);
  let error = $state(''),
    retry = $state(0),
    point = $state<any>(null);
  let world = $derived(String(status.blueMap?.map || status.world || ''));
  let live = $derived(
    !status.stale && !!status.capabilities?.includes('live-map'),
  );
  let waitTimer: ReturnType<typeof setTimeout>;
  let valid = $derived(/^[a-z0-9_-]{1,48}$/i.test(world));
  const landmark = $derived(cityCenter(status.map, status.refuge));
  const player = $derived(status.survivors?.find((p: any) => p.name === selected));
  // Only a new world should reset the current camera.
  let src = $derived.by(() => {
    const { x, z } = untrack(() => landmark);
    return `/map-picker-view/?scenario=${encodeURIComponent(world)}&v=3&epoch=${status.epoch}#${world}:${x}:80:${z}:900:0:0.5:0:0:perspective`;
  });

  function bounded(points: unknown, limit: number) {
    return Array.isArray(points) ? points.slice(0, limit) : [];
  }

  function send(type: string, detail: any = {}) {
    frame?.contentWindow?.postMessage(
      $state.snapshot({
        source: 'duckcatmine-map-picker',
        type,
        world,
        ...detail,
      }),
      location.origin,
    );
  }
  let focused = '';
  $effect(() => {
    const target = pickedPoint ?? player;
    const id = pickedPoint ? 'point:' + pickedPoint.x + ',' + pickedPoint.z : selected;
    if (!ready || !target || !id) focused = '';
    else if (focused !== id) {
      focused = id;
      send('focus', { x: target.x, y: target.y ?? 80, z: target.z, distance: 240 });
    }
  });
  function center() {
    send(
      'focus',
      player
        ? { x: player.x, y: player.y ?? 80, z: player.z, distance: 240 }
        : { ...landmark, y: 80, distance: 900 },
    );
  }
  $effect(() => {
    if (ready) {
      const visible =
        showInfected &&
        !status.stale &&
        !!status.capabilities?.includes('infected-map');
      send('infected', {
        visible,
        points: visible ? bounded(status.infectedPositions, 512) : [],
        labels: visible ? status.archetypeLabels || {} : {},
      });
    }
  });
  $effect(() => {
    if (ready)
      send('overlay', {
        showPlaces,
        showMetro: !!metro,
        noiseZones: live && showNoise ? bounded(status.noiseZones, 64) : [],
        activeSieges:
          live && showSieges ? bounded(status.activeSieges, 128) : [],
        vehiclePositions:
          live && showVehicles ? bounded(status.vehiclePositions, 256) : [],
        drops:
          !showRescue || status.stale ? [] : bounded(status.supplyDrops, 3),
        extractions:
          live && showRescue ? bounded(status.extractions, 1) : [],
        survivors:
          !showRescue || status.stale ? [] : bounded(status.survivorNpcs, 64),
        // Keep the metro entrances independent of the existing 64 public landmarks.
        metro: metro ? metroPins(metro).slice(0, 64).map(({ station, line, color }) => ({
          ...entrance(station, world, line), line, color,
        })) : [],
        sites: showPlaces ? [
          ...bounded(status.sites, 64),
          ...bounded(status.landmarks, 64).map((p: any, i: number) => ({
            ...p,
            id: 'repere-' + i,
          })),
        ].slice(0, 64) : [],
        bags: !showRescue || status.stale ? [] : bounded(status.bags, 64),
      });
  });
  // Status updates only change markers/details. They must never replace the iframe or reset its camera.
  function waitForMap() {
    clearTimeout(waitTimer);
    waitTimer = setTimeout(() => {
      if (!ready)
        error =
          'La carte met du temps à répondre. Tu peux réessayer ou utiliser la vue légère.';
    }, 20000);
  }
  $effect(() => {
    if (frame) {
      error = '';
      point = null;
      waitForMap();
    }
    return () => clearTimeout(waitTimer);
  });
  onMount(() => {
    const receive = (event: MessageEvent) => {
      if (
        !frame?.contentWindow ||
        event.origin !== location.origin ||
        event.source !== frame?.contentWindow ||
        event.data?.source !== 'duckcatmine-map-picker'
      )
        return;
      const data = event.data;
      if (data.type === 'ready' && data.world === world) {
        connected = frame;
        error = '';
        clearTimeout(waitTimer);
      }
      if (data.type === 'error')
        error = 'La carte Ground Zero n’est pas disponible pour le moment.';
      if (
        data.type === 'player' &&
        status.survivors?.some((p: any) => p.name === data.name)
      )
        onSelect(data.name);
      if (
        data.type === 'point' &&
        data.world === world &&
        [data.x, data.z].every(Number.isInteger) &&
        (data.y === null || Number.isInteger(data.y))
      ) {
        // BlueMap's map id may differ from the scenario world used by Paper.
        point = { world: status.world, x: data.x, y: data.y, z: data.z };
        onPoint(point);
      }
      if (data.type === 'clear') {
        point = null;
        onPoint(null);
      }
    };
    window.addEventListener('message', receive);
    return () => window.removeEventListener('message', receive);
  });
</script>

<div class="map-toolbar">
  <span class="live-dot" class:ready></span><strong>Carte interactive</strong>
  <div class="spacer"></div>
  <button class="secondary" disabled={!ready} onclick={center}
    ><Icon name="pin" size={15} />{player
      ? 'Voir ce joueur'
      : status.refuge ? 'Refuge' : 'Centre-ville'}</button
  >
</div>
<div class="map-frame">
  {#if valid}{#key world + ':' + retry}<iframe
        bind:this={frame}
        {src}
        title="Carte 3D de Ground Zero et des joueurs en direct"
        allow="fullscreen"
        referrerpolicy="same-origin"
      ></iframe>{/key}{/if}
  {#if !ready || error}<div class="map-status" role="status">
      <Icon name="map" size={30} />
      <p>{error || 'Ouverture de Ground Zero…'}</p>
      {#if error}<button class="secondary" onclick={() => retry++}
          >Réessayer</button
        >{/if}
    </div>{/if}
</div>
{#if live && (showNoise || showSieges || showVehicles)}
  <div class="readings" aria-label="Lecture des marqueurs">
    {#if showNoise}
      <span><i class="ring"></i>Portée des bruits sur 12 s</span>
      <span><i class="shot"></i>Tir</span>
    {/if}
    {#if showSieges}
      <span><i class="siege" aria-hidden="true">2</i>Nombre d’assaillants</span>
    {/if}
    {#if showVehicles}
      <span
        ><i class="occupied"><Icon name="car" size={14} /></i>Véhicule occupé</span
      >
    {/if}
  </div>
{/if}
<div class="map-caption">
  <span
    >{point
      ? `X ${point.x} · ${point.y === null ? 'Surface' : 'Y ' + point.y} · Z ${point.z}`
      : 'Zoom, rotation et déplacement comme dans Monde.'}</span
  ><span>Touche le sol pour te téléporter, ou un joueur pour ses actions.</span>
</div>

<style>
  .map-toolbar {
    display: flex;
    align-items: center;
    gap: 8px;
    flex-wrap: wrap;
    margin-bottom: 10px;
  }
  .map-toolbar strong {
    font-size: 12px;
  }
  .map-toolbar button {
    font-size: 11px;
    padding: 8px 10px;
  }
  .spacer {
    flex: 1;
  }
  .live-dot {
    width: 6px;
    height: 6px;
    border-radius: 50%;
    background: var(--muted);
  }
  .live-dot.ready {
    background: var(--accent);
  }
  .map-frame {
    position: relative;
    height: 560px;
    min-height: 320px;
    border: 1px solid var(--border);
    border-radius: 12px;
    overflow: hidden;
    background: #17221b;
  }
  iframe {
    display: block;
    width: 100%;
    height: 100%;
    border: 0;
  }
  .map-status {
    position: absolute;
    inset: 0;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 12px;
    padding: 20px;
    text-align: center;
    background: var(--surface);
    color: var(--muted);
    font-size: 13px;
  }
  .map-status p {
    max-width: 320px;
    line-height: 1.6;
  }
  .readings,
  .readings span {
    display: flex;
    align-items: center;
  }
  .readings {
    margin-top: 12px;
    gap: 8px 18px;
    flex-wrap: wrap;
    font-size: 11px;
  }
  .readings span {
    gap: 7px;
  }
  .readings i {
    display: grid;
    place-items: center;
    width: 12px;
    height: 12px;
    color: #141d23;
    box-shadow: 0 0 0 1px #141d23;
  }
  .ring {
    border-radius: 50%;
    background: #ffbf5033;
    border: 2px solid #ffbf50;
  }
  .shot {
    transform: rotate(45deg) scale(0.8);
    background: #ff812e;
  }
  .readings .siege {
    width: 16px;
    height: 16px;
    background: #ff7868;
    border-radius: 4px;
    font: 900 11px/1 system-ui;
  }
  .readings .occupied {
    width: 18px;
    height: 16px;
    border-radius: 3px;
    background: #55f2d0;
  }
  .map-caption {
    display: flex;
    justify-content: space-between;
    flex-wrap: wrap;
    gap: 7px;
    margin-top: 10px;
    color: var(--muted);
    font-size: 10px;
    line-height: 1.5;
  }
  @media (max-width: 600px) {
    .map-frame {
      height: clamp(340px, 65svh, 520px);
    }
    .map-toolbar button {
      min-height: 40px;
    }
    .map-caption {
      font-size: 11px;
    }
  }
</style>
