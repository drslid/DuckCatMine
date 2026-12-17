// The Minecraft client tints the potion model. The panel only receives its untinted icon.
function bottle(glass: string, liquid: string, label: string, cap: string) {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 16 16" shape-rendering="crispEdges">
    <path fill="#231c25" d="M5 0h6v3h-1v2h2v1h1v9h-1v1H4v-1H3V6h1V5h2V3H5z"/>
    <path fill="${glass}" d="M7 2h2v4h2v1h1v7h-1v1H5v-1H4V7h1V6h2z"/>
    <path fill="${liquid}" d="M5 7h6v7H5z"/>
    <path fill="${cap}" d="M6 1h4v2H6zM5 13h6v1H5z"/>
    <path fill="#ffefc7" d="M5 9h6v3H5z"/>
    <path fill="${label}" d="M6 10h4v1H6z"/>
    <path fill="#fff" opacity=".8" d="M7 3h1v2H7zM5 7h1v2H5zM5 12h1v1H5z"/>
  </svg>`;
  return 'data:image/svg+xml,' + encodeURIComponent(svg);
}

export const barDrinks = new Map([
  ['beer', bottle('#925b2b', '#f5b532', '#b23129', '#e46235')],
  ['vodka', bottle('#94c5d6', '#d5f6ff', '#154693', '#3479be')],
  ['whisky', bottle('#c9843d', '#aa4a12', '#271512', '#683221')],
]);
