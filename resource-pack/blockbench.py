"""Reassemble the six in-game item models of each creature into one editable Blockbench project."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import uuid
import zipfile

ROOT = Path(__file__).resolve().parent
PACKS = ROOT.parent / 'admin/public/packs'
RIGS = ROOT.parent / 'apocalypse/src/main/resources/horror-rigs.json'
ASSETS = 'assets/duckcatmine'


def project(pack, kind, pivots):
    def uid(name):
        return str(uuid.uuid5(uuid.NAMESPACE_URL, f'duckcatmine:ground-zero/{kind}/{name}'))

    textures, groups, outliner, elements = [], [], [], []
    indices = {}
    for part, pivot in pivots.items():
        item = json.loads(pack.read(f'{ASSETS}/items/{kind}_{part}.json'))['model']
        path = item['model'].removeprefix('duckcatmine:')
        model = json.loads(pack.read(f'{ASSETS}/models/{path}.json'))
        for ref in model['textures'].values():
            if ref in indices:
                continue
            name = ref.removeprefix('duckcatmine:')
            png = pack.read(f'{ASSETS}/textures/{name}.png')
            indices[ref] = len(textures)
            textures.append({
                'uuid': uid(ref), 'name': name.split('/')[-1] + '.png', 'id': str(indices[ref]),
                'source': 'data:image/png;base64,' + base64.b64encode(png).decode('ascii'),
            })

        # ItemDisplay is centred at (8, 8, 8). Put the feet at Y=0, centred on X/Z in Blockbench.
        origin = [pivot[0] - 8, pivot[1], pivot[2] - 8]
        groups.append({'uuid': uid(part), 'name': part, 'origin': origin})
        children = []
        outliner.append({'uuid': uid(part), 'isOpen': False, 'children': children})
        for i, box in enumerate(model['elements']):
            if 'rotation' in box:
                raise ValueError(f'Unsupported rotated cube in {kind}/{part}')
            name = f'{part}_{i + 1}'
            cube = {'uuid': uid(name), 'name': name, 'type': 'cube', 'origin': origin,
                    'box_uv': False, 'autouv': 0, 'faces': {}}
            for corner in ('from', 'to'):
                cube[corner] = [round(x + offset - 8, 4) for x, offset in zip(box[corner], origin)]
            for side, face in box['faces'].items():
                texture = model['textures'][face['texture'].removeprefix('#')]
                # Minecraft item UVs span 16 units even for 32 px textures.
                cube['faces'][side] = {'texture': indices[texture], 'uv': [v * 2 for v in face['uv']]}
            children.append(cube['uuid'])
            elements.append(cube)
    # Blockbench normally looks at -Z-facing models. Ground Zero faces +Z.
    low = [min(c['from'][i] for c in elements) for i in range(3)]
    high = [max(c['to'][i] for c in elements) for i in range(3)]
    centre = [(a + b) / 2 for a, b in zip(low, high)]
    width, height, depth = (b - a for a, b in zip(low, high))
    span = max(height, width * 1.25, depth)
    camera = [c + span * d for c, d in zip(centre, (-.63, .37, 1.52))]
    return {
        'meta': {'format_version': '5.0', 'model_format': 'free', 'box_uv': False},
        'name': kind, 'resolution': {'width': 32, 'height': 32},
        'editor_state': {'selected_elements': [], 'previews': {'main': {
            'target': centre, 'position': camera, 'orthographic': False,
        }}},
        'textures': textures, 'groups': groups, 'outliner': outliner, 'elements': elements,
    }


def export(destination):
    rig = json.loads(RIGS.read_text(encoding='utf-8'))
    manifest = json.loads((PACKS / 'manifest.json').read_text(encoding='utf-8'))
    source = PACKS / manifest['filename']
    if hashlib.sha1(source.read_bytes()).hexdigest() != manifest['sha1']:
        raise ValueError('The resource pack does not match the manifest')
    destination.parent.mkdir(parents=True, exist_ok=True)
    with zipfile.ZipFile(source) as pack, zipfile.ZipFile(destination, 'x') as out:
        def add(name, data):
            entry = zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0))
            out.writestr(entry, data, compress_type=zipfile.ZIP_DEFLATED)

        for kind, model in rig['models'].items():
            data = project(pack, kind, model['pivots'])
            add(f'{kind}.bbmodel', json.dumps(data, separators=(',', ':')))
        add('LICENSE.txt', pack.read('LICENSE.txt'))


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, default=ROOT / 'dist/ground-zero-blockbench.zip')
    args = parser.parse_args()
    if args.out.exists():
        parser.error('Output already exists. Choose a new archive with --out.')
    export(args.out)
    print(args.out)
