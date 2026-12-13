"""Start a new Val d’Aube game without replacing the shared Paper world root."""

from contextlib import closing
import hashlib
import os
from pathlib import Path
import re
import sqlite3
import tempfile
import time

import yaml

import backup_manager
import terrain


METADATA = Path('data/paper/metadata.dat')
SETTINGS = Path('data/minecraft/world_gen_settings.dat')
PDC = Path('data/paper/persistent_data_container.dat')
DIMENSIONS = tuple(terrain.ROOT / name for name in terrain.VAL)
MAPS = ('world', 'world_the_nether', 'world_the_end')
VAL_NAMES = {*MAPS, 'world_nether', *terrain.VAL, *('minecraft:' + name for name in terrain.VAL)}
LEAVE = ('Un profil est encore engagé dans Ground Zero. Les joueurs concernés doivent se reconnecter, '
         'utiliser /apoc leave, puis se déconnecter.')


def identity(data):
    """Same ordered, raw Paper UUID files as the confirmation in server.js."""
    digest = hashlib.sha256()
    for folder in DIMENSIONS:
        path = terrain._regular(data / folder / METADATA)
        if not 0 < path.stat().st_size <= 4096:
            raise ValueError('Métadonnées du Val invalides.')
        digest.update(path.read_bytes())
    return digest.hexdigest()


def _val(data, expected):
    if identity(data) != expected:
        raise ValueError('Le Val a changé depuis la confirmation. Actualise le panneau.')
    properties = terrain._regular(data / 'server.properties').read_text(encoding='utf-8')
    if re.findall(r'(?m)^level-name=(.*)$', properties) != ['world']:
        raise ValueError('Le monde principal doit être world.')
    terrain._regular(data / 'world/level.dat')
    for folder in DIMENSIONS:
        tags = terrain._nbt(data / folder / PDC)
        if b'duckcatmine:scenario' in tags or b'duckcatapocalypse:world_id' in tags:
            raise ValueError('Une dimension du Val appartient au scénario.')
    return terrain.identity(data, 'val'), bool(re.search(r'(?m)^level-seed=[^\n]+$', properties))


def _ground_zero(data, installed, since=None, *, check_profiles=True):
    """Read only the fresh VACUUM INTO copy online, then the closed DB offline."""
    if not installed:
        for name in (backup_manager.GZ_DATABASE, backup_manager.GZ_SNAPSHOT):
            if (data / name).exists() or (data / name).is_symlink():
                raise ValueError('Réactive le plugin Ground Zero avant de vérifier les inventaires.')
        return None
    path = terrain._regular(data / (backup_manager.GZ_SNAPSHOT if since is not None else backup_manager.GZ_DATABASE))
    if since is not None and path.stat().st_mtime < since:
        raise ValueError('Instantané Ground Zero trop ancien.')
    for suffix in ('-wal', '-journal'):
        sibling = Path(str(path) + suffix)
        if sibling.is_symlink() or sibling.exists() and sibling.stat().st_size:
            raise ValueError('Base Ground Zero non consolidée.')
    with closing(sqlite3.connect(path.as_uri() + '?mode=ro&immutable=1', uri=True)) as db:
        db.execute('PRAGMA trusted_schema = OFF')
        if db.execute('PRAGMA quick_check(1)').fetchone() != ('ok',):
            raise ValueError('Base Ground Zero endommagée.')
        if check_profiles:
            _check_profiles(db)
        meta = dict(db.execute("SELECT key,value FROM meta WHERE key IN ('world','world_id','world_epoch')"))
    if not meta:
        return None  # Plugin installed but no city has been created.
    world = terrain._worlds('zero', meta.get('world'))[0]
    with terrain._regular(data / terrain.ROOT / world / PDC).open('rb') as source:
        if not meta.get('world_id') or backup_manager.dimension_marker(source) != meta['world_id']:
            raise ValueError('La dimension Ground Zero ne correspond pas à sa base.')
    return meta


def _check_profiles(db):
    # Older installations have no infection departure copy.
    has_departure = any(r[1] == 'departure' for r in db.execute('PRAGMA table_info(infections)'))
    if (db.execute("SELECT 1 FROM profiles WHERE kind='CLASSIC' LIMIT 1").fetchone()
            or db.execute("SELECT 1 FROM ops WHERE state='PENDING' LIMIT 1").fetchone()
            or has_departure and db.execute("SELECT 1 FROM infections WHERE state='ACTIVE' "
                                            "AND departure IS NOT NULL LIMIT 1").fetchone()):
        raise ValueError(LEAVE)
    # Parked survivors own their items in SQLite, independent of the vanilla player file.
    if db.execute("""
            SELECT 1 FROM profiles f LEFT JOIN players p ON p.uuid=f.uuid
            LEFT JOIN runs r ON r.run_id=f.run_id AND r.uuid=f.uuid
            WHERE f.kind='APOCALYPSE' AND (p.current_run IS NOT f.run_id
            OR r.state IS NOT 'ALIVE' OR length(f.data)=0) LIMIT 1""").fetchone():
        raise ValueError('Profil Ground Zero sans vie correspondante. Vérifie le scénario.')


