#!/usr/bin/env python3
"""Private, file-queued Minecraft maintenance worker. No HTTP listener."""

import json
import os
import pathlib
import re
import shutil
import sqlite3
import subprocess
import sys
import tarfile
import tempfile
import time
from datetime import datetime, timezone
from contextlib import closing
from plugin_manager import PluginManager
import backup_manager
import terrain


PROJECT = pathlib.Path(os.environ.get('PROJECT_DIR', '/srv/duckcatmine'))
JOBS = pathlib.Path(os.environ.get('JOBS_DIR', '/jobs'))
DATA = PROJECT / 'data'
BACKUPS = PROJECT / 'backups'
COMPOSE = PROJECT / 'compose.yaml'
PENDING = pathlib.Path(os.environ.get('PENDING_FILE', str(PROJECT / 'admin' / 'state' / 'pending-settings.json')))
BACKUP_NAME = backup_manager.BACKUP_NAME
PROPERTIES = {
    'motd': ('motd', lambda v: isinstance(v, str) and 1 <= len(v) <= 80 and not any(c in v for c in '\r\n\0')),
    'maxPlayers': ('max-players', lambda v: type(v) is int and 2 <= v <= 50),
    'pvp': ('pvp', lambda v: type(v) is bool),
    'viewDistance': ('view-distance', lambda v: type(v) is int and 4 <= v <= 16),
    'simulationDistance': ('simulation-distance', lambda v: type(v) is int and 4 <= v <= 12),
}


def compose(*args, timeout=1800):
    result = subprocess.run(
        ['docker', 'compose', '-f', str(COMPOSE), *args],
        capture_output=True, text=True, timeout=timeout,
    )
    if result.returncode:
        raise RuntimeError((result.stderr or result.stdout).strip()[-2000:])
    return result.stdout.strip()


def no_players():
    output = compose('exec', '-T', 'minecraft', 'rcon-cli', 'list', timeout=20)
    if not re.search(r'\b0 of a max of \d+ players online\b', output):
        raise RuntimeError('Des joueurs sont connectés ; opération annulée.')


def update_metrics():
    result = subprocess.run(
        ['docker', 'stats', '--no-stream', '--format', '{{json .}}'],
        capture_output=True, text=True, timeout=20,
    )
    if result.returncode or not result.stdout.strip():
        return
    stats = [json.loads(line) for line in result.stdout.splitlines() if line.strip()]
    game_name = os.environ.get('MC_CONTAINER_NAME', 'duckcatmine-minecraft-1')
    game = next((item for item in stats if item.get('Name') == game_name), None)
    if game is None:
        return
    def bytes_used(text):
        value = text.split('/')[0].strip()
        match = re.match(r'([\d.]+)\s*([KMGT]?i?B)', value, re.I)
        if not match:
            return 0
        unit = match.group(2).lower()
        power = {'b': 0, 'kib': 1, 'mib': 2, 'gib': 3, 'tib': 4,
                 'kb': 1, 'mb': 2, 'gb': 3, 'tb': 4}[unit]
        base = 1024 if 'i' in unit else 1000
        return int(float(match.group(1)) * base ** power)
    services = [{
        'name': item.get('Name', ''),
        'cpu': float(item.get('CPUPerc', '0').removesuffix('%')),
        'memoryBytes': bytes_used(item.get('MemUsage', '')),
    } for item in stats]
    services.sort(key=lambda item: item['memoryBytes'], reverse=True)
    try:
        previous = json.loads((JOBS / 'metrics.json').read_text(encoding='utf-8'))
        history = previous.get('history', [])[-119:]
    except (FileNotFoundError, ValueError):
        history = []
    at = datetime.now(timezone.utc).isoformat()
    history.append({'at': at, 'cpu': float(game.get('CPUPerc', '0').removesuffix('%')),
                    'memoryBytes': bytes_used(game.get('MemUsage', ''))})
    host = {}
    try:
        meminfo = dict(re.findall(r'^(MemTotal|MemAvailable):\s*(\d+)\s*kB$',
                                  pathlib.Path('/proc/meminfo').read_text(), re.M))
        host = {key: int(value) * 1024 for key, value in meminfo.items()}
    except OSError:
        pass
    value = {
        'memory': game.get('MemUsage', ''),
        'memoryBytes': bytes_used(game.get('MemUsage', '')),
        'memoryLimitBytes': bytes_used(game.get('MemUsage', '').split('/')[-1]),
        'cpu': game.get('CPUPerc', ''),
        'at': at,
        'services': services,
        'history': history,
        'host': host,
        'cpuCount': os.cpu_count() or 1,
        'hostCpuPercent': float(game.get('CPUPerc', '0').removesuffix('%')) / (os.cpu_count() or 1),
    }
    temp = JOBS / 'metrics.json.tmp'
    temp.write_text(json.dumps(value), encoding='utf-8')
    temp.replace(JOBS / 'metrics.json')


