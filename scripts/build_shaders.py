"""Reproduce the two optional Modrinth client profiles. Never bundle third-party binaries."""
import argparse
import hashlib
import json
from pathlib import Path
from urllib.request import Request, urlopen
from zipfile import ZipFile, ZipInfo

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'site/public/shaders'
FILES = json.loads(Path(__file__).with_name('shaders.lock.json').read_text(encoding='utf-8'))
# Each Iris release declares a specific Sodium version on Modrinth.
CLIENTS = {'26.4': ('1.12.4', '0.9.4'), '26.3': ('1.12.3', '0.9.3')}
SHADER = 'ComplementaryReimagined_r5.10.1.zip'
# Preserve the pack's own vignette and avoid projecting height on flat item textures.
PRESET = """RP_MODE=3
POM=false
VIGNETTE_R=false
shadowDistance=96.0
LIGHTSHAFT_QUALI_DEFINE=1
BLOOM_STRENGTH=0.09
"""


def dependency(folder, name):
    file = FILES[name]
    return {
        'path': f'{folder}/{name}',
        'hashes': {alg: file[alg] for alg in ('sha1', 'sha512')},
        'env': {'client': 'required', 'server': 'unsupported'},
        'downloads': [file['url']],
        'fileSize': file['size'],
    }


def build(version, destination):
    iris, sodium = CLIENTS[version]
    manifest = {
        'formatVersion': 1, 'game': 'minecraft', 'versionId': f'1.0.0+mc{version}',
        'name': f'DuckCatMine · Shaders {version}',
        'summary': ('Iris et Sodium avec Complementary Reimagined par Complementary Development '
                    'activé en mode LabPBR. Assistance et intégration par DuckCatMine.'),
        'dependencies': {'minecraft': version, 'fabric-loader': '0.20.1'},
        'files': [
            dependency('mods', f'iris-fabric-{iris}+mc{version}.jar'),
            dependency('mods', f'sodium-fabric-{sodium}+mc{version}.jar'),
            dependency('shaderpacks', SHADER),
        ],
    }
    # Fixed ZIP timestamps. Only the manifest and our client settings go into the archive.
    with ZipFile(destination, 'w') as archive:
        archive.writestr(ZipInfo('modrinth.index.json'), json.dumps(manifest, ensure_ascii=False, indent=2))
        archive.writestr(ZipInfo('overrides/config/iris.properties'), f'enableShaders=true\nshaderPack={SHADER}\n')
        archive.writestr(ZipInfo(f'overrides/shaderpacks/{SHADER}.txt'), PRESET)


def verify_downloads():
    for name, file in FILES.items():
        req = Request(file['url'], headers={'User-Agent': 'DuckCatMine/1.0 (github.com/drslid/DuckCatMine)'})
        with urlopen(req, timeout=30) as response:
            data = response.read(file['size'] + 1)
        if len(data) != file['size'] or any(hashlib.new(alg, data).hexdigest() != file[alg]
                                             for alg in ('sha1', 'sha512')):
            raise ValueError(f'Empreinte invalide pour {name}')
        print(f'OK  {name}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--verify-downloads', action='store_true', help='Verify every release against the lock file')
    args = parser.parse_args()
    if args.verify_downloads:
        verify_downloads()
    OUT.mkdir(parents=True, exist_ok=True)
    for version in CLIENTS:
        build(version, OUT / f'duckcatmine-{version}.mrpack')
