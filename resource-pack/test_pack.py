"""Validate the exact bundled assets without running Minecraft or external tools."""
from pathlib import Path
import hashlib,json,unittest,zipfile

ROOT=Path(__file__).resolve().parent.parent
class PackTest(unittest.TestCase):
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
            self.assertEqual({n for n in names if n.startswith('assets/minecraft/')},{'assets/minecraft/items/paper.json','assets/minecraft/textures/gui/sprites/boss_bar/pink_background.png',
                'assets/minecraft/textures/gui/sprites/hud/experience_bar_background.png','assets/minecraft/textures/gui/sprites/hud/experience_bar_progress.png'})
            radar=json.loads(z.read('assets/duckcatmine/font/radar.json'))['providers']
            self.assertEqual(len(radar),353);self.assertTrue(all(p['ascent']<=p['height'] for p in radar if p['type']=='bitmap'))
            for role in ['engineer','scientist','guard','explorer']:
                for suffix in ['','_infected']:self.assertTrue(z.read(f'assets/duckcatmine/textures/entity/survivor/{role}{suffix}.png').startswith(b'\x89PNG'))
            dispatcher=json.loads(z.read('assets/minecraft/items/paper.json'))['model']
            self.assertEqual(dispatcher['property'],'minecraft:custom_model_data');self.assertEqual(dispatcher['index'],0)
            self.assertEqual(dispatcher['fallback'],{'type':'minecraft:model','model':'minecraft:item/paper'})
            self.assertEqual({c['when'] for c in dispatcher['cases']},{'duckcatmine:'+k for k in ['pistol','shotgun','smg','rocket_launcher','rocket_projectile']})
            rig=json.loads((ROOT/'apocalypse/src/main/resources/horror-rigs.json').read_text(encoding='utf-8'))
            self.assertEqual(rig['version'],2)
            self.assertEqual(len(rig['parts']),6)
            for kind in ['spitter','jumper','crawler','stalker','bloated','breaker','abomination','nemesis','smiler']:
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
            sounds=json.loads(z.read('assets/duckcatmine/sounds.json'));self.assertEqual(len(sounds),13)
            for sound in sounds.values():
                self.assertTrue(z.read('assets/duckcatmine/sounds/'+sound['sounds'][0]['name'].split(':')[1]+'.ogg').startswith(b'OggS'))

if __name__=='__main__':unittest.main()