def stage_properties(settings):
    if not isinstance(settings, dict) or not settings:
        raise ValueError('Aucun réglage.')
    replacements = {}
    for key, value in settings.items():
        if key not in PROPERTIES or not PROPERTIES[key][1](value):
            raise ValueError(f'Réglage invalide : {key}')
        replacements[PROPERTIES[key][0]] = str(value).lower() if isinstance(value, bool) else str(value)
    filename = DATA / 'server.properties'
    lines = filename.read_text(encoding='utf-8').splitlines()
    found = set()
    updated = []
    for line in lines:
        key = line.split('=', 1)[0]
        if key in replacements:
            updated.append(f'{key}={replacements[key]}')
            found.add(key)
        else:
            updated.append(line)
    for key in replacements.keys() - found:
        updated.append(f'{key}={replacements[key]}')
    temp = filename.with_suffix('.properties.tmp')
    temp.write_text('\n'.join(updated) + '\n', encoding='utf-8')
    temp.replace(filename)


def safe_members(archive):
    members = archive.getmembers()
    for member in members:
        parts = pathlib.PurePosixPath(member.name).parts
        if (member.name.startswith('/') or '..' in parts or
                not (member.isfile() or member.isdir())):
            raise ValueError('Archive contenant un chemin non autorisé.')
    return members


def extract_archive(filename):
    with tarfile.open(filename, 'r:gz') as archive:
        members = safe_members(archive)
        archive.extractall(DATA, members=members, filter='data')


def snapshot_before_restore():
    stamp = datetime.now(timezone.utc).strftime('%Y%m%d-%H%M%S')
    filename = BACKUPS / f'pre-restore-{stamp}.tar.gz'
    partial = filename.with_suffix('.gz.partial')
    try:
        with tarfile.open(partial, 'w:gz') as archive:
            archive.add(DATA, arcname='.')
        partial.replace(filename)
    finally:
        partial.unlink(missing_ok=True)
    return filename


def backup_required_files(installed=None):
    if installed is None:
        installed = PluginManager(DATA, JOBS).inventory()
    required = []
    for item in installed:
        ground_zero = item['name'].lower() == 'duckcatapocalypse'
        if item['core'] or ground_zero:
            required.append('plugins/' + item['filename'])
        if ground_zero:
            required.append(backup_manager.GZ_SNAPSHOT)
    return required


def backup_now(extra_required=()):
    required = [*backup_required_files(), *extra_required]
    # Tar headers store whole seconds. A previously valid snapshot left in
    # place after a failed save-all must not be used to approve a restart.
    started = int(time.time())
    compose('exec', '-T', 'backups', 'backup', 'now', timeout=1800)
    if backup_manager.GZ_SNAPSHOT not in required and not extra_required:
        return
    with backup_manager.archive_lock(BACKUPS):
        entries = backup_manager.inventory(BACKUPS)
        if not entries or entries[0][0].name.startswith('pre-restore-') or entries[0][1].st_mtime < started:
            raise ValueError('Aucune nouvelle sauvegarde complète à vérifier.')
        backup_manager.verify_latest(entries[0], JOBS, required, snapshot_since=started)
        return entries[0][0].name


def prune_backups():
    for scope in ('server', 'val', 'zero'):
        try:
            required = backup_required_files() if scope == 'server' else ()
            removed = backup_manager.prune(BACKUPS, JOBS, required, scope=scope)
            if removed:
                print('Backup retention: ' + json.dumps(removed), flush=True)
        except BlockingIOError:
            return  # An automatic backup is currently writing under the same lock.
        except Exception as error:
            print(f'Backup retention deferred ({scope}): {error}', flush=True)


def terrain_command(command, success):
    output = compose('exec', '-T', 'minecraft', 'rcon-cli', command, timeout=180)
    if not re.search(success, output, re.I):
        raise RuntimeError(f'Minecraft n’a pas confirmé {command}. {output[-250:]}')
    return output


