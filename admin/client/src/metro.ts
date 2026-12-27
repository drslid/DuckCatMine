type Point = { x: number; z: number };
export type Station = Point & { entryX: number; entryZ: number; name: string; vertical?: boolean };
type Loop = { line: 'M2' | 'M3' | 'M4' | 'M5' | 'M6' | 'M7' | 'M8' | 'M9'; color?: number; stations: Station[]; corners: Point[] };
type Transfer = { from: Point; to: Point };
export type Metro = {
  line: 'M1'; color?: number; y: number; stations: Station[];
  loop?: Loop; loops?: Loop[]; transfers?: Transfer[];
};
export const SEWER_Y = 56;

export function metroLines(plan: Metro) {
  return [plan, ...(plan.loop ? [plan.loop] : []), ...(plan.loops ?? [])];
}

export function metroColor(route: Metro | Loop) {
  // Original M1/M2 plans predate the colour fields.
  return Number.isInteger(route.color) && route.color >= 0 && route.color <= 0xffffff
    ? '#' + route.color.toString(16).padStart(6, '0')
    : route.line === 'M1' ? '#ffb765' : '#67e3e3';
}

const coordinate = (n: number) => Number.isInteger(n) && Math.abs(n) <= 30000000;
const validStations = (stops: Station[]) => Array.isArray(stops) && stops.length >= 2 && stops.length <= 32 &&
  stops.every(s => typeof s?.name === 'string' && s.name.length > 0 && s.name.length <= 32 &&
    [s.x, s.z, s.entryX, s.entryZ].every(coordinate));

function validLoop(loop: Loop) {
  const corners = loop?.corners;
  return validStations(loop?.stations) && Array.isArray(corners) &&
    corners.length >= 4 && corners.length <= 32 && corners.every((p, i) => {
      const next = corners[(i + 1) % corners.length];
      return coordinate(p?.x) && coordinate(p?.z) && ((p.x === next?.x) !== (p.z === next?.z));
    });
}

// These positions are plans supplied by the generator. A station in an old
// chunk may not be built yet. Never treat one as a verified underground spawn.
export function metroPlan(status: any): Metro | null {
  const plan = status?.metro;
  if (!status?.world || status.generatedCity !== true || !status.capabilities?.includes('metro') ||
      plan?.line !== 'M1' || !Number.isInteger(plan.y) || Math.abs(plan.y) > 2048 ||
      !validStations(plan.stations)) return null;
  const main: Metro = { line: plan.line, y: plan.y, stations: plan.stations };
  if (Number.isInteger(plan.color)) main.color = plan.color;
  if (plan.loop?.line === 'M2' && validLoop(plan.loop)) main.loop = plan.loop;
  if (Array.isArray(plan.loops) && plan.loops.length <= 7) {
    const loops: Loop[] = [];
    for (const route of plan.loops) {
      if (['M3', 'M4', 'M5', 'M6', 'M7', 'M8', 'M9'].includes(route?.line) && !loops.some(l => l.line === route.line)
          && validLoop(route) && Number.isInteger(route.color) && route.color >= 0 && route.color <= 0xffffff)
        loops.push(route);
    }
    if (loops.length) main.loops = loops;
  }
  if (Array.isArray(plan.transfers) && plan.transfers.length <= 32) {
    const pins = metroPins(main, true);
    const endpoint = (p: Point) => pins.find(s => s.station.x === p?.x && s.station.z === p?.z);
    main.transfers = plan.transfers.filter((link: Transfer) => {
      const a = endpoint(link?.from), b = endpoint(link?.to);
      if (!a || !b || a.line === b.line || a.station.vertical !== b.station.vertical) return false;
      return a.station.vertical ? a.station.z === b.station.z : a.station.x === b.station.x;
    });
  }
  return main;
}

// Keep the two platform centres separate at high zoom. At street level
// and on a small map the interchange should be one clickable entrance.
export function metroPins(plan: Metro, separatePlatforms = false) {
  const pins: { station: Station; order: number; line: string; color: string }[] = [];
  for (const route of metroLines(plan)) {
    const color = metroColor(route);
    for (const [order, station] of route.stations.entries()) {
      const shared = !separatePlatforms && pins.find(p => p.station.entryX === station.entryX && p.station.entryZ === station.entryZ);
      if (shared) shared.line += ' / ' + route.line;
      else pins.push({ station, order, line: route.line, color });
    }
  }
  return pins;
}

// Shared street access at République, plus the deeper passages between distinct stations.
export function metroTransfers(plan: Metro) {
  const pins = metroPins(plan, true);
  const links: { from: typeof pins[number]; to: typeof pins[number]; shared: boolean }[] = [];
  for (const to of pins) {
    if (to.line !== 'M2') continue;
    const from = pins.find(p => p.line === 'M1' && p.station.entryX === to.station.entryX && p.station.entryZ === to.station.entryZ);
    if (from) links.push({ from, to, shared: true });
  }
  for (const t of plan.transfers ?? []) {
    const from = pins.find(p => p.station.x === t.from.x && p.station.z === t.from.z);
    const to = pins.find(p => p.station.x === t.to.x && p.station.z === t.to.z);
    if (from && to) links.push({ from, to, shared: false });
  }
  return links;
}

