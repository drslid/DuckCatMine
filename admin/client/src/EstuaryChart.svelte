<script lang="ts">
  import { metroColor, type Metro } from './metro';
  import routes from './valley-routes.json';
  type Stop = { name: string; district: string; x: number; z: number };
  let { stops, locate, plan }: { plan: Metro | null; stops: Stop[]; locate: (s: Stop) => void } = $props();
  let selected = $state('');
  const target = $derived(stops.find(s => s.name === selected) ?? stops[0]);
  const valley = $derived(stops.length > 16);
  const route = $derived(valley ? routes[target.x + ',' + target.z] : null);
  const lines = $derived((plan?.loops ?? []).filter(l => l.line >= 'M6'));
  const line = $derived(lines.find(l => l.stations.some(s => s.x === target.x && s.z === target.z)));
  let roads = $state(false);
  const relief = $derived(valley ? import('./ground-zero-valley.png?inline') : null);
  const percent = (n: number) => (50 + n / (valley ? 153.6 : 54)) + '%';
</script>

<div class="atlas">
  <div class="chart" class:valley role="group" aria-label="Plan indicatif des arrêts express, nord en haut">
    {#if relief}
      {#await relief}
        <span>Chargement du relief…</span>
      {:then atlas}
        <img src={atlas.default} alt="La Vallée, archipel à l’ouest, montagnes au nord et salines au sud-est" />
        {#if line && !roads}
          <svg class="journey" viewBox="-7680 -7680 15360 15360" aria-hidden="true">
            {#each lines as l}
              <g opacity={line === l ? 1 : .58}>
                {#each ['#101723',metroColor(l)] as color,i}
                  <polygon points={l.corners.map(p => p.x+','+p.z).join(' ')} fill="none" stroke={color}
                    stroke-width={(line === l ? 5 : 3)-i*2} vector-effect="non-scaling-stroke" />
                {/each}
                <circle cx={l.stations[0].x} cy={l.stations[0].z} r="96" fill={metroColor(l)} stroke="#101723" stroke-width="32"/>
              </g>
            {/each}
          </svg>
        {:else if route}
          <svg class="journey" viewBox="-7680 -7680 15360 15360" aria-hidden="true">
            <polyline points={route.points} fill="none" stroke="#111a24" stroke-width="5" vector-effect="non-scaling-stroke" />
            <polyline points={route.points} fill="none" stroke="#ffe075" stroke-width="2.5" vector-effect="non-scaling-stroke" />
            <circle cx="-168" cy="-360" r="115" fill="#fff" stroke="#111a24" stroke-width="45" />
          </svg>
        {/if}
      {:catch}
        <span>Plan indisponible. Les coordonnées restent accessibles dans la liste.</span>
      {/await}
    {:else}
    <svg viewBox="-2700 -2700 5400 5400" aria-hidden="true">
      <defs>
        <pattern id="plots" width="192" height="192" patternUnits="userSpaceOnUse">
          <path fill="#d9e8ed" opacity=".14" d="M12 12h72v24H48v48H12zM108 12h72v72h-72zM12 108h72v72H12zM108 108h24v48h48v24h-72z"/>
        </pattern>
        <pattern id="pine" width="240" height="240" patternUnits="userSpaceOnUse">
          <path fill="#7abd85" opacity=".18" d="M35 10h30v30h30v55H5V40h30zM155 130h30v30h30v55h-90v-55h30z"/>
        </pattern>
        <pattern id="surf" width="200" height="120" patternUnits="userSpaceOnUse">
          <path stroke="#59cbea" opacity=".35" stroke-width="14" d="M0 10h80m10 60h90"/>
        </pattern>
      </defs>
      <rect x="-2700" y="-2700" width="5400" height="5400" fill="#102d27"/>
      <rect x="-2700" y="-2700" width="5400" height="5400" fill="url(#pine)"/>
      <path fill="#254442" d="M-2400 -2400h4800v4800h-4800z"/>
      <path fill="#385a71" d="M-2400 -2400h4800v850h-4800z"/>
      <path fill="#543939" d="M-2400 -1550h1600v1050h-1600z"/>
      <path fill="#2c3d62" d="M1680 -1550h720V0h-720z"/>
      <path fill="#34522e" d="M-2400 1550H400v850h-2800z"/>
      <path fill="#73452c" d="M400 1550h2000v850H400z"/>
      <path fill="url(#plots)" d="M-2400 -1550h4800v3100h-4800z"/>
      <path fill="#0b4563" d="M-2400 -960h672V960h-672z"/>
      <path fill="url(#surf)" d="M-2400 -960h672V960h-672z"/>
      <path stroke="#b3d2c4" stroke-width="32" d="M-2400 -552h672M-2400 24h672"/>
      <path fill="#172833" stroke="#90b3b0" stroke-width="15" stroke-dasharray="48 32" d="M-768 -768h1536V768H-768z"/>
      <g fill="#e1eeec" text-anchor="middle" font-size="192" font-weight="700">
        <text y="-80">CENTRE</text><text y="170">M1–M5</text>
        <text x="-2040" y="430">PORT</text><text x="1140" y="2160">SEL</text>
        <text x="-800" y="2180">VERGERS</text><text x="780" y="-2000">GIVRE</text>
        <text x="2230" y="-2490">N ↑</text>
      </g>
    </svg>
    {/if}
    {#each stops as stop, i}
      <button type="button" class="pin" aria-label={stop.name + ' · ' + stop.district}
        aria-pressed={stop === target} title={stop.name}
        style:left={percent(stop.x)} style:top={percent(stop.z)}
        onclick={() => selected = stop.name}>{i+1}</button>
    {/each}
  </div>
  <div class="route-info">
    <span>{valley ? 'LA VALLÉE · 15,36 KM' : 'PLAN INDICATIF · 4,8 KM'}</span>
    {#if valley}<small>Nord en haut · {line && !roads ? 'La ligne sélectionnée est en surbrillance.' : 'Routes régionales en jaune, centre en gris.'} Les points numérotés indiquent les bornes express.</small>{/if}
    {#if line}
      <div class="modes">
        <button aria-pressed={!roads} onclick={() => roads=false}>Métro</button>
        <button aria-pressed={roads} onclick={() => roads=true}>Route</button>
      </div>
    {/if}
    <label for="station-picker">Destination express</label>
    <select id="station-picker" value={target.name} onchange={(e) => selected=e.currentTarget.value}>
      {#each stops as stop, i}<option value={stop.name}>{i+1} · {stop.name}</option>{/each}
    </select>
    <div aria-live="polite">
      <strong>{target.district}</strong>
      <p>X {target.x} · Z {target.z}</p>
      {#if line && !roads}
        <p style:color={metroColor(line)}>{line.line} · Correspondance à {line.stations[0].name}</p>
        <small>Clic droit accroupi sur la balise express pour descendre. Clique sur celle du quai pour remonter.</small>
      {:else if route}
        <p class="distance">{route.metres.toLocaleString('fr-FR')} m de route · {route.walk} m à pied</p>
        <small>Trajet indicatif depuis le centre (−168, −360). La marche finale est estimée à vol d’oiseau.</small>
      {/if}
    </div>
    <button type="button" class="locate" onclick={() => locate(target)}>Repérer sur la carte</button>
  </div>
</div>

<style>
  .atlas { display:grid; grid-template-columns: minmax(0,1.5fr) minmax(0,1fr); align-items:center; gap:1rem; }
  .chart { position:relative; aspect-ratio:1; border:1px solid #456b69; }
  svg, img { display:block; width:100%; }
  button.pin { position:absolute; transform:translate(-50%,-50%); border:2px solid #8cecdf;
    background:#08202a; color:white; padding:0; width:25px; height:25px; min-height:0;
    font: bold 12px monospace; border-radius:50%; display:grid; place-items:center; }
  .pin:hover, .pin:focus-visible { outline:2px solid white; outline-offset:1px; }
  .pin[aria-pressed=true] { background:#ffd277; color:#152534; border-color:white; z-index:1; box-shadow:0 0 0 4px #ffcf7233; }
  .route-info { display:grid; min-width:0; gap:10px; color:#d5eeea; }
  .route-info span { font: bold .7rem monospace; letter-spacing:.08em; color:#8cecdf; }
  select { width:100%; padding:10px; min-width:0; background:#0b1821; border:1px solid #508b84; color:white; }
  strong { font-size:1rem; }
  p { margin:.25rem 0; font: .85rem monospace; }
  button.locate { background:#8cecdf; color:#0a2528; font-weight:700; padding:.7rem; }
  @container (max-width: 530px) { .atlas { grid-template-columns:1fr; } }
  @container (max-width: 305px) { button.pin { width:20px; height:20px; font-size:10px; } }
  .journey { position:absolute; inset:0; pointer-events:none; }
  .modes { display:flex; gap:4px; }
  .modes button { flex:1; border:1px solid #508b84; color:white; background:#0b1821; padding:.45rem; }
  .modes button[aria-pressed=true] { background:#8cecdf; color:#0a2528; font-weight:700; }
  .distance { color:#ffe075; }
  .valley { container-type:inline-size; }
  .valley button.pin { width:clamp(11px,4.4cqw,25px); height:clamp(11px,4.4cqw,25px); border-width:1px; font-size:clamp(7px,2.3cqw,12px); }
</style>