def flushed_identity(scope):
    started = time.time()
    terrain_command('save-all flush', r'Saved the (game|world)')
    return terrain.identity(DATA, scope, since=started)


def backup_terrain(scope):
    with backup_manager.archive_lock(BACKUPS):
        resume = True
        try:
            output = terrain_command('save-off', r'Automatic saving is now disabled|Saving is already turned off')
            if 'already turned off' in output.lower():
                resume = False
                raise RuntimeError('Sauvegarde automatique déjà suspendue. Vérifie le serveur.')
            info = flushed_identity(scope)
            path = terrain.capture(DATA, BACKUPS, info)
        finally:
            if resume:
                # Retry a lost RCON response. A second save-on is idempotent.
                for attempt in range(2):
                    try:
                        terrain_command('save-on', r'Automatic saving is now enabled|Saving is already turned on')
                        break
                    except (RuntimeError, subprocess.SubprocessError) as error:
                        if attempt:
                            raise RuntimeError('Vérifie immédiatement la sauvegarde automatique avec save-on.') from error
    return f'Terrain sauvegardé dans {path.name}.'


def restore_terrain(job, scope):
    import fcntl
    name = job.get('backup')
    if backup_manager.scope_of(name) != scope:
        raise ValueError('Sauvegarde incompatible avec le mode choisi.')
    source = BACKUPS / name
    no_players()
    restart = False
    try:
        # Keep staging on the same filesystem as the target stores. mc-backup
        # must not see the temporary tree or contend for its lock on startup.
        with backup_manager.archive_lock(BACKUPS), tempfile.TemporaryDirectory(dir=DATA, prefix='.terrain-') as temp:
            backup_manager.check_expected(source.lstat(), job.get('expected'))
            stage = pathlib.Path(temp) / 'new'
            info = terrain.verify(source, scope, stage)
            if info != flushed_identity(scope):
                raise ValueError('Version, dimension, générateur ou données du scénario incompatibles avec ce terrain.')
            no_players()
            restart = True
            compose('stop', 'backups', 'minecraft', timeout=180)
            with (DATA / 'world/session.lock').open('r+b') as handle:
                # Paper uses FileChannel.tryLock, a POSIX record lock.
                fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                if info != terrain.identity(DATA, scope):
                    raise ValueError('État du monde modifié pendant l’arrêt. Terrain conservé.')
                snapshot = terrain.capture(DATA, BACKUPS, info, before_restore=True)
                terrain.install(DATA, info, stage, pathlib.Path(temp) / 'old')
    except terrain.RollbackFailed:
        restart = False
        raise
    finally:
        if restart:
            compose('start', 'minecraft', 'backups', timeout=300)
    return f'Terrain {name} restauré. Copie précédente dans {snapshot.name}.'


def check_rebuild(world, epoch, new_game=False):
    status = json.loads(terrain._regular((DATA / backup_manager.GZ_DATABASE).with_name('status.json')).read_bytes())
    if (not terrain._zero_world(world) or world == 'world' or type(epoch) is not int or epoch < 1
            or status.get('world') != world or status.get('epoch') != epoch
            or status.get('generatedCity') is not True or 'terrain-rebuild' not in status.get('capabilities', [])
            or status.get('running') is not True or status.get('database') is not True
            or status.get('problem') or status.get('configProblem')
            or not 0 <= time.time() * 1000 - status.get('generatedAt', 0) <= 30000):
        raise ValueError('Impossible de confirmer la ville générée et sa version. Vérifie le diagnostic.')
    if (type(status.get('enabled')) is not bool or status.get('survivors') != []
            or status.get('mapRendering') is not False or status.get('renovation', {}).get('state') in ('running', 'paused')):
        raise ValueError('Termine les travaux et déconnecte les joueurs avant de reconstruire.')
    if not new_game and (status['enabled'] or status.get('activeBags') != 0):
        raise ValueError('Récupère les sacs, termine les travaux et ferme Ground Zero avant de reconstruire.')
    if new_game and status.get('classicProfilesHeld'):
        raise ValueError('Inventaire du Val en attente. Les joueurs concernés doivent se reconnecter, '
                         'revenir au Val avec /apoc leave, puis se déconnecter.')
    # Match ScenarioService.storageExists. Do not remove the dimension if a
    # second directory could then be mistaken for it on startup.
    if (DATA / world).exists() or list(DATA.glob(f'*/dimensions/*/{world}')) != [DATA / terrain.ROOT / world]:
        raise ValueError('Emplacement de la dimension Ground Zero absent ou ambigu.')
    no_players()


