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
  blast_furnace: `<g shape-rendering="crispEdges">
    <path fill="#405565" d="M3 5h28v27H3z"/>
    <path fill="#90aaaf" d="M3 5h28v3H3zM6 11h22v6H6zM6 29h22v2H6z"/>
    <path fill="#16263c" d="M9 10h3v7H9zM15 10h3v7h-3zM21 10h3v7h-3zM6 20h22v7H6z"/>
    <path fill="#f8853d" d="M8 22h18v4H8z"/>
    <path fill="#fff492" d="M12 23h10v3H12z"/>
  </g>`,
  oak_trapdoor: `<g shape-rendering="crispEdges">
    <path fill="#6a412f" d="M3 4h28v28H3z"/>
    <path fill="#cb8851" d="M5 6h24v5H5zM5 13h24v5H5zM5 20h24v5H5zM5 27h24v3H5z"/>
    <path fill="#f4c678" d="M7 6h3v24H7zM24 6h3v24h-3z"/>
    <path fill="#61667b" d="M7 7h3v3H7zM24 7h3v3h-3zM7 26h3v3H7zM24 26h3v3h-3z"/>
  </g>`,
  copper_bulb: `<g shape-rendering="crispEdges">
    <path fill="#ad6246" d="M3 4h28v28H3z"/>
    <path fill="#5bb4a7" d="M3 4h28v4H3zM3 28h28v4H3zM5 12h24v12H5z"/>
    <path fill="#eed279" d="M11 8h12v4h4v12h-4v4H11v-4H7V12h4z"/>
    <path fill="#fffad5" d="M14 12h6v3h3v6h-3v3h-6v-3h-3v-6h3z"/>
  </g>`,
  trial_key: `<g shape-rendering="crispEdges">
    <path fill="#bc8d53" fill-rule="evenodd" d="M12 3h10v3h4v10h-4v3h-2v5h5v3h-5v2h5v4H14V19h-2v-3H8V6h4zM13 8v6h8V8z"/>
    <path fill="#ffdb7c" d="M12 3h10v3H12zM8 6h3v10H8zM14 19h3v14h-3z"/>
    <path fill="#97f4f3" d="M15 9h4v4h-4z"/>
  </g>`,
  rabbit_hide: `<g shape-rendering="crispEdges">
    <path fill="#343a33" d="M7 4h20v3h4v11h-3v8h-4v7h-5v-6h-5v4H8v-7H4v-9H2V7h5z"/>
    <path fill="#7e8d6a" d="M7 6h19v3h3v7h-3v8h-4v6h-2v-6h-8v4h-2v-7H6v-8H4V9h3z"/>
    <path fill="#b9bb85" d="M9 7h15v3H9zM7 11h4v5H7zM14 18h6v3h-6zM22 13h5v3h-5z"/>
    <path fill="#485945" d="M11 12h10v3H11zM8 17h4v3H8zM21 19h4v3h-4z"/>
    <path fill="#953f3e" d="M24 7h3v5h-3zM11 20h4v4h-4zM15 22h3v2h-3z"/>
  </g>`,
  nautilus_shell: `<g shape-rendering="crispEdges">
    <path fill="#7891a9" d="M10 3h14v4h4v4h4v14h-4v4h-4v4H10v-4H6v-4H2V11h4V7h4z"/>
    <path fill="#233849" d="M12 6h10v3h4v4h3v10h-3v4h-4v3H12v-3H8v-4H5V13h3V9h4z"/>
    <path fill="#a2eee8" d="M12 8h6v7h-3v-4h-3zM27 13v6h-7v-3h4v-3zM22 28h-6v-7h3v4h3zM7 23v-6h7v3h-4v3z"/>
    <path fill="#eaa95b" d="M14 15h6v6h-6z"/>
  </g>`,
  elytra: `<g shape-rendering="crispEdges">
    <path fill="#344959" d="M6 3h6v3h10V3h6v3h3v19H20v-6h-6v6H3V6h3z"/>
    <path fill="#90aaaf" d="M6 6h5v15H6zM23 6h5v15h-5zM14 8h6v8h-6z"/>
    <path fill="#e8b060" d="M3 11h11v4H3zM20 11h11v4H20z"/>
    <path fill="#42c1d9" d="M5 25h7v5h-2v4H7v-4H5zM22 25h7v5h-2v4h-3v-4h-2z"/>
    <path fill="#d6fff5" d="M7 25h3v5H7zM24 25h3v5h-3z"/>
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
