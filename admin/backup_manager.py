"""Bounded backup retention, sharing mc-backup's lock. No game commands."""

from contextlib import closing, contextmanager
from datetime import datetime, timezone
import gzip
import io
import json
import os
from pathlib import Path, PurePosixPath
import re
import shutil
import sqlite3
import stat
import tarfile
import tempfile
import zlib

BACKUP_LIMIT = 5
GZ_SNAPSHOT = 'plugins/DuckCatApocalypse/backup/apocalypse-snapshot.db'
GZ_DATABASE = 'plugins/DuckCatApocalypse/apocalypse.db'
BACKUP_NAME = re.compile(r'^(?:world|manual|pre-restore)-[0-9-]+\.tar\.gz$')
TERRAIN_NAME = re.compile(r'^(?:terrain|pre-restore)-(val|zero)-[0-9-]+\.tar\.gz$')


def scope_of(name):
    if not isinstance(name, str):
        return None
    if BACKUP_NAME.fullmatch(name):
        return 'server'
    match = TERRAIN_NAME.fullmatch(name)
    return match[1] if match else None


@contextmanager
def archive_lock(directory):
    # mc-backup holds this lock while writing its final archive name.
    fd = os.open(Path(directory) / '.mc-backup-lock',
                 os.O_CREAT | os.O_RDWR | getattr(os, 'O_NOFOLLOW', 0), 0o600)
    try:
        if os.name == 'nt':
            import msvcrt
            msvcrt.locking(fd, msvcrt.LK_NBLCK, 1)
        else:
            import fcntl
            fcntl.flock(fd, fcntl.LOCK_EX | fcntl.LOCK_NB)
        yield
    finally:
        os.close(fd)


def inventory(directory, scope='server'):
    if scope not in ('server', 'val', 'zero'):
        raise ValueError('Mode de sauvegarde invalide.')
    result = []
    for path in Path(directory).iterdir():
        if scope_of(path.name) != scope:
            continue
        info = path.lstat()
        if stat.S_ISREG(info.st_mode) and info.st_size > 0:
            result.append((path, info))
    return sorted(result, key=lambda item: (item[1].st_mtime_ns, item[0].name), reverse=True)


def restore_sources(jobs):
    protected = set()
    for suffix in ('request', 'running'):
        for path in Path(jobs).glob(f'*.{suffix}'):
            try:
                job = json.loads(path.read_text(encoding='utf-8'))
                if job.get('type') == 'restore':
                    protected.add(job.get('backup', ''))
            except (OSError, ValueError):
                continue
    return protected


@contextmanager
def restore_queue_lock(jobs):
    # Shared with server.js. Hold only while checking the queue and removing
    # files, never during archive verification or a Minecraft command.
    guard = Path(jobs) / '.restore-queue'
    try:
        guard.mkdir(mode=0o700)
    except FileExistsError as error:
        raise BlockingIOError('Une restauration est en préparation. Réessaie dans un instant.') from error
    try:
        yield
    finally:
        guard.rmdir()


def write_json(path, value):
    temp = path.with_suffix('.tmp')
    temp.write_text(json.dumps(value, ensure_ascii=False), encoding='utf-8')
    temp.replace(path)


def check_ground_zero_database(source, jobs):
    # Keep the database out of RAM and the worker's small /tmp tmpfs.
    with tempfile.TemporaryDirectory(dir=jobs) as directory:
        path = Path(directory) / 'check.db'
        with path.open('wb') as output:
            shutil.copyfileobj(source, output)
        try:
            uri = path.resolve().as_uri() + '?mode=ro&immutable=1'
            with closing(sqlite3.connect(uri, uri=True)) as db:
                db.execute('PRAGMA trusted_schema = OFF')
                tables = {r[0] for r in db.execute("SELECT name FROM sqlite_master WHERE type='table'")}
                if not {'meta', 'players', 'runs', 'profiles'}.issubset(tables):
                    raise ValueError('Tables Ground Zero manquantes.')
                if db.execute('PRAGMA quick_check(1)').fetchone() != ('ok',):
                    raise ValueError('Base Ground Zero endommagée.')
                meta = dict(db.execute("SELECT key, value FROM meta WHERE key IN ('world','world_id')"))
                if not meta:  # Installed, no scenario world created yet.
                    return None
                if not meta.get('world') or not meta.get('world_id'):
                    raise ValueError('Identité du monde Ground Zero incomplète.')
                return meta['world'], meta['world_id']
        except sqlite3.DatabaseError as error:
            raise ValueError('Base Ground Zero illisible.') from error


