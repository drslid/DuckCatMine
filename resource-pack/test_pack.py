"""Validate the exact bundled assets without running Minecraft or external tools."""
from pathlib import Path
import base64,hashlib,json,tempfile,unittest,zipfile,zlib

import blockbench
import build
import furniture
import motors
import vehicles
from test_labpbr import LabPBRTest  # Include sidecar tests in the existing CI entry point.

ROOT=Path(__file__).resolve().parent.parent
class PackTest(unittest.TestCase):
    def test_household_display_models_share_one_dispatcher_and_fit_the_reserved_space(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text())
        self.assertIs(manifest['furniture'], True)
        self.assertIs(manifest['lounge'], True)
        expected = {'microwave', 'toaster', 'coffee', 'dishes', 'bin', 'sink',
                    'sink_hook', 'toilet', 'shower', 'bedside', 'radio', 'tv', 'table', 'sofa'}
        with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(root / manifest['filename']) as pack:
            assets = Path(tmp) / 'assets/duckcatmine'
            furniture.build_furniture(assets, build.box, build.write_json)
            for path in assets.rglob('*.json'):
                self.assertEqual(pack.read(path.relative_to(tmp).as_posix()), path.read_bytes())
            selector = json.loads(pack.read('assets/duckcatmine/items/home.json'))['model']
            self.assertEqual(selector['type'], 'minecraft:select')
            self.assertEqual(selector['property'], 'minecraft:custom_model_data')
            self.assertEqual(selector['index'], 0)
            self.assertEqual(selector['fallback'], {'type': 'minecraft:empty'})
            self.assertCountEqual([c['when'] for c in selector['cases']], ['duckcatmine:' + k for k in expected])
            for case in selector['cases']:
                key = case['when'].removeprefix('duckcatmine:')
                with self.subTest(key=key):
                    model = case['model']
                    self.assertEqual(model['type'], 'minecraft:model')
                    self.assertEqual(model['model'], 'duckcatmine:item/home/' + key)
                    mesh = json.loads(pack.read(f'assets/duckcatmine/models/item/home/{key}.json'))
                    parts = mesh['elements']
                    self.assertLessEqual(len(parts), 32)
                    # The shower display sits half a block up. Other displays sit on the surface.
                    floor = 0 if key == 'shower' else 8
                    ceiling = floor + {'shower': 32, 'toilet': 20}.get(key, 16)
                    self.assertEqual(min(p['from'][1] for p in parts), floor)
                    for part in parts:
                        for lo, hi, low, high in zip(part['from'], part['to'], [0, floor, 0], [16, ceiling, 16]):
                            self.assertTrue(low <= lo < hi <= high <= 32)
                    indicators = [(side, face['tintindex']) for part in parts
                                  for side, face in part['faces'].items() if 'tintindex' in face]
                    if key in {'microwave', 'toaster', 'coffee'}:
                        self.assertEqual(indicators, [('south', 0)])
                        self.assertEqual(model['tints'], [
                            {'type': 'minecraft:custom_model_data', 'index': 0, 'default': 0x303030}])
                    else:
                        self.assertEqual(indicators, [])
                        self.assertNotIn('tints', model)

    def test_lounge_and_sanitary_fittings_face_the_room(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text())
        with zipfile.ZipFile(root / manifest['filename']) as pack:
            def elements(name):
                return json.loads(pack.read(f'assets/duckcatmine/models/item/home/{name}.json'))['elements']

            # The wall lies along Z=0 and the interaction side faces +Z, before client rotation.
            wc = elements('toilet')
            cistern = next(p for p in wc if p['to'][1] - p['from'][1] >= 9)
            self.assertLessEqual(cistern['from'][2], .1)
            self.assertLessEqual(cistern['to'][2], 4)
            tv = elements('tv')
            screen = next(p for p in tv if p['faces']['south']['texture'] == '#screen')
            self.assertLessEqual(screen['to'][2], 4)
            self.assertGreater(screen['to'][0] - screen['from'][0], 14)
            self.assertTrue(all('light_emission' not in p for p in tv))
            # The player sits at half a block. Adjacent cushions meet without an arm rest.
            sofa = elements('sofa')
            seat = next(p for p in sofa if p['to'][1] == 8 + 8)
            self.assertGreater(seat['to'][0] - seat['from'][0], 15)
            self.assertGreater(seat['to'][2], 14)
            self.assertTrue(all(p['to'][2] < 8 for p in sofa if p['to'][1] > 16))
            self.assertTrue(any(p['from'][2] < .1 and p['to'][1] > 22 for p in sofa))
            table = elements('table')
            top = max(table, key=lambda p: p['to'][0] - p['from'][0])
            self.assertLessEqual(top['to'][1] - 8, 9)
            self.assertTrue(any(p['from'][1] == top['to'][1] for p in table))

    def test_editable_models_recover_authored_geometry_from_bundled_pack(self):
        rigs = json.loads(blockbench.RIGS.read_text(encoding='utf-8'))
        with tempfile.TemporaryDirectory() as tmp:
            target = Path(tmp) / 'models.zip'
            blockbench.export(target)
            with self.assertRaises(FileExistsError):
                blockbench.export(target)
            with zipfile.ZipFile(target) as archive, zipfile.ZipFile(ROOT / 'docs/modeles/ground-zero-blockbench.zip') as published:
                self.assertEqual(set(archive.namelist()), {'LICENSE.txt'} | {f'{k}.bbmodel' for k in build.ROSTER})
                self.assertEqual(archive.namelist(), published.namelist())
                for entry in archive.namelist():
                    self.assertTrue(archive.read(entry) == published.read(entry), f'Stale Blockbench export: {entry}')
                for kind in build.ROSTER:
                    model = json.loads(archive.read(f'{kind}.bbmodel'))
                    parts = build.geometry(kind, build.box)
                    groups = {g['name']: g for g in model['groups']}
                    self.assertEqual(list(parts), rigs['parts'])
                    self.assertEqual(list(groups), rigs['parts'])
                    hierarchy = {g['uuid']: g['children'] for g in model['outliner']}
                    cubes = {c['uuid']: c for c in model['elements']}
                    self.assertEqual(set(groups), set(parts))
                    self.assertEqual(len(cubes), len(model['elements']))
                    textures = model['textures']
                    for tex in textures:
                        prefix, data = tex['source'].split(',')
                        self.assertEqual(prefix, 'data:image/png;base64')
                        self.assertTrue(base64.b64decode(data, validate=True).startswith(b'\x89PNG'))
                    for name, original in parts.items():
                        group = groups[name]
                        pivot = rigs['models'][kind]['pivots'][name]
                        self.assertEqual(group['origin'], [pivot[0]-8, pivot[1], pivot[2]-8])
                        children = hierarchy[group['uuid']]
                        self.assertEqual(len(children), len(original))
                        for key, box in zip(children, original):
                            cube = cubes.pop(key)
                            for corner in ('from', 'to'):
                                x, y, z = box[corner]
                                for got, expected in zip(cube[corner], (x-8, y, z-8)):
                                    self.assertAlmostEqual(got, expected, places=4)
                            self.assertEqual(set(cube['faces']), set(box['faces']))
                            for side, face in cube['faces'].items():
                                original_face = box['faces'][side]
                                texture = kind + '_' + original_face['texture'][1:] + '.png'
                                self.assertEqual(textures[face['texture']]['name'], texture)
                                self.assertEqual(face['uv'], [v*2 for v in original_face['uv']])
                    self.assertFalse(cubes)

    def test_bite_keeps_the_same_survivor(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text(encoding='utf-8'))
        with zipfile.ZipFile(root / manifest['filename']) as archive:
            def rows(name):
                # build.png writes one IDAT with unfiltered rows of 64 RGBA pixels.
                data = archive.read(f'assets/duckcatmine/textures/entity/survivor/{name}.png')
                self.assertEqual(data[37:41], b'IDAT')
                raw = zlib.decompress(data[41:41 + int.from_bytes(data[33:37], 'big')])
                self.assertEqual(len(raw), 64 * 257)
                self.assertEqual(raw[::257], bytes(64))
                return [raw[i + 1:i + 257] for i in range(0, len(raw), 257)]

            for role in ('engineer', 'scientist', 'guard', 'explorer'):
                with self.subTest(role=role):
                    healthy, bitten = rows(role), rows(role + '_infected')
                    self.assertNotEqual(healthy[12][8*4:16*4], bitten[12][8*4:16*4])
                    # Blood can cover the face, but the hair and hat on the back stay identical.
                    for y in range(8, 16):
                        self.assertEqual(healthy[y][24*4:32*4], bitten[y][24*4:32*4])
                        self.assertEqual(healthy[y][32*4:], bitten[y][32*4:])

    def test_only_tagged_vehicle_items_use_the_new_surfaces(self):
        packs = ROOT / 'admin/public/packs'
        manifest = json.loads((packs / 'manifest.json').read_text())
        with zipfile.ZipFile(packs / manifest['filename']) as archive:
            self.assertEqual(archive.read('assets/minecraft/optifine/texture.properties'), b'format=lab-pbr/1.3\n')
            for color in vehicles.PAINTS:
                block = color + '_concrete'
                model = json.loads(archive.read(f'assets/minecraft/items/{block}.json'))['model']
                self.assertEqual(model['fallback'], {'type':'minecraft:model', 'model':'minecraft:block/' + block})
                self.assertEqual(model['type'], 'minecraft:select')
                self.assertEqual(model['property'], 'minecraft:custom_model_data')
                self.assertEqual(model['index'], 0)
                by_tag = {case['when']: case['model']['model'] for case in model['cases']}
                expected = {'paint'}
                if color in ('gray', 'light_gray', 'black'):
                    expected.add('metal')
                if color == 'black':
                    expected.add('rubber')
                self.assertEqual(set(by_tag), {'duckcatmine:vehicle_' + role for role in expected})
                for role in expected:
                    name = f'item/vehicles/{color}_{role}'
                    self.assertEqual(by_tag['duckcatmine:vehicle_' + role], 'duckcatmine:' + name)
                    cube = json.loads(archive.read(f'assets/duckcatmine/models/{name}.json'))
                    self.assertEqual(cube['parent'], 'minecraft:block/cube_all')
                    self.assertEqual(cube['textures']['all'], 'duckcatmine:' + name)

    def test_one_lens_pass_for_each_stage_and_eclipse_condition(self):
        packs = ROOT / 'admin/public/packs'
        manifest = json.loads((packs / 'manifest.json').read_text())
        self.assertIs(manifest['postEffects'], True)
        self.assertIs(manifest['dusk'], True)
        self.assertEqual(manifest['version'], build.VERSION)
        with tempfile.TemporaryDirectory() as tmp, zipfile.ZipFile(packs / manifest['filename']) as archive:
            assets = Path(tmp) / 'assets/duckcatmine'
            build.build_effects(assets)
            for path in assets.rglob('*'):
                if path.is_file():
                    self.assertEqual(archive.read(path.relative_to(tmp).as_posix()), path.read_bytes())
            prefix = 'assets/duckcatmine/post_effect/'
            exposure = {}
            for file in archive.namelist():
                if not file.startswith(prefix):
                    continue
                chain = json.loads(archive.read(file))
                self.assertEqual(chain['targets'], {'swap': {}})
                lens, blit = chain['passes']
                for entry in (lens, blit):
                    self.assertEqual(entry['vertex_shader'], 'duckcatmine:post/lens')
                self.assertEqual(lens['fragment_shader'], 'duckcatmine:post/lens')
                self.assertEqual(blit['fragment_shader'], 'minecraft:post/blit')
                self.assertEqual(lens['inputs'], [
                    {'sampler_name': 'In', 'target': 'minecraft:main', 'bilinear': True},
                    {'sampler_name': 'Depth', 'target': 'minecraft:main', 'use_depth_buffer': True},
                ])
                self.assertEqual(len(blit['inputs']), 1)
                self.assertEqual(blit['output'], 'minecraft:main')
                self.assertEqual(lens['output'], blit['inputs'][0]['target'])
                self.assertEqual(lens['output'], 'swap')
                uniform, = lens['uniforms']['GroundZero']
                self.assertEqual((uniform['name'], uniform['type']), ('Exposure', 'vec4'))
                self.assertEqual(len(uniform['value']), 4)
                self.assertTrue(all(0 <= weight <= 1 for weight in uniform['value']))
                exposure[Path(file).stem] = uniform['value']
            self.assertEqual(len(exposure), 12)
            self.assertEqual(exposure['dusk'], [0.] * 4)
            for sky in ('', 'eclipse_', 'eclipse_lit_'):
                fever, cough, late = (exposure[sky + symptom] for symptom in ('fever', 'cough', 'hallucinations'))
                self.assertTrue(0 < fever[0] < cough[0] < late[0])
                self.assertTrue(fever[2] > fever[0] and cough[2] < cough[0])
                self.assertTrue(0 < fever[3] < cough[3] < .9 < late[3])
            for stage in ('', '_fever', '_cough', '_hallucinations'):
                dark, lit = exposure['eclipse' + stage], exposure['eclipse_lit' + stage]
                normal = exposure[stage[1:] or 'dusk']
                self.assertEqual(normal[1], 0.)
                for i in (0, 2, 3):
                    self.assertEqual(dark[i], normal[i])
                    self.assertEqual(lit[i], normal[i])
                self.assertTrue(0 < lit[1] < dark[1] <= 1)

    def test_published_pack_supports_both_client_formats(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text(encoding='utf-8'))
        self.assertEqual(manifest['minecraft'], '26.4')
        self.assertEqual(manifest['format'], [104, 0])
        self.assertEqual(manifest['filename'], f"duckcatmine-horror-{manifest['sha1'][:16]}.zip")
        self.assertEqual(manifest['path'], '/packs/' + manifest['filename'])
        with zipfile.ZipFile(root / manifest['filename']) as archive:
            pack = json.loads(archive.read('pack.mcmeta'))['pack']
            self.assertEqual(pack['min_format'], [97, 1])
            self.assertEqual(pack['max_format'], manifest['format'])

    def test_parentless_models_provide_particle_textures(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text(encoding='utf-8'))
        with zipfile.ZipFile(root / manifest['filename']) as pack:
            for name in pack.namelist():
                if not name.startswith('assets/duckcatmine/models/') or not name.endswith('.json'):
                    continue
                model = json.loads(pack.read(name))
                if 'parent' in model:
                    continue
                with self.subTest(model=name):
                    textures = model['textures']
                    self.assertIn('particle', textures)
                    reference = textures.pop('particle')
                    self.assertIn(reference, textures.values())
                    namespace, path = reference.split(':')
                    self.assertIn(f'assets/{namespace}/textures/{path}.png', pack.namelist())

    def test_bundled_pack_is_self_contained_and_matches_manifest(self):
        root=ROOT/'admin/public/packs'
        manifest=json.loads((root/'manifest.json').read_text(encoding='utf-8'))
        data=(root/manifest['filename']).read_bytes()
        self.assertEqual(hashlib.sha1(data).hexdigest(),manifest['sha1']);self.assertEqual(len(data),manifest['size'])
        self.assertLess(len(data),1024*1024)
        with zipfile.ZipFile(root/manifest['filename']) as z:
            names=set(z.namelist());self.assertEqual(z.testzip(),None)
            self.assertIn('LICENSE.txt',names)
            self.assertTrue(all('..' not in Path(n).parts and not n.startswith('/') for n in names))
            self.assertEqual({n for n in names if n.startswith('assets/minecraft/')},{'assets/minecraft/sounds.json','assets/minecraft/items/paper.json','assets/minecraft/textures/gui/sprites/boss_bar/pink_background.png',
                'assets/minecraft/optifine/texture.properties', *{f'assets/minecraft/items/{color}_concrete.json' for color in vehicles.PAINTS},
                'assets/minecraft/textures/gui/sprites/hud/experience_bar_background.png','assets/minecraft/textures/gui/sprites/hud/experience_bar_progress.png'})
            radar=json.loads(z.read('assets/duckcatmine/font/radar.json'))['providers']
            self.assertEqual(len(radar),353);self.assertTrue(all(p['ascent']<=p['height'] for p in radar if p['type']=='bitmap'))
            for role in ['engineer','scientist','guard','explorer']:
                for suffix in ['','_infected']:self.assertTrue(z.read(f'assets/duckcatmine/textures/entity/survivor/{role}{suffix}.png').startswith(b'\x89PNG'))
            dispatcher=json.loads(z.read('assets/minecraft/items/paper.json'))['model']
            self.assertEqual(dispatcher['property'],'minecraft:custom_model_data');self.assertEqual(dispatcher['index'],0)
            self.assertEqual(dispatcher['fallback'],{'type':'minecraft:model','model':'minecraft:item/paper'})
            self.assertEqual({c['when'] for c in dispatcher['cases']},{'duckcatmine:'+k for k in ['pistol','shotgun','smg','rocket_launcher','rocket_projectile','backpack']})
            rig=json.loads((ROOT/'apocalypse/src/main/resources/horror-rigs.json').read_text(encoding='utf-8'))
            self.assertEqual(rig['version'],2)
            self.assertEqual(len(rig['parts']),6)
            self.assertEqual(set(rig['models']), set(build.ROSTER))
            for kind in build.ROSTER:
                self.assertIn('<title>',(ROOT/'admin/public/horror'/f'{kind}.svg').read_text(encoding='utf-8'))
                for part in rig['parts']:
                    definition=json.loads(z.read(f'assets/duckcatmine/items/{kind}_{part}.json'))
                    model=definition['model']['model'].split(':')[1]
                    body=json.loads(z.read(f'assets/duckcatmine/models/{model}.json'))
                    for texture in body['textures'].values():
                        self.assertTrue(z.read('assets/duckcatmine/textures/'+texture.split(':')[1]+'.png').startswith(b'\x89PNG'))
                    for box in body['elements']:
                        for lo,hi in zip(box['from'],box['to']):self.assertTrue(-16<=lo<hi<=32)
            for kind in ['pistol','shotgun','smg','rocket_launcher','rocket_projectile']:
                model=json.loads(z.read(f'assets/duckcatmine/models/item/weapons/{kind}.json'))
                self.assertIn('firstperson_righthand',model['display']);self.assertIn('thirdperson_righthand',model['display'])
                for texture in model['textures'].values():self.assertTrue(z.read('assets/duckcatmine/textures/'+texture.split(':')[1]+'.png').startswith(b'\x89PNG'))
                for box in model['elements']:
                    for lo,hi in zip(box['from'],box['to']):self.assertTrue(-16<=lo<hi<=32)
            city = json.loads(z.read("assets/minecraft/sounds.json"))
            self.assertEqual(set(city), {"duckcatmine.city." + k for k in ("siren", "static", "timber", "fever", "cable")})
            for event in city.values():
                for lang in ("fr_fr", "en_us"):
                    self.assertIn(event["subtitle"], json.loads(z.read(f"assets/duckcatmine/lang/{lang}.json")))
                path = event["sounds"][0]["name"].removeprefix("duckcatmine:")
                self.assertTrue(z.read(f"assets/duckcatmine/sounds/{path}.ogg").startswith(b"OggS"))
            sounds=json.loads(z.read('assets/duckcatmine/sounds.json'))
            self.assertEqual(len([s for s in sounds if s.startswith('horror.')]), 14)
            for sound in sounds.values():
                self.assertTrue(z.read('assets/duckcatmine/sounds/'+sound['sounds'][0]['name'].split(':')[1]+'.ogg').startswith(b'OggS'))

    def test_resonant_screech_is_mono_fades_out_and_fits_the_roar_gesture(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text())
        self.assertIs(manifest['resonant'], True)
        samples = build.resonant_screech(22050)
        self.assertEqual(samples, build.resonant_screech(22050))
        self.assertEqual(len(samples), round(22050 * 1.2))
        self.assertEqual((samples[0], samples[-1]), (0, 0))
        self.assertTrue(12000 < max(map(abs, samples)) < 26000)
        with zipfile.ZipFile(root / manifest['filename']) as pack:
            event = json.loads(pack.read('assets/duckcatmine/sounds.json'))['horror.resonant_screech']
            sound, = event['sounds']
            self.assertEqual(sound['name'], 'duckcatmine:horror/resonant_screech')
            self.assertEqual(sound['attenuation_distance'], 96)
            for code in ('fr_fr', 'en_us'):
                lang = json.loads(pack.read(f'assets/duckcatmine/lang/{code}.json'))
                self.assertTrue(lang[event['subtitle']].strip())
            data = pack.read('assets/duckcatmine/sounds/horror/resonant_screech.ogg')
            header = data.index(b'\x01vorbis')
            self.assertEqual(data[header + 11], 1)
            self.assertEqual(int.from_bytes(data[header + 12:header + 16], 'little'), 22050)
            last = data.rindex(b'OggS')
            self.assertEqual(int.from_bytes(data[last + 6:last + 14], 'little'), len(samples))

    def test_vehicle_bank_matches_paper_events_and_mono_playback_intervals(self):
        root = ROOT / 'admin/public/packs'
        manifest = json.loads((root / 'manifest.json').read_text())
        self.assertIs(manifest['vehicleSounds'], True)
        self.assertIs(manifest['recordedEngines'], True)
        expected = {f'vehicle.{model}.{action}' for model in ('sedan', 'motorbike', 'van', 'jeep')
                    for action in ('start', 'idle', 'drive', 'rev', 'stop', 'horn')}
        expected.update('vehicle.metro.' + action for action in ('start', 'idle', 'drive', 'stop'))
        with zipfile.ZipFile(root / manifest['filename']) as pack:
            events = json.loads(pack.read('assets/duckcatmine/sounds.json'))
            self.assertEqual({k for k in events if k.startswith('vehicle.')}, expected)
            langs = [json.loads(pack.read(f'assets/duckcatmine/lang/{code}.json')) for code in ('fr_fr', 'en_us')]
            payloads = set()
            for key in expected:
                event = events[key]
                for lang in langs:
                    self.assertTrue(lang[event['subtitle']].strip())
                sound, = event['sounds']
                path = key.replace('.', '/')
                self.assertEqual(sound['name'], 'duckcatmine:' + path)
                self.assertEqual(sound['attenuation_distance'], 64 if key.endswith('.horn') else
                                 24 if key.endswith('.idle') or '.metro.' in key else 40)
                data = pack.read(f'assets/duckcatmine/sounds/{path}.ogg')
                header = data.index(b'\x01vorbis')
                self.assertEqual(data[header + 11], 1, key)
                self.assertEqual(int.from_bytes(data[header + 12:header + 16], 'little'), 22050)
                last = data.rindex(b'OggS')
                frames = int.from_bytes(data[last + 6:last + 14], 'little')
                if key.endswith('.horn') or '.metro.' in key:
                    duration = .46 if key.endswith('.horn') else .72
                    with zipfile.ZipFile(root / 'duckcatmine-horror-55de3999864c8a41.zip') as previous:
                        self.assertTrue(data == previous.read(f'assets/duckcatmine/sounds/{path}.ogg'), key)
                else:
                    duration = 1.36
                    source = build.ROOT / 'engines' / (path.removeprefix('vehicle/') + '.ogg')
                    self.assertTrue(data == source.read_bytes(), key)
                self.assertEqual(frames, round(22050 * duration), key)
                payloads.add(hashlib.sha256(data[last:]).digest())
            self.assertEqual(len(payloads), 28)

    def test_metro_and_horn_fades_and_sample_levels(self):
        self.assertEqual(motors.STEP * 20, 12)
        for model, action, _ in motors.events():
            if model != 'metro' and action != 'horn':
                continue
            buf = list(motors.samples(model, action))
            self.assertEqual((buf[0], buf[-1]), (0, 0))
            self.assertLess(max(map(abs, buf)), 26000)
            self.assertGreater(sum(x*x for x in buf) / len(buf), 3000**2)

if __name__=='__main__':unittest.main()
