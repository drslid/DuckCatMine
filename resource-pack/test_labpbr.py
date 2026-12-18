"""Verify LabPBR pixel conventions and the actual texture pairs served by the panel."""
import json
from pathlib import Path
import struct
import tempfile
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

    def test_disconnected_uv_islands_have_independent_highlights_and_relief(self):
        gap = (255, 0, 0, 0)
        dark, light = (12, 12, 12, 255), (230, 230, 230, 255)
        first = [dark, (18, 18, 18, 255), gap, light, light] * 5
        second = [dark, (18, 18, 18, 255), gap, dark, light] * 5
        # A change in the right cutout must not shift the median, height or
        # orientation on the left, even at the boundary between two rows.
        a = labpbr.maps(first, labpbr.PAINT)
        b = labpbr.maps(second, labpbr.PAINT)
        for i in range(len(first)):
            if i % 5 < 3:
                self.assertEqual((a[0][i], a[1][i]), (b[0][i], b[1][i]))
            else:
                self.assertEqual(a[0][i], (128, 128, 255, 255))
        self.assertNotEqual(a[0], b[0])

    def test_wet_film_follows_the_skin_and_front_face_instead_of_coating_the_whole_model(self):
        with tempfile.TemporaryDirectory() as tmp:
            path = Path(tmp) / 'skin.png'
            for index, (kind, (_, base, eye)) in enumerate(build.ROSTER.items()):
                if kind == 'resonant':
                    continue  # The mineral rig has its own materials and no skin or eyes.
                with self.subTest(kind=kind):
                    skin = build.texture(path, base, eye, index*71, kind=kind)
                    _, spec = labpbr.maps(skin, creatures.creature_material('skin'))
                    wet = [s for s in spec if s[0] > 160]
                    self.assertTrue(len(spec) // 20 < len(wet) < len(spec) // 3)
                    self.assertTrue(all(s[1] == 5 and s[2] > 65 for s in wet))
                    face = build.texture(path, base, eye, index*71, True, kind=kind)
                    _, spec = labpbr.maps(face, creatures.creature_material('face'))
                    eye_gloss = spec[9*32+8][0]
                    socket_gloss = spec[7*32+6][0]
                    tooth_gloss = spec[(18 if kind == 'smiler' else 19)*32+8][0]
                    self.assertLess(socket_gloss, 50)
                    self.assertTrue(120 < tooth_gloss < eye_gloss)
                    self.assertGreater(eye_gloss, 200)
                    self.assertTrue(all(s[1] < 230 and s[3] == 255 for s in spec))
                    _, blood = labpbr.maps(build.blood(path, index*31), creatures.creature_material('blood'))
                    self.assertTrue(any(s[0] < 100 and s[2] > 0 for s in blood))
                    self.assertTrue(any(s[0] > 190 and s[2] == 0 for s in blood))

    def test_resonant_forks_are_copper_but_the_eyeless_mask_and_crystals_are_dielectric(self):
        _, basalt, seam = build.ROSTER['resonant']
        pixels = creatures.resonant_textures(basalt, seam)
        materials = creatures.RESONANT_MATERIALS
        self.assertEqual(set(pixels), set(materials))
        self.assertEqual({key for key, mat in materials.items() if mat.f0 >= 230}, {'copper'})
        self.assertEqual(materials['copper'].f0, 234)
        head = creatures.geometry('resonant', build.box)['head']
        names = {face['texture'] for cube in head for face in cube['faces'].values()}
        self.assertTrue({'#mask', '#copper', '#crystal'} <= names)
        self.assertTrue(names.isdisjoint({'#eye', '#skin', '#face'}))

    def test_vehicle_coatings_and_tread_depth(self):
        self.assertEqual(set(vehicles.TRIM), set(vehicles.TRIM_MATERIALS))
        self.assertEqual(vehicles.TRIM_MATERIALS['light_gray'].f0, 232)
        for color, base in vehicles.PAINTS.items():
            albedo = vehicles.pixels(base, labpbr.PAINT, f'item/vehicles/{color}_paint')
            _, paint = labpbr.maps(albedo, labpbr.PAINT)
            self.assertLess(paint[0][0], 100)  # exposed primer
            self.assertGreater(paint[16*32+16][0], 150)
            self.assertTrue(all(s[1] < 230 and s[2] <= 64 for s in paint))
        tyre = vehicles.pixels((33, 34, 36), labpbr.RUBBER, 'item/vehicles/black_rubber')
        normals, spec = labpbr.maps(tyre, labpbr.RUBBER)
        grooves = [s[0] < 40 for s in spec]
        self.assertEqual(grooves, grooves[8*32:] + grooves[:8*32])
        self.assertEqual(grooves[::32], grooves[31::32])
        self.assertLess(max(n[3] for n, low in zip(normals, grooves) if low),
                        min(n[3] for n, low in zip(normals, grooves) if not low))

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
            for color, material in vehicles.TRIM_MATERIALS.items():
                expected[f'vehicles/{color}_metal'] = material
            expected['vehicles/black_rubber'] = labpbr.RUBBER
            for kind in build.ROSTER:
                materials = creatures.RESONANT_MATERIALS if kind == 'resonant' else creatures.MATERIALS
                for key, mat in materials.items():
                    expected[f'horror/{kind}_{key}'] = mat
            for name in archive.namelist():
                if not name.startswith('assets/duckcatmine/models/item/') or not name.endswith('.json'):
                    continue
                model = json.loads(archive.read(name))
                for cube in model.get('elements', []):
                    self.assertFalse(cube.get('light_emission'), name)
                    for face in cube['faces'].values():
                        key = face['texture'].removeprefix('#')
                        ref = model['textures'][key].removeprefix('duckcatmine:item/')
                        self.assertIn(ref, expected)
                        self.assertTrue(all(0 <= v <= 16 for v in face['uv']), name)
            item_root = 'assets/duckcatmine/textures/item/'
            sidecars = {name[len(item_root):] for name in archive.namelist()
                        if name.startswith(item_root) and name.endswith(('_n.png', '_s.png'))}
            self.assertEqual(sidecars, {stem + suffix for stem in expected for suffix in ('_n.png', '_s.png')})
            for stem, mat in expected.items():
                with self.subTest(texture=stem):
                    normal, specular = labpbr.maps(read(stem), mat)
                    self.assertEqual(read(stem + '_n'), normal)
                    self.assertEqual(read(stem + '_s'), specular)
                    self.assertTrue(any(n[:2] != (128, 128) for n in normal))
                    self.assertEqual(max(n[3] for n in normal), 255)
                    self.assertTrue(all((2*r-255)**2 + (2*g-255)**2 <= 255**2 and ao > 0 and h > 0
                                        for r, g, ao, h in normal))
                    self.assertTrue(all(s[3] == 255 for s in specular))


if __name__ == '__main__':
    unittest.main()
