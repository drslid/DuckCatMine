export type Point = { x: number; z: number };
export type Bounds = { minX: number; minZ: number; size: number };

// The legacy refuge can be away from the origin. New cities use the rendered terrain bounds.
export function cityCenter(map?: Bounds, refuge?: Point): Point {
  if (refuge && Number.isFinite(refuge.x) && Number.isFinite(refuge.z))
    return { x: refuge.x, z: refuge.z };
  if (!map || ![map.minX, map.minZ, map.size].every(Number.isFinite) || map.size <= 0)
    return { x: 0, z: 0 };
  return { x: map.minX + map.size / 2, z: map.minZ + map.size / 2 };
}

// Only a cut through the map supplies an explicit level. Zero is a valid cut.
export function terrainPoint(world: string, point: Point, sliceY?: number | null) {
  return { world, x: point.x, y: sliceY ?? null, z: point.z };
}

export function contains(map: Bounds, point?: Point) {
  return (
    !!point &&
    point.x >= map.minX &&
    point.x < map.minX + map.size &&
    point.z >= map.minZ &&
    point.z < map.minZ + map.size
  );
}

export function viewport(map: Bounds, zoom: number, center: Point): Bounds {
  const size = map.size / zoom;
  const start = (min: number, value: number) =>
    Math.min(min + map.size - size, Math.max(min, value - size / 2));
  return {
    minX: start(map.minX, center.x),
    minZ: start(map.minZ, center.z),
    size,
  };
}

// The terrain image has one pixel per block. Markers sit at the centre of each pixel.
export function project(view: Bounds, point: Point, width: number) {
  return {
    x: ((point.x + 0.5 - view.minX) * width) / view.size,
    y: ((point.z + 0.5 - view.minZ) * width) / view.size,
  };
}

// Unlike ordinary pins, the extraction beacon must stay clickable even on crowded, narrow maps.
export function reserveExtraction(view: Bounds, flight: Point | null, width: number) {
  if (!flight || !contains(view, flight)) return [];
  const { x, y } = project(view, flight, width);
  return [{ x: x - 18, y: y - 18, w: 36, h: 36 }];
}

export function unproject(
  view: Bounds,
  x: number,
  y: number,
  width: number,
): Point {
  const block = (min: number, pixel: number) =>
    Math.floor(
      min + Math.min(Math.max(0, pixel / width), 1 - 1e-8) * view.size,
    );
  return { x: block(view.minX, x), z: block(view.minZ, y) };
}

// Keep co-located players separately clickable, without moving their exact position dots.
export function labels(
  players: { name: string; x: number; y: number; extra?: number }[],
  width: number,
  pins: { x: number; y: number }[] = [],
  controls: { x: number; y: number; w: number; h: number }[] = [],
) {
  const placed: { x: number; y: number; w: number }[] = [];
  return players.map(({ name, x, y, extra = 0 }) => {
    const w = Math.min(width - 8, 24 + name.length * 8 + extra);
    const clamp = (offset: number) =>
      Math.max(4, Math.min(width - 4 - w, x - w / 2 + offset));
    let label: (typeof placed)[number] | undefined;
    // Search near the player first. Prefer a readable name over avoiding a pin on crowded streets.
    search: for (let i = 0; i < 20; i++) {
      const top =
        y + (i % 2 ? 13 : -39) + (i % 2 ? 1 : -1) * Math.floor(i / 2) * 29;
      if (top < 3 || top + 26 > width - 3) continue;
      if (label && i >= 6) break;
      for (const shift of [0, -w * 0.65, w * 0.65]) {
        const left = clamp(shift);
        if (
          controls.some(
            (p) =>
              left < p.x + p.w &&
              left + w > p.x &&
              top < p.y + p.h &&
              top + 26 > p.y,
          )
        )
          continue;
        if (
          placed.some(
            (p) =>
              left < p.x + p.w + 3 &&
              left + w + 3 > p.x &&
              Math.abs(top - p.y) < 29,
          )
        )
          continue;
        label ??= { x: left, y: top, w };
        if (
          pins.some(
            (pin) =>
              pin.x > left - 16 &&
              pin.x < left + w + 16 &&
              pin.y > top - 16 &&
              pin.y < top + 42,
          )
        )
          continue;
        label = { x: left, y: top, w };
        break search;
      }
    }
    label ??= { x: clamp(0), y: Math.min(width - 29, Math.max(3, y - 39)), w };
    placed.push(label);
    return label;
  });
}

export function atlasBounds(raster: Bounds | undefined, stops: number, slice?: number | null): Bounds {
  if (raster && (!stops || slice != null)) return raster;
  const half = stops > 16 ? 7680 : 2700;
  return { minX: -half, minZ: -half, size: half * 2 };
}

// Fractional screen coordinates preserve the block under the mouse or between two fingers.
export function anchoredCenter(view: Bounds, size: number, before: Point, after = before): Point {
  return {
    x: view.minX + before.x * view.size + (.5 - after.x) * size,
    z: view.minZ + before.z * view.size + (.5 - after.z) * size,
  };
}

export function regionalPlaces(data: any) {
  const markers = data?.['gz-valley']?.markers ?? {};
  return Object.values(markers).flatMap((marker: any) => {
    const { x, z } = marker?.position ?? {};
    if (!Number.isFinite(x) || !Number.isFinite(z) || typeof marker.label !== 'string') return [];
    return [{ x: Math.floor(x), z: Math.floor(z), label: marker.label.slice(0, 100) }];
  });
}
