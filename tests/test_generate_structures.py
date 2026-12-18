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

# Each workshop keeps the orientation, cellar and furnished annex of its predecessor.
WORKSHOPS = {'baker': 'orchard', 'clockmaker': 'lockdown', 'mariner': 'heath',
             'painter': 'hill', 'potter': 'heath'}
WALLS = {'orchard': 'white_terracotta', 'heath': 'spruce_planks', 'lockdown': 'bricks', 'hill': 'calcite',
         'baker': 'smooth_sandstone', 'clockmaker': 'tuff_bricks', 'mariner': 'cyan_terracotta',
         'painter': 'smooth_quartz', 'potter': 'smooth_red_sandstone'}
MIRRORED = {name for name in WALLS if WORKSHOPS.get(name, name) in ('hill', 'lockdown')}
CROSSWING = {name for name in WALLS if WORKSHOPS.get(name, name) in ('hill', 'heath')}
FIXTURES = {'chest', 'barrel', 'tripwire_hook', 'water_cauldron', 'chiseled_bookshelf',
            'smoker', 'furnace', 'blast_furnace', 'ladder'}


def read(path, *, doors=None, stairs=None, ladders=None, fixtures=None):
    doc = nbtlib.load(path)
    floor = int(doc['city_floor'])
    blocks, loot = {}, {}
    for entry in doc['blocks']:
        x, y, z = map(int, entry['pos'])
        pos = x, y - floor, z
        state = doc['palette'][entry['state']]
        blocks[pos] = state['Name'].removeprefix('minecraft:')
        if fixtures is not None:
            name = blocks[pos]
            if name.endswith(('_bed', '_door')) or name in FIXTURES or name == 'glass_pane' and pos[1] in (2, 7):
                fixtures[pos] = name, dict(state.get('Properties', {}))
        if doors is not None and blocks[pos].endswith('_door'):
            doors[pos] = state['Properties']
        if stairs is not None and blocks[pos].endswith('_stairs'):
            stairs[pos] = state['Properties']['facing']
        if ladders is not None and blocks[pos] == 'ladder':
            ladders[pos] = state['Properties']['facing']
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

    def test_home_doors_have_complete_frames_and_clear_passages(self):
        for name, wall in WALLS.items():
            count = 8 if name in CROSSWING else 6
            with self.subTest(house=name):
                doors = {}
                blocks, _ = read(STRUCTURES / 'houses' / (name + '.nbt'), doors=doors)
                self.assertEqual(blocks[7, 1, 2], 'dark_oak_door')
                self.assertEqual(doors[7, 1, 2]['facing'], 'north')
                for x in (6, 7, 8):
                    for y in (1, 2, 3):
                        if x != 7 or y == 3:
                            self.assertEqual(blocks[x, y, 2], wall, (x, y, 2))
                    for z in (0, 1):
                        for y in (1, 2):
                            self.assertEqual(blocks[x, y, z], 'air')

                # Check both halves, the jambs and the route through every interior door too.
                self.assertEqual(len(doors), count * 2)
                for (x, y, z), state in doors.items():
                    if state['half'] == 'upper':
                        self.assertEqual(doors[x, y - 1, z]['half'], 'lower')
                        continue
                    self.assertEqual(state['half'], 'lower')
                    self.assertEqual(blocks[x, y + 1, z], blocks[x, y, z])
                    self.assertEqual(doors[x, y + 1, z]['half'], 'upper')
                    self.assertEqual(doors[x, y + 1, z]['facing'], state['facing'])
                    self.assertNotEqual(blocks.get((x, y - 1, z), 'air'), 'air')
                    self.assertNotEqual(blocks.get((x, y + 2, z), 'air'), 'air')
                    dx, dz = (1, 0) if state['facing'] in ('north', 'south') else (0, 1)
                    for side in (-1, 1):
                        for h in (y, y + 1):
                            self.assertNotEqual(blocks.get((x + side * dx, h, z + side * dz), 'air'), 'air')
                            self.assertEqual(blocks.get((x + side * dz, h, z + side * dx), 'air'), 'air')

    def test_homes_have_room_loot_and_two_lane_cellar_stairs(self):
        for name in WALLS:
            with self.subTest(house=name):
                blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'))
                rooms = {table for (_, y, _), table in loot.items() if y < 10}
                self.assertEqual(rooms, {'kitchen', 'bedroom', 'bathroom', 'garage',
                                         'survivor' if name in ('lockdown', 'clockmaker') else 'cellar'})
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

    def test_house_flights_have_straight_approaches_and_clear_landings_on_both_lanes(self):
        for name in WALLS:
            with self.subTest(house=name):
                stairs = {}
                blocks, _ = read(STRUCTURES / 'houses' / (name + '.nbt'), stairs=stairs)
                mirror = name in MIRRORED

                def column(x, z, floor):
                    u = 14 - x if mirror else x
                    self.assertNotEqual(blocks.get((u, floor, z), 'air'), 'air', (u, floor, z))
                    for y in range(floor + 1, floor + 4):
                        self.assertEqual(blocks.get((u, y, z), 'air'), 'air', (u, y, z))
                    return u

                for lane in (0, 1):
                    for step in range(1, 6):
                        z = 10 + lane
                        u = column(8 - step, z, step)
                        self.assertEqual(stairs[u, step, z], 'east' if mirror else 'west')
                        u = column(11 + lane, 11 - step, step - 5)
                        self.assertEqual(stairs[u, step - 5, 11 - step], 'north')
                    column(8, 10 + lane, 0)
                    column(2, 10 + lane, 5)
                    column(11 + lane, 11, -5)
                    column(11 + lane, 5, 0)

                # The landing turns towards the two upstairs doors along z=8.
                for x in range(2, 9):
                    column(x, 8, 5)
                column(2, 9, 5)
                for x, z in ((4, 9), (5, 9), (6, 9), (7, 9), (7, 10), (7, 11)):
                    self.assertEqual(blocks[14 - x if mirror else x, 6, z], 'spruce_fence')

    def test_lofts_have_supported_ladders_and_a_walkable_return_from_the_cache(self):
        for name, table, furniture in (('orchard', 'stockpile', 'hay_block'), ('lockdown', 'survivor', 'cartography_table'),
                                       ('heath', 'cellar', 'loom'), ('hill', 'hardware', 'note_block'),
                                       ('baker', 'stockpile', 'smoker'), ('clockmaker', 'survivor', 'waxed_copper_grate'),
                                       ('mariner', 'cellar', 'cartography_table'), ('painter', 'hardware', 'green_wool'),
                                       ('potter', 'cellar', 'orange_glazed_terracotta')):
            with self.subTest(house=name):
                ladders = {}
                blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'), ladders=ladders)
                mirror = name in MIRRORED
                self.assertEqual(ladders, {(6 if mirror else 8, y, 10): 'east' if mirror else 'west'
                                           for y in range(6, 11)})
                if mirror:
                    blocks = {(14 - x, y, z): value for (x, y, z), value in blocks.items()}
                    loot = {(14 - x, y, z): value for (x, y, z), value in loot.items()}
                self.assertEqual({pos: value for pos, value in loot.items() if pos[1] >= 10}, {(3, 11, 6): table})
                self.assertIn(blocks[3, 11, 6], ('chest', 'barrel'))
                self.assertEqual(blocks.get((3, 12, 6), 'air'), 'air')
                self.assertIn(furniture, {block for (_, y, _), block in blocks.items() if y in (11, 12)})
                for y in range(6, 11):
                    self.assertIn(blocks[9, y, 10], (WALLS[name], 'spruce_planks'))
                for z in (8, 9):
                    for y in (6, 7):
                        self.assertEqual(blocks.get((8, y, z), 'air'), 'air')

                # The last rung opens into a recess. Require a clear, two-high
                # route on level boards, including an approach from the side.
                def clear(x, z):
                    return all(blocks.get((x, y, z), 'air') == 'air' for y in (11, 12))

                self.assertTrue(clear(8, 10))
                reached = {(8, 10)}
                pending = list(reached)
                while pending:
                    x, z = pending.pop()
                    for a, b in ((x - 1, z), (x + 1, z), (x, z - 1), (x, z + 1)):
                        if (a, b) not in reached and blocks.get((a, 10, b)) == 'spruce_planks' and clear(a, b):
                            reached.add((a, b))
                            pending.append((a, b))
                self.assertTrue({(9, 10), (8, 9), (7, 10), (8, 11), (4, 6)} <= reached)
                self.assertGreaterEqual(len(reached), 22)

    def test_roof_profiles_preserve_the_plot_and_the_garage_shutter(self):
        for name, landmark, material in (
                ('orchard', (1, 13, 0), 'waxed_weathered_cut_copper_stairs'),
                ('lockdown', (4, 15, 5), 'polished_deepslate'),
                ('heath', (5, 19, 7), 'dark_oak_log'),
                ('hill', (4, 15, 9), 'light_blue_stained_glass'),
                ('baker', (11, 17, 3), 'mud_brick_wall'),
                ('clockmaker', (4, 17, 0), 'waxed_chiseled_copper'),
                ('mariner', (12, 19, 8), 'shroomlight'),
                ('painter', (4, 15, 7), 'light_blue_stained_glass'),
                ('potter', (5, 20, 7), 'waxed_chiseled_copper')):
            with self.subTest(house=name):
                path = STRUCTURES / 'houses' / (name + '.nbt')
                width, height, depth = nbtlib.load(path)['size']
                self.assertEqual((width, depth), (15, 14))
                self.assertLessEqual(height, 32)
                blocks, _ = read(path)
                if name in MIRRORED:
                    blocks = {(14 - x, y, z): value for (x, y, z), value in blocks.items()}
                self.assertEqual(blocks[landmark], material)
                front = 4 if name in CROSSWING else 1
                self.assertEqual({(x, z) for (x, y, z), block in blocks.items()
                                  if y == 1 and z in (1, 4) and block == 'iron_block'},
                                 {(x, front) for x in (10, 11, 12)})

    def test_residents_have_distinct_workspaces_without_moving_wake_or_loot_points(self):
        for name, signature in (('orchard', 'composter'), ('lockdown', 'cartography_table'),
                                ('heath', 'loom'), ('hill', 'note_block'),
                                ('baker', 'cake'), ('clockmaker', 'grindstone'), ('mariner', 'cartography_table'),
                                ('painter', 'white_wool'), ('potter', 'cyan_glazed_terracotta')):
            with self.subTest(house=name):
                blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'))
                # Compare the same rooms on either side of the mirrored façades.
                if name in MIRRORED:
                    blocks = {(14 - x, y, z): value for (x, y, z), value in blocks.items()}
                    loot = {(14 - x, y, z): value for (x, y, z), value in loot.items()}
                room = {b for (x, y, z), b in blocks.items() if 2 <= x <= 5 and 1 <= y <= 4 and 3 <= z <= 6}
                self.assertIn(signature, room)
                self.assertEqual(loot[2, 1, 8], 'kitchen')
                self.assertEqual(loot[4, 6, 3], 'bedroom')
                self.assertEqual(loot[8, 6, 5], 'bathroom')
                self.assertEqual(loot[10, 1, 6], 'garage')
                self.assertEqual(loot[3, -4, 11], 'survivor' if name in ('lockdown', 'clockmaker') else 'cellar')
                beds = {(2, 6, 3), (2, 6, 4)}
                if name in CROSSWING:
                    beds.update({(12, 6, 6), (12, 6, 7)})
                    self.assertEqual(loot[10, 6, 6], 'bedroom')
                self.assertEqual({pos for pos, b in blocks.items() if b.endswith('_bed')}, beds)
                for x, y, z in beds:
                    for dy in (1, 2):
                        self.assertEqual(blocks.get((x, y + dy, z), 'air'), 'air')
                for x in range(3, 8):
                    for y in (1, 2):
                        self.assertIn(blocks.get((x, y, 6), 'air'), ('air', 'red_carpet'))

    def test_workshops_keep_existing_fixtures_and_all_optional_cellar_reserves(self):
        self.assertEqual({path.stem for path in (STRUCTURES / 'houses').glob('*.nbt')}, set(WALLS))
        for name, previous in WORKSHOPS.items():
            with self.subTest(house=name):
                old, new = {}, {}
                _, original_loot = read(STRUCTURES / 'houses' / (previous + '.nbt'), fixtures=old)
                blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'), fixtures=new)
                self.assertEqual(loot, original_loot)
                self.assertEqual(new, old)
                # CellarStock places these in plot space even in mirrored houses.
                for x, z in ((4, 3), (4, 7), (5, 8), (9, 8)):
                    self.assertEqual(blocks[x, -4, z], 'air')
                for x, y, z in loot:
                    if blocks[x, y, z] == 'chest':
                        self.assertEqual(blocks.get((x, y + 1, z), 'air'), 'air')

    def test_workshop_floors_are_walkable_without_climbing_furniture(self):
        # Check each landing independently, including cellars with the full optional stock.
        for name in WORKSHOPS:
            blocks, loot = read(STRUCTURES / 'houses' / (name + '.nbt'))
            for x, z in ((4, 3), (4, 7), (5, 8), (9, 8)):
                blocks[x, -4, z] = 'barrel'
                loot[x, -4, z] = 'stockpile'

            def column(x):
                return 14 - x if name in MIRRORED else x

            def neighbours(x, z):
                return ((x - 1, z), (x + 1, z), (x, z - 1), (x, z + 1))

            def passable(x, y, z):
                block = blocks.get((x, y, z), 'air')
                return block == 'air' or block.endswith(('_door', '_carpet'))

            for y, start in ((1, (7, 0)), (-4, (column(11), 11)), (6, (column(2), 10))):
                with self.subTest(house=name, level=y):
                    reached = {start}
                    pending = [start]
                    while pending:
                        for x, z in neighbours(*pending.pop()):
                            if (x, z) not in reached and blocks.get((x, y - 1, z), 'air') != 'air' and (
                                    passable(x, y, z) and passable(x, y + 1, z)):
                                reached.add((x, z))
                                pending.append((x, z))
                    if y == 1:
                        self.assertTrue({(column(8), 10), (column(11), 5)} <= reached)
                    for (x, height, z), block in blocks.items():
                        if height == y and ((x, y, z) in loot or block == 'water_cauldron' or block.endswith('_bed')):
                            self.assertTrue(reached.intersection(neighbours(x, z)), (x, y, z, block))

    def test_service_pumps_and_secured_wings(self):
        blocks, _ = read(STRUCTURES / 'gasstation/forecourt.nbt')
        pumps = {(x, y, z) for (x, y, z), name in blocks.items() if name == 'iron_block'
                 and blocks.get((x, y + 1, z)) == 'andesite_wall'}
        self.assertEqual(pumps, {(7, 1, 9), (11, 1, 9), (15, 1, 9)})
        for name, x in (('police/watch', 16), ('hospital/emergency', 24)):
            blocks, _ = read(STRUCTURES / (name + '.nbt'))
            self.assertEqual({pos for pos, block in blocks.items() if block == 'iron_door'},
                             {(x, 1, 10), (x, 2, 10)})

    def test_exterior_windows_are_recognized_by_siege_and_barricade_rules(self):
        # Local facade bounds from CityRenovator. Frame rotates them together with the NBT.
        for folder, left, right, front, back, entry, levels in (
                ('hospital', 0, 32, 0, 28, 16, (2, 7, 12)), ('police', 0, 20, 0, 13, 10, (2,)),
                ('houses', 1, 13, 2, 12, 7, (2, 7)), ('firestation', 0, 28, 4, 24, 14, (2, 9)),
                ('shops', 0, 30, 6, 24, 16, (2,)), ('gasstation', 0, 34, 21, 34, 27, (2,))):
            for path in (STRUCTURES / folder).glob('*.nbt'):
                blocks, _ = read(path)
                for y in levels:
                    with self.subTest(model=path.stem, level=y):
                        facade = [(x, y, z) for x in range(left + 1, right) for z in (front, back)
                                  if z != front or abs(x - entry) > 1]
                        facade.extend((x, y, z) for x in (left, right) for z in range(front + 1, back))
                        self.assertIn('glass_pane', {blocks.get(p) for p in facade})

    def test_hospital_cross_is_backlit_without_blocking_the_lobby_or_pad(self):
        blocks, _ = read(STRUCTURES / 'hospital/emergency.nbt')
        cross = {(16 + i, 11, 0) for i in range(-2, 3)} | {(16, 11 + i, 0) for i in range(-2, 3)}
        self.assertEqual({p for p, block in blocks.items() if block == 'red_stained_glass'}, cross)
        for x, y, z in cross:
            self.assertEqual(blocks[x, y, z + 1], 'shroomlight')
        for y in (1, 2, 3):
            for x in range(9, 18):
                self.assertEqual(blocks[x, y, 2], 'air', 'Access to service stairs')
            for x in (15, 16, 17):
                for z in range(4):
                    self.assertEqual(blocks[x, y, z], 'air', 'Main entrance')
        for x in range(8, 25):
            for z in range(6, 23):
                self.assertNotEqual(blocks.get((x, 15, z), 'air'), 'air')
                for y in (16, 17):
                    self.assertEqual(blocks.get((x, y, z), 'air'), 'air', 'Landing pad')

    def test_ruined_corners_open_to_the_sky_and_keep_the_floor_below(self):
        for name, right, floor, front in (('hospital/emergency', 32, 10, 0),
                                          ('firestation/ladder', 28, 7, 5)):
            with self.subTest(model=name):
                blocks, _ = read(STRUCTURES / (name + '.nbt'))
                self.assertEqual(blocks[right, floor + 4, front], 'iron_bars')
                self.assertNotEqual(blocks.get((right - 1, floor, front + 1), 'air'), 'air')
                for y in range(floor + 1, floor + 7):
                    self.assertEqual(blocks[right - 1, y, front + 1], 'air')

    def test_foliage_survives_without_logs_and_vines_have_support_and_mature_tips(self):
        overgrown = set()
        for path in STRUCTURES.glob('*/*.nbt'):
            doc = nbtlib.load(path)
            for state in doc['palette']:
                if state['Name'] == 'minecraft:azalea_leaves':
                    self.assertEqual(state['Properties']['persistent'], 'true', path)
                if state['Name'] == 'minecraft:cave_vines':
                    self.assertEqual(state['Properties']['age'], '25', path)
                    overgrown.add(path.parent.name)
            blocks, _ = read(path)
            for (x, y, z), block in blocks.items():
                if block in ('cave_vines', 'cave_vines_plant'):
                    self.assertIn(blocks.get((x, y + 1, z)), ('moss_block', 'cave_vines_plant'), path)
                if block == 'cave_vines_plant':
                    self.assertIn(blocks.get((x, y - 1, z)), ('cave_vines', 'cave_vines_plant'), path)
        self.assertTrue({'houses', 'shops', 'firestation', 'hospital', 'gasstation', 'police'} <= overgrown)

    def test_cells_match_the_two_custody_spawn_points(self):
        blocks, _ = read(STRUCTURES / 'police/watch.nbt')
        for x in (2, 6):
            self.assertEqual(blocks[x, 0, 14], 'polished_andesite')
            for h in (1, 2):
                self.assertEqual(blocks.get((x, h, 14), 'air'), 'air')
                self.assertEqual(blocks[x, h, 12], 'iron_bars')
