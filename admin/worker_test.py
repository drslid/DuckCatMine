import gzip
import io
import json
import os
import pathlib
import sqlite3
import sys
import tarfile
import tempfile
import unittest
from unittest.mock import patch

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import worker


class GroundZeroBackupTests(unittest.TestCase):
    def setUp(self):
        from plugin_manager_test import jar
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        root = pathlib.Path(directory.name)
        for field in ('DATA', 'BACKUPS', 'JOBS'):
            path = root / field.lower()
            path.mkdir()
            self.enterContext(patch.object(worker, field, path))
        plugins = worker.DATA / 'plugins'
        plugins.mkdir()
        (worker.DATA / 'server.properties').write_bytes(b'properties')
        (worker.DATA / 'world').mkdir()
        (worker.DATA / 'world/level.dat').write_bytes(b'level')
        # A renamed Ground Zero JAR must still be detected via its plugin metadata.
        self.jar = plugins / 'Scenario.jar'
        jar(self.jar, name='DuckCatApocalypse')
        self.db = plugins / 'DuckCatApocalypse/apocalypse.db'
        self.db.parent.mkdir()
        db = sqlite3.connect(self.db)
        try:
            db.execute('CREATE TABLE meta (key TEXT PRIMARY KEY, value TEXT)')
            for table in ('players', 'runs', 'profiles'):
                db.execute(f'CREATE TABLE {table} (id INTEGER PRIMARY KEY)')
        finally:
            db.close()
        self.compose = self.enterContext(patch.object(
            worker, 'compose', return_value='There are 0 of a max of 10 players online:'))

    def archive(self, *, number=1, database='snapshot', include_jar=True, saved_at=100, cold=False, files=None):
        prefix = 'pre-restore' if cold else 'world'
        path = worker.BACKUPS / f'{prefix}-20261201-{number:06}.tar.gz'
        with tarfile.open(path, 'w:gz') as archive:
            if include_jar:
                archive.add(self.jar, arcname='./plugins/' + self.jar.name)
            entries = {'world/level.dat': b'level', 'server.properties': b'properties'}
            entries.update(files or {})
            if database:
                name = 'apocalypse.db' if database == 'live' else 'backup/apocalypse-snapshot.db'
                entries['plugins/DuckCatApocalypse/' + name] = (
                    b'invalid sqlite' if database == 'corrupt' else self.db.read_bytes())
            for name, content in entries.items():
                member = tarfile.TarInfo('./' + name)
                member.size, member.mtime = len(content), saved_at
                archive.addfile(member, io.BytesIO(content))
        os.utime(path, (number + 100, number + 100))
        return path

    def test_bound_dimension_must_match_database_before_restore_or_pruning(self):
        world_id = '528282a9-61fe-48df-b5c9-1f7b08dfd2db'
        db = sqlite3.connect(self.db)
        try:
            db.executemany('INSERT INTO meta VALUES (?, ?)', [('world', 'ma_ville'), ('world_id', world_id)])
            db.commit()
        finally:
            db.close()
        root = 'world/dimensions/minecraft/ma_ville/'
        pdc = root + 'data/paper/persistent_data_container.dat'
        region = root + 'region/r.-1.2.mca'
        settings = root + 'data/minecraft/world_gen_settings.dat'
        marker = b'\x08\x00\x1aduckcatapocalypse:world_id\x00\x24' + world_id.encode()
        files = {pdc: gzip.compress(marker), region: b'blocks', settings: b'generator'}
        required = worker.backup_required_files()
        for i in range(5):
            path = self.archive(number=i, files=files)
            worker.backup_manager.verify_archive(path, worker.JOBS, required)
        for partial in ({}, {**files, pdc: marker.replace(b'5282', b'0000')},
                        {**files, region: b''}, {**files, settings: b''}):
            with self.subTest(files=list(partial)):
                path = self.archive(number=6, files=partial)
                with self.assertRaisesRegex(ValueError, 'Dimension Ground Zero'):
                    worker.run_job({'type': 'restore', 'backup': path.name})
                with self.assertRaisesRegex(ValueError, 'Dimension Ground Zero'):
                    worker.backup_manager.prune(worker.BACKUPS, worker.JOBS, required)
                self.assertEqual(len(worker.backup_manager.inventory(worker.BACKUPS)), 6)
                self.compose.assert_not_called()

    def test_incomplete_restore_never_stops_the_server_or_touches_live_data(self):
        existing = self.db.read_bytes()
        for mismatch in ({'database': None}, {'database': 'live'}, {'database': 'corrupt'},
                         {'include_jar': False}, {'cold': True, 'database': 'snapshot'}):
            with self.subTest(**mismatch):
                path = self.archive(**mismatch)
                with self.assertRaisesRegex(ValueError, 'Ground Zero'):
                    worker.run_job({'type': 'restore', 'backup': path.name})
                self.compose.assert_not_called()
                self.assertEqual(self.db.read_bytes(), existing)

    def test_online_backup_and_cold_rollback_both_restore_the_correct_database(self):
        expected = self.db.read_bytes()
        path = self.archive()
        worker.run_job({'type': 'restore', 'backup': path.name})
        snapshot = self.db.parent / 'backup/apocalypse-snapshot.db'
        self.assertEqual(snapshot.read_bytes(), expected)
        self.assertFalse(self.db.exists())  # Promoted by the plugin on startup.
        rollback = next(worker.BACKUPS.glob('pre-restore-*.tar.gz'))
        # Simulate the server returning online and a subsequent restore.
        snapshot.replace(self.db)
        self.db.write_bytes(b'changed')
        with patch.object(worker, 'snapshot_before_restore', return_value=path):
            worker.run_job({'type': 'restore', 'backup': rollback.name})
        self.assertEqual(self.db.read_bytes(), expected)

    def test_retention_and_manual_delete_preserve_earlier_recovery_points(self):
        old = [self.archive(number=i) for i in range(6)]
        self.archive(number=6, database=None)
        with patch('builtins.print'):
            worker.prune_backups()
        self.assertTrue(all(path.exists() for path in old))
        info = old[0].stat()
        with self.assertRaisesRegex(ValueError, 'Ground Zero'):
            worker.run_job({'type': 'backup-delete', 'backup': old[0].name, 'expected': {
                'size': info.st_size, 'mtimeMs': info.st_mtime_ns / 1_000_000}})
        self.assertTrue(old[0].exists())
        self.compose.assert_not_called()

    def test_restart_requires_a_new_snapshot_before_stopping(self):
        self.archive(saved_at=50)
        with patch('worker.time.time', return_value=100):
            with self.assertRaisesRegex(ValueError, 'Ground Zero'):
                worker.run_job({'type': 'restart'})
            self.assertNotIn('stop', [call.args[0] for call in self.compose.call_args_list])
            self.archive(saved_at=100, number=2)
            self.assertIn('créée', worker.run_job({'type': 'backup'}))


class TerrainBackupTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        for field in ('DATA', 'BACKUPS', 'JOBS'):
            path = pathlib.Path(directory.name) / field.lower()
            path.mkdir()
            self.enterContext(patch.object(worker, field, path))
        self.root = worker.DATA / worker.terrain.ROOT
        self.version = worker.DATA / '.papermc-manifest.json'
        self.version.write_text('{"minecraftVersion": "26.4"}')
        self.regions = {}
        for idx, name in enumerate((*worker.terrain.VAL, 'ground_zero')):
            folder = self.root / name
            region = folder / 'region/r.-1.2.mca'
            region.parent.mkdir(parents=True)
            region.write_bytes(name.encode())
            self.regions[name] = region
            paper = folder / 'data/paper'
            paper.mkdir(parents=True)
            metadata = b'\x0b\x00\x04uuid\x00\x00\x00\x04' + bytes([idx]) * 16
            (paper / 'metadata.dat').write_bytes(gzip.compress(metadata))
            settings = folder / 'data/minecraft/world_gen_settings.dat'
            settings.parent.mkdir()
            settings.write_bytes(b'\x04\x00\x04seed12345678\x08\x00\x04type\x00\x0fminecraft:noise')
        world_id = '528282a9-61fe-48df-b5c9-1f7b08dfd2db'
        marker = self.root / 'ground_zero/data/paper/persistent_data_container.dat'
        marker.write_bytes(b'\x08\x00\x1aduckcatapocalypse:world_id\x00\x24' + world_id.encode())
        (worker.DATA / 'world/session.lock').touch()
        self.inventory = worker.DATA / 'world/players/offline.dat'
        self.inventory.parent.mkdir()
        self.inventory.write_bytes(b'inventory')
        self.db = worker.DATA / worker.backup_manager.GZ_DATABASE
        self.snapshot = worker.DATA / worker.backup_manager.GZ_SNAPSHOT
        self.snapshot.parent.mkdir(parents=True)
        self.sql("CREATE TABLE meta(key, value); CREATE TABLE ops(state);"
                 "CREATE TABLE profiles(uuid, kind, run_id, data, saved_sys_ms, op_seq);"
                 "CREATE TABLE players(uuid, current_run); CREATE TABLE runs(run_id, uuid, scenario, state, death_id);"
                 "CREATE TABLE bags(state); INSERT INTO meta VALUES ('world', 'ground_zero'),"
                 f"('world_id', '{world_id}');")
        self.online = 0
        self.recreate_reply = 'DCAPO_REBUILT:2'
        self.commands = []
        self.enterContext(patch.object(worker, 'compose', side_effect=self.compose))

    def sql(self, query):
        db = sqlite3.connect(self.db)
        try:
            db.executescript(query)
        finally:
            db.close()

    def compose(self, *args, **kwargs):
        command = args[-1] if args[0] == 'exec' else args[0]
        self.commands.append(command)
        if command == 'start':
            with worker.backup_manager.archive_lock(worker.BACKUPS):
                self.assertFalse(list(worker.DATA.glob('.terrain-*')))
        if command == 'save-all flush':
            self.snapshot.write_bytes(self.db.read_bytes())
            os.utime(self.snapshot, (worker.time.time() + 1,) * 2)
            return 'Saving the game (this may take a moment!)Saved the game'
        if command == 'apocalypse admin world recreate confirm':
            return self.recreate_reply
        if command == 'apocalypse admin enable':
            return 'Ground Zero est ouvert.'
        return {'save-off': 'Automatic saving is now disabled', 'save-on': 'Automatic saving is now enabled',
                'list': f'There are {self.online} of a max of 10 players online:', 'stop': '', 'start': ''}[command]

    def backup(self, scope):
        worker.run_job({'type': 'backup', 'scope': scope})
        return worker.backup_manager.inventory(worker.BACKUPS, scope)[0][0]

    def request(self, path, kind='restore'):
        stat = path.stat()
        return dict(type=kind, scope=worker.backup_manager.scope_of(path.name), backup=path.name,
                    expected=dict(size=stat.st_size, mtimeMs=stat.st_mtime_ns / 1e6))

    def prepare_rebuild(self, **overrides):
        self.sql("INSERT INTO meta VALUES ('enabled', 'false'), ('world_origin', 'generated');"
                 "INSERT INTO profiles VALUES('id', 'CLASSIC', 'life', x'4567', 321, 45)")
        status = dict(world='ground_zero', epoch=1, enabled=False, activeBags=0, survivors=[],
                      mapRendering=False, database=True, running=True, generatedCity=True,
                      generatedAt=int(worker.time.time()*1000), capabilities=['terrain-rebuild'])
        self.db.with_name('status.json').write_text(json.dumps({**status, **overrides}))
        def backup():
            self.compose('exec', 'save-all flush')
            return 'complete.tar.gz'
        self.enterContext(patch.object(worker, 'backup_now', side_effect=backup))
        return dict(type='terrain-rebuild', world='ground_zero', epoch=1)

    def test_rebuild_keeps_world_and_database_and_never_touches_val(self):
        job = self.prepare_rebuild()
        db = self.db.read_bytes()
        result = worker.run_job(job)
        self.assertIn('génération 2', result)
        self.assertIn('complete.tar.gz', result)
        self.assertEqual(self.commands, ['list', 'save-all flush', 'list', 'stop', 'start', 'list',
                                        'apocalypse admin world recreate confirm'])
        original, = worker.BACKUPS.glob('ground-zero-1-*')
        self.assertFalse((self.root / 'ground_zero').exists())
        self.assertEqual((original / 'ground_zero/region/r.-1.2.mca').read_bytes(), b'ground_zero')
        self.assertEqual((original / 'apocalypse.db').read_bytes(), db)
        self.assertEqual(self.db.read_bytes(), db)
        self.assertEqual(self.inventory.read_bytes(), b'inventory')
        for key in worker.terrain.VAL:
            self.assertEqual(self.regions[key].read_bytes(), key.encode())

    def test_rebuild_rechecks_generation_and_status(self):
        job = self.prepare_rebuild()
        path = self.db.with_name('status.json')
        status = json.loads(path.read_text())
        for changes in (dict(epoch=2), dict(world='overworld'), dict(world='../unsafe')):
            with self.assertRaises(ValueError):
                worker.run_job({**job, **changes})
        for changes in (dict(generatedCity=False), dict(capabilities=[]), dict(mapRendering=True),
                        dict(enabled=True), dict(renovation=dict(state='paused')), dict(activeBags=1),
                        dict(generatedAt=1), dict(survivors=[{}]), dict(running=False), dict(database=False),
                        dict(configProblem='configuration invalide'), dict(problem='monde absent')):
            path.write_text(json.dumps({**status, **changes}))
            with self.assertRaises(ValueError):
                worker.run_job(job)
        self.assertEqual(self.commands, [])

    def test_new_game_preserves_val_and_reopens_a_fresh_scenario(self):
        job = self.prepare_rebuild(enabled=True, activeBags=1)
        self.sql("UPDATE profiles SET kind='APOCALYPSE'; UPDATE meta SET value='true' WHERE key='enabled';"
                 "INSERT INTO bags VALUES ('ACTIVE'); INSERT INTO meta VALUES('waves','150'), ('pvp','true');"
                 "INSERT INTO players VALUES('player','old')")
        before = self.db.read_bytes()
        result = worker.run_job({**job, 'type': 'zero-reset'})
        self.assertIn('Nouvelle partie ouverte', result)
        self.assertEqual(self.commands[-2:], ['apocalypse admin world recreate confirm', 'apocalypse admin enable'])
        original, = worker.BACKUPS.glob('ground-zero-1-*')
        self.assertEqual((original / 'apocalypse.db').read_bytes(), before)
        self.assertEqual((original / self.snapshot.name).read_bytes(), before)
        self.assertFalse(self.snapshot.exists())
        self.assertTrue((original / 'ground_zero').is_dir())
        db = sqlite3.connect(self.db)
        try:
            meta = dict(db.execute('SELECT key,value FROM meta'))
            self.assertEqual(set(meta), {'world','world_epoch','world_id','world_origin','enabled','pvp'})
            self.assertEqual(meta['enabled'], 'false')
            self.assertEqual(db.execute("SELECT name FROM sqlite_master WHERE type='table'").fetchall(), [('meta',)])
        finally:
            db.close()
        self.assertEqual(self.inventory.read_bytes(), b'inventory')
        for key in worker.terrain.VAL:
            self.assertEqual(self.regions[key].read_bytes(), key.encode())

    def test_new_game_protects_escrow_and_unfinished_operations(self):
        job = {**self.prepare_rebuild(), 'type': 'zero-reset'}
        with self.assertRaisesRegex(ValueError, 'inventaire du Val'):
            worker.run_job(job)
        self.sql("DELETE FROM profiles; INSERT INTO ops VALUES ('PENDING')")
        with self.assertRaisesRegex(ValueError, 'profil'):
            worker.run_job(job)
        self.assertNotIn('stop', self.commands)

    def test_new_game_rolls_back_if_database_install_fails(self):
        job = {**self.prepare_rebuild(), 'type': 'zero-reset'}
        self.sql("DELETE FROM profiles")
        before = self.db.read_bytes()
        with patch.object(pathlib.Path, 'replace', side_effect=OSError('disk error')), self.assertRaises(OSError):
            worker.run_job(job)
        self.assertTrue(self.regions['ground_zero'].exists())
        self.assertEqual(self.snapshot.read_bytes(), before)
        self.assertEqual(self.db.read_bytes(), before)
        self.assertEqual(self.commands[-1], 'start')

    def test_new_game_never_opens_on_missing_confirmation(self):
        job = {**self.prepare_rebuild(), 'type': 'zero-reset'}
        self.sql("DELETE FROM profiles")
        self.recreate_reply = 'DCAPO_ERROR'
        with self.assertRaisesRegex(RuntimeError, 'Ancienne ville et base'):
            worker.run_job(job)
        self.assertNotIn('apocalypse admin enable', self.commands)

    def test_rebuild_requires_backup_origin_and_no_players(self):
        job = self.prepare_rebuild()
        with patch.object(worker, 'backup_now', return_value=None), self.assertRaises(ValueError):
            worker.run_job(job)
        with patch.object(worker, 'no_players', side_effect=[None, RuntimeError()]), self.assertRaises(RuntimeError):
            worker.run_job(job)
        self.sql("UPDATE meta SET value='bound' WHERE key='world_origin'")
        with self.assertRaisesRegex(ValueError, 'générateur'):
            worker.run_job(job)
        self.assertNotIn('stop', self.commands)
        self.assertTrue(self.regions['ground_zero'].exists())

    def test_rebuild_requires_exact_paper_confirmation_without_replay(self):
        job = self.prepare_rebuild()
        self.recreate_reply = 'DCAPO_REBUILT:21'
        with self.assertRaisesRegex(RuntimeError, r'backups/ground-zero-1-.*complete.tar.gz'):
            worker.run_job(job)
        self.assertEqual(self.commands.count('apocalypse admin world recreate confirm'), 1)

    def test_rebuild_verifies_offline_profiles_before_moving_the_dimension(self):
        job = self.prepare_rebuild()
        def mutate(*args, **kwargs):
            if args[0] == 'stop':
                self.sql("UPDATE profiles SET data=x'1234' WHERE kind='CLASSIC'")
            return self.compose(*args, **kwargs)
        with patch.object(worker, 'compose', side_effect=mutate), self.assertRaisesRegex(ValueError, 'pendant l’arrêt'):
            worker.run_job(job)
        self.assertEqual(self.commands[-2:], ['stop', 'start'])
        self.assertTrue(self.regions['ground_zero'].exists())
        self.assertFalse(list(worker.BACKUPS.glob('ground-zero-*')))

    def test_rebuild_rejects_duplicate_storage_and_nonmatching_epoch_before_stopping(self):
        job = self.prepare_rebuild()
        other = worker.DATA / 'other/dimensions/custom/ground_zero'
        other.mkdir(parents=True)
        with self.assertRaisesRegex(ValueError, 'ambigu'):
            worker.run_job(job)
        other.rmdir()
        self.sql("INSERT INTO meta VALUES ('world_epoch','4')")
        with self.assertRaisesRegex(ValueError, 'génération confirmée'):
            worker.run_job(job)
        self.assertNotIn('stop', self.commands)

    def test_isolated_round_trip_and_cold_pre_restore_copy(self):
        extra = self.root / 'overworld/entities/c.-1.2.mcc'
        extra.parent.mkdir()
        extra.write_bytes(b'large chunk')
        val = self.backup('val')
        zero = self.backup('zero')
        self.assertEqual(self.commands, ['save-off', 'save-all flush', 'save-on'] * 2)
        with tarfile.open(val) as archive:
            self.assertEqual(set(archive.getnames()), {
                *(str(self.regions[key].relative_to(worker.DATA)) for key in worker.terrain.VAL),
                'terrain.json', str(extra.relative_to(worker.DATA))})
        extra.unlink()
        for region in self.regions.values():
            region.write_bytes(b'new')
        late = self.root / 'the_end/poi/r.1.1.mca'
        late.parent.mkdir()
        late.write_bytes(b'late')
        self.inventory.write_bytes(b'new inventory')
        self.sql("INSERT INTO meta VALUES ('clock_ms','5000')")
        current_db = self.db.read_bytes()
        worker.run_job(self.request(val))
        for key in worker.terrain.VAL:
            self.assertEqual(self.regions[key].read_bytes(), key.encode())
        self.assertEqual(extra.read_bytes(), b'large chunk')
        self.assertFalse(late.exists())
        self.assertEqual(self.regions['ground_zero'].read_bytes(), b'new')
        rollback = next(worker.BACKUPS.glob('pre-restore-val-*.tar.gz'))
        worker.run_job(self.request(rollback))
        self.assertEqual(late.read_bytes(), b'late')
        worker.run_job(self.request(zero))
        self.assertEqual(self.regions['ground_zero'].read_bytes(), b'ground_zero')
        self.assertEqual(self.regions['overworld'].read_bytes(), b'new')
        self.assertEqual(self.db.read_bytes(), current_db)
        self.assertEqual(self.inventory.read_bytes(), b'new inventory')
        self.assertEqual(self.commands[-2:], ['stop', 'start'])
        self.assertEqual(worker.backup_manager.inventory(worker.BACKUPS), [])

    def test_wrong_version_generation_player_or_file_rejected_before_stopping(self):
        path = self.backup('zero')
        job = self.request(path)
        self.online = 1
        with self.assertRaisesRegex(RuntimeError, 'joueurs'):
            worker.run_job(job)
        self.online = 0
        for scope in ('server', 'val', None):
            with self.assertRaises(ValueError):
                worker.run_job(dict(job, scope=scope))
        self.version.write_text('{"minecraftVersion": "26.3"}')
        with self.assertRaisesRegex(ValueError, 'incompatibles'):
            worker.run_job(job)
        self.version.write_text('{"minecraftVersion": "26.4"}')
        self.sql("INSERT INTO meta VALUES ('world_epoch', '2')")
        with self.assertRaisesRegex(ValueError, 'incompatibles'):
            worker.run_job(job)
        path.write_bytes(b'stale')
        with self.assertRaisesRegex(ValueError, 'changé'):
            worker.run_job(job)
        self.assertNotIn('stop', self.commands)

    def test_unsafe_scenario_or_unknown_live_files_abort_and_resume_saving(self):
        for table, value in (('ops', 'PENDING'), ('bags', 'ACTIVE')):
            self.sql(f"INSERT INTO {table} VALUES ('{value}')")
            with self.assertRaises(ValueError):
                self.backup('zero')
            self.assertEqual(self.commands[-1], 'save-on')
            self.sql(f'DELETE FROM {table}')
        marker = self.root / 'ground_zero/data/paper/persistent_data_container.dat'
        marker.write_bytes(b'unrelated world')
        with self.assertRaisesRegex(ValueError, 'dimension'):
            self.backup('zero')
        self.regions['overworld'].with_name('unknown.db').write_bytes(b'leave in place')
        with self.assertRaisesRegex(ValueError, 'non reconnu'):
            self.backup('val')
        self.assertEqual(self.commands[-1], 'save-on')
        self.assertFalse(list(worker.BACKUPS.glob('*.tar.gz*')))

    def test_escrowed_classic_profiles_and_lives_must_match_without_restoring_them(self):
        self.sql("INSERT INTO profiles VALUES('player-uuid', 'CLASSIC', NULL, x'0123', 200, 1);"
                 "INSERT INTO players VALUES('player-uuid', 'life-1');"
                 "INSERT INTO runs VALUES('life-1', 'player-uuid', 'ground_zero', 'ALIVE', NULL)")
        archive = self.backup('zero')
        self.assertNotIn(b'player-uuid', gzip.decompress(archive.read_bytes()))
        original = self.db.read_bytes()
        worker.run_job(self.request(archive))
        self.assertEqual(self.db.read_bytes(), original)
        self.commands.clear()
        for statement in ("UPDATE runs SET scenario='other'",
                          "UPDATE runs SET scenario='ground_zero'; UPDATE players SET current_run='life-2'",
                          "UPDATE players SET current_run='life-1'; UPDATE profiles SET data=x'1234'",
                          "DELETE FROM profiles"):
            self.sql(statement)
            with self.assertRaisesRegex(ValueError, 'incompatibles'):
                worker.run_job(self.request(archive))
        self.assertNotIn('stop', self.commands)

    def test_legacy_terrain_remains_compatible_until_the_current_city_is_damaged(self):
        archive = self.backup('zero')
        self.sql("CREATE TABLE siege_damage(world_id, epoch, x, y, z, original, damaged, points, resistance)")
        worker.run_job(self.request(archive))
        # No world_epoch key in a first-generation city. Other worlds and generations must not count.
        self.sql("INSERT INTO siege_damage VALUES('other', 1, -3, 64, 15, 'minecraft:glass', 'minecraft:air', 4, 4);"
                 "INSERT INTO siege_damage SELECT value, 2, -3, 64, 15, 'minecraft:glass', 'minecraft:air', 4, 4"
                 " FROM meta WHERE key='world_id'")
        worker.run_job(self.request(archive))
        self.commands.clear()
        self.sql("UPDATE siege_damage SET epoch=1 WHERE epoch=2")
        with self.assertRaisesRegex(ValueError, 'incompatibles'):
            worker.run_job(self.request(archive))
        self.assertNotIn('stop', self.commands)

    def test_damage_must_match_without_restoring_sqlite(self):
        self.sql("INSERT INTO meta VALUES('world_epoch', '3');"
                 "CREATE TABLE siege_damage(world_id, epoch, x, y, z, original, damaged, points, resistance);"
                 "INSERT INTO siege_damage SELECT value, 3, -3, 64, 15, 'minecraft:glass', 'minecraft:air', 4, 4"
                 " FROM meta WHERE key='world_id'")
        archive = self.backup('zero')
        self.assertNotIn(b'minecraft:glass', gzip.decompress(archive.read_bytes()))
        original = self.db.read_bytes()
        worker.run_job(self.request(archive))
        self.assertEqual(self.db.read_bytes(), original)
        self.commands.clear()
        for statement in ("UPDATE siege_damage SET points=3.5",
                          "UPDATE siege_damage SET points=4, damaged='minecraft:glass'",
                          "DELETE FROM siege_damage"):
            self.sql(statement)
            with self.assertRaisesRegex(ValueError, 'incompatibles'):
                worker.run_job(self.request(archive))
        self.assertNotIn('stop', self.commands)

    def test_untrusted_or_truncated_archive_never_installed(self):
        path = self.backup('val')
        content = path.read_bytes()
        path.write_bytes(content[:-6])
        with self.assertRaises(EOFError):
            worker.run_job(self.request(path))
        for name in ('world/players/offline.dat', '../outside',
                     'world/dimensions/minecraft/ground_zero/region/r.-1.2.mca'):
            with tarfile.open(path, 'w:gz') as archive:
                archive.add(self.inventory, arcname=name)
            with self.assertRaisesRegex(ValueError, 'non autorisé'):
                worker.run_job(self.request(path))
        self.assertNotIn('stop', self.commands)

    def test_incomplete_terrain_and_insufficient_disk_space_never_replace_live_data(self):
        source = self.backup('val')
        with patch.object(worker.terrain.shutil, 'disk_usage') as space:
            space.return_value.free = 1
            with self.assertRaisesRegex(ValueError, 'disque'):
                worker.run_job(self.request(source))
        self.assertNotIn('stop', self.commands)
        self.regions['the_end'].unlink()
        with self.assertRaisesRegex(ValueError, 'incomplètes'):
            self.backup('val')
        self.assertEqual(self.commands[-1], 'save-on')
        self.assertEqual(list(worker.BACKUPS.glob('*.tar.gz*')), [source])

    def test_failed_flush_resumes_automatic_saves_and_retries_lost_response(self):
        with patch.object(worker, 'compose', side_effect=[
                'Automatic saving is now disabled', 'Save failed', RuntimeError('lost RCON'),
                'Saving is already turned on']) as compose:
            with self.assertRaisesRegex(RuntimeError, 'flush'):
                self.backup('val')
            self.assertEqual([call.args[-1] for call in compose.call_args_list],
                             ['save-off', 'save-all flush', 'save-on', 'save-on'])
        with patch.object(worker, 'compose', return_value='Saving is already turned off') as compose:
            with self.assertRaisesRegex(RuntimeError, 'suspendue'):
                self.backup('val')
            self.assertEqual(compose.call_count, 1)
        self.assertFalse(list(worker.BACKUPS.glob('*.tar.gz*')))

    def test_failed_install_returns_original_stores_and_restarts(self):
        path = self.backup('val')
        original = pathlib.Path.rename
        for region in self.regions.values():
            region.write_bytes(b'untouched')

        def fail_once(source, target):
            if source.is_relative_to(worker.DATA) and source == self.root / 'the_nether/region':
                raise OSError('injected')
            return original(source, target)

        with patch.object(pathlib.Path, 'rename', fail_once), self.assertRaisesRegex(OSError, 'injected'):
            worker.run_job(self.request(path))
        self.assertTrue(all(region.read_bytes() == b'untouched' for region in self.regions.values()))
        self.assertEqual(self.commands[-2:], ['stop', 'start'])
        self.assertTrue(next(worker.BACKUPS.glob('pre-restore-val-*.tar.gz')).exists())

    def test_retention_and_delete_protection_per_scope(self):
        full = worker.BACKUPS / 'world-1.tar.gz'
        full.write_bytes(b'full')
        for _ in range(6):
            self.backup('val')
            self.backup('zero')
        manager = worker.backup_manager
        val = manager.inventory(worker.BACKUPS, 'val')
        protected = val[-1][0]
        request = worker.JOBS / 'queued.request'
        request.write_text(json.dumps(self.request(protected)))
        self.assertFalse(manager.prune(worker.BACKUPS, worker.JOBS, scope='val'))
        self.assertEqual(len(manager.prune(worker.BACKUPS, worker.JOBS, scope='zero')), 1)
        request.unlink()
        self.assertEqual(len(manager.prune(worker.BACKUPS, worker.JOBS, scope='val')), 1)
        self.assertFalse(protected.exists())
        self.assertTrue(full.exists())
        with self.assertRaisesRegex(ValueError, 'protégée'):
            worker.run_job(self.request(val[0][0], 'backup-delete'))
        worker.run_job(self.request(val[1][0], 'backup-delete'))
        self.assertEqual(len(manager.inventory(worker.BACKUPS, 'val')), 4)
        self.assertEqual(len(manager.inventory(worker.BACKUPS, 'zero')), 5)