def _required(data):
    # Ask the existing streaming archive verifier to check the actual player and
    # chunk files too. Metadata alone cannot restore the Val after a new game.
    for folder in DIMENSIONS:
        for file in (METADATA, SETTINGS):
            yield (folder / file).as_posix()
        for store in terrain.STORES:
            directory = data / folder / store
            if directory.exists():
                for file in directory.iterdir():
                    if terrain.REGION.fullmatch(file.name) and terrain._regular(file).stat().st_size:
                        yield file.relative_to(data).as_posix()
    for subdir, pattern in (('data', '*.dat'), ('advancements', '*.json'), ('stats', '*.json')):
        for file in (data / 'world/players' / subdir).glob(pattern):
            if terrain._regular(file).stat().st_size:
                yield file.relative_to(data).as_posix()


def _is_val(location, default=None):
    if not isinstance(location, dict):
        raise ValueError('Destination DuckCatWelcome invalide.')
    return location.get('world_key', location.get('world', default)) in VAL_NAMES


def _settings(data):
    """Only remove destinations and structures within the three replaced worlds."""
    for name in ('DuckCatWelcome/data.yml', 'DuckCatWelcome/config.yml', 'DuckCatTowers/towers.yml'):
        path = data / 'plugins' / name
        if not path.exists() and not path.is_symlink():
            continue
        doc = yaml.safe_load(terrain._regular(path).read_bytes()) or {}
        if not isinstance(doc, dict):
            raise ValueError(f'Configuration invalide dans {name}.')
        original = doc.copy()
        if name.endswith('data.yml'):
            for key in ('homes', 'warps'):
                if key in doc:
                    if not isinstance(doc[key], dict):
                        raise ValueError('Destinations DuckCatWelcome invalides.')
                    doc[key] = {k: v for k, v in doc[key].items() if not _is_val(v)}
        elif name.endswith('config.yml'):
            for key in ('spawn', 'starting-warp'):
                if key in doc and _is_val(doc[key], 'world'):
                    del doc[key]
        elif 'towers' in doc:
            towers = doc['towers']
            if not isinstance(towers, list) or any(not isinstance(t, str) or len(t.split()) not in (6, 9)
                                                   for t in towers):
                raise ValueError('Registre DuckCatTowers invalide.')
            doc['towers'] = [t for t in towers if t.split()[1] not in VAL_NAMES]
        if doc != original:
            yield path, yaml.safe_dump(doc, sort_keys=False, allow_unicode=True).encode()


def _prepare(data):
    for folder in ('world/players/data', 'world/playerdata'):
        for file in (data / folder).glob('*.dat'):
            if b'duckcatapocalypse:profile\x00\x0aAPOCALYPSE' in terrain._nbt(file):
                raise ValueError(LEAVE)

    targets = [*DIMENSIONS, Path('world/level.dat'), Path('world/level.dat_old'), Path('world/players'),
               Path('world/playerdata'), Path('world/advancements'), Path('world/stats'),
               *(Path('bluemap/web/maps') / name for name in MAPS)]
    originals = []
    for folder in targets:
        path = data / folder
        if path.is_symlink() or path.resolve() != path.absolute():
            raise ValueError(f'Lien interdit dans {folder}.')
        if not path.exists():
            continue
        if folder in DIMENSIONS:
            config = path / 'paper-world.yml'
            if config.exists() or config.is_symlink():
                _custom_config(config)
        originals.append(path)
    replacements = dict(_settings(data))
    return originals + list(replacements), replacements


def _custom_config(path):
    settings = yaml.safe_load(terrain._regular(path).read_bytes()) or {}
    if not isinstance(settings, dict):
        raise ValueError('Configuration Paper invalide.')
    return bool(settings.keys() - {'_version'})


def _install(path, content, previous):
    with tempfile.TemporaryDirectory(dir=path.parent) as tmp:
        replacement = Path(tmp) / path.name
        with replacement.open('xb') as output:
            output.write(content)
            output.flush()
            os.fchown(output.fileno(), previous.st_uid, previous.st_gid)
            os.fchmod(output.fileno(), previous.st_mode & 0o777)
            os.fsync(output.fileno())
        replacement.replace(path)


