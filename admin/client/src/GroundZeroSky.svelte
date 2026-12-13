<script lang="ts">
  let { night = false }: { night?: boolean } = $props();
  // Fixed skyline, so marker and player updates never move the scenery.
  const buildings = [
    [6, 87, 38],
    [49, 72, 29],
    [80, 102, 36],
    [118, 51, 26],
    [152, 66, 40],
    [192, 84, 29],
    [218, 43, 35],
    [257, 71, 20],
    [276, 85, 40],
    [322, 101, 47],
    [366, 77, 23],
    [392, 49, 33],
    [426, 63, 38],
    [473, 36, 49],
    [533, 71, 25],
    [561, 52, 33],
    [601, 82, 33],
    [645, 54, 30],
    [680, 45, 56],
    [749, 87, 88],
  ];
</script>

<svg
  viewBox="0 0 820 150"
  preserveAspectRatio="xMidYMax slice"
  aria-hidden="true"
>
  <defs>
    <linearGradient id="gz-dusk" x1="0" x2="0" y1="0" y2="1">
      <stop stop-color={night ? '#142842' : '#295167'} />
      <stop offset=".42" stop-color={night ? '#2b556a' : '#c16d60'} />
      <stop offset=".83" stop-color={night ? '#549799' : '#ffc880'} />
    </linearGradient>
    <linearGradient id="gz-haze">
      <stop stop-color="#122b36" /><stop
        offset=".34"
        stop-color="#122b36"
        stop-opacity=".16"
      />
      <stop offset=".68" stop-color="#122b36" stop-opacity="0" />
      <stop offset="1" stop-color="#122b36" stop-opacity=".91" />
    </linearGradient>
    <pattern
      id="gz-window"
      width="10"
      height="14"
      patternUnits="userSpaceOnUse"
    >
      <path
        d="M2 2h3v4H2zM7 3h2v3H7zM3 9h3v3H3z"
        fill="#46606b"
        opacity=".58"
      />
      <path
        d="M7 9h2v3H7z"
        fill={night ? '#ffd491' : '#eb9b64'}
        opacity=".65"
      />
    </pattern>
  </defs>
  <rect width="820" height="150" fill="url(#gz-dusk)" />
  <g shape-rendering="crispEdges">
    <circle
      cx="337"
      cy="68"
      r="44"
      fill={night ? '#91e8ea' : '#ffe6a1'}
      opacity=".15"
    />
    <circle cx="337" cy="68" r="36" fill={night ? '#cef0eb' : '#ffe5a6'} />
    <path
      d="M75 26h122v-5h35v-4h52v5h43v4H199v4H75zM262 48h48v-4h18v4h56v4H262zM393 25h67v-5h36v-4h92v6h-58v5H393z"
      fill={night ? '#498198' : '#f8ae82'}
      opacity=".68"
    />
    {#each Array(38) as _, i}
      <rect
        x={i * 23}
        y={65 + ((i * 19) % 37)}
        width={18 + (i % 7)}
        height="85"
        fill={night ? '#29495a' : '#915257'}
        opacity=".77"
      />
    {/each}
    <path
      d="M0 104h144V61h10v-9h8v9h10v43h188V75h7V60h2v15h9v29h140V52h17v46h142V75h65v31h78v44H0z"
      fill="#324353"
    />
    {#each buildings as [x, y, w], i}
      <g transform={'translate(' + x + ' ' + y + ')'}>
        <rect
          width={w}
          height="116"
          fill={i % 3 === 0 ? '#142d3d' : '#1f3545'}
        />
        <rect width={w - 6} height="100" fill="url(#gz-window)" />
        <path d={'M0 0h' + w + 'v4H0zM3 0v-4h10v4z'} fill="#172f40" />
        {#if i % 3 === 0}<path
            d="M9 0v-13"
            stroke="#1e303b"
            stroke-width="2"
          /><rect x="8" y="-15" width="2.5" height="3" fill="#ff9570" />{/if}
      </g>
    {/each}
    <path
      d="M0 130h56v-19h24V91h33v39h26v-23h62v13h76v-18h46v16h26v-6h36V93h12v-8h28v8h14v22h19V98h14V67h41v41h68V70h20v42h44v-11h70v49H0z"
      fill="#102736"
    />
    <path
      d="M187 133l13-106 13 106M200 25V5M184 47h32m-31 16h30m-25 16h20m-16-30 13 13-14 16 15 18-18 17m19-1-18-16 15-18-13-15 12-14"
      stroke="#162b39"
      stroke-width="2.5"
      fill="none"
    />
    <path d="M197 8h6v5h-6zM491 32h5v4h-5z" fill="#ff9778" />
    <path d="M475 78h28m-14-14v28" stroke="#ff926a" stroke-width="7" />
    <path
      d="M277 113h6v5h-6zm11 0h6v5h-6zm11 0h6v5h-6zm107-11h9v4h-9zm-11 0h5v4h-5z"
      fill="#ffd187"
    />
    <path
      d="M0 95q95 48 215 5t254 15 216-68"
      fill="none"
      stroke="#0a1e2b"
      stroke-width="1.5"
    />
    <path
      d="M380 11l5 4 5-7m-17 14 4 3 6-5m14 10 5 4 6-6"
      fill="none"
      stroke="#203144"
      stroke-width="2"
    />
    <path
      d="M0 150v-15h174v-7h118v6h50v-9h95v5h72v-4h70v-11h59v35z"
      fill="#0c202a"
    />
  </g>
  <rect width="820" height="150" fill="url(#gz-haze)" />
</svg>

<style>
  svg {
    position: absolute;
    height: 100%;
    right: 0;
    bottom: 0;
    width: min(78%, 930px);
    pointer-events: none;
  }
  @media (max-width: 680px) {
    svg {
      width: 88%;
      opacity: 0.8;
    }
  }
</style>