class WorkerTests(unittest.TestCase):
    def setUp(self):
        # Tests must never create /jobs or depend on the developer's permissions.
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        jobs = patch.object(worker, 'JOBS', pathlib.Path(directory.name))
        jobs.start()
        self.addCleanup(jobs.stop)

    def test_restore_backup_from_before_an_addon_was_installed(self):
        from plugin_manager_test import jar
        with tempfile.TemporaryDirectory() as directory:
            old_data, old_backups, old_jobs = worker.DATA, worker.BACKUPS, worker.JOBS
            try:
                root = pathlib.Path(directory)
                worker.DATA, worker.BACKUPS, worker.JOBS = root / 'data', root / 'backups', root / 'jobs'
                (worker.DATA / 'plugins').mkdir(parents=True)
                worker.BACKUPS.mkdir()
                worker.JOBS.mkdir()
                jar(worker.DATA / 'plugins' / 'BlueMap.jar', name='BlueMap')
                jar(worker.DATA / 'plugins' / 'Addon.jar')
                filename = worker.BACKUPS / 'world-20260101-000000.tar.gz'
                with tarfile.open(filename, 'w:gz') as archive:
                    archive.add(worker.DATA / 'plugins' / 'BlueMap.jar', arcname='./plugins/BlueMap.jar')
                with patch.object(worker, 'compose', return_value='There are 0 of a max of 10 players online:'):
                    worker.run_job({'type': 'restore', 'backup': filename.name})
                self.assertTrue((worker.DATA / 'plugins' / 'BlueMap.jar').exists())
                self.assertFalse((worker.DATA / 'plugins' / 'Addon.jar').exists())
            finally:
                worker.DATA, worker.BACKUPS, worker.JOBS = old_data, old_backups, old_jobs

    def test_clear_data_keeps_panel_mount_directories_but_removes_contents(self):
        with tempfile.TemporaryDirectory() as directory:
            previous = worker.DATA
            try:
                worker.DATA = pathlib.Path(directory)
                mount = worker.DATA / 'plugins/DuckCatTowers/schematics'
                mount.mkdir(parents=True)
                inode = mount.stat().st_ino
                (mount / 'old.schem').write_bytes(b'old')
                (worker.DATA / 'world').mkdir()
                worker.clear_data()
                self.assertEqual(mount.stat().st_ino, inode)
                self.assertEqual(list(mount.iterdir()), [])
                self.assertFalse((worker.DATA / 'world').exists())
            finally:
                worker.DATA = previous

    def test_manual_delete_never_stops_or_contacts_minecraft(self):
        with patch.object(worker.backup_manager, 'delete', return_value={'name': 'world-1.tar.gz', 'size': 123}), \
                patch.object(worker, 'backup_required_files', return_value=[]), \
                patch.object(worker, 'compose') as compose:
            message = worker.run_job({'type': 'backup-delete', 'backup': 'world-1.tar.gz', 'expected': {}})
            self.assertIn('123 octets', message)
            compose.assert_not_called()

    def test_failed_snapshot_does_not_publish_a_complete_archive(self):
        with tempfile.TemporaryDirectory() as directory:
            with patch.object(worker, 'BACKUPS', pathlib.Path(directory)), \
                    patch.object(tarfile.TarFile, 'add', side_effect=OSError('disk full')):
                with self.assertRaises(OSError):
                    worker.snapshot_before_restore()
                self.assertEqual(list(pathlib.Path(directory).iterdir()), [])

    def test_restore_refuses_archives_missing_plugin_binaries_before_stopping_game(self):
        with tempfile.TemporaryDirectory() as directory:
            old_data, old_backups = worker.DATA, worker.BACKUPS
            try:
                root = pathlib.Path(directory)
                worker.DATA, worker.BACKUPS = root / 'data', root / 'backups'
                (worker.DATA / 'plugins').mkdir(parents=True)
                worker.BACKUPS.mkdir()
                (worker.DATA / 'plugins' / 'Required.jar').write_bytes(b'plugin')
                filename = worker.BACKUPS / 'world-20260101-000000.tar.gz'
                with tarfile.open(filename, 'w:gz') as archive:
                    info = tarfile.TarInfo('./world/level.dat')
                    info.size = 4
                    archive.addfile(info, io.BytesIO(b'data'))
                with patch.object(worker, 'compose') as compose:
                    with self.assertRaises(ValueError):
                        worker.run_job({'type': 'restore', 'backup': filename.name})
                    compose.assert_not_called()
                self.assertEqual((worker.DATA / 'plugins' / 'Required.jar').read_bytes(), b'plugin')
            finally:
                worker.DATA, worker.BACKUPS = old_data, old_backups

    def test_map_policy_and_rollback(self):
        with tempfile.TemporaryDirectory() as directory:
            previous = worker.DATA
            try:
                worker.DATA = pathlib.Path(directory)
                config = worker.DATA / 'plugins' / 'BlueMap' / 'plugin.conf'
                config.parent.mkdir(parents=True)
                original = 'enabled: true\nplayer-render-limit: -1\nother-setting: true\n'
                config.write_text(original, encoding='utf-8')
                with patch.object(worker, 'compose', return_value='OK'):
                    worker.run_job({'type': 'map-policy', 'policy': 'idle'})
                self.assertIn('player-render-limit: 1', config.read_text())
                self.assertIn('other-setting: true', config.read_text())
                with self.assertRaises(ValueError):
                    worker.run_job({'type': 'map-policy', 'policy': 'unknown'})
                before = config.read_text()
                with patch.object(worker, 'compose', side_effect=[RuntimeError('reload failed'), 'OK']):
                    with self.assertRaises(RuntimeError):
                        worker.run_job({'type': 'map-policy', 'policy': 'live'})
                self.assertEqual(config.read_text(), before)
            finally:
                worker.DATA = previous
    def test_stage_properties_preserves_other_values(self):
        with tempfile.TemporaryDirectory() as directory:
            previous = worker.DATA
            try:
                worker.DATA = pathlib.Path(directory)
                prop = worker.DATA / 'server.properties'
                prop.write_text('online-mode=true\nmax-players=10\npvp=true\n', encoding='utf-8')
                worker.stage_properties({'maxPlayers': 12, 'pvp': False, 'motd': 'Mon monde'})
                result = prop.read_text(encoding='utf-8')
                self.assertIn('online-mode=true', result)
                self.assertIn('max-players=12', result)
                self.assertIn('pvp=false', result)
                self.assertIn('motd=Mon monde', result)
                with self.assertRaises(ValueError):
                    worker.stage_properties({'maxPlayers': 1000})
            finally:
                worker.DATA = previous

    def test_archive_paths_are_confined(self):
        with tempfile.TemporaryDirectory() as directory:
            filename = pathlib.Path(directory) / 'bad.tar.gz'
            with tarfile.open(filename, 'w:gz') as archive:
                payload = b'bad'
                info = tarfile.TarInfo('../escape.txt')
                info.size = len(payload)
                archive.addfile(info, io.BytesIO(payload))
            with tarfile.open(filename, 'r:gz') as archive:
                with self.assertRaises(ValueError):
                    worker.safe_members(archive)

    def test_extract_normal_archive(self):
        with tempfile.TemporaryDirectory() as directory:
            root = pathlib.Path(directory)
            filename = root / 'good.tar.gz'
            with tarfile.open(filename, 'w:gz') as archive:
                payload = b'world data'
                info = tarfile.TarInfo('./world/level.dat')
                info.size = len(payload)
                archive.addfile(info, io.BytesIO(payload))
            previous = worker.DATA
            try:
                worker.DATA = root / 'data'
                worker.DATA.mkdir()
                worker.extract_archive(filename)
                self.assertEqual((worker.DATA / 'world' / 'level.dat').read_bytes(), b'world data')
            finally:
                worker.DATA = previous


if __name__ == '__main__':
    unittest.main()
