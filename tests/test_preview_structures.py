"""Check the offline atlas without installing Paper in the website job."""
import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest


ROOT = Path(__file__).resolve().parents[1]
SCRIPT = ROOT / 'scripts/preview_structures.py'


def atlas(*args, variable='models'):
    with tempfile.TemporaryDirectory() as work:
        path = Path(work) / 'atlas.html'
        subprocess.run([sys.executable, SCRIPT, '--out', path, *args], check=True, capture_output=True)
        data = path.read_text(encoding='utf-8').split(f'const {variable}=', 1)[1]
        return json.JSONDecoder().raw_decode(data)[0]


class PreviewTests(unittest.TestCase):
    def test_java_interiors_can_be_compared_in_the_same_shell(self):
        catalog = atlas(variable='interiors')
        self.assertEqual(set(catalog), {'houses', 'flats'})
        for kind, rooms in catalog.items():
            houses = kind == 'houses'
            self.assertEqual(len(rooms), 20)
            self.assertEqual(len({room['name'] for room in rooms}), 20)
            self.assertEqual(len({room['seed'] for room in rooms}), 20)
            signatures = set()
            for room in rooms:
                with self.subTest(kind=kind, room=room['name']):
                    cells, palette = room['blocks'], room['palette']
                    self.assertEqual((room['w'], room['d']), (15, 14) if houses else (6, 15))
                    self.assertTrue(all(0 <= x < room['w'] and 0 <= z < room['d'] and
                                        0 <= y <= room['h'] and 0 <= i < len(palette)
                                        for x, y, z, i, *_ in cells))
                    self.assertEqual(len({tuple(cell[:3]) for cell in cells}), len(cells))
                    self.assertEqual([y for x, y, z, i, *_ in cells if palette[i][0].endswith('_bed')],
                                     [6, 6] if houses else [1, 1])
                    self.assertCountEqual([tuple(cell[:3] + cell[4:]) for cell in cells if len(cell) == 5],
                                          [(2, 1, 8, 'Cuisine'), (4, 6, 3, 'Chambre'), (8, 6, 5, 'Salle de bains'),
                                           (10, 1, 6, 'Atelier mécanique')] if houses else
                                          [(1, 1, 1, 'Cuisine'), (2, 1, 13, 'Chambre'), (4, 1, 11, 'Salle de bains')])
                    # Ignore names, floors and palette order. Compare actual ground-floor furnishing.
                    signatures.add(frozenset((x, z, palette[i][0]) for x, y, z, i, *_ in cells if y == 1))
            self.assertEqual(len(signatures), 20)

    def test_java_examples_include_the_completed_balconies_roofs_and_both_flats(self):
        plots = [m for m in atlas() if m['file'].startswith('apartments/')]
        self.assertEqual(len(plots), 9)
        self.assertEqual(len({m['seed'] for m in plots}), 9)
        for plot in plots:
            with self.subTest(plot=plot['name']):
                palette = plot['palette']
                cells = plot['blocks']
                self.assertEqual(len({tuple(cell[:3]) for cell in cells}), len(cells))
                self.assertTrue(all(0 <= x < plot['w'] and 0 <= z < plot['d'] and
                                    plot['low'] <= y <= plot['h'] and 0 <= i < len(palette)
                                    for x, y, z, i, *_ in cells))
                self.assertTrue(any(z == 0 and y > 3 for x, y, z, *_ in cells))
                self.assertGreater(plot['h'], 22)
                self.assertTrue(any(y < 0 and label for x, y, z, i, *label in cells))
                for level in range(5):
                    row = [cell for cell in cells if cell[1] == level * 4 + 1]
                    self.assertCountEqual([c[4] for c in row if len(c) == 5],
                                          ['Cuisine', 'Chambre', 'Salle de bains'] * 2)
                    self.assertEqual(sum(palette[c[3]][0].endswith('_bed') for c in row), 4)

    def test_custom_source_only_contains_its_own_models(self):
        with tempfile.TemporaryDirectory() as work:
            folder = Path(work) / 'houses'
            folder.mkdir()
            shutil.copyfile(ROOT / 'apocalypse/src/main/resources/structures/houses/heath.nbt', folder / 'custom.nbt')
            self.assertEqual([m['file'] for m in atlas('--source', work)], ['houses/custom.nbt'])
            self.assertEqual(atlas('--source', work, variable='interiors'), {})
