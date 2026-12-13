<svelte:options namespace="svg" />

<script lang="ts">
  import { intensity, noiseLabel, type NoiseZone } from './ground-zero-live';
  let {
    zones,
    center,
    pixelsPerBlock,
    compact = false,
  }: {
    zones: NoiseZone[];
    center: (zone: NoiseZone) => { x: number; y: number };
    pixelsPerBlock: number;
    compact?: boolean;
  } = $props();
  const uid = $props.id();
</script>

<defs>
  {#each ['shot', 'noise'] as kind}
    {@const color = kind === 'shot' ? '#ff7b32' : '#ffc250'}
    <radialGradient id={uid + kind}>
      <stop stop-color={color} stop-opacity=".85" />
      <stop offset=".5" stop-color={color} stop-opacity=".44" />
      <stop offset="1" stop-color={color} stop-opacity=".1" />
    </radialGradient>
  {/each}
</defs>
{#each zones as zone (zone.id)}
  {@const at = center(zone)}
  {@const shot = zone.kind === 'shot'}
  <g
    transform={'translate(' + at.x + ' ' + at.y + ')'}
    opacity={intensity(zone)}
  >
    <title>{noiseLabel(zone)}</title>
    <circle
      r={zone.radius * pixelsPerBlock}
      fill={'url(#' + uid + zone.kind + ')'}
      stroke={shot ? '#ff9d59' : '#ffda87'}
      stroke-width={compact ? 1 : 1.5}
      stroke-dasharray={shot ? 'none' : '4 3'}
    />
    {#if shot}
      <path
        d="M0 -9 3 -3 9 0 3 3 0 9 -3 3 -9 0 -3 -3Z"
        transform={compact ? 'scale(.75)' : undefined}
        fill="#ff8839"
        stroke="#291712"
        stroke-width="1.5"
      />
    {:else}
      <circle
        r={compact ? 3 : 4}
        fill="#ffe59e"
        stroke="#4b2b13"
        stroke-width="1.5"
      />
    {/if}
  </g>
{/each}
