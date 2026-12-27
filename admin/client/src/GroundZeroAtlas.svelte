<script lang="ts">
  import { untrack } from 'svelte';
  import { nemesisLabel } from './bestiary';
  import { demo, asset } from './api';
  import journeys from './valley-routes.json';
  import estuary from './estuary.svg?inline';
  import Icon from './Icon.svelte';
  import GroundZeroHeat from './GroundZeroHeat.svelte';
  import { demoMap, entrance, metroColor, metroLines, metroPins, metroRoutes, SEWER_Y, type Metro } from './metro';
  import { bagLabel, dropLabel, extractionLabel, infectionLabel, noiseLabel, siegeLabel, vehicleLabel, type NoiseZone } from './ground-zero-live';
  import {
    anchoredCenter, atlasBounds, regionalPlaces,
    contains,
    labels,
    project,
    reserveExtraction,
    unproject,
    terrainPoint,
    viewport,
    type Bounds,
    type Point,
  } from './ground-zero-atlas';

  let {
    status,
    selected,
    pickedPoint,
    initialZoom = 1,
    showInfected,
    showPlaces,
    showRescue,
    showNoise = true,
    showSieges = true,
    showVehicles = true,
    metro = null,
    onSelect,
    onPoint,
  }: {
    status: any;
    selected: string;
    pickedPoint: any;
    initialZoom?: number;
    showInfected: boolean;
    showPlaces: boolean;
    showRescue: boolean;
    showNoise?: boolean;
    showSieges?: boolean;
    showVehicles?: boolean;
    metro?: Metro | null;
    onSelect: (name: string) => void;
    onPoint: (point: any) => void;
  } = $props();

  type Stop = Point & { name: string; district: string };
  const raster = $derived(status.mapRenderedAt ? status.map : null);
  const stops = $derived<Stop[]>(raster?.sliceY == null ? status.express ?? [] : []);
  const districts = [
    { x: 0, z: -5750, name: 'Hauts de givre' },
    { x: 4430, z: -3650, name: 'Forges mortes' },
    { x: -4830, z: -1030, name: 'Archipel' },
    { x: 4490, z: 4260, name: 'Salines rouges' },
    { x: -3020, z: 4110, name: 'Les Vergers' },
  ];
  const valley = $derived(stops.length > 16);
  const map = $derived(atlasBounds(raster, stops.length, raster?.sliceY));
  const maximum = $derived(stops.length ? 128 : 8);
  const relief = $derived(valley ? import('./ground-zero-valley.png?inline').then(m => m.default) : Promise.resolve(estuary));
  let canvas = $state<HTMLCanvasElement>();
  let destination = $state('');
  const stop = $derived(stops.find(s => s.name === destination));
  const connection = $derived(stop && status.metro?.loops?.find((line: any) =>
    line.stations?.some((s: Point) => s.x === stop.x && s.z === stop.z)));
  const road = $derived(valley && stop ? journeys[stop.x + ',' + stop.z] : null);
  let itinerary = $state(false);
  let services = $state.raw<ReturnType<typeof regionalPlaces>>([]);
  const source = $derived(status.blueMap?.available && !demo && valley && showPlaces
    ? status.blueMap.map || status.world : '');
  $effect(() => {
    const name = source;
    const epoch = status.epoch;
    services = [];
    if (!/^[a-z0-9_-]{1,48}$/i.test(name)) return;
    const request = new AbortController();
    fetch('/map/maps/' + name + '/live/markers.json?epoch=' + epoch, { signal: request.signal })
      .then(r => r.ok ? r.json() : null)
      .then(data => { if (!request.signal.aborted) services = regionalPlaces(data); })
      .catch(() => {}); // Le plan reste utilisable pendant un arrêt de BlueMap.
    return () => request.abort();
  });
  const sewerCut = $derived(status.generatedCity && raster?.sliceY === SEWER_Y);
  const metroCut = $derived(status.metro && raster?.sliceY === status.metro.y);
  let src = $derived(
    demo
      ? asset(demoMap(raster?.sliceY, status.metro?.y).image)
      : '/api/apocalypse/map.png?epoch=' + status.epoch + '&v=' + Math.round(status.mapRenderedAt),
  );
  let failed = $state('');
  let width = $state(640);
  let zoom = $state(untrack(() => initialZoom));
  let pan = $state<Point | null>(null);
  let cursor = $state<Point | null>(null);
  let pointer = $state<Point | null>(null);
  let info = $state('');
  const flight = $derived(showRescue && !status.stale ? status.extractions?.[0] : null);
  let survivors = $derived<any[]>(status.stale ? [] : status.survivors || []);
  let target = $derived(
    survivors.find((s) => s.name === selected) || pickedPoint,
  );
  let middle = $derived({
    x: map.minX + map.size / 2,
    z: metro && metroLines(metro).length === 1 && metroCut ? metro.stations[0].z : map.minZ + map.size / 2,
  });
  let view = $derived(
    viewport(map, zoom, pan || (contains(map, target) ? target : middle)),
  );
  $effect(() => {
    const layer = canvas, bounds = view, w = width;
    if (!layer) return;
    let active = true;
    import('./valley-detail').then(m => { if (active) m.drawValley(layer, bounds, w); });
    return () => { active = false; };
  });
  const regional = $derived(stops.length > 0 && view.size > 2400);
  // On a live slice leave gaps in the actual rails visible. Foot tunnels are below this cut.
  const routes = $derived(metro ? metroRoutes(metro).filter(r => regional ? Number(r.line.slice(1)) >= 6 : demo || !metroCut || r.line === 'transfer').map(route => ({
    line: route.line,
    color: route.color,
    points: route.points.map(p => {
      const { x, y } = project(view, p, width);
      return x + ',' + y;
    }).join(' '),
  })) : []);
  // Keep the entire loop on screen when cropping the empty rock above and below the network.
  const strip = $derived.by(() => {
    if (!metro || !metroCut || zoom !== 1 || width < 240) return null;
    const rows = metroLines(metro).flatMap(l => l.line === 'M1' ? l.stations : l.corners).map(p => project(view, p, width).y);
    const first = Math.min(...rows), last = Math.max(...rows);
    if (first < 0 || last > width) return null;
    const height = Math.min(width, Math.max(224, width * 0.42, last - first + 120));
    const top = Math.min(width - height, Math.max(0, (first + last - height) / 2));
    const focus = cursor || target;
    if (contains(view, focus)) {
      const row = project(view, focus, width).y;
      if (row < top + 16 || row > top + height - 16) return null;
    }
    return { top, height };
  });
  let markers = $derived(
    survivors
      .filter((s) => contains(view, s))
      .map((s) => ({
        ...project(view, s, width),
        name: s.name,
        extra: showVehicles && s.inVehicle ? 16 : 0,
        data: s,
        hurt: s.infectionSeconds != null || s.health <= 8,
      })),
  );
  let infected = $derived<any[]>(
    showInfected && !status.stale
      ? (status.infectedPositions || []).filter((p: any) => contains(view, p))
      : [],
  );
  let noise = $derived<NoiseZone[]>(showNoise && !status.stale ? status.noiseZones || [] : []);
  let scale = $derived(
    [1, 2, 5, 10, 20, 25, 50, 100, 200, 500, 1000]
      .filter((n) => (n * width) / view.size <= 82)
      .at(-1) || 1,
  );
  let focusKey = $derived(
    [
      status.world,
      map.minX,
      raster?.sliceY,
      map.minZ,
      map.size,
      selected,
      pickedPoint?.x,
      pickedPoint?.z,
    ].join('/'),
  );
  $effect(() => {
    focusKey;
    untrack(() => {
      if (target && contains(map, target) && stops.length) zoom = Math.max(zoom, 8);
      else if (!target || zoom > maximum) zoom = initialZoom;
    });
    pan = null;
    cursor = null;
    info = '';
  });

  const glyphs: Record<string, string> = {
    pharmacy: '✚',
    hospital: 'H',
    gas_station: 'P',
    supermarket: 'S',
    police: '★',
  };
  const time = (seconds: number) =>
    Math.floor(seconds / 60) +
    ' min ' +
    String(Math.floor(seconds % 60)).padStart(2, '0') +
    ' s';
  const coords = (p: Point) => 'X ' + p.x + ' · Z ' + p.z;
  const place = (p: Point) => {
    const { x, y } = project(view, p, width);
    return 'left:' + x + 'px;top:' + y + 'px';
  };

  let points = $derived.by(() => {
    const list: {
      p: Point & { id?: string; entrance?: ReturnType<typeof entrance>; name?: string; order?: number; vertical?: boolean; lineColor?: string };
      label: string;
      kind: string;
      icon: string;
      detail: string;
    }[] = [];
    function add(
      p: any,
      label: string,
      kind: string,
      icon: string,
      detail = '',
    ) {
      if (contains(view, p))
        list.push({
          p,
          label,
          kind,
          icon,
          detail: [label, detail, coords(p.entrance ?? p)].filter(Boolean).join(' · '),
        });
    }
    if (regional || !metro || !valley) {
      for (const s of stops) {
        if (list.some(q => Math.hypot(q.p.x-s.x,q.p.z-s.z)*width/view.size < 26)) continue;
        add(s, s.name, 'express', 'E', s.district);
      }
    }
    if (showPlaces && !regional)
      for (const site of [...(status.landmarks || []), ...(status.sites || []), ...services])
        if ((site.x !== flight?.x || site.z !== flight?.z) && contains(view,site) &&
          !list.some(q => Math.hypot(q.p.x-site.x,q.p.z-site.z)*width/view.size < 26))
          add(site, site.label || 'Lieu', 'poi', glyphs[site.kind] || 'pin');
    if (metro && !regional)
      for (const { station, order, line, color } of metroPins(metro, metroCut && 24 * width / view.size > 28)) {
        const shared = line === 'M1 / M2';
        add({ ...station, order, lineColor: color, entrance: entrance(station, status.world, line) },
          line + ' · ' + station.name, shared ? 'metro interchange' : line === 'M1' ? 'metro' : 'metro loop',
          shared ? 'M' : line[1], shared ? 'Correspondance prévue' : 'Entrée prévue');
      }
    if (showRescue && !status.stale) {
      for (const npc of status.survivorNpcs || [])
        add(
          npc,
          npc.name || 'Survivant',
          'npc',
          'users',
          npc.state === 'infected'
            ? 'Infection'
            : npc.owner
              ? 'Recruté'
              : 'À secourir',
        );
      for (const drop of status.supplyDrops || [])
        add(drop, dropLabel(drop), 'drop', 'box');
      for (const bag of status.bags || [])
        add(bag, bagLabel(bag), bag.guarded ? 'carrier' : 'bag', bag.guarded ? 'skull' : 'bag',
          (bag.guarded ? 'Éliminer le porteur · ' : '') + time(bag.secondsLeft));
    }
    if (!status.stale && showVehicles)
      for (const car of status.vehiclePositions || [])
        add(car, vehicleLabel(car), car.occupied ? 'vehicle occupied' : 'vehicle', 'car');
    if (!status.stale && showSieges)
      for (const siege of status.activeSieges || [])
        add(siege, siegeLabel(siege), 'siege', 'siege');
    if (showInfected && !status.stale && status.nemesis?.alive)
      add(
        status.nemesis,
        'Némésis',
        'boss',
        'skull',
        nemesisLabel(status.nemesis),
      );
    if (status.refuge) add(status.refuge, 'Refuge', 'refuge', 'shield');
    if (flight) {
      const wake = status.capabilities?.includes('bed-spawns')
        ? ' · Après extraction, reprise au dernier lit valide avec le butin'
        : '';
      add(flight, extractionLabel(flight), 'extraction', 'extraction', 'rayon ' + flight.radius + ' blocs' + wake);
    }
    return list;
  });
  const tooltip = $derived(info === 'extraction' ? points.find(p => p.kind === 'extraction')?.detail : info);
  let pins = $derived([...points.map(({p}) => p), ...noise].map(p => project(view, p, width)));
  let positions = $derived(labels(markers, width, pins, [
    {x: 8, y: 8, w: 44, h: 58},
    ...reserveExtraction(view, flight, width),
    ...(width < 420 ? [] : [
    {x: 8, y: width - 49, w: 90 + scale * width / view.size, h: 45},
    {x: width - 57, y: width - 133, w: 53, h: 129},
    ]),
  ]));
  let showRefugeLabel = $derived.by(() => {
    if (!contains(view, status.refuge)) return false;
    const home = project(view, status.refuge, width);
    return home.x + 84 < width && !pins.some(pin => pin.x > home.x + 8 &&
      pin.x < home.x + 96 && Math.abs(pin.y - home.y) < 28);
  });

  function locate(name: string) {
    destination = name;
    itinerary = false;
    if (stop) {
      size(valley ? 16 : 8);
      pan = stop;
    } else size(1);
  }
  function pick(p: Point) {
    if (contains(map, p)) onPoint(terrainPoint(status.world, p, raster?.sliceY));
  }
  function size(next: number) {
    const center = cursor || pan || (contains(map, target) ? target : null);
    pan = next === 1 ? null : center || pan;
    zoom = Math.max(1, Math.min(maximum, next));
    pointer = null;
    cursor = null;
  }
  function key(event: KeyboardEvent) {
    const delta: Record<string, number[]> = {
      ArrowLeft: [-1, 0],
      ArrowRight: [1, 0],
      ArrowUp: [0, -1],
      ArrowDown: [0, 1],
    };
    if (event.key === 'Escape') {
      cursor = null;
      return;
    }
    if (!delta[event.key]) return;
    event.preventDefault();
    const [dx, dz] = delta[event.key];
    const step = event.shiftKey ? 10 : 1;
    const start =
      cursor ||
      (contains(view, target)
        ? target
        : unproject(view, width / 2, width / 2, width));
    cursor = {
      x: Math.max(
        map.minX,
        Math.min(map.minX + map.size - 1, start.x + dx * step),
      ),
      z: Math.max(
        map.minZ,
        Math.min(map.minZ + map.size - 1, start.z + dz * step),
      ),
    };
    if (!contains(view, cursor)) pan = cursor;
  }

  let drag: { x: number; y: number; view: Bounds } | null = null;
  let moved = false;
  function navigate(next: number, before: Point, after = before) {
    const viewBefore = view;
    zoom = Math.max(1, Math.min(maximum, next));
    pan = zoom === 1 ? null : anchoredCenter(viewBefore, map.size / zoom, before, after);
    pointer = cursor = null;
  }
  function wheel(e: WheelEvent) {
    if (!e.deltaY || e.ctrlKey || (zoom === 1 && e.deltaY > 0) || (zoom === maximum && e.deltaY < 0)) return;
    e.preventDefault();
    const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
    navigate(zoom * (e.deltaY < 0 ? 1.25 : .8), {
      x: (e.clientX-rect.left)/rect.width, z: (e.clientY-rect.top)/rect.height,
    });
  }
  const fingers = new Map<number, Point>();
  function pinch() {
    const [a,b] = fingers.values();
    return { x:(a.x+b.x)/2, z:(a.z+b.z)/2, distance: Math.hypot(a.x-b.x,a.z-b.z) };
  }
  function release(e: PointerEvent) {
    fingers.delete(e.pointerId);
    drag = null;
  }
  function down(e: PointerEvent) {
    if (e.pointerType === 'touch') {
      fingers.set(e.pointerId,{x:e.clientX, z:e.clientY});
      (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
      if (fingers.size > 1) { moved = true; drag = null; return; }
    }
    if (!e.isPrimary || e.button !== 0) return;
    moved = false;
    cursor = null;
    if (zoom === 1) return;
    drag = { x: e.clientX, y: e.clientY, view };
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
  }
  function move(e: PointerEvent) {
    if (fingers.has(e.pointerId)) {
      const prev = fingers.size === 2 ? pinch() : null;
      fingers.set(e.pointerId,{x:e.clientX, z:e.clientY});
      if (prev) {
        const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
        const fraction = (p: Point) => ({x:(p.x-rect.left)/width,z:(p.z-rect.top)/width});
        const next = pinch();
        navigate(zoom * next.distance/Math.max(1,prev.distance), fraction(prev), fraction(next));
        return;
      }
    }
    if (!e.isPrimary) return;
    if (drag) {
      let dx = e.clientX - drag.x,
        dy = e.clientY - drag.y;
      if (Math.hypot(dx, dy) > 4) moved = true;
      if (moved) {
        const { minX, minZ, size } = drag.view;
        pan = {
          x: minX + size * (0.5 - dx / width),
          z: minZ + size * (0.5 - dy / width),
        };
        pointer = null;
        return;
      }
    }
    const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
    pointer = unproject(
      view,
      e.clientX - rect.left,
      e.clientY - rect.top,
      width,
    );
  }
  function click(e: MouseEvent) {
    if (!e.detail) {
      pick(cursor || unproject(view, width / 2, width / 2, width));
      return;
    }
    if (moved) return;
    const rect = (e.currentTarget as HTMLElement).getBoundingClientRect();
    pick(unproject(view, e.clientX - rect.left, e.clientY - rect.top, width));
  }
  let hovered = $derived(
    pointer &&
      infected.find(
        (p) =>
          (Math.hypot(p.x - pointer.x, p.z - pointer.z) * width) / view.size <
          6,
      ),
  );
  let readout = $derived(cursor || pointer);
  let audible = $derived(readout && noise.find(p =>
    Math.hypot(p.x - readout.x, p.z - readout.z) <= p.radius));
</script>

<div class="atlas">
  {#if stops.length}
    <div class="navigator">
      <button class="secondary" aria-pressed={zoom === 1} onclick={() => size(1)}>Vue d’ensemble</button>
      <button class="secondary" onclick={() => { locate(''); size(valley ? 8 : 3); pan = middle; }}>Centre-ville</button>
      <select aria-label="Destination express" value={destination} onchange={e => locate(e.currentTarget.value)}>
        <option value="">Aller à un arrêt express…</option>
        {#each stops as s}<option value={s.name}>{s.name} · {s.district}</option>{/each}
      </select>
      {#if road}
        <button class="secondary" aria-pressed={itinerary} onclick={() => { itinerary = !itinerary; size(1); }}>
          Route depuis République
        </button>
      {/if}
    </div>
    {#if stop}
      <small>{stop.name} · {coords(stop)} {#if connection && !itinerary} · {connection.line} via {connection.stations[0].name}{/if} {#if road && itinerary} · {road.metres.toLocaleString('fr-FR')} m par la route puis ≈ {road.walk} m à pied{/if}</small>
    {/if}
  {/if}
  <div class="frame">
  <div class="scene" onwheel={wheel} role="group" aria-label="Carte interactive"  class:cut={metroCut || sewerCut} class:dense={width / view.size < .45}
    style:--second-line={metro?.loop ? metroColor(metro.loop) : undefined}
    bind:clientWidth={width} style:height={strip ? strip.height + "px" : undefined}>
    <div class="plane" style:top={strip ? -strip.top + 'px' : '0'}>
    <button
      class="terrain"
      type="button"
      class:magnified={zoom > 1}
      aria-label="Choisir un bloc. Déplacer le curseur avec les flèches, Maj pour dix blocs, Entrée pour valider."
      onpointerdown={down}
      onpointermove={move}
      onpointerleave={() => (pointer = null)}
      onpointerup={release}
      onpointercancel={release}
      onkeydown={key}
      onblur={() => (cursor = null)}
      onclick={click}
    >
      {#if stops.length}
        {#await relief}
          Chargement du plan…
        {:then image}
          <img class="region" src={image} alt="" draggable="false"
            style:width={zoom * 100 + '%'}
            style:left={((map.minX-view.minX)/view.size)*100+'%'}
            style:top={((map.minZ-view.minZ)/view.size)*100+'%'}/>
        {:catch}
          Plan régional indisponible
        {/await}
        {#if valley && zoom >= 4}<canvas bind:this={canvas}></canvas>{/if}
      {/if}
      {#if raster}
      <img
        {src}
        alt=""
        draggable="false"
        onerror={() => (failed = src)}
        onload={() => (failed = '')}
        class:reduced={width < view.size}
        style:width={raster.size / view.size * 100 + '%'}
        style:left={((raster.minX - view.minX) / view.size) * 100 + '%'}
        style:top={((raster.minZ - view.minZ) / view.size) * 100 + '%'}
      />
      {/if}
    </button>
    {#if itinerary && road}
      <svg class="links" viewBox={[view.minX,view.minZ,view.size,view.size].join(' ')} aria-hidden="true">
        {#each ['#131725','#ffdf61'] as color,i}
          <polyline points={road.points} stroke={color} fill="none" stroke-width={5-i*2.5} vector-effect="non-scaling-stroke" />
        {/each}
      </svg>
    {/if}
    {#if raster && failed === src}<span class="failed" role="status"
        >Terrain indisponible. Les repères restent visibles.</span
      >{/if}
    {#if contains(view, status.refuge)}
      <span
        class="safe"
        style={place(status.refuge)}
        style:width={(status.refuge.radius * 2 * width) / view.size + 'px'}
      ></span>
    {/if}
    {#if flight}
      <span class="safe flight-zone" style={place(flight)}
        style:width={(flight.radius * 2 * width) / view.size + 'px'}></span>
    {/if}
    {#if noise.length}
      <svg class="heat" aria-label="Portée des bruits récents" role="img">
        <GroundZeroHeat zones={noise} center={p => project(view, p, width)} pixelsPerBlock={width/view.size} />
      </svg>
    {/if}
    {#if routes.length && !(itinerary && road)}
      <svg class="links" aria-hidden="true">
        {#each routes as route}
          <polyline points={route.points} fill="none" stroke="#102435" stroke-width="5" />
          <polyline points={route.points} fill="none" stroke-width={route.line === 'transfer' ? 2 : 3}
            stroke-dasharray={route.line === 'transfer' ? '2 3' : '6 3'} stroke={route.color} />
        {/each}
      </svg>
    {/if}
    {#if valley && view.size > 8500}
      {#each districts as d}
        {#if contains(view,d)}
          <span class="district" style={place(d)}>{d.name}</span>
        {/if}
      {/each}
    {/if}
    {#each infected as mob}
      <span class="infected" style={place(mob)}></span>
    {/each}
    {#each points as point}
      <button
        type="button"
        class={'pin ' + point.kind}
        class:tracking={!!pickedPoint?.bag && point.p.id === pickedPoint.bagId}
        style={place(point.p)}
        style:--line-color={point.p.lineColor}
        aria-label={point.detail}
        title={point.detail}
        onclick={() => point.kind === 'express'
          ? locate(point.label)
          : point.p.entrance
          ? onPoint(point.p.entrance)
          : point.p.id && (point.kind === 'bag' || point.kind === 'carrier')
          ? onPoint({ bagId: point.p.id, world: status.world })
          : pick(point.p)}
        onpointerenter={() => (info = point.kind === 'extraction' ? point.kind : point.detail)}
        onpointerleave={() => (info = '')}
        onfocus={() => (info = point.kind === 'extraction' ? point.kind : point.detail)}
        onblur={() => (info = '')}
      >
        {#if point.icon.length === 1}{point.icon}
        {:else}<Icon name={point.icon} size={16} />{/if}
        {#if point.p.entrance && metroCut && (!metro?.loop || width / view.size >= (metro?.loops ? 1.2 : .5)
          || (point.kind === 'metro interchange' && (!metro?.loops || width / view.size >= .45)))}
          <span class="station-label" class:vertical={point.p.vertical} class:west={point.p.x < 0}
            class:below={point.kind !== 'metro interchange' && (point.p.order ?? 0) % 2 === (point.kind === 'metro' ? 0 : 1)}
            class:tilt={!metro?.loop && width < 560}>
            {point.p.name}
          </span>
        {/if}
        {#if point.kind === 'refuge' && showRefugeLabel}<span class="home-label">Refuge</span>{/if}
      </button>
    {/each}
    <svg class="links" aria-hidden="true">
      {#each markers as m, i}
        {@const label = positions[i]}
        <line
          x1={m.x}
          y1={m.y}
          x2={label.x + label.w / 2}
          y2={label.y + 13}
          stroke={m.hurt ? 'var(--coral)' : 'var(--aqua)'}
          stroke-width="1.5"
        />
      {/each}
    </svg>
    {#each markers as m, i (m.name)}
      {@const pos = positions[i]}
      {@const tip = [
        m.name,
        m.data.health + ' PV',
        showVehicles && m.data.inVehicle ? 'En véhicule' : '',
        m.data.infectionSeconds != null
          ? infectionLabel(m.data) + ' · ' + time(m.data.infectionSeconds)
          : '',
        coords(m.data),
      ]
        .filter(Boolean)
        .join(' · ')}
      <button
        type="button"
        class="player"
        class:hurt={m.hurt}
        aria-pressed={selected === m.name}
        style:left={pos.x + 'px'}
        style:top={pos.y + 'px'}
        style:width={pos.w + 'px'}
        title={tip}
        aria-label={tip}
        onclick={() => onSelect(m.name)}
        onpointerenter={() => (info = tip)}
        onpointerleave={() => (info = '')}
        onfocus={() => (info = tip)}
        onblur={() => (info = '')}
      >
        <span
          class="player-dot"
          class:hurt={m.hurt}
          class:chosen={selected === m.name}
          style:left={m.x - pos.x - 1 + 'px'}
          style:top={m.y - pos.y - 1 + 'px'}
        ></span>
        {#if m.hurt}<b>!</b>{/if}{m.name}
        {#if showVehicles && m.data.inVehicle}<Icon name="car" size={12}/>{/if}
      </button>
    {/each}
    {#if contains(view, cursor || pickedPoint) && (cursor || !pickedPoint?.bag)}
      <span class="aim" style={place(cursor || pickedPoint)}></span>
    {/if}
    </div>
    <span class="north" aria-hidden="true"
      >N<svg width="16" height="18" viewBox="0 0 16 18"
        ><path fill="#effffa" d="M8 0 16 18 8 13 0 18Z" /><path
          fill="var(--aqua)"
          d="M8 0V13L0 18Z"
        /></svg
      ></span
    >
    {#if tooltip || readout}
      <div class="readout">
        {tooltip ||
          (hovered
            ? (status.archetypeLabels?.[hovered.type] || hovered.type) + ' · '
            : '') + (audible ? noiseLabel(audible) + ' · ' : '') + coords(readout)}
      </div>
    {/if}
    <span class="sr" aria-live="polite">{cursor ? coords(cursor) : ''}</span>
  </div>
  <div class="controls" class:below={width < 420 || !!strip}>
    <div class="tools">
      <button
        type="button"
        aria-label="Zoom avant"
        title="Zoom avant"
        disabled={zoom >= maximum}
        onclick={() => size(zoom * 2)}>+</button
      >
      <button
        type="button"
        aria-label="Zoom arrière"
        title="Zoom arrière"
        disabled={zoom <= 1}
        onclick={() => size(zoom / 2)}>−</button
      >
      {#if !stops.length}
      <button
        type="button"
        aria-label="Réinitialiser la carte"
        title="Vue d’ensemble"
        onclick={() => size(1)}
      >
        <svg
          width="18"
          height="18"
          viewBox="0 0 20 20"
          fill="none"
          stroke="currentColor"
          stroke-width="1.8"
          aria-hidden="true"
          ><path d="M2 7V2h5m6 0h5v5m0 6v5h-5m-6 0H2v-5" /><circle
            cx="10"
            cy="10"
            r="2"
          /></svg
        >
      </button>
      {/if}
    </div>
    <span class="scale"
      ><i style:width={(scale * width) / view.size + 'px'}></i>{scale} blocs</span
    >
  </div>
  </div>
  {#if stops.length}
    <small>Plan indicatif · {map.size.toLocaleString('fr-FR')} blocs de côté{raster ? ' · Terrain détaillé au centre' : ''} · Zoom ×{+zoom.toFixed(1)}</small>
  {/if}
  <div class="key">
    {#if stops.length}<span><i style="background:#f7ce80"></i>Express</span>{/if}
    <span><i></i>Joueur</span><span><strong>!</strong>En danger</span>
    {#if showInfected}<span><i class="red"></i>Infecté</span>{/if}
    {#if showRescue}<span><Icon name="users" size={14} />Survivant</span><span
        ><Icon name="box" size={14} />Largage</span
      ><span><Icon name="bag" size={16} />Sac</span>
      {#if flight}
        <span class="flight-key"><Icon name="extraction" size={16} />{extractionLabel(flight)}</span>
      {/if}
      {#if points.some(p => p.kind === 'carrier')}
        <span class="carrier-key"><Icon name="skull" size={15} />Revenant avec sac</span>
      {/if}
    {/if}
    {#if showPlaces}<span><Icon name="pin" size={14} />Lieu</span>{/if}
    {#if noise.length}<span class="heat-key">● Bruit · ✦ Tir</span>{/if}
    {#if showSieges && status.activeSieges?.length}<span class="siege-key"><Icon name="siege" size={14} />Siège</span>{/if}
    {#if showVehicles && status.vehiclePositions?.length}<span class="car-key"><Icon name="car" size={14} />Véhicule</span>{/if}
  </div>
</div>

<style>
  .atlas {
    position: relative;
    --aqua: #55f2d0;
    --coral: #ff8974;
    --gold: #ffcb72;
    --deep: #05232b;
    --panel: #071f28ef;
    min-width: 0;
  }
  .scene {
    position: relative;
    isolation: isolate;
    width: 100%;
    aspect-ratio: 1;
    overflow: hidden;
    border-radius: 14px;
    background: #082d35;
    color: #eafdf9;
    user-select: none;
  }
  .tools button,
  .scene button {
    border: 0;
    min-height: 0;
    padding: 0;
    gap: 3px;
    line-height: 1;
    font-family: inherit;
  }
  .scene button:focus-visible {
    outline: 3px solid white;
    outline-offset: 2px;
    z-index: 9;
  }
  .scene .terrain,
  .scene .terrain:hover {
    position: absolute;
    inset: 0;
    display: block;
    width: 100%;
    height: 100%;
    cursor: crosshair;
    background: #0e3740;
    overflow: hidden;
    border-radius: inherit;
  }
  .scene .terrain:focus-visible {
    outline-offset: -4px;
    z-index: 0;
  }
  .frame { position:relative; }
  .district {
    position:absolute;
    transform: translate(-50%,-50%);
    pointer-events:none;
    color:#fff9e8;
    font-size:clamp(10px,1vw,13px);
    font-weight:700;
    text-shadow:0 1px 3px #000,0 0 6px #000;
    white-space:nowrap;
  }
  .scene.dense .pin.express { width:12px; height:12px; font-size:0; border:2px solid #142932; }
  .navigator { display:flex; flex-wrap:wrap; gap:.45rem; margin-bottom:.65rem; }
  .navigator select { min-width:0; flex:1 1 12rem; max-width:100%; }
  .navigator button[aria-pressed=true] { border-color:#69d8c8; color:#8ce4d3; }
  .atlas small { display:block; margin:.5rem 0; color:#a4bfca; }
  .scene .pin.express { background:#f7ce80; color:#112531; font-weight:800; }
  .terrain canvas { position:absolute; inset:0; width:100%; height:100%; pointer-events:none; }
  .terrain img:not(.region) { opacity:1; }
  .terrain img.region { image-rendering:auto; filter:none; opacity:1; }
  .terrain { touch-action:none; }
  .terrain.magnified {
    touch-action: none;
    cursor: grab;
  }
  .terrain img {
    position: absolute;
    max-width: none;
    image-rendering: pixelated;
    filter: saturate(0.67) brightness(0.98);
    opacity: 0.85;
    pointer-events: none;
  }
  .terrain::after {
    position: absolute;
    content: '';
    inset: 0;
    background: radial-gradient(
      ellipse at center,
      #07384518,
      #03263344 70%,
      #01202b99
    );
    pointer-events: none;
  }
  .safe,
  .aim,
  .player-dot,
  .infected,
  .scene .pin {
    position: absolute;
    transform: translate(-50%, -50%);
    border-radius: 50%;
  }
  .safe,
  .aim,
  .infected,
  .links,
  .failed,
  .scale,
  .north,
  .readout,
  .home-label {
    pointer-events: none;
  }
  .safe {
    aspect-ratio: 1;
    border: 1.5px dashed var(--aqua);
    background: #22e1c32b;
  }
  .flight-zone {
    border-color: #ffe294;
    background: #ffe2942b;
  }
  .infected {
    width: 7px;
    height: 7px;
    border: 1px solid #250f17;
    background: #ff604f;
    box-shadow: 0 0 6px #f53521;
    outline: 1px solid #ff9a803d;
  }
  .heat,
  .links {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
  }
  .heat-key { color: #ffcb7a; }
  .flight-key { color: #ffe294; font-variant-numeric: tabular-nums; }
  .car-key { color: #76eedb; }
  .siege-key { color: #ff9a87; }
  .scene .pin {
    width: 26px;
    height: 26px;
    background: var(--panel);
    box-shadow:
      0 0 0 1px currentColor,
      0 2px 6px #0007;
    font-size: 13px;
    font-weight: 800;
    color: var(--gold);
  }
  .scene .pin.poi {
    width: 23px;
    height: 23px;
    border-radius: 6px;
  }
  .scene .pin.metro {
    width: 21px;
    height: 21px;
    background: var(--line-color);
    color: #102435;
    box-shadow: 0 0 0 2px #102435;
  }
  .scene .pin.metro.interchange { background: linear-gradient(135deg, var(--line-color) 50%, var(--second-line) 50%); }
  .scene.dense .pin.metro {
    width: 12px;
    height: 12px;
    box-shadow: 0 0 0 1px #102435;
    font-size: 10px;
  }
  .scene.cut .north { flex-direction: row; padding: 5px 7px; }
  .scene.cut.dense .north { top: 2px; left: 2px; padding: 2px 4px; }
  .plane {
    position: absolute;
    left: 0;
    width: 100%;
    aspect-ratio: 1;
  }
  .scene.cut img {
    opacity: 1;
    filter: none;
  }
  .scene.cut img.reduced {
    image-rendering: auto;
  }
  .station-label {
    pointer-events: none;
    position: absolute;
    white-space: nowrap;
    top: -25px;
    left: 50%;
    transform: translateX(-50%);
    color: var(--line-color);
    background: var(--panel);
    padding: 3px 4px;
    border-radius: 4px;
    font-size: 12px;
    font-weight: 650;
  }
  .station-label.below { top: 28px; }
  .station-label.vertical { top: 50%; left: calc(100% + 6px); transform: translateY(-50%); }
  .station-label.vertical.west { left: auto; right: calc(100% + 6px); }
  .station-label.tilt {
    left: 55%;
    top: -13px;
    transform-origin: left center;
    transform: rotate(-72deg);
    font-size: 10px;
  }
  .station-label.below.tilt {
    left: auto;
    right: 55%;
    top: 18px;
    transform-origin: right center;
  }
  .scene .pin.npc {
    color: #8ed2ff;
  }
  .scene .pin.drop {
    background: #aff79a;
    color: var(--deep);
    border-radius: 5px;
  }
  .scene .pin.extraction {
    background: #ffe294;
    color: var(--deep);
    box-shadow: 0 0 0 2px #30220f, 0 0 0 5px #ffe29455;
  }
  .scene .pin.vehicle {
    color: #76eedb;
    border-radius: 6px;
    width: 22px;
    height: 22px;
  }
  .scene .pin.occupied {
    background: #76eedb;
    color: var(--deep);
  }
  .scene .pin.siege {
    color: #fff3e8;
    background: #9e332d;
    box-shadow: 0 0 0 2px #ff8e72, 0 0 0 5px #ff665638;
  }
  .scene .pin.boss {
    color: var(--coral);
  }
  .scene .pin.tracking {
    outline: 3px solid #fff;
    outline-offset: 5px;
    z-index: 8;
  }
  .scene .pin.bag {
    color: #f9cdff;
  }
  .scene .pin.carrier {
    background: #651d33;
    color: #ffe6eb;
    border-radius: 6px;
    box-shadow: 0 0 0 2px #ff8fa6, 0 0 0 5px #ff789033;
  }
  .carrier-key { color: #ff9aaf; }
  .scene .pin.refuge {
    color: var(--aqua);
    transform: translate(-50%, -50%);
  }
  .home-label,
  .north,
  .scale,
  .tools,
  .readout,
  .failed {
    position: absolute;
    background: var(--panel);
    color: #effffc;
    box-shadow: 0 1px 5px #0003;
    border-radius: 7px;
    font-size: 12px;
    font-weight: 650;
  }
  .home-label {
    left: calc(100% + 10px);
    padding: 5px 7px;
    color: var(--aqua);
  }
  .player-dot {
    width: 13px;
    height: 13px;
    background: var(--aqua);
    border: 2px solid #051b21;
    box-shadow:
      0 0 0 1px white,
      0 0 0 7px #34ffcb40;
  }
  .player-dot.chosen {
    outline: 2px solid white;
    outline-offset: 5px;
  }
  .scene .player {
    position: absolute;
    overflow: visible;
    background: var(--panel);
    border: 1px solid var(--aqua);
    border-radius: 6px;
    font-size: 12px;
    font-weight: 750;
    color: var(--aqua);
    height: 26px;
    box-shadow: 0 2px 8px #0006;
    white-space: nowrap;
    z-index: 2;
  }
  .scene .hurt,
  .player-dot.hurt {
    --aqua: var(--coral);
  }
  .player-dot.hurt {
    box-shadow:
      0 0 0 1px white,
      0 0 0 7px #ff604f45;
  }
  .scene .player[aria-pressed='true'],
  .scene .player:hover {
    color: var(--deep);
    background: var(--aqua);
    z-index: 4;
  }
  .scene .pin:hover {
    background: #123a49;
    z-index: 4;
    color: white;
  }
  .aim {
    width: 28px;
    height: 28px;
    border: 2px solid white;
    box-shadow:
      0 0 0 1px black,
      inset 0 0 0 1px black;
    background: #fff2;
    z-index: 4;
  }
  .aim::before,
  .aim::after {
    position: absolute;
    content: '';
    background: white;
    left: 50%;
    top: 50%;
    width: 36px;
    height: 2px;
    transform: translate(-50%, -50%);
    box-shadow: 0 0 2px black;
  }
  .aim::after {
    transform: translate(-50%, -50%) rotate(90deg);
  }
  .north,
  .tools,
  .scale,
  .readout,
  .failed {
    display: flex;
    align-items: center;
    gap: 4px;
    z-index: 5;
  }
  .north {
    top: 12px;
    left: 12px;
    padding: 7px 10px;
    flex-direction: column;
  }
  .controls {
    position: absolute;
    top: 0;
    width: 100%;
    aspect-ratio: 1;
    pointer-events: none;
  }
  .controls.below {
    position: static;
    display: flex;
    flex-direction: row-reverse;
    align-items: center;
    justify-content: space-between;
    margin-top: 8px;
    aspect-ratio: auto;
  }
  .below .scale, .below .tools { position: static; }
  .below .tools { flex-direction: row; }
  .below .tools button + button { border-top: 0; border-left: 1px solid #ffffff29; }
  .below .scale { font-size: 10px; padding: 8px 4px; white-space: nowrap; }
  .tools {
    pointer-events: auto;
    right: 12px;
    bottom: 12px;
    flex-direction: column;
    gap: 0;
    overflow: hidden;
    border: 1px solid #fff3;
  }
  .tools button {
    background: transparent;
    color: inherit;
    width: 38px;
    height: 38px;
    font-size: 23px;
    border-radius: 0;
  }
  .tools button + button {
    border-top: 1px solid #ffffff29;
  }
  .tools button:focus-visible {
    outline-offset: -3px;
  }
  .tools button:hover {
    background: #21545f;
  }
  .readout,
  .failed {
    top: 12px;
    left: 50%;
    transform: translateX(-50%);
    width: max-content;
    max-width: calc(100% - 112px);
    padding: 7px 10px;
    font-variant-numeric: tabular-nums;
  }
  .failed {
    top: 38%;
  }
  .scale {
    bottom: 12px;
    left: 12px;
    gap: 7px;
    padding: 8px 10px;
    font-size: 11px;
  }
  .scale i {
    height: 6px;
    border: 2px solid currentColor;
    border-top: none;
  }
  .key,
  .key span {
    display: flex;
    align-items: center;
    gap: 6px;
  }
  .key {
    flex-wrap: wrap;
    gap: 7px 15px;
    padding: 12px 0 2px;
    font-size: 12px;
  }
  .key i {
    background: #27b89d;
    width: 9px;
    height: 9px;
    border-radius: 50%;
    border: 1px solid #08594c77;
  }
  .key i.red {
    background: #ff5648;
    border-color: #811c1377;
  }
  .key strong {
    color: #ed5847;
    font-weight: 900;
  }
  .sr {
    position: absolute;
    width: 1px;
    height: 1px;
    overflow: hidden;
    clip-path: inset(50%);
  }
</style>