def reset_city(path, world, epoch):
    """Paper is stopped. Bootstrap an empty schema with only the old binding.

    Schema.migrate owns every gameplay table. The usual console recreation
    validates the missing world and advances its epoch exactly once.
    """
    current = terrain._regular(DATA / backup_manager.GZ_DATABASE)
    snapshot = terrain._regular(DATA / backup_manager.GZ_SNAPSHOT)
    dimension = DATA / terrain.ROOT / world
    with tempfile.TemporaryDirectory(dir=current.parent) as tmp:
        seed = pathlib.Path(tmp) / 'new.db'
        with closing(sqlite3.connect(seed)) as db:
            db.execute('CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT NOT NULL)')
            with closing(sqlite3.connect(current.resolve().as_uri() + '?mode=ro&immutable=1', uri=True)) as old:
                old.execute('PRAGMA trusted_schema = OFF')
                keys = dict(old.execute("SELECT key,value FROM meta WHERE key IN ('world_id','pvp')"))
            keys.update(world=world, world_epoch=str(epoch), world_origin='generated', enabled='false')
            db.executemany('INSERT INTO meta VALUES (?,?)', keys.items())
            db.commit()
        owner = current.stat()
        os.chown(seed, owner.st_uid, owner.st_gid)
        shutil.copymode(current, seed)
        # Do not let the auto-restore path or a stale WAL repopulate the new game.
        transfers = [(snapshot, path / snapshot.name)]
        for suffix in ('-shm', '-wal', '-journal'):
            sidecar = current.with_name(current.name + suffix)
            if sidecar.exists() or sidecar.is_symlink():
                transfers.append((terrain._regular(sidecar), path / sidecar.name))
        transfers.append((dimension, path / world))
        moved = []
        try:
            for source, target in transfers:
                source.rename(target)
                moved.append((source, target))
            seed.replace(current)
        except Exception:
            try:
                for source, target in reversed(moved):
                    target.rename(source)
            except Exception as error:
                raise terrain.RollbackFailed(f'Retour incomplet, Minecraft arrêté. Vérifie backups/{path.name}.') from error
            raise


def rebuild_terrain(job):
    """Keep the original dimension and its matching DB, and let Paper create the next generation."""
    import fcntl
    world, epoch = job.get('world'), job.get('epoch')
    new_game = job.get('type') == 'zero-reset'
    check_rebuild(world, epoch, new_game)
    started = int(time.time())
    archive = backup_now()
    if not archive:
        raise ValueError('Sauvegarde complète de Ground Zero non confirmée.')
    info = terrain.identity(DATA, 'zero', since=started, rebuild_epoch=epoch, new_game=new_game)
    if info['world'] != world:
        raise ValueError('La dimension a changé depuis la confirmation.')
    restart = False
    stash = None
    try:
        try:
            with backup_manager.archive_lock(BACKUPS):
                check_rebuild(world, epoch, new_game)
                restart = True
                compose('stop', 'backups', 'minecraft', timeout=180)
                with terrain._regular(DATA / 'world/session.lock').open('r+b') as handle:
                    fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    if info != terrain.identity(DATA, 'zero', rebuild_epoch=epoch, new_game=new_game):
                        raise ValueError('État du monde modifié pendant l’arrêt. Terrain conservé.')
                    path = pathlib.Path(tempfile.mkdtemp(prefix=f'ground-zero-{epoch}-', dir=BACKUPS))
                    shutil.copy2(DATA / backup_manager.GZ_DATABASE, path / 'apocalypse.db')
                    # Atomic rename only. Never copy and delete a live world across filesystems.
                    if new_game:
                        reset_city(path, world, epoch)
                    else:
                        (DATA / terrain.ROOT / world).rename(path / world)
                    stash = path
        except terrain.RollbackFailed:
            restart = False
            raise
        finally:
            if restart:
                # The backups service depends on a healthy Minecraft server.
                compose('start', 'minecraft', 'backups', timeout=300)
        no_players()
        reply = compose('exec', '-T', 'minecraft', 'rcon-cli', 'apocalypse admin world recreate confirm', timeout=240)
        if 'DCAPO_ERROR' in reply or not re.search(rf'DCAPO_REBUILT:{epoch + 1}\b', reply):
            raise RuntimeError(f'Reconstruction non confirmée. {reply[-220:]}')
        if new_game:
            terrain_command('apocalypse admin enable', r'Ground Zero est ouvert\.')
    except Exception as error:
        # A lost RCON response may mean Paper already committed the new epoch.
        # Never roll a dimension back alone or replay the command automatically.
        if stash:
            raise RuntimeError(f'Ancienne ville et base dans backups/{stash.name}. Sauvegarde {archive}. '
                               f'Vérifie la génération avant toute reprise. {error}') from error
        raise
    state = 'Nouvelle partie ouverte.' if new_game else 'Ville fermée.'
    return (f'Ground Zero reconstruit, génération {epoch + 1}. {state} '
            f'Sauvegarde complète {archive}. Ancienne ville et base dans backups/{stash.name}.')


