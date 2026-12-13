import gzip
import io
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