def dimension_marker(source):
    # Paper stores the UUID in a TAG_String in persistent_data_container.dat.
    # Bound both compressed and expanded input, including for unrelated worlds.
    limit = 4 * 1024 * 1024
    data = source.read(limit + 1)
    if len(data) > limit:
        return None
    if data.startswith(b'\x1f\x8b'):
        try:
            with gzip.GzipFile(fileobj=io.BytesIO(data)) as stream:
                data = stream.read(limit + 1)
        except (OSError, EOFError, zlib.error):
            return None
    if len(data) <= limit:
        match = re.search(rb'\x08\x00\x1aduckcatapocalypse:world_id\x00\x24([0-9a-f-]{36})', data)
        if match:
            return match.group(1).decode('ascii')
    return None


def verify_archive(path, jobs, required_files, *, require_plugin=False, snapshot_since=None):
    required = set(required_files)
    database = None
    if GZ_SNAPSHOT in required:
        # mc-backup excludes the live files. The worker's own pre-restore copy
        # is made with Minecraft stopped, and the plugin prefers its live DB.
        database = GZ_DATABASE if path.name.startswith('pre-restore-') else GZ_SNAPSHOT
        required.remove(GZ_SNAPSHOT)
        required.update({database, 'world/level.dat', 'server.properties'})
    found = set()
    has_plugin = False
    bound_world = None
    markers, terrain, regions = {}, set(), set()
    # Read each archive once. Drain gzip past tar's end marker to check its CRC.
    with gzip.open(path, 'rb') as stream:
        with tarfile.open(fileobj=stream, mode='r|') as archive:
            for member in archive:
                parts = PurePosixPath(member.name)
                if parts.is_absolute() or '..' in parts.parts or not (member.isfile() or member.isdir()):
                    raise ValueError('Chemin non autorisé dans la sauvegarde.')
                if not member.isfile():
                    continue
                name = str(parts)
                if database == GZ_SNAPSHOT and name in (GZ_DATABASE, GZ_DATABASE + '-wal', GZ_DATABASE + '-shm'):
                    raise ValueError('Base Ground Zero copiée à chaud. Vérifie les exclusions de sauvegarde.')
                if name == database:
                    if name in found:
                        raise ValueError('Base Ground Zero en double.')
                    if snapshot_since is not None and member.mtime < snapshot_since:
                        raise ValueError('L’instantané Ground Zero est antérieur à la sauvegarde demandée.')
                    with archive.extractfile(member) as source:
                        bound_world = check_ground_zero_database(source, jobs)
                # The DB may come after the dimension in the tar stream. Only
                # accept a matching generation with terrain in that same folder.
                if database and member.size > 0 and parts.parts[:2] == ('world', 'dimensions'):
                    if parts.parts[-3:] == ('data', 'paper', 'persistent_data_container.dat'):
                        with archive.extractfile(member) as source:
                            markers[parts.parents[2]] = dimension_marker(source)
                    elif parts.parts[-3:] == ('data', 'minecraft', 'world_gen_settings.dat'):
                        terrain.add(parts.parents[2])
                    elif parts.parent.name == 'region' and re.fullmatch(r'r\.-?\d+\.-?\d+\.mca', parts.name):
                        regions.add(parts.parents[1])
                if name in required and member.size > 0:
                    found.add(name)
                if re.fullmatch(r'plugins/[^/]+\.jar', name):
                    has_plugin = True
        while stream.read(1024 * 1024):
            pass
    if database and required - found:
        raise ValueError('Sauvegarde Ground Zero incomplète. Fichiers absents ou vides : '
                         + ', '.join(sorted(required - found)))
    if bound_world:
        world, world_id = bound_world
        if not any(root.name == world and markers.get(root) == world_id for root in terrain & regions):
            raise ValueError('Dimension Ground Zero absente, incomplète ou différente de celle de la base.')
    if required - found or (require_plugin and not has_plugin):
        raise ValueError('La sauvegarde ne contient pas tous les fichiers nécessaires à la restauration.')


