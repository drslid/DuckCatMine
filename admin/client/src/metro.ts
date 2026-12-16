type Point = { x: number; z: number };
export type Station = Point & { entryX: number; entryZ: number; name: string; vertical?: boolean };
type Loop = { line: 'M2'; stations: Station[]; corners: Point[] };
export type Metro = { line: 'M1'; y: number; stations: Station[]; loop?: Loop };
export const SEWER_Y = 56;

const coordinate = (n: number) => Number.isInteger(n) && Math.abs(n) <= 30000000;
const validStations = (stops: Station[]) => Array.isArray(stops) && stops.length >= 2 && stops.length <= 32 &&
  stops.every(s => typeof s?.name === 'string' && s.name.length > 0 && s.name.length <= 32 &&
    [s.x, s.z, s.entryX, s.entryZ].every(coordinate));

function validLoop(loop: Loop) {
  const corners = loop?.corners;
  return loop?.line === 'M2' && validStations(loop.stations) && Array.isArray(corners) &&
    corners.length >= 4 && corners.length <= 32 && corners.every((p, i) => {
      const next = corners[(i + 1) % corners.length];
      return coordinate(p?.x) && coordinate(p?.z) && (p.x === next?.x || p.z === next?.z);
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
  return validLoop(plan.loop) ? { ...main, loop: plan.loop } : main;
}

// Keep the two platform centres separate at high zoom. At street level
// and on a small map the interchange should be one clickable entrance.
export function metroPins(plan: Metro, separatePlatforms = false) {
  const pins = plan.stations.map((station, order) => ({ station, order, line: 'M1' }));
  for (const [order, station] of plan.loop?.stations.entries() ?? []) {
    const shared = pins.find(p => p.station.entryX === station.entryX && p.station.entryZ === station.entryZ);
    if (shared && !separatePlatforms) shared.line = 'M1 / M2';
    else pins.push({ station, order, line: 'M2' });
  }
  return pins;
}

export function metroRoutes(plan: Metro) {
  const routes: { line: string; points: Point[] }[] = [{ line: 'M1', points: plan.stations }];
  if (plan.loop) {
    // Connecting stations directly would draw tracks diagonally through blocks.
    const corners = plan.loop.corners;
    routes.push({ line: 'M2', points: [...corners, corners[0]] });
    for (const b of plan.loop.stations) {
      const a = plan.stations.find(s => s.entryX === b.entryX && s.entryZ === b.entryZ);
      if (a) routes.push({ line: 'transfer', points: [a, b] });
    }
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
  const inside = sewer ? sewerPoint : (p: any) => Number.isFinite(p?.y) && Math.abs(p.y - y) <= 3;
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
