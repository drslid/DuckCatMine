import { cpSync, mkdirSync, readFileSync, readFile } from 'node:fs';
import { resolve } from 'node:path';
import { parse } from 'yaml';
import { buildDemoBestiary, buildDemoEnvironment } from './src/bestiary-demo.ts';

export function readDemoBestiary() {
  const file = new URL('../../apocalypse/src/main/resources/config.yml', import.meta.url);
  const config = parse(readFileSync(file, 'utf8'));
  return { ...buildDemoBestiary(config.archetypes), environment: buildDemoEnvironment(config) };
}

export function readDemoWeaponLab() {
  const file = new URL('../../apocalypse/src/test/resources/weapon-lab.json', import.meta.url);
  return JSON.parse(readFileSync(file, 'utf8'));
}

export function readDemoMetro() {
  const file = new URL('../../apocalypse/src/test/resources/metro-plan.json', import.meta.url);
  return JSON.parse(readFileSync(file, 'utf8'));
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
