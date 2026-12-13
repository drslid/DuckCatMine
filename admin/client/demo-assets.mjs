import { cpSync, mkdirSync, readFileSync } from 'node:fs';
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
