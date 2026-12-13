import { cpSync, mkdirSync, readFileSync, readFile } from 'node:fs';
import { resolve } from 'node:path';
import { parse } from 'yaml';
import { buildDemoBestiary } from './src/bestiary-demo.ts';

export function readDemoBestiary() {
  const file = new URL('../../apocalypse/src/main/resources/config.yml', import.meta.url);
  return buildDemoBestiary(parse(readFileSync(file, 'utf8')).archetypes);
}

export function copyDemoAssets(directory) {
  for(const folder of ['horror','weapons']){
    mkdirSync(resolve(directory,folder),{recursive:true});
    cpSync(resolve('../public',folder),resolve(directory,folder),{recursive:true});
  }
}

// Vite's dev server never runs writeBundle. Keep the same artwork as the built demo.
export function demoArtwork(req, res, next) {
  const match = /^\/(weapons|horror)\/([a-z0-9_]+)\.svg$/.exec(req.url);
  if (!match || req.method !== 'GET') return next();
  readFile(resolve('../public', match[1], match[2] + '.svg'), (error, svg) => {
    if (error) return next();
    res.setHeader('Content-Type', 'image/svg+xml');
    res.end(svg);
  });
}
