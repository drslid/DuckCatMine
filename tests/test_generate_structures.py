"""Cross-check authored structures against shipped NBT and fixed gameplay landmarks."""

import gzip
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest

import nbtlib


ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / 'scripts/generate_structures.py'
STRUCTURES = ROOT / 'apocalypse/src/main/resources/structures'


def read(path):
    doc = nbtlib.load(path)
    floor = int(doc['city_floor'])
    blocks, loot = {}, {}
    for entry in doc['blocks']:
        x, y, z = map(int, entry['pos'])
        pos = x, y - floor, z
        blocks[pos] = doc['palette'][entry['state']]['Name'].removeprefix('minecraft:')
        if 'city_loot' in entry:
            loot[pos] = str(entry['city_loot'])
    return blocks, loot


class GeneratedStructuresTests(unittest.TestCase):
    def test_offline_atlas_matches_the_shipped_library(self):
        with tempfile.TemporaryDirectory() as work:
            output = Path(work) / 'atlas.html'
            subprocess.run([sys.executable, str(ROOT / 'scripts/preview_structures.py'),
                            '--out', str(output)], check=True, capture_output=True)
            self.assertEqual((ROOT / 'site/public/atlas-structures.html').read_bytes(), output.read_bytes())
            self.assertNotIn(b'/*MODELS*/', output.read_bytes())

    def test_generator_reproduces_shipped_nbt_without_touching_custom_files(self):
        with tempfile.TemporaryDirectory() as output:
            target = Path(output)
            custom = target / 'houses' / 'local.schem'
            custom.parent.mkdir()
            custom.write_bytes(b'local')
            subprocess.run([sys.executable, SCRIPT, '--out', target], check=True, stdout=subprocess.PIPE)
            self.assertEqual(custom.read_bytes(), b'local')
            folders = set()
            for model in target.rglob('*.nbt'):
                folders.add(model.parent.name)
                shipped = STRUCTURES / model.relative_to(target)
                # The gzip platform flag can differ between CI and a local workstation.
                self.assertEqual(gzip.decompress(model.read_bytes()), gzip.decompress(shipped.read_bytes()), model)
                doc = nbtlib.load(model)
                self.assertEqual(doc['DataVersion'], 5136)
                self.assertFalse(doc['entities'])
                self.assertFalse(any('nbt' in row for row in doc['blocks']))
            self.assertEqual(folders, {'houses', 'shops', 'firestation', 'military', 'subway',
                                       'police', 'hospital', 'gasstation', 'wrecks'})

    def test_homes_have_room_loot_and_two_lane_cellar_stairs(self):
        for name in ('orchard', 'heath', 'hill', 'lockdown'):
            with self.subTest(house=name):
                blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'))
                self.assertEqual(set(loot.values()), {'kitchen', 'bedroom', 'bathroom', 'garage',
                                                       'survivor' if name == 'lockdown' else 'cellar'})
                cellar = [pos for pos in loot if pos[1] < 0]
                self.assertEqual(len(cellar), 1)
                self.assertEqual(cellar[0][1], -4)
                for y in range(-4, 1):
                    steps = [(u, v) for (u, h, v), block in blocks.items()
                             if h == y and block == 'polished_andesite_stairs']
                    self.assertEqual(len(steps), 2)
                    self.assertEqual(abs(steps[0][0] - steps[1][0]), 1)
                    for x, z in steps:
                        self.assertEqual(z, 6 - y)
                        for dy in (1, 2, 3):
                            self.assertEqual(blocks[x, y + dy, z], 'air')

    def test_service_pumps_and_secured_wings(self):
        blocks, _ = read(STRUCTURES / 'gasstation/forecourt.nbt')
        pumps = {(x, y, z) for (x, y, z), name in blocks.items() if name == 'iron_block'
                 and blocks.get((x, y + 1, z)) == 'andesite_wall'}
        self.assertEqual(pumps, {(7, 1, 9), (11, 1, 9), (15, 1, 9)})
        for name, x in (('police/watch', 16), ('hospital/emergency', 24)):
            blocks, _ = read(STRUCTURES / (name + '.nbt'))
            self.assertEqual({pos for pos, block in blocks.items() if block == 'iron_door'},
                             {(x, 1, 10), (x, 2, 10)})

    def test_cells_match_the_two_custody_spawn_points(self):
        blocks, _ = read(STRUCTURES / 'police/watch.nbt')
        for x in (2, 6):
            self.assertEqual(blocks[x, 0, 14], 'polished_andesite')
            for h in (1, 2):
                self.assertEqual(blocks.get((x, h, 14), 'air'), 'air')
                self.assertEqual(blocks[x, h, 12], 'iron_bars')
