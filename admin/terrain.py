"""Paper terrain only. Never restore player files, plugins, SQLite or world metadata."""

from contextlib import closing, nullcontext
from datetime import datetime, timezone
import gzip
import hashlib
import io
import json
from pathlib import Path
import re
import shutil
import sqlite3
import stat
import tarfile

from backup_manager import GZ_DATABASE, GZ_SNAPSHOT, dimension_marker

ROOT = Path('world/dimensions/minecraft')
VAL = ('overworld', 'the_nether', 'the_end')
STORES = ('region', 'entities', 'poi')
REGION = re.compile(r'(?:r\.-?[0-9]+\.-?[0-9]+\.mca|c\.-?[0-9]+\.-?[0-9]+\.mcc)')
MANIFEST = 'terrain.json'


def _regular(path):
    if path.resolve(strict=True) != path.absolute() or not path.is_file():
        raise ValueError(f'Fichier de terrain non autorisé ({path.name}).')
    return path


def _nbt(path):
    # Only read fixed-size Paper tags. NBT compound order can change on restart.
    with _regular(path).open('rb') as raw:
        stream = gzip.GzipFile(fileobj=raw) if raw.peek(2).startswith(b'\x1f\x8b') else raw
        content = stream.read(4 * 1024 * 1024 + 1)
        if len(content) > 4 * 1024 * 1024:
            raise ValueError('Métadonnées de monde trop volumineuses.')
        return content


def _fingerprint(dimension):
    metadata = _nbt(dimension / 'data/paper/metadata.dat')
    settings = _nbt(dimension / 'data/minecraft/world_gen_settings.dat')
    uuids = re.findall(rb'\x0b\x00\x04uuid\x00\x00\x00\x04(.{16})', metadata, re.S)
    seeds = re.findall(rb'\x04\x00\x04seed(.{8})', settings, re.S)
    generators = sorted(re.findall(rb'\x08\x00\x04type\x00.(minecraft:(?:noise|flat|debug))', settings, re.S))
    if len(uuids) != 1 or len(seeds) != 1 or not generators:
        raise ValueError(f'Identité Paper inconnue pour {dimension.name}.')
    return hashlib.sha256(uuids[0] + seeds[0] + b','.join(generators)).hexdigest()


def _zero_world(world):
    return isinstance(world, str) and world not in VAL and re.fullmatch(r'[a-z0-9_-]+', world)


def _worlds(scope, world):
    if scope == 'val' and world == 'overworld':
        return VAL
    if scope == 'zero' and _zero_world(world):
        return (world,)
    raise ValueError('Dimension incompatible avec le mode demandé.')


