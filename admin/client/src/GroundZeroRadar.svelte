<script lang="ts">
  import Icon from './Icon.svelte';
  import GroundZeroHeat from './GroundZeroHeat.svelte';
  import {
    bagLabel,
    dropLabel,
    extractionLabel,
    noiseLabel,
    radarProjection,
    siegeLabel,
    vehicleLabel,
    type NoiseZone,
  } from './ground-zero-live';
  let {
    status,
    player,
    showInfected = true,
    showNoise = true,
    showVehicles = true,
    showSieges = true,
    showRescue = true,
  }: {
    status: any;
    player: any;
    showInfected?: boolean;
    showNoise?: boolean;
    showVehicles?: boolean;
    showSieges?: boolean;
    showRescue?: boolean;
  } = $props();
  const uid = $props.id();
  let zoom = $state(100);
  let maximum = $derived(status.capabilities?.includes('radar-100') ? 100 : 10);
  let range = $derived(Math.min(zoom, maximum));
  let project = $derived(radarProjection(player, range));

  let dots = $derived.by(() => {
    if (!player || status.stale) return [];
    const marks: {
      x: number;
      y: number;
      far: boolean;
      label: string;
      enemy: boolean;
    }[] = [];
    function add(p: any, enemy: boolean, name: string, edge = false) {
      const pt = project(p, edge);
      if (edge || !pt.far)
        marks.push({
          ...pt,
          enemy: enemy && !pt.far,
          label: name + ' · ' + Math.round(pt.distance) + ' blocs',
        });
    }
    if (showInfected)
      for (const p of status.infectedPositions || [])
        add(p, true, status.archetypeLabels?.[p.type] || 'Infecté');
    for (const p of status.survivors || [])
      if (p.name !== player.name)
        add(p, p.infectionSeconds != null, p.name, true);
    return marks;
  });

  // Preserve the actual centre even when a sound just outside the radar reaches into it.
  let noise = $derived<NoiseZone[]>(
    showNoise && !status.stale
      ? (status.noiseZones || []).filter(
          (zone: NoiseZone) => project(zone).distance <= range + zone.radius,
        )
      : [],
  );
  let signals = $derived.by(() => {
    const list: {
      x: number;
      y: number;
      label: string;
      distance: number;
      icon: string;
      color: string;
    }[] = [];
    if (!player || status.stale) return list;
    function add(p: any, label: string, icon: string, color: string) {
      const pt = project(p);
      if (!pt.far) list.push({ ...pt, label, icon, color });
    }
    if (showVehicles)
      for (const car of status.vehiclePositions || [])
        add(car, vehicleLabel(car), 'car', '#76eedb');
    if (showRescue) {
      for (const flight of status.extractions || [])
        add(flight, extractionLabel(flight), 'extraction', '#ffe294');
      for (const drop of status.supplyDrops || [])
        add(drop, dropLabel(drop), 'box', '#aff79a');
      for (const bag of status.bags || [])
        add(bag, bagLabel(bag), bag.guarded ? 'skull' : 'bag', bag.guarded ? '#ff978b' : '#f9cdff');
    }
    if (showSieges)
      for (const siege of status.activeSieges || [])
        add(siege, siegeLabel(siege), 'siege', '#ff907b');
    return list.sort((a, b) => Number(b.icon === 'extraction') - Number(a.icon === 'extraction') || a.distance - b.distance);
  });
</script>

