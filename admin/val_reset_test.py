"""Offline fixtures for the 26.4 Paper layout. Never invoke Docker or real RCON."""
import gzip
import hashlib
from pathlib import Path
import sqlite3
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch

import yaml

sys.path.insert(0, str(Path(__file__).resolve().parent))
import backup_manager
import terrain
import val_reset
import worker


class ValResetTests(unittest.TestCase):
    def setUp(self):
        root = Path(self.enterContext(tempfile.TemporaryDirectory()))
        self.data = root / 'data'
        self.backups = root / 'backups'
        self.backups.mkdir()
        (root / 'jobs').mkdir()
        self.required = [backup_manager.GZ_SNAPSHOT]
        self.enterContext(patch.multiple(worker, DATA=self.data, BACKUPS=self.backups, JOBS=root / 'jobs',
                                         compose=self.compose, backup_required_files=lambda: self.required))
        self.commands = []
        self.before_stop = None
        self.after_start = None
        self.fail_start = False
        self.reuse_seed = False
        self.omit = None
        self.archive = self.backups / 'world-20261213-100000.tar.gz'
        self.db = self.data / backup_manager.GZ_DATABASE
        self.snapshot = self.data / backup_manager.GZ_SNAPSHOT
        self.snapshot.parent.mkdir(parents=True)
        self.sql("""
            CREATE TABLE meta(key, value);
            CREATE TABLE profiles(uuid,kind,run_id,data);
            CREATE TABLE players(uuid,current_run);
            CREATE TABLE runs(uuid,run_id,state);
            CREATE TABLE ops(state);
            CREATE TABLE infections(state,departure);
            CREATE TABLE bags(state);
            INSERT INTO meta VALUES('world','ground_zero'),('world_id','986991d7-d201-4afa-a140-a515e9940214'),
                                   ('world_epoch','4'),('waves','72');
            INSERT INTO profiles VALUES('a','APOCALYPSE','life',x'abc123');
            INSERT INTO players VALUES('a','life');
            INSERT INTO runs VALUES('a','life','ALIVE');
            INSERT INTO bags VALUES('ACTIVE');
        """)
        self.write('.papermc-manifest.json', b'{"minecraftVersion":"26.4"}')
        self.write('server.properties', b'level-name=world\nlevel-seed=\n')
        self.write('world/session.lock', b'lock')
        self.write('world/level.dat_old', b'old')
        self.write('world/players/data/alex.dat', gzip.compress(b'Inventory'))
        self.write('world/players/stats/alex.json', b'stats')
        self.write('world/players/advancements/alex.json', b'advancements')
        self.write('world/data/minecraft/maps/map_0.dat', b'radar')
        self.write('world/datapacks/pack.json', b'pack')
        self.write('plugins/DuckCatWelcome/data.yml', b"""
helpers: ['helper']
warps:
  construire: {world_key: 'minecraft:overworld'}
  nether: {world: world_nether}
  special: {world: ground_zero}
homes: {a: {world_key: 'minecraft:the_end'}}
""")
        self.write('plugins/DuckCatWelcome/config.yml', b'spawn: {x: 10}\nstarting-warp: {world: world}\nnews: [hello]')
        self.write('plugins/DuckCatTowers/towers.yml', b'towers: ["1 world 3 4 5 6", "2 ground_zero 3 4 5 6 7 8 true"]')
        self.write('plugins/DuckCatTowers/schematics/exemple.schem', b'schematic')
        for name in (*val_reset.MAPS, 'ground_zero', 'custom'):
            self.write(f'bluemap/web/maps/{name}/tiles/one', b'map')
        self.zero = terrain.ROOT / 'ground_zero'
        self.write(self.zero / val_reset.PDC, b'\x08\x00\x1aduckcatapocalypse:world_id\x00\x24'
                                                b'986991d7-d201-4afa-a140-a515e9940214')
        self.write(self.zero / val_reset.SETTINGS, b'generator')
        self.write(self.zero / 'region/r.0.0.mca', b'city')
        self.generate(0)
        self.job = {'type': 'val-reset', 'identity': val_reset.identity(self.data)}

    def sql(self, sql):
        db = sqlite3.connect(self.db)
        try:
            db.executescript(sql)
        finally:
            db.close()

    def write(self, name, content):
        path = self.data / name
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_bytes(content)
        return path

    def generate(self, generation):
        self.write('world/level.dat', b'level' + bytes([generation]))
        for i, folder in enumerate(val_reset.DIMENSIONS):
            seed = b'12345678' if self.reuse_seed or generation == 0 else b'87654321'
            self.write(folder / val_reset.SETTINGS, b'\x04\x00\x04seed' + seed + b'\x08\x00\x04type\x00\x0fminecraft:noise')
            uuid = b'\x0b\x00\x04uuid\x00\x00\x00\x04' + bytes([10 * generation + i]) * 16
            self.write(folder / val_reset.METADATA, gzip.compress(uuid))
            self.write(folder / val_reset.PDC, b'vanilla')
            self.write(folder / 'region/r.0.0.mca', bytes([i, generation]))
            if not generation:
                self.write(folder / 'paper-world.yml', b'settings: 1').chmod(0o640)
            else:
                self.write(folder / 'paper-world.yml', b'_version: 33')

    def compose(self, *args, **kwargs):
        command = args[-1] if args[0] == 'exec' else args[0]
        self.commands.append(command)
        if command == 'list':
            return 'There are 0 of a max of 10 players online:'
        if command in ('now', 'save-all flush') and self.db.exists():
            self.snapshot.write_bytes(self.db.read_bytes())
        if command == 'now':
            with tarfile.open(self.archive, 'w:gz') as archive:
                for path in self.data.rglob('*'):
                    if path.is_file() and path not in (self.db, self.omit):
                        archive.add(path, arcname=path.relative_to(self.data), recursive=False)
        elif command == 'stop' and self.before_stop:
            self.before_stop()
        elif command == 'start':
            with backup_manager.archive_lock(self.backups):
                if self.fail_start:
                    raise RuntimeError('Paper indisponible')
                if not (self.data / 'world/level.dat').exists():
                    # A directory without world_gen_settings.dat prevents a 26.3 startup.
                    for folder in val_reset.DIMENSIONS:
                        self.assertFalse((self.data / folder).exists())
                    self.generate(1)
                    if self.after_start:
                        self.after_start()
        elif command == 'save-all flush':
            return 'Saved the game'
        return ''

    def test_new_val_keeps_stored_survivor_bags_maps_schematics_and_permissions(self):
        db = self.db.read_bytes()
        expected = hashlib.sha256(b''.join((self.data / terrain.ROOT / name / val_reset.METADATA).read_bytes()
                                           for name in ('overworld', 'the_nether', 'the_end'))).hexdigest()
        self.assertEqual(self.job['identity'], expected)
        result = worker.run_job(self.job)
        self.assertIn(self.archive.name, result)
        self.assertIn('Nouvelle graine', result)
        self.assertIn('Réglages Paper personnalisés', result)
        self.assertEqual(self.commands, ['list', 'now', 'list', 'stop', 'start', 'save-all flush'])
        stash, = self.backups.glob('val-*')
        self.assertIn(stash.name, result)
        self.assertEqual(self.db.read_bytes(), db)
        self.assertNotEqual(val_reset.identity(self.data), expected)
        for file in ('world/players/data/alex.dat', 'world/players/stats/alex.json',
                     'world/players/advancements/alex.json', 'world/level.dat_old',
                     *(f'bluemap/web/maps/{name}/tiles/one' for name in val_reset.MAPS)):
            self.assertFalse((self.data / file).exists())
            self.assertTrue((stash / file).is_file())
        for file in ('world/data/minecraft/maps/map_0.dat', 'world/datapacks/pack.json',
                     'plugins/DuckCatTowers/schematics/exemple.schem', self.zero / 'region/r.0.0.mca',
                     'bluemap/web/maps/ground_zero/tiles/one', 'bluemap/web/maps/custom/tiles/one'):
            self.assertTrue((self.data / file).is_file())
        for folder in val_reset.DIMENSIONS:
            file = folder / 'paper-world.yml'
            self.assertEqual((self.data / file).read_bytes(), b'settings: 1')
            live, previous = (p.stat() for p in (self.data / file, stash / file))
            self.assertEqual((live.st_uid, live.st_gid, live.st_mode),
                             (previous.st_uid, previous.st_gid, previous.st_mode))
        read = lambda name: yaml.safe_load((self.data / 'plugins' / name).read_bytes())
        self.assertEqual(read('DuckCatWelcome/data.yml'), {'helpers': ['helper'], 'homes': {},
                                                          'warps': {'special': {'world': 'ground_zero'}}})
        self.assertEqual(read('DuckCatWelcome/config.yml'), {'news': ['hello']})
        self.assertEqual(read('DuckCatTowers/towers.yml'), {'towers': ['2 ground_zero 3 4 5 6 7 8 true']})
        with self.assertRaisesRegex(ValueError, 'a changé'):
            worker.run_job(self.job)

    def test_classic_only_and_fixed_seed(self):
        self.required.clear()
        self.db.unlink()
        self.write('server.properties', b'level-name=world\nlevel-seed=123\n')
        for folder in val_reset.DIMENSIONS:
            self.write(folder / 'paper-world.yml', b'_version: 32')
        self.reuse_seed = True
        result = worker.run_job(self.job)
        self.assertIn('Graine fixe', result)
        self.assertNotIn('Réglages Paper personnalisés', result)
        for folder in val_reset.DIMENSIONS:
            self.assertEqual((self.data / folder / 'paper-world.yml').read_bytes(), b'_version: 33')

    def test_legacy_schema_without_departure(self):
        self.sql('DROP TABLE infections; CREATE TABLE infections(state);')
        self.assertIn('Nouvelle partie', worker.run_job(self.job))

    def test_escrow_unfinished_operations_and_departures_are_rejected_even_offline(self):
        for table, values in [('profiles', "('b','CLASSIC',NULL,x'88')"), ('ops', "('PENDING')"),
                              ('infections', "('ACTIVE',x'ff')")]:
            with self.subTest(table=table):
                self.sql(f'INSERT INTO {table} VALUES{values}')
                with self.assertRaisesRegex(ValueError, '/apoc leave'):
                    worker.run_job(self.job)
                self.sql(f'DELETE FROM {table} WHERE rowid=(SELECT max(rowid) FROM {table})')
        self.assertNotIn('stop', self.commands)
        self.before_stop = lambda: self.sql("INSERT INTO ops VALUES ('PENDING')")
        with self.assertRaisesRegex(ValueError, '/apoc leave'):
            worker.run_job(self.job)
        self.assertEqual(self.commands[-1], 'start')
        self.assertEqual(val_reset.identity(self.data), self.job['identity'])

    def test_orphan_or_live_survivor_is_not_lost(self):
        self.sql("UPDATE runs SET state='DEAD'")
        with self.assertRaisesRegex(ValueError, 'sans vie'):
            worker.run_job(self.job)
        self.sql("UPDATE runs SET state='ALIVE'")
        self.write('world/players/data/other.dat', gzip.compress(b'duckcatapocalypse:profile\x00\x0aAPOCALYPSE'))
        with self.assertRaisesRegex(ValueError, '/apoc leave'):
            worker.run_job(self.job)
        self.assertFalse(list(self.backups.glob('val-*')))

    def test_missing_terrain_in_archive_aborts_before_stop(self):
        for file in (terrain.ROOT / 'the_end' / val_reset.METADATA,
                     terrain.ROOT / 'the_nether' / 'region/r.0.0.mca', Path('world/players/data/alex.dat')):
            with self.subTest(file=file):
                self.omit = self.data / file
                with self.assertRaisesRegex(ValueError, file.name):
                    worker.run_job(self.job)
        self.assertNotIn('stop', self.commands)

    def test_world_changed_during_shutdown(self):
        self.before_stop = lambda: self.write(terrain.ROOT / 'overworld' / val_reset.METADATA, b'new')
        with self.assertRaisesRegex(ValueError, 'a changé'):
            worker.run_job(self.job)
        self.assertEqual(self.commands[-1], 'start')
        self.assertFalse(list(self.backups.glob('val-*')))

    def test_player_can_join_after_restart(self):
        self.after_start = lambda: self.sql("INSERT INTO profiles VALUES('b','CLASSIC',NULL,x'88')")
        self.assertIn('Nouvelle partie', worker.run_job(self.job))

    def test_city_identity_must_match_after_restart(self):
        self.after_start = lambda: self.sql("UPDATE meta SET value='5' WHERE key='world_epoch'")
        with self.assertRaisesRegex(RuntimeError, 'liaison'):
            worker.run_job(self.job)

    def test_player_returns_before_stop_or_server_is_locked(self):
        with patch.object(worker, 'no_players', side_effect=[None, RuntimeError('Connecté')]):
            with self.assertRaisesRegex(RuntimeError, 'Connecté'):
                worker.run_job(self.job)
        self.assertNotIn('stop', self.commands)
        with patch('fcntl.lockf', side_effect=BlockingIOError()), self.assertRaisesRegex(RuntimeError, 'verrouillé'):
            worker.run_job(self.job)
        self.assertEqual(self.commands[-1], 'start')
        self.assertFalse(list(self.backups.glob('val-*')))

    def test_scenario_or_link_in_val_refused(self):
        pdc = self.data / val_reset.DIMENSIONS[1] / val_reset.PDC
        pdc.write_bytes(b'duckcatmine:scenario')
        with self.assertRaisesRegex(ValueError, 'scénario'):
            worker.run_job(self.job)
        pdc.write_bytes(b'vanilla')
        link = self.data / 'world/advancements'
        link.symlink_to(self.data / self.zero, target_is_directory=True)
        with self.assertRaisesRegex(ValueError, 'Lien interdit'):
            worker.run_job(self.job)
        self.assertTrue((link / 'region/r.0.0.mca').is_file())
        self.assertFalse(list(self.backups.glob('val-*')))

    def test_partial_change_rolls_back_before_server_start(self):
        with patch('os.fchown', side_effect=PermissionError('rights')), self.assertRaises(PermissionError):
            worker.run_job(self.job)
        self.assertEqual(self.commands[-1], 'start')
        self.assertEqual((self.data / 'world/level.dat').read_bytes(), b'level\0')
        self.assertTrue((self.data / 'world/players/data/alex.dat').exists())
        self.assertIn('construire', (self.data / 'plugins/DuckCatWelcome/data.yml').read_text())
        self.assertEqual(val_reset.identity(self.data), self.job['identity'])

    def test_incomplete_rollback_keeps_server_stopped(self):
        rename = Path.rename
        def fail_on_rollback(source, target):
            if self.backups in source.parents:
                raise OSError('disk error')
            return rename(source, target)
        with patch.object(Path, 'rename', fail_on_rollback), patch('os.fchown', side_effect=PermissionError()):
            with self.assertRaisesRegex(terrain.RollbackFailed, 'Minecraft arrêté'):
                worker.run_job(self.job)
        self.assertNotIn('start', self.commands)
        stash, = self.backups.glob('val-*')
        self.assertEqual(val_reset.identity(stash), self.job['identity'])

    def test_ambiguous_restart_keeps_quarantine_without_replay(self):
        self.fail_start = True
        with self.assertRaisesRegex(RuntimeError, 'backups/val-'):
            worker.run_job(self.job)
        self.assertEqual(self.commands.count('start'), 1)
        stash, = self.backups.glob('val-*')
        self.assertEqual(val_reset.identity(stash), self.job['identity'])

    def test_random_seed_must_really_change(self):
        self.reuse_seed = True
        with self.assertRaisesRegex(RuntimeError, 'Régénération'):
            worker.run_job(self.job)
        self.assertEqual(self.commands.count('start'), 1)
