// Keep the registry id intact for the API, regardless of the catalogue's French typography.
export function creatureList(catalog: { items: string[]; meta?: Record<string, { name?: string }> }) {
  return catalog.items.flatMap((icon) => {
    const id = /^minecraft:([a-z0-9_]+)_spawn_egg$/.exec(icon)?.[1];
    if (!id) return [];
    const label = catalog.meta?.[icon]?.name
      ?.replace(/^(?:œ|oe)uf d['’]apparition (?:de |d['’])?/iu, '')
      .trim() || id.replaceAll('_', ' ');
    return [{ id, icon, name: label[0].toLocaleUpperCase('fr') + label.slice(1) }];
  }).sort((a, b) => a.name.localeCompare(b.name, 'fr'));
}
