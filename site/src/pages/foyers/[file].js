import { readFile } from 'node:fs/promises';

// Keep the downloadable, self-contained previews in the same files as the design notes.
export function getStaticPaths() {
  return ['visite.html', 'parcours.html', 'mobilier.png'].map(file => ({ params: { file } }));
}

export async function GET({ params: { file } }) {
  const png = file === 'mobilier.png';
  const path = png ? '../resource-pack/mobilier.png' : `../docs/interieurs-2060/${file}`;
  return new Response(await readFile(path), {
    headers: { 'Content-Type': png ? 'image/png' : 'text/html; charset=utf-8' },
  });
}
