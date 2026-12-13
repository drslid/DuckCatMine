export type Station = { x: number; z: number; entryX: number; entryZ: number; name: string };
export type Metro = { line: string; y: number; stations: Station[] };

// These positions are plans supplied by the generator. A station in an old
// chunk may not be built yet. Never treat one as a verified underground spawn.
export function metroPlan(status: any): Metro | null {
  const plan = status?.metro;
  if (!status?.world || status.generatedCity !== true || !status.capabilities?.includes('metro') ||
      plan?.line !== 'M1' || !Number.isInteger(plan.y) || Math.abs(plan.y) > 2048 ||
      !Array.isArray(plan.stations) || plan.stations.length < 2 || plan.stations.length > 32 ||
      !plan.stations.every((s: Station) => typeof s?.name === 'string' && s.name.length > 0 && s.name.length <= 32 &&
        [s.x, s.z, s.entryX, s.entryZ].every(n => Number.isInteger(n) && Math.abs(n) <= 30000000))) return null;
  return plan;
}

export function entrance(s: Station, world: string, line: string) {
  return { world, x: s.entryX, z: s.entryZ, label: line + ' · ' + s.name };
}

// Keep the full live feed for the sonar and player actions. In the metro cut
// the surface would hide the tunnels and their occupants on a phone.
export function metroView(status: any, plan: Metro | null) {
  if (!plan || status?.map?.sliceY !== plan.y) return status;
  const inside = (p: any) => Number.isFinite(p?.y) && Math.abs(p.y - plan.y) <= 3;
  const cut = { ...status, refuge: null, nemesis: inside(status.nemesis) ? status.nemesis : null };
  for (const key of ['survivors', 'infectedPositions', 'vehiclePositions', 'activeSieges', 'noiseZones',
    'sites', 'landmarks', 'bags', 'survivorNpcs', 'supplyDrops', 'extractions'])
    cut[key] = (status[key] ?? []).filter(inside);
  return cut;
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