def _ground_zero(data, since, rebuild_epoch, new_game):
    # Only the fresh VACUUM INTO copy is safe online. Offline, compare the
    # final DB after clean shutdown, never open a live WAL in immutable mode.
    path = _regular(data / (GZ_SNAPSHOT if since is not None else GZ_DATABASE))
    if since is not None and path.stat().st_mtime < since:
        raise ValueError('Instantané Ground Zero trop ancien. Vérifie le plugin.')
    for suffix in ('-wal', '-journal'):
        sibling = Path(str(path) + suffix)
        if sibling.exists() and sibling.stat().st_size:
            raise ValueError('La base Ground Zero contient des opérations non consolidées.')
    status = (data / GZ_DATABASE).with_name('status.json')
    if status.exists() and json.loads(_regular(status).read_bytes()).get('renovation', {}).get('state') in ('running', 'paused'):
        raise ValueError('Attends la fin de la rénovation de Ground Zero.')
    with closing(sqlite3.connect(path.resolve().as_uri() + '?mode=ro&immutable=1', uri=True)) as db:
        db.execute('PRAGMA trusted_schema = OFF')
        if db.execute('PRAGMA quick_check(1)').fetchone() != ('ok',):
            raise ValueError('Base Ground Zero endommagée.')
        if db.execute("SELECT 1 FROM ops WHERE state='PENDING' LIMIT 1").fetchone():
            raise ValueError('Opération de profil en attente. Les joueurs concernés doivent se reconnecter, '
                             'revenir au Val avec /apoc leave, puis se déconnecter.')
        if new_game and db.execute("SELECT 1 FROM profiles WHERE kind='CLASSIC' LIMIT 1").fetchone():
            raise ValueError('Un inventaire du Val est encore dans Ground Zero. Reconnecte les joueurs concernés, '
                             'puis utilise /apoc leave avant de quitter le serveur.')
        if not new_game and db.execute("SELECT 1 FROM bags WHERE state='ACTIVE' LIMIT 1").fetchone():
            raise ValueError('Récupère les sacs de mort actifs de Ground Zero ou attends leur expiration.')
        # A player who logged out in Ground Zero has a classic inventory in
        # escrow. Bind this snapshot to that exact set and their associated
        # lives, without storing any profile or player ID in the archive.
        digest = hashlib.sha256()
        for data_blob, *fields in db.execute("""
            SELECT f.data, f.uuid, f.run_id, f.saved_sys_ms, f.op_seq, p.current_run,
                   r.scenario, r.state, r.death_id
            FROM profiles f LEFT JOIN players p ON p.uuid=f.uuid
            LEFT JOIN runs r ON r.run_id=p.current_run AND r.uuid=f.uuid
            WHERE f.kind='CLASSIC' ORDER BY f.uuid"""):
            digest.update(hashlib.sha256(data_blob).digest())
            digest.update(json.dumps(fields).encode())
        meta = dict(db.execute("""SELECT key, value FROM meta WHERE
            key IN ('world','world_id','world_epoch','survivors') OR
            key LIKE 'site:%' OR key LIKE 'bed:%' OR key LIKE 'treasure:%'"""))
        if rebuild_epoch is not None:
            if db.execute("SELECT value FROM meta WHERE key='world_origin'").fetchone() != ('generated',):
                raise ValueError('Seule une ville créée par le générateur Ground Zero peut être reconstruite.')
            if not new_game and db.execute("SELECT value FROM meta WHERE key='enabled'").fetchone() != ('false',):
                raise ValueError('La ville doit rester fermée sur la génération confirmée.')
            if meta.get('world_epoch', '1') != str(rebuild_epoch):
                raise ValueError('La ville ne correspond plus à la génération confirmée.')
        # Terrain restores leave SQLite untouched. Match the current generation's repair records
        # to its blocks without changing legacy fingerprints when no façades are damaged.
        if db.execute("SELECT 1 FROM sqlite_master WHERE type='table' AND name='siege_damage'").fetchone():
            for row in db.execute("""
                SELECT x, y, z, original, damaged, points, resistance FROM siege_damage
                WHERE world_id=? AND epoch=? ORDER BY x, y, z""",
                    (meta.get('world_id'), int(meta.get('world_epoch', '1')))):
                digest.update(b'siege_damage:' + json.dumps(row).encode())
    world = _worlds('zero', meta.get('world'))[0]
    with _regular(data / ROOT / world / 'data/paper/persistent_data_container.dat').open('rb') as source:
        if not meta.get('world_id') or dimension_marker(source) != meta['world_id']:
            raise ValueError('La dimension Ground Zero ne correspond pas à la base du scénario.')
    meta.setdefault('survivors', '[]')
    digest.update(json.dumps(meta, sort_keys=True).encode())
    return world, digest.hexdigest()


def identity(data, scope, *, since=None, rebuild_epoch=None, new_game=False):
    version = json.loads(_regular(data / '.papermc-manifest.json').read_bytes())['minecraftVersion']
    if not isinstance(version, str) or not version:
        raise ValueError('Version de Minecraft inconnue.')
    if new_game and (scope != 'zero' or rebuild_epoch is None):
        raise ValueError('Génération Ground Zero requise pour une nouvelle partie.')
    world, scenario = _ground_zero(data, since, rebuild_epoch, new_game) if scope == 'zero' else ('overworld', None)
    dimensions = {name: _fingerprint(data / ROOT / name) for name in _worlds(scope, world)}
    return dict(format=1, scope=scope, version=version, world=world, dimensions=dimensions, scenario=scenario)


def _stores(info):
    for dimension in _worlds(info['scope'], info['world']):
        for store in STORES:
            yield ROOT / dimension / store


def _files(data, info):
    result = {}
    for folder in _stores(info):
        base = data / folder
        if base.is_symlink() or base.resolve() != base.absolute():
            raise ValueError(f'Lien de terrain interdit ({folder}).')
        if not base.exists():  # An unvisited End can have no POI/entities.
            continue
        for path in sorted(base.iterdir()):
            detail = path.lstat()
            if not REGION.fullmatch(path.name) or not stat.S_ISREG(detail.st_mode) or detail.st_nlink != 1:
                raise ValueError(f'Fichier de terrain non reconnu ({path.name}).')
            result[(folder / path.name).as_posix()] = (detail.st_size, detail.st_mtime_ns, detail.st_ino)
    return result


