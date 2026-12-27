import json
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

ROOT = Path(__file__).resolve().parents[1]


class MobileInstallTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)
        (self.root / 'scripts').mkdir()
        for file in ('setup.py', 'mobile.py'):
            shutil.copy(ROOT / 'scripts' / file, self.root / 'scripts')
        (self.root / 'mobile.lock.json').write_text('[]')
        self.plugins = self.root / 'data/plugins'
        self.plugins.mkdir(parents=True)
        self.properties = self.root / 'data/server.properties'
        self.properties.write_text('online-mode=true\nwhite-list=true\n')

    def install(self, host='play.example.org'):
        return subprocess.run([sys.executable, 'scripts/mobile.py', host], cwd=self.root, capture_output=True)

    def test_isolated_accounts_and_transports(self):
        self.assertEqual(self.install().returncode, 0)
        config = (self.plugins / 'Geyser-Spigot/config.yml').read_text()
        for option in ('auth-type: floodgate', 'transport: both', 'play.example.org:19133', 'port: 19132'):
            self.assertIn(option, config)
        floodgate = self.plugins / 'floodgate/config.yml'
        self.assertIn("key-file-name: key.pem", floodgate.read_text())
        self.assertIn('username-prefix: "."', floodgate.read_text())
        self.assertIn('enabled: false', floodgate.read_text())
        floodgate.write_text('local settings')
        self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(floodgate.read_text(), 'local settings')

    def test_unsafe_installations_are_refused(self):
        self.assertNotEqual(self.install('x\nauth-type: offline').returncode, 0)
        jar = self.plugins / 'ViaVersion-older.jar'
        jar.touch()
        self.assertNotEqual(self.install().returncode, 0)
        jar.unlink()
        for option in ('white-list', 'online-mode'):
            self.properties.write_text(f'{option}=true\n')
            self.assertNotEqual(self.install().returncode, 0)
        self.assertEqual(list(self.plugins.iterdir()), [])

    def test_pins(self):
        pins = json.loads((ROOT / 'mobile.lock.json').read_text())
        self.assertEqual({p['project'] for p in pins}, {'geyser', 'floodgate', 'viaversion'})
        for pin in pins:
            self.assertRegex(pin['sha512'], '^[a-f0-9]{128}$')
            self.assertNotIn('latest', pin['url'])
