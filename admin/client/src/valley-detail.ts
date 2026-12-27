import vectors from './valley-vectors.json';
import type { Bounds } from './ground-zero-atlas';

// Plan geometry only. Keep the interpolation in sync with ValleyRoads.Link.centre.
export function drawValley(canvas: HTMLCanvasElement, view: Bounds, width: number) {
  const side = Math.round(width * Math.min(devicePixelRatio, 2));
  canvas.width = canvas.height = side;
  const ctx = canvas.getContext('2d');
  if (!ctx || !side) return;
  const scale = side / view.size;
  ctx.scale(scale, scale);
  ctx.translate(-view.minX, -view.minZ);
  const visible = (x: number, z: number, r: number) =>
    x + r >= view.minX && x - r <= view.minX + view.size &&
    z + r >= view.minZ && z - r <= view.minZ + view.size;
  ctx.fillStyle = '#b79e7e';
  ctx.strokeStyle = '#3a3532';
  for (const [x,z,r] of vectors.plots) {
    if (!visible(x,z,r)) continue;
    ctx.fillRect(x-r,z-r,2*r,2*r);
    ctx.strokeRect(x-r,z-r,2*r,2*r);
  }
  ctx.beginPath();
  for (const [east,start,end,from,to,bend] of vectors.roads) {
    const radius = end-start + Math.abs(to-from) + Math.abs(bend) + 5;
    if (!visible(east ? start : from, east ? from : start, radius)) continue;
    ctx.moveTo(east ? start : from, east ? from : start);
    for (let a=start; a<=end; a++) {
      const t = Math.max(0, Math.min(1, (a-start-12)/(end-start-24)));
      const b = from + Math.round((to-from)*t*t*(3-2*t) + bend * Math.sin(Math.PI*t)**2);
      ctx.lineTo(east ? a : b, east ? b : a);
    }
  }
  ctx.lineJoin = ctx.lineCap = 'round';
  ctx.lineWidth = 9;
  ctx.strokeStyle = '#252c32';
  ctx.stroke();
  ctx.lineWidth = 5;
  ctx.strokeStyle = '#f6d395';
  ctx.stroke();
}
