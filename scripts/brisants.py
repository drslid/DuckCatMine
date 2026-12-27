"""Export Paper's audited example plans as WorldEdit schematics, outside the live server."""
import argparse
from pathlib import Path
from types import SimpleNamespace
import mcschematic
import nbtlib

TABLES = Path(__file__).resolve().parents[1] / 'structures/brisants/data/duckcatmine/loot_table/brisants'


def convert(source, dest, version):
    model = mcschematic.MCSchematic()
    stocks = 0
    with source.open() as stream:
        for line in stream:
            x, y, z, state, stock = line.rstrip('\n').split('\t')
            if stock:
                if not (TABLES / f'{stock}.json').is_file() or not state.startswith('minecraft:barrel'):
                    raise ValueError(f'Unsupported stock {stock} on {state}')
                state += '{LootTable:"duckcatmine:brisants/' + stock + '"}'
                stocks += 1
            model.setBlock((int(x), int(y), int(z)), state)
    model.save(str(dest), source.stem, SimpleNamespace(value=version))
    nbt = nbtlib.load(dest / (source.stem + '.schem'))
    entities = nbt['BlockEntities']
    if not stocks or len(entities) != stocks or any('LootTable' not in e for e in entities):
        raise RuntimeError(f'Missing barrels in {source}')
    print(source.stem, stocks)


if __name__ == '__main__':
    args = argparse.ArgumentParser(description=__doc__)
    args.add_argument('source', type=Path)
    args.add_argument('destination', type=Path)
    args.add_argument('--minecraft', choices=['26.3', '26.4'], required=True)
    opt = args.parse_args()
    opt.destination.mkdir(parents=True, exist_ok=True)
    plans = sorted(opt.source.glob('*.tsv'))
    if not plans:
        args.error('No TSV from BuildingAudit')
    for path in plans:
        convert(path, opt.destination, {'26.3': 5023, '26.4': 5136}[opt.minecraft])