def _restore_custom_configs(data, stash):
    # Paper 26.3 treats an existing directory containing only paper-world.yml as
    # a corrupt world with missing generation settings. Let it create the folders.
    restored = False
    for folder in DIMENSIONS:
        old, fresh = (root / folder / 'paper-world.yml' for root in (stash, data))
        if old.exists() and _custom_config(old):
            if _custom_config(fresh):
                raise ValueError('Configuration Paper personnalisée déjà présente dans le nouveau Val.')
            _install(fresh, old.read_bytes(), old.stat())
            restored = True
    return restored


def _quarantine(data, backups):
    originals, replacements = _prepare(data)
    terrain._check_space(backups, 0)
    stash = Path(tempfile.mkdtemp(prefix='val-', dir=backups))
    moved = []
    try:
        for source in originals:
            saved = stash / source.relative_to(data)
            saved.parent.mkdir(parents=True, exist_ok=True)
            source.rename(saved)  # Deliberately refuse cross-filesystem moves.
            moved.append((source, saved))
        for path, content in replacements.items():
            _install(path, content, (stash / path.relative_to(data)).stat())
    except Exception:
        try:
            for live, previous in reversed(moved):
                if live.exists():
                    partial = stash / 'partial' / live.relative_to(data)
                    partial.parent.mkdir(parents=True, exist_ok=True)
                    live.rename(partial)
                previous.rename(live)
        except Exception as error:
            raise terrain.RollbackFailed(f'Retour incomplet, Minecraft arrêté. Vérifie backups/{stash.name}.') from error
        raise
    return stash


def _check_regeneration(data, stash, fixed_seed):
    terrain._regular(data / 'world/level.dat')
    for folder in DIMENSIONS:
        # terrain.identity validated both the structure and uniqueness of these tags.
        for file, tag in ((METADATA, rb'\x0b\x00\x04uuid\x00\x00\x00\x04(.{16})'),
                          (SETTINGS, rb'\x04\x00\x04seed(.{8})')):
            if fixed_seed and file == SETTINGS:
                continue
            old, new = (re.findall(tag, terrain._nbt(root / folder / file), re.S) for root in (stash, data))
            if len(new) != 1 or len(old) != 1 or old == new:
                raise RuntimeError(f'Régénération de {folder.name} non confirmée.')


def reset(worker, job):
    import fcntl
    if (job.get('type') != 'val-reset' or not isinstance(job.get('identity'), str)
            or not re.fullmatch('[a-f0-9]{64}', job['identity'])):
        raise ValueError('Confirmation du Val invalide.')
    data = worker.DATA
    worker.no_players()
    before, fixed_seed = _val(data, job['identity'])
    installed = backup_manager.GZ_SNAPSHOT in worker.backup_required_files()
    started = int(time.time())
    archive = worker.backup_now(extra_required=list(_required(data)))
    if not archive:
        raise ValueError('Sauvegarde complète du Val non confirmée.')
    zero = _ground_zero(data, installed, started)
    restart = False
    stash = None
    try:
        try:
            with backup_manager.archive_lock(worker.BACKUPS):
                terrain._regular(worker.BACKUPS / archive)
                worker.no_players()
                restart = True
                worker.compose('stop', 'backups', 'minecraft', timeout=180)
                with terrain._regular(data / 'world/session.lock').open('r+b') as handle:
                    fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    if (before, fixed_seed) != _val(data, job['identity']) or zero != _ground_zero(data, installed):
                        raise ValueError('Le monde a changé pendant l’arrêt. Terrain conservé.')
                    stash = _quarantine(data, worker.BACKUPS)
        except terrain.RollbackFailed:
            restart = False
            raise
        except BlockingIOError as error:
            raise RuntimeError('Monde ou sauvegarde verrouillés. Réessaie plus tard.') from error
        finally:
            if restart:
                worker.compose('start', 'minecraft', 'backups', timeout=300)

        # Once Paper starts, neither IDs nor inventories can be rolled back separately.
        started = int(time.time())
        worker.flushed_identity('val')
        _check_regeneration(data, stash, fixed_seed)
        # A player may already have joined the new game. Only recheck the binding now.
        if zero != _ground_zero(data, installed, started, check_profiles=False):
            raise RuntimeError('La liaison avec Ground Zero a changé.')
        custom = _restore_custom_configs(data, stash)
    except Exception as error:
        if stash:
            raise RuntimeError(f'Nouvelle partie à vérifier avant toute reprise. Ancien Val dans backups/{stash.name}. '
                               f'Sauvegarde complète {archive}. {error}') from error
        raise
    seed = 'Graine fixe configurée.' if fixed_seed else 'Nouvelle graine aléatoire.'
    settings = ' Réglages Paper personnalisés restaurés, actifs à la prochaine relance.' if custom else ''
    return (f'Nouvelle partie du Val d’Aube. {seed} Ground Zero conservé. '
            f'Sauvegarde complète {archive}. Ancien Val dans backups/{stash.name}.{settings}')
