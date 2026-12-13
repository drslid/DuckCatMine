#!/usr/bin/env python3
"""Migrate only Ground Zero's saved terrain delegate for Paper 26.4, offline."""

import argparse
import fcntl
import gzip
import io
import os
from pathlib import Path
import stat
import tempfile
import uuid

try:
    import nbtlib
except ImportError:
    raise SystemExit('Installe nbtlib==2.0.4 dans un environnement Python dédié.') from None


GENERATOR = Path('data/minecraft/world_gen_settings.dat')
MARKERS = Path('data/paper/persistent_data_container.dat')
BACKUP_SUFFIX = '.before-ground-zero-26.4'

# The only delegate used by the original GroundZeroGenerator on 26.3.
NORMAL = nbtlib.parse_nbt('''{
    type: "minecraft:noise", settings: "minecraft:overworld",
    biome_source: {type: "minecraft:multi_noise", preset: "minecraft:overworld"}
}''')
# Same delegate as WorldCreator.type(FLAT) on Paper 26.4 build 65.
FLAT = nbtlib.parse_nbt('''{
    type: "minecraft:flat",
    settings: {
        layers: [
            {block: "minecraft:bedrock", height: 1},
            {block: "minecraft:dirt", height: 2},
            {block: "minecraft:grass_block", height: 1}
        ],
        features: 0b, lakes: 0b, biome: "minecraft:plains",
        structure_overrides: ["minecraft:strongholds", "minecraft:villages"]
    }
}''')


def encode(document):
    stream = io.BytesIO()
    document.write(stream)
    return stream.getvalue()


def decode(content):
    # Check gzip's CRC and refuse truncated or lossy NBT input before editing it.
    raw = gzip.decompress(content) if content.startswith(b'\x1f\x8b') else content
    document = nbtlib.File.parse(io.BytesIO(raw))
    if encode(document) != raw:
        raise ValueError('Le fichier NBT ne peut pas être réécrit sans perte.')
    return document


def replace_settings(path, original, updated):
    backup = path.with_name(path.name + BACKUP_SUFFIX)
    info = path.stat()
    temporary = tempfile.NamedTemporaryFile(dir=path.parent, delete=False)
    try:
        with temporary:
            temporary.write(updated)
            temporary.flush()
            os.fchown(temporary.fileno(), info.st_uid, info.st_gid)
            os.fchmod(temporary.fileno(), stat.S_IMODE(info.st_mode))
            os.fsync(temporary.fileno())
        if path.read_bytes() != original:
            raise ValueError('Le fichier a changé pendant la vérification.')
        # A hard link keeps the original inode, ownership and bytes intact even
        # across an interrupted replacement. Never overwrite an earlier backup.
        os.link(path, backup)
        os.replace(temporary.name, path)
        directory = os.open(path.parent, os.O_DIRECTORY)
        try:
            os.fsync(directory)
        finally:
            os.close(directory)
    finally:
        Path(temporary.name).unlink(missing_ok=True)
    print(f'Copie de l’original conservée dans {backup}')


def migrate(dimension, apply):
    dimension = Path(os.path.abspath(dimension))
    if (dimension.parent.parent.name != 'dimensions'
            or dimension.name in {'overworld', 'the_nether', 'the_end'}):
        raise ValueError('Indique le dossier de la dimension dédiée à Ground Zero.')
    lock = dimension.parent.parent.parent / 'session.lock'
    path = dimension / GENERATOR
    markers = dimension / MARKERS
    for file in (lock, markers, path):
        if file.resolve(strict=True) != file or not file.is_file():
            raise ValueError(f'Fichier invalide ou lien symbolique interdit pour {file}')
    # Minecraft's DirectoryLock uses FileChannel.tryLock (POSIX record lock,
    # not flock). Hold its lock through the atomic replacement.
    with lock.open('r+b') as handle:
        try:
            fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except (BlockingIOError, PermissionError):
            raise ValueError('Monde verrouillé. Arrête Minecraft avant la migration.') from None
        tags = decode(markers.read_bytes())['data']
        if tags.get('duckcatmine:scenario') != 'ground_zero':
            raise ValueError('Marqueur Ground Zero absent.')
        uuid.UUID(str(tags['duckcatapocalypse:world_id']))
        original = path.read_bytes()
        document = decode(original)
        data = document['data']
        overworld = data['dimensions']['minecraft:overworld']
        if (overworld['type'] != 'minecraft:overworld' or data['generate_structures'] != 0
                or not isinstance(data['seed'], nbtlib.Long)):
            raise ValueError('Paramètres de dimension incompatibles avec Ground Zero.')
        if overworld['generator']['type'] == 'minecraft:flat':
            print('Ground Zero utilise déjà minecraft:flat. Aucun changement.')
            return
        if overworld['generator'] != NORMAL:
            raise ValueError('Générateur personnalisé ou inconnu. Migration refusée.')
        print(f'{path} — minecraft:noise → minecraft:flat. Graine et tronçons conservés.')
        if not apply:
            print('Aperçu uniquement. Ajoute --apply pour appliquer la migration.')
            return
        overworld['generator'] = FLAT
        updated = encode(document)
        if original.startswith(b'\x1f\x8b'):
            updated = gzip.compress(updated, mtime=0)
        replace_settings(path, original, updated)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description='Préparer Ground Zero pour Paper 26.4, serveur arrêté.')
    parser.add_argument('dimension', type=Path, help='Par exemple data/world/dimensions/minecraft/ground_zero')
    parser.add_argument('--apply', action='store_true', help='Sauvegarder et remplacer le fichier du générateur')
    args = parser.parse_args()
    try:
        migrate(args.dimension, args.apply)
    except (OSError, EOFError, KeyError, TypeError, ValueError, AttributeError) as error:
        parser.exit(1, f'Migration interrompue ({error}).\n')
