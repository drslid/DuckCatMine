"""Convert the audited Paper drawings to WorldEdit schematics for a separate creative world."""
import argparse
import json
from pathlib import Path
from types import SimpleNamespace

import mcschematic
import nbtlib

TABLES = Path(__file__).resolve().parent / 'data/duckcatmine/loot_table/foyers'
VERSIONS = {'26.3': 5023, '26.4': 5136}


def verify(file, version, blocks, stocks):
    """Check that the exact audited routes, paired beds and loot bindings survived encoding."""
    doc = nbtlib.load(file)
    if int(doc['DataVersion']) != version or len(doc['BlockEntities']) != len(stocks):
        raise ValueError(f'Invalid schematic metadata in {file}')
    offset = tuple(doc['Metadata']['WEOffset' + axis] for axis in 'XYZ')
    saved = {tuple(int(v) + d for v, d in zip(e['Pos'], offset)): str(e['LootTable'])
             for e in doc['BlockEntities']}
    if saved != stocks:
        raise ValueError(f'Stocks changed in {file}')
    model = mcschematic.MCSchematic(str(file))
    if len(model.getStructure().getBlockStates()) != len(blocks):
        raise ValueError(f'Unexpected blocks in {file}')
    for pos, state in blocks.items():
        if model.getBlockStateAt(pos) != state:
            raise ValueError(f'Changed block at {pos} in {file}')


def convert(name, plot, out, version, tables):
    model = mcschematic.MCSchematic()
    blocks, stocks = {}, {}
    for x, y, z, state, key in plot['blocks']:
        pos = x, y, z
        container = state.partition('[')[0] in ('minecraft:barrel', 'minecraft:chest')
        if container != bool(key) or pos in blocks:
            raise ValueError(f'Invalid block or missing stock in {name} at {pos}')
        blocks[pos] = state
        if key:
            if key not in tables:
                raise ValueError(f'Unknown loot table {key}')
            stocks[pos] = 'duckcatmine:foyers/' + key
            state += '{LootTable:"' + stocks[pos] + '"}'
        model.setBlock(pos, state)
    beds = sum('part=foot' in state for state in blocks.values())
    if not beds or 'duckcatmine:foyers/' + name not in stocks.values():
        raise ValueError(f'No furnished bedroom in {name}')
    model.save(str(out), name, SimpleNamespace(value=version))
    verify(out / (name + '.schem'), version, blocks, stocks)
    print(f"{name} · graine {plot['seed']} · {beds} lit(s) · {len(stocks)} réserve(s)")


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path)
    parser.add_argument('destination', type=Path)
    parser.add_argument('--minecraft', choices=VERSIONS, required=True)
    opt = parser.parse_args()
    plans = json.loads(opt.source.read_text())
    keys = {p.relative_to(TABLES).with_suffix('').as_posix() for p in TABLES.rglob('*.json')}
    if not plans or plans.keys() != {key for key in keys if '/' not in key}:
        parser.error('A complete export and one bedroom table per building are required')
    opt.destination.mkdir(parents=True, exist_ok=True)
    for name, plot in plans.items():
        convert(name, plot, opt.destination, VERSIONS[opt.minecraft], keys)