<div class="sonar" aria-label={`Sonar autour de ${player.name}`}>
  <div class="heading">
    <strong>Sonar · {range} blocs</strong><small
      >Devant ↑ · {status.capabilities?.includes('live-map')
        ? '1 s'
        : '5 s'}</small
    >
  </div>
  {#if maximum === 100}<div class="zoom" aria-label="Portée du sonar">
      {#each [50, 100] as value}<button
          type="button"
          aria-pressed={zoom === value}
          onclick={() => (zoom = value)}>{value} blocs</button
        >{/each}
    </div>{/if}
  <svg
    viewBox="0 0 200 200"
    role="img"
    aria-label="Sonar orienté vers le regard du joueur. Les joueurs éloignés sont hors du cercle."
  >
    <circle cx="100" cy="100" r="73" fill="#102b30" stroke="#438e83" />
    <circle cx="100" cy="100" r="36" fill="none" stroke="#29515b" />
    <circle cx="100" cy="100" r="18" fill="none" stroke="#29515b" />
    <path d="M27 100H173M100 27V173" stroke="#29515b" />
    <defs>
      <clipPath id={uid + '-range'}
        ><circle cx="100" cy="100" r="70" /></clipPath
      >
    </defs>
    <g clip-path={'url(#' + uid + '-range)'}>
      <GroundZeroHeat
        zones={noise}
        center={project}
        pixelsPerBlock={70 / range}
        compact
      />
    </g>
    {#each dots as dot}<circle
        cx={dot.x}
        cy={dot.y}
        r={dot.far ? 3.5 : 4.5}
        fill={dot.enemy ? '#ff625f' : '#58b7ff'}
        stroke="#0d2028"
        stroke-width="1.5"><title>{dot.label}</title></circle
      >{/each}
    {#each signals as signal}
      <g
        transform={'translate(' + signal.x + ' ' + signal.y + ')'}
        color={signal.color}
      >
        <title>{signal.label} · {Math.round(signal.distance)} blocs</title>
        <rect
          x="-7"
          y="-7"
          width="14"
          height="14"
          rx="3"
          fill="#092129"
          stroke="currentColor"
        />
        <g transform="translate(-6 -6)"><Icon name={signal.icon} size={12} /></g
        >
      </g>
    {/each}
    <path
      d="M100 92l6 13-6-2-6 2z"
      fill="#f1f5ed"
      stroke="#092129"
      stroke-width="1.5"
    />
    <text x="100" y="20" text-anchor="middle">DEVANT</text>
  </svg>
  <p>
    <span class="blue"></span>Survivants
    {#if showInfected}<span class="red"></span>Infectés{/if}
    {#if noise.length}<b>● Bruit · ✦ Tir</b>{/if}
  </p>
  <small>Hors cercle, direction des joueurs éloignés.</small>
  {#if status.capabilities?.includes('survivor-gps')}
    <small class="gps">
      En jeu, le GPS indique <strong>le lit</strong> en orange et <strong>les survivants</strong> en bleu.
      {#if status.capabilities.includes('visual-gps')}
        Toutes les flèches restent à l’extérieur du cadran, y compris la flèche jaune de guidage.
        Un point rouge disparaît dès que le joueur perd l’infecté de vue.
        <code>/apoc gps carte</code> donne la carte à tenir en main.
      {:else}
        <code>/apoc gps</code> affiche les noms.
      {/if}
    </small>
  {/if}
  {#if signals.length}
    <ul aria-label="Signaux à portée">
      {#each signals as signal}
        <li class:flight={signal.icon === 'extraction'}>
          <span style:color={signal.color}
            ><Icon name={signal.icon} size={16} /></span
          >
          {signal.label} <strong>{Math.round(signal.distance)} bl.</strong>
        </li>
      {/each}
    </ul>
  {/if}
</div>

<style>
  .sonar {
    margin: 16px 0;
    padding: 12px;
    border: 1px solid var(--border);
    border-radius: 12px;
    background: #102127;
  }
  .heading {
    display: flex;
    justify-content: space-between;
    align-items: center;
    gap: 6px;
    flex-wrap: wrap;
    font-size: 12px;
  }
  .zoom {
    display: flex;
    gap: 4px;
    margin-top: 8px;
  }
  .zoom button {
    font: inherit;
    font-size: 11px;
    padding: 4px 8px;
    min-height: 32px;
    color: var(--muted);
    background: transparent;
    border: 1px solid var(--border);
    border-radius: 6px;
  }
  .zoom button[aria-pressed='true'] {
    color: #b8efdd;
    border-color: #438e83;
    background: #183a39;
  }
  small {
    color: var(--muted);
    font-size: 10px;
  }
  .gps {
    display: block;
    margin-top: 8px;
    color: #b7cfd5;
    font-size: 12px;
    line-height: 1.5;
  }
  .gps code { white-space: nowrap; }
  .gps strong { color: #ffb659; }
  .gps strong + strong { color: #69c5ff; }
  .sonar > svg {
    width: min(100%, 280px);
    display: block;
    margin: 4px auto;
  }
  text {
    fill: #97b4b7;
    font-size: 7px;
    letter-spacing: 1.5px;
  }
  p {
    display: flex;
    gap: 7px;
    flex-wrap: wrap;
    align-items: center;
    justify-content: center;
    font-size: 10px;
    margin: 0 0 7px;
  }
  p span {
    width: 6px;
    height: 6px;
    border-radius: 50%;
  }
  .blue {
    background: #58b7ff;
  }
  .red {
    background: #ff625f;
  }
  p b {
    color: #ffcb7a;
  }
  ul {
    padding: 0;
    margin: 10px 0 0;
    max-height: 140px;
    overflow: auto;
  }
  li {
    display: flex;
    gap: 7px;
    align-items: center;
    padding: 7px 0;
    font-size: 11px;
    overflow-wrap: anywhere;
    border-top: 1px solid #285059;
  }
  li strong {
    margin-left: auto;
    white-space: nowrap;
  }
  li.flight {
    color: #ffe294;
    font-variant-numeric: tabular-nums;
  }
</style>
