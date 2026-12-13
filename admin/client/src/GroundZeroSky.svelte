<script lang="ts">
  import { asset } from './api';
  let { night = false }: { night?: boolean } = $props();
</script>

<div class="sky" class:night aria-hidden="true">
  <img src={asset('zero.webp')} alt="" />
</div>

<style>
  .sky,
  .sky:after,
  .sky img {
    position: absolute;
    inset: 0;
    width: 100%;
    height: 100%;
    pointer-events: none;
  }
  .sky {
    z-index: -1;
    background: #220e15;
  }
  img {
    object-fit: cover;
    object-position: 50% 18%;
  }
  .night img {
    filter: hue-rotate(-21deg) brightness(0.77);
  }
  .sky:after {
    content: '';
    background:
      linear-gradient(90deg, #150c18ea, transparent 55%, #150c184a),
      linear-gradient(0deg, #140b17a8, transparent 55%),
      repeating-linear-gradient(0deg, #1b08192b 0 1px, transparent 1px 4px);
  }
  @media (max-width: 680px) {
    .sky:after {
      background:
        linear-gradient(90deg, #180b17d1, transparent 94%),
        linear-gradient(0deg, #150b17b3, transparent 100%);
    }
  }
</style>
