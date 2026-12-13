"""Offline migration checks. Uses only synthetic NBT in a temporary world."""

import fcntl
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

import nbtlib

SCRIPT = Path(__file__).resolve().parents[1] / 'scripts/migrate-ground-zero.py'


class GroundZeroMigrationTests(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        world = Path(temporary.name).resolve() / 'world'
        self.dimension = world / 'dimensions/minecraft/ground_zero'
        self.settings = self.dimension / 'data/minecraft/world_gen_settings.dat'
        self.markers = self.dimension / 'data/paper/persistent_data_container.dat'
        self.backup = self.settings.with_name(self.settings.name + '.before-ground-zero-26.4')
        self.lock = world / 'session.lock'
        self.settings.parent.mkdir(parents=True)
        self.markers.parent.mkdir(parents=True)
        self.lock.write_bytes(b'lock')
        self.marker_data = nbtlib.File(nbtlib.parse_nbt('''{
            data: {
                "duckcatmine:scenario": "ground_zero",
                "duckcatapocalypse:world_id": "fabd432f-c4f7-4392-9dcf-86eacb53b22b"
            }
        }'''))
        self.marker_data.save(self.markers, gzipped=True)
        self.original = nbtlib.File(nbtlib.parse_nbt('''{
            DataVersion: 5136,
            data: {
                seed: -779578799934302907L, bonus_chest: 0b, generate_structures: 0b,
                dimensions: {
                    "minecraft:the_nether": {type: "minecraft:the_nether"},
                    "minecraft:overworld": {
                        type: "minecraft:overworld",
                        generator: {
                            type: "minecraft:noise", settings: "minecraft:overworld",
                            biome_source: {type: "minecraft:multi_noise", preset: "minecraft:overworld"}
                        }
                    }
                }
            }
        }'''))
        self.original.save(self.settings, gzipped=True)
        self.settings.chmod(0o640)

    def command(self, *args, success=True):
        result = subprocess.run([sys.executable, SCRIPT, self.dimension, *args],
                                capture_output=True, text=True)
        self.assertEqual(result.returncode, 0 if success else 1, result.stdout + result.stderr)
        self.assertNotIn('Traceback', result.stderr)
        return result.stdout + result.stderr

    def test_preview_apply_and_repeat(self):
        content = self.settings.read_bytes()
        markers = self.markers.read_bytes()
        before = self.settings.stat()
        self.assertIn('--apply', self.command())
        self.assertEqual(content, self.settings.read_bytes())
        self.assertFalse(self.backup.exists())
        self.command('--apply')
        after = self.settings.stat()
        self.assertEqual((before.st_uid, before.st_gid, before.st_mode),
                         (after.st_uid, after.st_gid, after.st_mode))
        self.assertEqual(content, self.backup.read_bytes())
        self.assertEqual(markers, self.markers.read_bytes())
        result = nbtlib.load(self.settings)
        self.assertTrue(result.gzipped)
        generator = result['data']['dimensions']['minecraft:overworld'].pop('generator')
        self.assertEqual(generator['type'], 'minecraft:flat')
        self.assertEqual([x['height'] for x in generator['settings']['layers']], [1, 2, 1])
        self.original['data']['dimensions']['minecraft:overworld'].pop('generator')
        self.assertEqual(result, self.original)
        self.command('--apply')
        self.assertEqual(self.settings.stat().st_ino, after.st_ino)
        self.assertEqual(content, self.backup.read_bytes())

    def test_running_world_is_refused_before_any_change(self):
        with self.lock.open('r+b') as handle:
            fcntl.lockf(handle, fcntl.LOCK_EX | fcntl.LOCK_NB)
            self.assertIn('verrouillé', self.command('--apply', success=False))
        self.assertFalse(self.backup.exists())
        self.assertEqual(self.original, nbtlib.load(self.settings))

    def test_missing_or_wrong_marker_refused(self):
        for key in ('duckcatmine:scenario', 'duckcatapocalypse:world_id'):
            with self.subTest(key=key):
                tag = self.marker_data['data'].pop(key)
                self.marker_data.save(self.markers, gzipped=True)
                self.command('--apply', success=False)
                self.marker_data['data'][key] = tag
                self.assertFalse(self.backup.exists())
                self.assertEqual(self.original, nbtlib.load(self.settings))

    def test_custom_terrain_and_vanilla_dimensions_refused(self):
        generator = self.original['data']['dimensions']['minecraft:overworld']['generator']
        generator['settings'] = nbtlib.String('custom:terrain')
        self.original.save(self.settings)
        self.assertIn('personnalisé', self.command('--apply', success=False))
        self.assertFalse(self.backup.exists())
        self.assertEqual(self.original, nbtlib.load(self.settings))
        self.dimension = self.dimension.with_name('overworld')
        self.assertIn('dédiée', self.command('--apply', success=False))

    def test_existing_backup_and_symlink_are_never_replaced(self):
        self.backup.write_bytes(b'preserve this backup')
        self.command('--apply', success=False)
        self.assertEqual(self.backup.read_bytes(), b'preserve this backup')
        self.assertEqual(self.original, nbtlib.load(self.settings))
        self.backup.unlink()
        outside = self.settings.rename(self.dimension / 'unrelated.dat')
        self.settings.symlink_to(outside)
        self.command('--apply', success=False)
        self.assertTrue(self.settings.is_symlink())
        self.assertEqual(self.original, nbtlib.load(outside))


if __name__ == '__main__':
    unittest.main()