// New tunnels extend the middle of the pedestrian underpass at local u = −12.
function passage(s: Station) {
  return { x: s.x - (s.vertical ? 0 : 12), z: s.z - (s.vertical ? 12 : 0) };
}

export function metroRoutes(plan: Metro) {
  // Connecting stations directly would draw tracks diagonally through blocks.
  const routes: { line: string; color: string; points: Point[] }[] = metroLines(plan).map(route => ({
    line: route.line, color: metroColor(route),
    points: route.line === 'M1' ? route.stations : [...route.corners, route.corners[0]],
  }));
  for (const { from, to, shared } of metroTransfers(plan)) {
    const points = [from.station, to.station].map(s => shared ? s : passage(s));
    routes.push({ line: 'transfer', color: '#fff', points });
  }
  return routes;
}

export function entrance(s: Station, world: string, line: string) {
  return { world, x: s.entryX, z: s.entryZ, label: line + ' · ' + s.name };
}

export function sewerPoint(p: any) {
  return Number.isFinite(p?.y) && p.y >= SEWER_Y - 1 && p.y <= SEWER_Y + 2;
}

// Keep the full live feed for the sonar and player actions. In the sewers the
// water is at Y 55 and cellar floors start at Y 59.
export function metroView(status: any, plan: Metro | null) {
  const y = status?.map?.sliceY;
  const sewer = status?.generatedCity === true && y === SEWER_Y;
  if (!sewer && (!plan || y !== plan.y)) return status;
  const paths = !sewer && plan?.transfers?.length ? metroTransfers(plan)
    .filter(link => !link.shared).map(({ from, to }) => [passage(from.station), passage(to.station)]) : [];
  const inside = sewer ? sewerPoint : (p: any) => {
    if (!Number.isFinite(p?.y)) return false;
    if (Math.abs(p.y - y) <= 3) return true;
    // At Y 40–42 only the three blocks across a passage belong to this overlay.
    if (p.y < y - 6 || p.y >= y - 3 || !Number.isFinite(p.x) || !Number.isFinite(p.z)) return false;
    const x = Math.floor(p.x), z = Math.floor(p.z);
    return paths.some(([a, b]) => x >= Math.min(a.x, b.x) - 1 && x <= Math.max(a.x, b.x) + 1
      && z >= Math.min(a.z, b.z) - 1 && z <= Math.max(a.z, b.z) + 1);
  };
  const cut = { ...status, refuge: null, nemesis: inside(status.nemesis) ? status.nemesis : null };
  for (const key of ['survivors', 'infectedPositions', 'vehiclePositions', 'activeSieges', 'noiseZones',
    'sites', 'landmarks', 'bags', 'survivorNpcs', 'supplyDrops', 'extractions'])
    cut[key] = (status[key] ?? []).filter(inside);
  return cut;
}

// Keep the image and its coordinate system together when changing floors in the demo.
export function demoMap(sliceY: number | null, metroY: number) {
  const image = sliceY === SEWER_Y ? 'ground-zero-sewers.png'
    : sliceY === metroY ? 'ground-zero-metro.png' : 'ground-zero-map.png';
  const radius = sliceY === SEWER_Y || sliceY === metroY ? 640 : 320;
  return { image, bounds: { minX: -radius, minZ: -radius, size: radius * 2, sliceY } };
}

export function mapIntent(radius: number, slice?: number) {
  return {
    action: 'map',
    value: { radius, ...(slice == null ? {} : { slice }) },
    title: slice == null ? 'Actualiser la carte de surface' : 'Afficher la coupe Y ' + slice,
    description: `Remplacer l’image 2D par une vue de ${radius * 2} × ${radius * 2} blocs. Le calcul préserve les constructions et peut générer les secteurs encore inexplorés. Préfère un moment calme.`,
  };
}

export function rebuildIssue(status: any, newGame = false, demo = false): string {
  if (!status?.world || !status.capabilities?.includes('terrain-rebuild') || status.generatedCity !== true)
    return 'Cette opération est réservée aux villes créées par le générateur Ground Zero compatible.';
  if (status.stale || !status.running || status.database !== true)
    return 'Attends un relevé valide de Ground Zero.';
  if (status.configProblem || status.problem)
    return 'Corrige les erreurs signalées dans le diagnostic avant la reconstruction.';
  if (status.mapRendering !== false || ['running', 'paused'].includes(status.renovation?.state))
    return 'Termine le rendu ou la rénovation en cours avant de reconstruire.';
  if (newGame) {
    if (demo) return '';
    if (status.survivors?.length) return 'Les survivants doivent revenir au Val avec /apoc leave, puis se déconnecter.';
    if (status.classicProfilesHeld !== 0)
      return 'Un inventaire du Val reste à restituer. Les joueurs concernés doivent se reconnecter, revenir au Val avec /apoc leave, puis se déconnecter.';
    return '';
  }
  if (status.activeBags !== 0)
    return status.enabled ? 'Récupère les sacs de mort ou attends leur expiration en jeu avant la pause.'
      : 'Rouvre Ground Zero pour récupérer les sacs de mort ou attendre leur expiration en jeu.';
  if (status.enabled !== false || status.survivors?.length)
    return 'Mets Ground Zero en pause, puis attends la déconnexion de tous les joueurs des deux mondes.';
  return '';
}
