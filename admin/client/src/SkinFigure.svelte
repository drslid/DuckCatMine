<script lang="ts">
  import { demo } from './api';
  let {
    src = '',
    back = false,
    label = 'Aperçu du skin',
    variant = 0,
    onready = (_ready: boolean) => {},
  }: {
    src?: string;
    back?: boolean;
    label?: string;
    variant?: number;
    onready?: (ready: boolean) => void;
  } = $props();
  let canvas: HTMLCanvasElement;
  $effect(() => {
    const source = src,
      reverse = back,
      color = variant,
      notify = onready;
    if (!canvas) return;
    const c = canvas.getContext('2d');
    c.clearRect(0, 0, 16, 32);
    c.imageSmoothingEnabled = false;
    if (demo) {
      const colors = ['#70b6bf', '#a993d9', '#e3ad67', '#c281a2', '#80aa74'];
      // Original demo skin. The real panel always reads the selected player's texture below.
      const block = (paint: string, x: number, y: number, w: number, h: number) => {
        c.fillStyle = paint;
        c.fillRect(x, y, w, h);
      };
      const jacket = colors[color % colors.length];
      block('#362c34', 4, 0, 8, 8);
      block('#61453b', 5, 0, 6, 2);
      block('#846049', 6, 0, 2, 1);
      block('#452f35', 9, 1, 2, 3);
      if (!reverse) {
        block('#d59870', 4, 3, 8, 5);
        block('#f1bd8b', 5, 3, 6, 4);
        block('#43323b', 4, 2, 2, 2);
        block('#61453b', 9, 2, 2, 1);
        block('#643d38', 7, 6, 2, 1);
        for (const x of [5, 9]) {
          block('#fff5d5', x, 4, 2, 1);
          block('#222d37', x === 5 ? 6 : 9, 4, 1, 1);
        }
      } else {
        block('#594337', 6, 2, 1, 4);
        block('#a96d51', 5, 7, 6, 1);
      }
      block('#2c3947', 0, 8, 16, 11);
      block(jacket, 5, 9, 6, 9);
      block('#202431', 7, 11, 1, 7);
      block('#ad3831', 4, 8, 8, 2);
      block('#ef6245', 5, 8, 4, 1);
      block('#df543d', reverse ? 4 : 10, 9, 2, 4);
      block('#201d29', 4, 18, 8, 14);
      block('#d6a86a', 7, 18, 2, 1);
      for (const x of [0, 12]) {
        block(jacket, x, 9, 4, 5);
        block('#edd6a0', x, 12, 4, 1);
        block('#cb8862', x, 15, 4, 2);
        block('#1d2434', x, 17, 4, 3);
        block('#4f555e', x + 1, 17, 2, 2);
      }
      for (const x of [4, 8]) {
        block('#38485c', x, 20, 4, 9);
        block('#485771', x + 1, 21, 2, 6);
        block('#2d3343', x, 24, 4, 2);
        block('#80503a', x, 28, 4, 3);
        block('#b97e53', x + 1, 28, 2, 1);
      }
      notify(true);
      return;
    }
    if (!source) {
      notify(false);
      return;
    }
    notify(false);
    let alive = true;
    const img = new Image();
    img.onload = () => {
      if (!alive) return;
      const modern = img.height >= 64;
      const pieces = reverse
        ? [
            [24, 8, 8, 8, 4, 0],
            [32, 20, 8, 12, 4, 8],
            [52, 20, 4, 12, 0, 8],
            [44, 52, 4, 12, 12, 8],
            [12, 20, 4, 12, 4, 20],
            [28, 52, 4, 12, 8, 20],
          ]
        : [
            [8, 8, 8, 8, 4, 0],
            [20, 20, 8, 12, 4, 8],
            [44, 20, 4, 12, 0, 8],
            [36, 52, 4, 12, 12, 8],
            [4, 20, 4, 12, 4, 20],
            [20, 52, 4, 12, 8, 20],
          ];
      const overlay = reverse
        ? [
            [56, 8, 8, 8, 4, 0],
            [32, 36, 8, 12, 4, 8],
            [52, 36, 4, 12, 0, 8],
            [60, 52, 4, 12, 12, 8],
            [12, 36, 4, 12, 4, 20],
            [12, 52, 4, 12, 8, 20],
          ]
        : [
            [40, 8, 8, 8, 4, 0],
            [20, 36, 8, 12, 4, 8],
            [44, 36, 4, 12, 0, 8],
            [52, 52, 4, 12, 12, 8],
            [4, 36, 4, 12, 4, 20],
            [4, 52, 4, 12, 8, 20],
          ];
      const draw = (p) => {
        const [x, y, w, h, dx, dy] = p;
        if (x + w <= img.width && y + h <= img.height)
          c.drawImage(img, x, y, w, h, dx, dy, w, h);
      };
      pieces.forEach((p, i) =>
        draw(
          !modern && [3, 5].includes(i)
            ? [...pieces[i - 1].slice(0, 4), ...p.slice(4)]
            : p,
        ),
      );
      overlay.forEach((p, i) => {
        if (modern || i === 0) draw(p);
      });
      notify(true);
    };
    img.onerror = () => {
      if (alive) notify(false);
    };
    img.src = source;
    return () => {
      alive = false;
    };
  });
</script>

<canvas bind:this={canvas} width="16" height="32" aria-label={label}></canvas>