def clear_data():
    # These directories are bind-mounted into the panel. Keep their inodes so
    # that uploads and custom item writes still reach the restored data tree.
    mounted = [DATA / 'plugins/mCraft/items', DATA / 'plugins/DuckCatTowers/schematics']
    def clear(directory):
        for child in directory.iterdir():
            keep = any(child == mount or child in mount.parents for mount in mounted)
            if child.is_dir() and not child.is_symlink():
                if keep:
                    clear(child)
                else:
                    shutil.rmtree(child)
            else:
                child.unlink()
    clear(DATA)


def run_job(job):
    kind = job.get('type')
    scope = job.get('scope', 'server')
    if scope not in ('server', 'val', 'zero') or (scope != 'server' and kind not in ('backup', 'restore', 'backup-delete')):
        raise ValueError('Mode de sauvegarde invalide.')
    if kind == 'val-reset':
        import val_reset
        return val_reset.reset(sys.modules[__name__], job)
    if kind in ('terrain-rebuild', 'zero-reset'):
        return rebuild_terrain(job)
    if scope != 'server' and kind in ('backup', 'restore'):
        try:
            return backup_terrain(scope) if kind == 'backup' else restore_terrain(job, scope)
        except BlockingIOError as error:
            raise RuntimeError('Le monde ou les sauvegardes sont verrouillés. Réessaie plus tard.') from error
    if kind == 'backup-delete':
        try:
            required = backup_required_files() if scope == 'server' else ()
            removed = backup_manager.delete(BACKUPS, JOBS, job.get('backup'),
                                            job.get('expected'), required, scope=scope)
        except BlockingIOError as error:
            raise RuntimeError('Une sauvegarde est en cours ; réessaie dans quelques instants.') from error
        return f'Sauvegarde supprimée : {removed["name"]} ({removed["size"]} octets libérés).'
    if kind == 'plugin-stage':
        return PluginManager(DATA, JOBS).stage(job)
    if kind == 'plugin-cancel':
        return PluginManager(DATA, JOBS).cancel(job.get('artifact'))
    if kind == 'backup':
        backup_now()
        return 'Sauvegarde créée.'
    if kind == 'map-policy':
        policy = job.get('policy')
        if policy not in ('idle', 'live'):
            raise ValueError('Politique de carte invalide.')
        filename = DATA / 'plugins' / 'BlueMap' / 'plugin.conf'
        previous = filename.read_text(encoding='utf-8')
        value = '1' if policy == 'idle' else '-1'
        setting = f'player-render-limit: {value}'
        updated, count = re.subn(r'^player-render-limit:\s*-?\d+\s*$', setting, previous, flags=re.M)
        if not count:
            updated = previous.rstrip() + '\n' + setting + '\n'
        filename.with_suffix('.conf.before-duckcatmine').write_text(previous, encoding='utf-8')
        filename.write_text(updated, encoding='utf-8')
        try:
            output = compose('exec', '-T', 'minecraft', 'rcon-cli', 'bluemap reload light', timeout=90)
            if re.search(r'unknown command|error|failed', output, re.I):
                raise RuntimeError(output[-500:])
            compose('exec', '-T', 'minecraft', 'rcon-cli', 'bluemap start', timeout=30)
        except Exception:
            filename.write_text(previous, encoding='utf-8')
            compose('exec', '-T', 'minecraft', 'rcon-cli', 'bluemap reload light', timeout=90)
            raise
        return ('Priorité au jeu activée : terrain redessiné sans joueur, positions en direct.'
                if policy == 'idle' else 'Actualisation du terrain pendant les parties activée.')
    if kind == 'apply':
        settings = job.get('settings')
        no_players()
        backup_now()
        no_players()
        try:
            compose('stop', 'backups', 'minecraft', timeout=180)
            stage_properties(settings)
            PluginManager(DATA, JOBS).apply()
        finally:
            compose('up', '-d', 'minecraft', 'backups', timeout=300)
        if PENDING.exists() and json.loads(PENDING.read_text(encoding='utf-8')) == settings:
            PENDING.unlink()
        return 'Sauvegarde créée, réglages appliqués, puis Minecraft relancé.'
    if kind == 'restart':
        no_players()
        backup_now()
        no_players()
        settings = json.loads(PENDING.read_text(encoding='utf-8')) if PENDING.exists() else {}
        try:
            compose('stop', 'backups', 'minecraft', timeout=180)
            if settings:
                stage_properties(settings)
            PluginManager(DATA, JOBS).apply()
        finally:
            compose('up', '-d', 'minecraft', 'backups', timeout=300)
        if settings and PENDING.exists() and json.loads(PENDING.read_text(encoding='utf-8')) == settings:
            PENDING.unlink()
        return 'Sauvegarde créée, réglages en attente appliqués et Minecraft relancé.' if settings else 'Sauvegarde créée, puis Minecraft relancé avec les nouveaux plugins.'
    if kind == 'restore':
        name = job.get('backup')
        if not isinstance(name, str) or not BACKUP_NAME.fullmatch(name):
            raise ValueError('Nom de sauvegarde invalide.')
        source = BACKUPS / name
        if source.is_symlink() or not source.is_file():
            raise FileNotFoundError('Sauvegarde introuvable.')
        if 'expected' in job:
            backup_manager.check_expected(source.lstat(), job['expected'])
        installed = PluginManager(DATA, JOBS).inventory()
        backup_manager.verify_archive(source, JOBS, backup_required_files(installed),
                                      require_plugin=bool(installed))
        no_players()
        compose('stop', 'backups', 'minecraft', timeout=180)
        snapshot = None
        try:
            snapshot = snapshot_before_restore()
            clear_data()
            extract_archive(source)
        except Exception:
            if snapshot:
                clear_data()
                extract_archive(snapshot)
            raise
        finally:
            compose('up', '-d', 'minecraft', 'backups', timeout=300)
        return f'Sauvegarde {name} restaurée. Copie précédente : {snapshot.name}.'
    raise ValueError('Type d’opération inconnu.')


