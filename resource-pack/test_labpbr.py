"""Verify LabPBR pixel conventions and the actual texture pairs served by the panel."""
import json
from pathlib import Path
import struct
import unittest
import zipfile
import zlib

import build
import creatures
import labpbr
import vehicles
import weapons


class LabPBRTest(unittest.TestCase):
    def test_directx_normals_follow_relief_without_emission(self):
        dark, light = (15, 15, 15, 255), (220, 220, 220, 255)
        patch = [dark] * 25
        patch[12] = light
        normals, specular = labpbr.maps(patch, labpbr.METAL)
        # A raised centre faces left on its left edge and up on its upper edge.
        self.assertLess(normals[11][0], 128)
        self.assertGreater(normals[13][0], 128)
        self.assertLess(normals[7][1], 128)
        self.assertGreater(normals[17][1], 128)
        self.assertEqual(normals[12], (128, 128, 255, 255))
        self.assertLess(normals[11][2], 255)
        self.assertLess(normals[11][3], normals[12][3])
        self.assertGreater(normals[11][3], 0)
        self.assertEqual({s[1:] for s in specular}, {(230, 0, 255)})

    def test_transparency_does_not_create_bevels_or_reflections(self):
        flat = [(60, 90, 110, 255)] * 9
        flat[4] = (255, 0, 0, 0)
        normal, specular = labpbr.maps(flat, labpbr.GLASS)
        self.assertEqual(set(normal), {(128, 128, 255, 255)})
        self.assertEqual(specular[4], (0, 0, 0, 255))
        with self.assertRaises(ValueError):
            labpbr.maps(flat[:-1], labpbr.METAL)

    def test_materials_distinguish_metal_paint_wet_tissue_and_fabric(self):
        self.assertEqual(set(weapons.MATERIALS), set(weapons.PALETTE))
        self.assertEqual(set(creatures.MATERIALS), set(build.TEXTURE_KEYS))
        metallic = {key for key, mat in weapons.MATERIALS.items() if mat.f0 >= 230}
        self.assertEqual(metallic, {'metal', 'dark', 'brass'})
        self.assertTrue(all(mat.f0 < 230 for mat in creatures.MATERIALS.values()))
        cloth = creatures.creature_material('cloth')
        for key in ('skin', 'face', 'eye', 'wound', 'blood'):
            self.assertGreater(creatures.creature_material(key).smoothness, cloth.smoothness)

    def test_bundled_sidecars_match_each_albedo_and_its_material(self):
        packs = Path(__file__).resolve().parents[1] / 'admin/public/packs'
        filename = json.loads((packs / 'manifest.json').read_text(encoding='utf-8'))['filename']
        with zipfile.ZipFile(packs / filename) as archive:
            def read(stem):
                # The pack writer uses RGBA8 and one IDAT with unfiltered rows.
                data = archive.read(f'assets/duckcatmine/textures/item/{stem}.png')
                self.assertEqual(data[16:26], struct.pack('>IIBB', 32, 32, 8, 6))
                self.assertEqual(data[37:41], b'IDAT')
                raw = zlib.decompress(data[41:41 + int.from_bytes(data[33:37], 'big')])
                self.assertEqual(raw[::129], bytes(32))
                return [px for y in range(32) for px in struct.iter_unpack('4B', raw[y*129+1:(y+1)*129])]

            expected = {f'weapons/{key}': mat for key, mat in weapons.MATERIALS.items()}
            for color in vehicles.PAINTS:
                expected[f'vehicles/{color}_paint'] = labpbr.PAINT
            for color in vehicles.TRIM:
                expected[f'vehicles/{color}_metal'] = labpbr.METAL
            expected['vehicles/black_rubber'] = labpbr.RUBBER
            for kind in build.ROSTER:
                for key, mat in creatures.MATERIALS.items():
                    expected[f'horror/{kind}_{key}'] = mat
                for part in build.geometry(kind, build.box):
                    model = json.loads(archive.read(f'assets/duckcatmine/models/item/{kind}_{part}.json'))
                    self.assertFalse(any(cube.get('light_emission') for cube in model['elements']))
            for stem, mat in expected.items():
                with self.subTest(texture=stem):
                    normal, specular = labpbr.maps(read(stem), mat)
                    self.assertEqual(read(stem + '_n'), normal)
                    self.assertEqual(read(stem + '_s'), specular)
                    self.assertTrue(any(n[:2] != (128, 128) for n in normal))
                    self.assertTrue(all(s[3] == 255 for s in specular))


if __name__ == '__main__':
    unittest.main()
