// Standalone demo artwork. The live catalogue uses locally extracted client icons.
const equipment: Record<string, string> = {
  bell: `<g shape-rendering="crispEdges">
    <path fill="#71381e" d="M13 3h8v5h5v5h2v10h3v6H21v4h-8v-4H3v-6h3V13h2V8h5z"/>
    <path fill="#e99d30" d="M15 5h4v5h5v4h2v10h3v3H5v-3h3V14h2v-4h5zM15 29h4v2h-4z"/>
    <path fill="#ffe885" d="M10 14h2v-2h6v3h-5v7h-3zM5 24h21v2H5z"/>
  </g>`,
  soul_lantern: `<g shape-rendering="crispEdges">
    <path fill="#425366" d="M12 2h10v7h4v4h3v20H5V13h3V9h4z"/>
    <path fill="#93b3bd" d="M15 5h4v4h-4zM10 10h13v2H10zM7 29h20v2H7z"/>
    <path fill="#15bccd" d="M8 15h18v12H8z"/>
    <path fill="#a2fff5" d="M13 26v-6h2v-4h4v4h2v6z"/>
  </g>`,
  cobweb: `<g fill="none" stroke="#ded0fc" stroke-width="2" shape-rendering="crispEdges">
    <path d="M2 3l30 30M2 33 32 3M17 1v34M1 18h32"/>
    <path d="m6 7 11 2 11-2-2 11 2 11-11-2-11 2 2-11zM12 13h10v10H12z"/>
  </g>`,
};

export function image(id: string) {
  const name = id.replace('minecraft:', '');
  const egg = name.endsWith('_egg');
  const green = name.includes('emerald');
  const stone = name.includes('stone') || name.includes('iron');
  const color = green
    ? '#6bc58d'
    : stone
      ? '#a9b9be'
      : name.includes('diamond')
        ? '#7fd6db'
        : name.includes('apple')
          ? '#dbaa64'
          : '#bd9b65';
  const art = equipment[name] ?? (egg
    ? `<path d="M10 3h12l7 12v11l-6 6H9l-6-6V15z" fill="${color}"/><path d="M10 9h6v6h-6zM20 19h6v6h-6z" fill="#758a62"/>`
    : name.includes('diamond') || green
      ? `<path d="M8 3h18l7 10-16 20L1 13z" fill="${color}"/><path d="M8 3 1 13h32M8 3l9 30 9-30" fill="none" stroke="#e6f7ec" stroke-width="2"/>`
      : `<path d="m2 10 15-8 15 8v17l-15 8-15-8z" fill="${color}"/><path d="m2 10 15 8 15-8M17 18v17" fill="none" stroke="#493e34" stroke-width="2"/>`);
  return `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 34 36">${art}</svg>`)}`;
}
