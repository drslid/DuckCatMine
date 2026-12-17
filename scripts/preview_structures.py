#!/usr/bin/env python3
"""Export a local, dependency-free isometric catalogue of Ground Zero NBT models.

Build with Python 3.13 and nbtlib==2.0.4. No client assets are extracted.
"""
import argparse
import json
from pathlib import Path

import nbtlib

ROOT = Path(__file__).resolve().parents[1]
NAMES = {
    'houses/orchard': 'Mansarde du verger', 'houses/heath': 'Chalet de la couturière',
    'houses/lockdown': 'Fortin du guetteur', 'houses/hill': 'Villa des terrasses',
    'hospital/emergency': 'Hôpital central', 'police/watch': 'Commissariat',
    'firestation/ladder': 'Caserne de pompiers', 'shops/market': 'Supermarché',
    'gasstation/forecourt': 'Station-service', 'military/triage': 'Camp de quarantaine',
    'subway/derailed': 'Rame déraillée', 'wrecks/umber': 'Épave rouillée',
    'wrecks/lichen': 'Épave envahie',
}
TABLES = {
    'houses': 'Logement', 'hospital': 'Hôpital', 'police': 'Commissariat',
    'firestation': 'Caserne', 'shops': 'Commerce', 'gasstation': 'Station-service',
    'military': 'Barrage militaire', 'subway': 'Métro', 'wrecks': 'Épave',
    'kitchen': 'Cuisine', 'bedroom': 'Chambre', 'bathroom': 'Salle de bains',
    'garage': 'Garage', 'cellar': 'Cave', 'survivor': 'Cache sous alarme', 'stockpile': 'Provisions',
    'armory': 'Armurerie', 'sublevel': 'Réserve souterraine', 'gas_station': 'Station-service',
    'hardware': 'Quincaillerie', 'supermarket': 'Supermarché',
}


def model(path, root):
    key = path.relative_to(root).with_suffix('').as_posix()
    doc = nbtlib.load(path)
    palette = [[str(state['Name']).removeprefix('minecraft:'), dict(state.get('Properties', {}))]
               for state in doc['palette']]
    floor = int(doc.get('city_floor', 0))
    blocks = []
    for row in doc['blocks']:
        idx = int(row['state'])
        block = palette[idx][0]
        if block in ('air', 'structure_void', 'cave_air', 'void_air'):
            continue
        x, y, z = map(int, row['pos'])
        cell = [x, y - floor, z, idx]
        if block in ('barrel', 'chest', 'trapped_chest', 'dispenser', 'dropper'):
            table = str(row.get('city_loot', path.parent.name))
            label = TABLES.get(table, table)
            if key.startswith('houses/') and y - floor == 11:
                label = {'cellar': 'Récupération', 'hardware': 'Outillage'}.get(table, label)
            cell.append(label)
        blocks.append(cell)
    w, h, d = map(int, doc['size'])
    return dict(name=NAMES.get(key, path.stem.replace('_', ' ').capitalize()),
                file=key + '.nbt', w=w, d=d, h=h - floor - 1, low=-floor,
                blocks=blocks, palette=palette)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, default=ROOT / 'apocalypse/src/main/resources/structures')
    parser.add_argument('--out', type=Path, default=ROOT / '.cache/city-preview.html')
    args = parser.parse_args()
    order = {f'{key}.nbt': i for i, key in enumerate(NAMES)}
    models = [model(path, args.source) for path in sorted(args.source.glob('*/*.nbt'))]
    models.sort(key=lambda m: order.get(m['file'], len(order)))
    if not models:
        parser.error('Aucun fichier NBT dans les dossiers thématiques')
    template = Path(__file__).with_suffix('.html').read_text(encoding='utf-8')
    data = json.dumps(models, ensure_ascii=False, separators=(',', ':')).replace('<', r'\u003c')
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(template.replace('/*MODELS*/', data), encoding='utf-8')
    print(f'{len(models)} structures · {args.out}')


if __name__ == '__main__':
    main()
