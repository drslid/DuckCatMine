#!/usr/bin/env python3
"""Export an offline isometric catalogue of Ground Zero NBT and Java buildings.

Build with Python 3.13 and nbtlib==2.0.4. No client assets are extracted.
Refresh the Java samples with scripts/atlas/capture.sh after changing buildings or rooms.
"""
import argparse
import gzip
import json
from pathlib import Path

import nbtlib

ROOT = Path(__file__).resolve().parents[1]
STRUCTURES = ROOT / 'apocalypse/src/main/resources/structures'
APARTMENTS = {
    'mansard': 'Les Mansardes', 'garden': 'Les Jardins', 'loft': 'Les Forges', 'modern': 'Les Verrières',
    'rialto': 'Le Rialto', 'arcades': 'Les Arcades', 'gables': 'Les Pignons',
    'beacon': 'Le Phare', 'relay': 'Le Relais',
}
NAMES = {
    'houses/orchard': 'Mansarde du verger', 'houses/heath': 'Chalet de la couturière',
    'houses/lockdown': 'Fortin du guetteur', 'houses/hill': 'Villa des terrasses',
    'houses/baker': 'Fournil des Cendres', 'houses/clockmaker': 'Maison de l’horloger',
    'houses/mariner': 'Maison du navigateur', 'houses/painter': 'Villa de la peintre',
    'houses/potter': 'Maison de la potière',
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
    sample = dict(name=NAMES.get(key, path.stem.replace('_', ' ').capitalize()),
                  file=key + '.nbt', w=w, d=d, h=h - floor - 1, low=-floor,
                  blocks=blocks, palette=palette)
    if key.startswith('houses/') and key in NAMES and root.resolve() == STRUCTURES.resolve():
        sample['levels'] = {'RDC': 0, 'Étage 1': 5, 'Grenier': 10}
    return sample


def java_model(plot, name, w, d, low=0):
    palette = []
    for state in plot['palette']:
        block, _, props = state.removeprefix('minecraft:').partition('[')
        palette.append([block, dict(pair.split('=') for pair in props.rstrip(']').split(',') if pair)])
    blocks = plot['blocks']
    return dict(name=name, seed=plot['seed'], w=w, d=d, h=max(row[1] for row in blocks),
                low=low, blocks=blocks, palette=palette)


def interiors():
    with gzip.open(ROOT / 'scripts/atlas/interiors.json.gz', 'rt', encoding='utf-8') as src:
        houses, flats = json.load(src)
    if len(houses) != 20 or len(flats) != 20:
        raise ValueError('Sélection des logements incomplète. Relancer scripts/atlas/capture.sh.')
    return dict(houses=[java_model(r['plot'], r['name'], 15, 14) for r in houses],
                flats=[java_model(r['plot'], r['name'], 6, 15) for r in flats])


def apartments():
    with gzip.open(ROOT / 'scripts/atlas/apartments.json.gz', 'rt', encoding='utf-8') as src:
        plots = json.load(src)
    if plots.keys() != APARTMENTS.keys():
        raise ValueError('Sélection des immeubles incomplète. Relancer scripts/atlas/capture.sh.')
    for key, name in APARTMENTS.items():
        plot = plots[key]
        for level in range(5):
            if sum(len(row) == 5 and row[1] == level * 4 + 1 for row in plot['blocks']) != 6:
                raise ValueError(f'Réserves manquantes au niveau {level} de {name}')
        yield dict(java_model(plot, name, 15, 16, -4), file=f'apartments/{key}',
                   levels={'RDC': 0, 'Étage 1': 4, 'Étage 2': 8, 'Étage 3': 12, 'Étage 4': 16, 'Toit': 20})


def inline(data):
    return json.dumps(data, ensure_ascii=False, separators=(',', ':')).replace('<', r'\u003c')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source', type=Path, default=STRUCTURES)
    parser.add_argument('--out', type=Path, default=ROOT / '.cache/city-preview.html')
    args = parser.parse_args()
    order = {f'{key}.nbt': i for i, key in enumerate(NAMES)}
    models = [model(path, args.source) for path in sorted(args.source.glob('*/*.nbt'))]
    models.sort(key=lambda m: order.get(m['file'], len(order)))
    if not models:
        parser.error('Aucun fichier NBT dans les dossiers thématiques')
    rooms = {}
    if args.source.resolve() == STRUCTURES.resolve():
        # A custom directory is a preview of its own NBT files only.
        index = sum(m['file'].startswith('houses/') for m in models)
        models[index:index] = apartments()
        rooms = interiors()
    template = Path(__file__).with_suffix('.html').read_text(encoding='utf-8')
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(template.replace('/*ROOMS*/', inline(rooms)).replace('/*MODELS*/', inline(models)),
                        encoding='utf-8')
    print(f'{len(models)} structures · {sum(map(len, rooms.values()))} intérieurs · {args.out}')


if __name__ == '__main__':
    main()