def handle_request(filename):
    running = filename.with_suffix('.running')
    done = filename.with_suffix('.done')
    filename.replace(running)
    try:
        job = json.loads(running.read_text(encoding='utf-8'))
        if not re.fullmatch(r'[a-f0-9]{32}', job.get('id', '')):
            raise ValueError('Identifiant invalide.')
        message = run_job(job)
        result = {'ok': True, 'message': message}
    except Exception as error:
        print(f'Job failed: {error}', flush=True)
        result = {'ok': False, 'error': str(error)[:500]}
    result['at'] = datetime.now(timezone.utc).isoformat()
    done.write_text(json.dumps(result), encoding='utf-8')
    running.unlink(missing_ok=True)


def main():
    JOBS.mkdir(parents=True, exist_ok=True)
    for stale in JOBS.glob('*.running'):
        failed = stale.with_suffix('.done')
        failed.write_text(json.dumps({'ok': False, 'error': 'Opération interrompue ; vérifier le serveur avant de réessayer.'}), encoding='utf-8')
        stale.unlink()
    last_metrics = 0
    last_retention = 0
    plugins = PluginManager(DATA, JOBS)
    idle_since = {}
    last_idle_check = {}
    while True:
        if time.monotonic() - last_metrics > 15:
            try:
                update_metrics()
                plugins.publish()
            except Exception as error:
                print(f'Metrics unavailable: {error}', flush=True)
            last_metrics = time.monotonic()
        for filename in sorted(JOBS.glob('*.request')):
            try:
                job = json.loads(filename.read_text(encoding='utf-8'))
            except Exception:
                handle_request(filename)
                continue
            if job.get('type') == 'restart':
                job_id = job.get('id', '')
                now = time.monotonic()
                if now - last_idle_check.get(job_id, 0) < 30:
                    continue
                last_idle_check[job_id] = now
                try:
                    no_players()
                    idle_since.setdefault(job_id, now)
                except Exception:
                    idle_since.pop(job_id, None)
                    continue
                if now - idle_since[job_id] < 300:
                    continue
            handle_request(filename)
        if time.monotonic() - last_retention > 60:
            prune_backups()
            last_retention = time.monotonic()
        time.sleep(2)


if __name__ == '__main__':
    main()