def verify_latest(entry, jobs, required_files, *, snapshot_since=None):
    path, info = entry
    required = sorted({'world/level.dat', 'server.properties', *required_files})
    identity = [2, path.name, info.st_size, info.st_mtime_ns, info.st_ino, required]
    cache = Path(jobs) / 'backup-verification.json'
    try:
        verified = json.loads(cache.read_text(encoding='utf-8'))
    except (OSError, ValueError):
        verified = {}
    if snapshot_since is None and verified.get('identity') == identity:
        if not verified.get('ok'):
            raise ValueError(verified['error'])
        return
    try:
        verify_archive(path, jobs, required, snapshot_since=snapshot_since)
    except (OSError, ValueError, tarfile.TarError, EOFError) as error:
        message = f'Nettoyage suspendu : dernière sauvegarde invalide ({error}).'
        write_json(cache, {'identity': identity, 'ok': False, 'error': message})
        raise ValueError(message) from error
    write_json(cache, {'identity': identity, 'ok': True})


def remove_entry(entry):
    path, before = entry
    current = path.lstat()
    if (not stat.S_ISREG(current.st_mode) or
            (current.st_ino, current.st_size, current.st_mtime_ns) !=
            (before.st_ino, before.st_size, before.st_mtime_ns)):
        raise ValueError('La sauvegarde a changé ; recommence après son actualisation.')
    path.unlink()
    return {'name': path.name, 'size': before.st_size}


def check_latest(entry, jobs, required_files, scope):
    if scope == 'server':
        verify_latest(entry, jobs, required_files)
    else:
        from terrain import verify
        verify(entry[0], scope)


def prune(directory, jobs, required_files=(), *, scope='server'):
    with archive_lock(directory):
        entries = inventory(directory, scope)
        # A queued restore must keep its exact input until it has finished.
        if len(entries) <= BACKUP_LIMIT or any(scope_of(name) == scope for name in restore_sources(jobs)):
            return []
        check_latest(entries[0], jobs, required_files, scope)
        with restore_queue_lock(jobs):
            if any(scope_of(name) == scope for name in restore_sources(jobs)):
                return []
            removed = [remove_entry(entry) for entry in entries[BACKUP_LIMIT:]]
        suffix = '' if scope == 'server' else '-' + scope
        write_json(Path(jobs) / f'backup-retention{suffix}.json', {
            'at': datetime.now(timezone.utc).isoformat(), 'limit': BACKUP_LIMIT,
            'removed': removed, 'freedBytes': sum(item['size'] for item in removed),
        })
        return removed


def check_expected(info, expected):
    if (not isinstance(expected, dict) or expected.get('size') != info.st_size or
            abs(expected.get('mtimeMs', -1) - info.st_mtime_ns / 1_000_000) >= 1):
        raise ValueError('La sauvegarde a changé. Actualise la liste.')


def delete(directory, jobs, name, expected, required_files=(), *, scope='server'):
    if scope_of(name) != scope:
        raise ValueError('Nom de sauvegarde invalide.')
    with archive_lock(directory):
        entries = inventory(directory, scope)
        target = next((entry for entry in entries if entry[0].name == name), None)
        if not target:
            raise FileNotFoundError('Sauvegarde introuvable.')
        if target == entries[0]:
            raise ValueError('La sauvegarde la plus récente est protégée.')
        if name in restore_sources(jobs):
            raise ValueError('Cette sauvegarde est utilisée pour une restauration.')
        check_expected(target[1], expected)
        check_latest(entries[0], jobs, required_files, scope)
        with restore_queue_lock(jobs):
            if name in restore_sources(jobs):
                raise ValueError('Cette sauvegarde est utilisée pour une restauration.')
            removed = remove_entry(target)
        write_json(Path(jobs) / 'backup-deletion.json', {
            'at': datetime.now(timezone.utc).isoformat(), **removed,
        })
        return removed