def _check_space(directory, size):
    # Leave headroom for Paper/SQLite and the small tar and gzip overhead.
    if shutil.disk_usage(directory).free < size + max(64 * 1024**2, size // 100):
        raise ValueError('Espace disque insuffisant pour copier le terrain en sécurité.')


class _Reader:
    """Hash the exact bytes fed to tar or written to staging, in bounded memory."""
    def __init__(self, source, digest, name, size):
        self.source = source
        self.digest = digest
        digest.update(f'{name}\0{size}\0'.encode())

    def read(self, size):
        block = self.source.read(size)
        self.digest.update(block)
        return block


def capture(data, backups, info, *, before_restore=False):
    files = _files(data, info)
    _check_space(backups, sum(size for size, _, _ in files.values()))
    prefix = 'pre-restore' if before_restore else 'terrain'
    stamp = datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S-%f')
    target = backups / f'{prefix}-{info["scope"]}-{stamp}.tar.gz'
    partial = target.with_suffix('.gz.partial')
    try:
        digest = hashlib.sha256()
        with tarfile.open(partial, 'x:gz', compresslevel=1) as archive:
            for name, (size, mtime, _) in files.items():
                member = tarfile.TarInfo(name)
                member.size, member.mtime = size, mtime // 1_000_000_000
                with _regular(data / name).open('rb') as source:
                    archive.addfile(member, _Reader(source, digest, name, size))
            manifest = json.dumps(dict(identity=info, sha256=digest.hexdigest())).encode()
            member = tarfile.TarInfo(MANIFEST)
            member.size = len(manifest)
            archive.addfile(member, io.BytesIO(manifest))
        if files != _files(data, info):
            raise ValueError('Le terrain a changé pendant la copie. Réessaie sans joueur connecté.')
        verify(partial, info['scope'])
        partial.replace(target)
        return target
    finally:
        partial.unlink(missing_ok=True)


def verify(path, scope, stage=None):
    """Stream into an empty staging directory. Never use tar paths as live targets."""
    digest = hashlib.sha256()
    seen, regions = set(), set()
    manifest = None
    with gzip.open(_regular(path), 'rb') as stream:
        with tarfile.open(fileobj=stream, mode='r|') as archive:
            for member in archive:
                name = member.name
                if manifest is not None or not member.isfile() or name in seen or member.size <= 0:
                    raise ValueError('Entrée de terrain invalide ou dupliquée.')
                if name == MANIFEST:
                    if member.size > 16384:
                        raise ValueError('Manifeste de terrain trop volumineux.')
                    manifest = json.load(archive.extractfile(member))
                    if not isinstance(manifest, dict):
                        raise ValueError('Manifeste de terrain invalide.')
                    continue
                parts = name.split('/')
                if (len(parts) != 6 or tuple(parts[:3]) != ROOT.parts or parts[4] not in STORES or
                        not REGION.fullmatch(parts[5]) or
                        (parts[3] not in VAL if scope == 'val' else not _zero_world(parts[3]))):
                    raise ValueError('Chemin non autorisé dans la sauvegarde de terrain.')
                seen.add(name)
                if parts[4] == 'region' and name.endswith('.mca'):
                    regions.add(parts[3])
                if stage:
                    _check_space(stage.parent, member.size)
                    (stage / name).parent.mkdir(parents=True, exist_ok=True)
                with (stage / name).open('xb') if stage else nullcontext() as output:
                    reader = _Reader(archive.extractfile(member), digest, name, member.size)
                    while block := reader.read(1024 * 1024):
                        if output:
                            output.write(block)
        while stream.read(1024 * 1024):  # also check gzip CRC
            pass
    if not manifest or manifest.get('sha256') != digest.hexdigest():
        raise ValueError('Sauvegarde de terrain incomplète ou endommagée.')
    info = manifest.get('identity')
    if (not isinstance(info, dict) or info.get('scope') != scope or info.get('format') != 1 or
            not info.get('version') or (scope == 'zero' and not info.get('scenario'))):
        raise ValueError('Manifeste incompatible avec le mode demandé.')
    worlds = _worlds(scope, info.get('world'))
    if (set(info.get('dimensions', {})) != set(worlds) or regions != set(worlds) or
            any(name.split('/')[3] not in worlds for name in seen)):
        raise ValueError('Dimensions de terrain incomplètes ou incompatibles.')
    return info


class RollbackFailed(RuntimeError):
    """Do not restart Paper with only some region stores restored."""


def install(data, info, stage, previous):
    # The cold capture validated every original file in exactly these stores.
    # Swapping whole directories also removes chunks created after the snapshot.
    moved = []
    try:
        for folder in _stores(info):
            live, saved, incoming = data / folder, previous / folder, stage / folder
            if live.exists():
                saved.parent.mkdir(parents=True, exist_ok=True)
                live.rename(saved)
            moved.append((live, saved, incoming))
            if incoming.exists():
                incoming.rename(live)
    except Exception:
        try:
            for live, saved, incoming in reversed(moved):
                if live.exists():
                    live.rename(incoming)
                if saved.exists():
                    saved.rename(live)
        except Exception as error:
            raise RollbackFailed('Récupération incomplète. Minecraft reste arrêté. Utilise la copie préalable.') from error
        raise
