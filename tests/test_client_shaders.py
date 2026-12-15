"""Offline checks for the public Iris imports. No game, account or network required."""
import importlib.util
import io
import json
import unittest
from pathlib import Path
from urllib.parse import unquote, urlsplit
from zipfile import ZipFile

# CI discovers these tests from admin/, while local runs usually start at the repository root.
SCRIPT = Path(__file__).resolve().parents[1] / 'scripts/build_shaders.py'
spec = importlib.util.spec_from_file_location('build_shaders', SCRIPT)
profiles = importlib.util.module_from_spec(spec)
spec.loader.exec_module(profiles)


class ShaderProfilesTest(unittest.TestCase):
    def test_published_profiles_match_their_sources(self):
        for version in profiles.CLIENTS:
            with self.subTest(version=version):
                data = io.BytesIO()
                profiles.build(version, data)
                self.assertEqual((profiles.OUT / f'duckcatmine-{version}.mrpack').read_bytes(), data.getvalue())

    def test_only_client_settings_are_embedded(self):
        for version, (iris, sodium) in profiles.CLIENTS.items():
            with self.subTest(version=version), ZipFile(profiles.OUT / f'duckcatmine-{version}.mrpack') as z:
                index = json.loads(z.read('modrinth.index.json'))
                self.assertEqual(index['formatVersion'], 1)
                self.assertEqual(index['game'], 'minecraft')
                self.assertEqual(index['dependencies']['minecraft'], version)
                self.assertIn('fabric-loader', index['dependencies'])
                self.assertEqual([f['path'] for f in index['files']], [
                    f'mods/iris-fabric-{iris}+mc{version}.jar',
                    f'mods/sodium-fabric-{sodium}+mc{version}.jar',
                    f'shaderpacks/{profiles.SHADER}',
                ])
                for f in index['files']:
                    self.assertEqual(f['env'], {'client': 'required', 'server': 'unsupported'})
                    self.assertGreater(f['fileSize'], 0)
                    self.assertRegex(f['hashes']['sha1'], r'^[0-9a-f]{40}$')
                    self.assertRegex(f['hashes']['sha512'], r'^[0-9a-f]{128}$')
                    url, = f['downloads']
                    remote = urlsplit(url)
                    self.assertEqual((remote.scheme, remote.netloc), ('https', 'cdn.modrinth.com'))
                    self.assertEqual(unquote(remote.path.split('/')[-1]), f['path'].split('/')[-1])

                config = 'overrides/config/iris.properties'
                selected = dict(line.split('=', 1) for line in z.read(config).decode().splitlines())
                self.assertEqual(selected, {'enableShaders': 'true', 'shaderPack': profiles.SHADER})
                preset = 'overrides/shaderpacks/' + selected['shaderPack'] + '.txt'
                self.assertCountEqual(z.namelist(), ['modrinth.index.json', config, preset])
                settings = dict(line.split('=', 1) for line in z.read(preset).decode().splitlines())
                self.assertEqual(settings['RP_MODE'], '3')  # LabPBR
                self.assertEqual(settings['VIGNETTE_R'], 'false')
                self.assertEqual(settings['POM'], 'false')
