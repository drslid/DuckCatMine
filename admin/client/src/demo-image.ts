// Standalone demo artwork. The live catalogue uses locally extracted client icons.
const equipment: Record<string, string> = {
  leather_boots: `<g shape-rendering="crispEdges">
    <path fill="#102b30" d="M5 5h11v24H1V19h4zM18 5h11v14h4v10H18z"/>
    <path fill="#286059" d="M7 7h7v18H3v-4h4zM20 7h7v14h4v4H20z"/>
    <path fill="#62ada0" d="M7 7h7v4H7zM20 7h7v4h-7zM3 21h6v2H3zM25 21h6v2h-6z"/>
    <path fill="#d2af72" d="M7 14h5v2H7zM22 14h5v2h-5zM3 25h11v2H3zM20 25h11v2H20z"/>
    <path fill="#a3e6cf" d="M7 7h3v2H7zM20 7h3v2h-3z"/>
  </g>`,
  lead: `<g shape-rendering="crispEdges">
    <path fill="#4a3340" d="M3 9h4V5h14v4h5v11h6v9H14v-3H7v-4H3z"/>
    <path fill="#e69d2b" d="M5 11h4V7h10v4h5v12H9v-3H5z"/>
    <path fill="#ffe475" d="M8 11h10v3H8zM15 22h15v5H15z"/>
    <path fill="#465060" d="M10 15h8v6h-8zM18 22h2v3h-2zM23 22h2v4h-2zM28 20h3v7h-3z"/>
  </g>`,
  orange_bundle: `<g shape-rendering="crispEdges">
    <path fill="#4a2a27" d="M2 9h30v12H2zM6 17h22v11H6z"/>
    <path fill="#ce6728" d="M3 11h28v6H3zM8 15h8v11H8zM19 15h7v11h-7z"/>
    <path fill="#ffb24d" d="M8 16h8v4H8zM19 16h7v4h-7z"/>
    <path fill="#bdd3d9" d="M12 5h4v11h-4zM7 3h12v5H7zM20 6h3v10h-3zM10 21h3v3h-3zM21 21h3v3h-3z"/>
  </g>`,
  wooden_shovel: `<g shape-rendering="crispEdges">
    <path fill="#502f32" d="M3 28h3v-4h4v-4h4v-4h-2v-5h4V7h4V3h8v3h3v8h-4v4h-4v4h-5v-2h-2v4h-4v4H8v4H3z"/>
    <path fill="#b16940" d="M5 28h3v-3h4v-4h4v-4h-2v-4h4V9h4V5h5v3h2v5h-4v3h-4v3h-5v4h-4v4H8v3H5z"/>
    <path fill="#f3bf70" d="M15 13h3V9h4V6h4v3h-3v3h-4v4h-4zM8 25h4v2H8z"/>
  </g>`,
  stone_sword: `<g shape-rendering="crispEdges">
    <path fill="#405368" d="M3 28h4v-4h4v-5H8v-4h7v-4h4V7h4V3h8v8h-4v4h-4v4h-4v3h3v5h-5v-3h-4v4H9v4H3z"/>
    <path fill="#9fb4ca" d="M14 18h3v-5h4V9h4V5h4v5h-4v4h-4v4h-4v3h-3z"/>
    <path fill="#e1fff5" d="M14 17h3v-4h4V9h4V5h4v2h-3v4h-4v4h-3v3h-5z"/>
    <path fill="#dc8453" d="M8 16h6v4h4v3h3v3h-4v-3h-4v-3H8zM5 28h4v3H5z"/>
  </g>`,
  stone_spear: `<g shape-rendering="crispEdges">
    <path stroke="#794936" stroke-width="4" d="m4 31 21-21"/>
    <path stroke="#f6af66" stroke-width="2" d="m3 30 21-21"/>
    <path fill="#465676" d="M15 11h4V8h4V5h5V3h4v6h-3v6h-4v3h-7v-4h-3z"/>
    <path fill="#b0d7d2" d="M18 11h3V9h4V7h4V5h2v3h-3v3h-3v3h-4v-2h-3z"/>
    <path fill="#f67d68" d="M13 16h4v3h3v2h-4v-2h-3z"/>
  </g>`,
  mace: `<g shape-rendering="crispEdges">
    <path stroke="#704338" stroke-width="6" d="m5 30 17-17"/>
    <path stroke="#dea96b" stroke-width="3" d="m5 29 16-16"/>
    <path fill="#32415f" d="M8 8h4V4h11v4h4v4h4v10h-4v4H17v-4h-4v-4H8z"/>
    <path fill="#8195ac" d="M10 9h4V6h7v4h4v4h4v6h-4v4h-6v-4h-4v-4h-5z"/>
    <path fill="#c6e2eb" d="M10 9h4V6h7v3h-5v4h-6zM22 18h4v4h-4z"/>
    <path fill="#f09761" d="M14 14h5v-4h4v4h-4v4h-5z"/>
  </g>`,
  iron_axe: `<g shape-rendering="crispEdges">
    <path stroke="#823837" stroke-width="5" d="M5 31 26 6"/>
    <path stroke="#ff9564" stroke-width="2" d="M4 30 25 5"/>
    <path fill="#36425c" d="M10 7h3V3h9v4h5v4h4v11h-7v-3h-5v-5h-4v-3h-5z"/>
    <path fill="#8ca7b8" d="M13 7h2V5h5v4h5v4h4v7h-5v-3h-4v-4h-3V9h-4z"/>
    <path fill="#daf7ef" d="M20 13h3v3h4v-3h2v7h-5v-3h-4z"/>
  </g>`,
  bow: `<g shape-rendering="crispEdges">
    <path stroke="#bce4e5" stroke-width="2" d="M5 6 29 30"/>
    <path fill="#75443a" d="M3 4h15v3h6v4h5v5h2v15h-5V18h-3v-4h-5v-3h-4V9H3z"/>
    <path fill="#e7a658" d="M5 4h13v3h6v4h5v5h2v12h-2V17h-3v-4h-5v-3h-5V7H5z"/>
    <path fill="#70d8c8" d="M18 8h5v3h3v4h-4v-3h-4z"/>
  </g>`,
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

// Original pixel icons for the static demo and missing local textures.
const eggColors: Record<string, [string, string]> = {
  bee: ['#ffcc42', '#42273a'], cat: ['#ffae79', '#ffe8ce'],
  cow: ['#805747', '#f3e5d7'], fox: ['#de682b', '#fcf2d8'],
  horse: ['#a67a55', '#482e36'], villager: ['#b77859', '#76c287'],
  wolf: ['#e7e6db', '#687281'], zombie: ['#729d68', '#283d5d'],
};

function eggArt(kind: string) {
  let hash = 0;
  for (const c of kind) hash = (hash * 31 + c.charCodeAt(0)) >>> 0;
  const [base, spots] = eggColors[kind] ?? [`hsl(${hash % 360} 55% 65%)`, `hsl(${(hash >>> 8) % 360} 40% 29%)`];
  return `<g shape-rendering="crispEdges">
    <path d="M12 2h10v3h4v6h3v7h2v10h-4v4H7v-4H3V18h2v-7h3V5h4z" fill="${base}"/>
    <path d="M12 5h9v5h-9zM5 17h7v7H5zM21 13h7v7h-7zM16 24h7v6h-7z" fill="${spots}"/>
    <path d="M26 13h3v5h2v10h-4v4H7v-4h16v-4h3z" fill="#121530" opacity=".27"/>
    <path d="M11 7h3v4h-3v4H8v-4h3zM6 17h3v4H6z" fill="#fff" opacity=".52"/>
  </g>`;
}

export function image(id: string) {
  const name = id.replace('minecraft:', '');
  const egg = name.endsWith('_spawn_egg');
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
    ? eggArt(name.slice(0, -'_spawn_egg'.length))
    : name.includes('diamond') || green
      ? `<path d="M8 3h18l7 10-16 20L1 13z" fill="${color}"/><path d="M8 3 1 13h32M8 3l9 30 9-30" fill="none" stroke="#e6f7ec" stroke-width="2"/>`
      : `<path d="m2 10 15-8 15 8v17l-15 8-15-8z" fill="${color}"/><path d="m2 10 15 8 15-8M17 18v17" fill="none" stroke="#493e34" stroke-width="2"/>`);
  return `data:image/svg+xml,${encodeURIComponent(`<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 34 36">${art}</svg>`)}`;
}
