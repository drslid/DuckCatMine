"""Generate an offline explorer of the actual walkable space exported by FoyerExport."""
from collections import deque
import json
from pathlib import Path
import sys
from zipfile import ZipFile

HERE = Path(__file__).parent
SIDES = [(0, 1), (0, -1), (-1, 0), (1, 0)]
APPLIANCES = {'sink': 'Point d’eau', 'microwave': 'Micro-ondes', 'toaster': 'Grille-pain',
              'coffee': 'Cafetière', 'shower': 'Douche', 'toilet': 'WC',
              'tv': 'Télévision', 'sofa': 'Canapé', 'table': 'Table basse',
              'bin': 'Poubelle', 'bedside': 'Chevet', 'radio': 'Radio', 'dishes': 'Vaisselle'}
NORMAL = {'NORTH': (0,-1), 'SOUTH': (0,1), 'EAST': (1,0), 'WEST': (-1,0)}
FLOOR = {'sofa', 'table', 'bin', 'shower', 'toilet'}
STOCK = {'kitchen': 'Provisions', 'bathroom': 'Pharmacie', 'motorpool': 'Atelier',
         'cellar': 'Cave', 'stockpile': 'Réserve', 'triage': 'Secours'}


def explore(plot):
    blocks = {(x, y, z): state.removeprefix('minecraft:').split('[')[0]
              for x, y, z, state, _ in plot['blocks']}
    walk = {tuple(p) for p in plot['walk']}
    start = (0, 0, 1)
    assert start in walk
    previous = {start: None}
    queue = deque(previous)
    # Same horizontal neighbours and changes of level as AccessAudit.walk(reversible).
    while queue:
        p = x, y, z = queue.popleft()
        for dx, dz in SIDES + [(0, 0)]:
            for dy in (0, -1, 1):
                q = x+dx, y+dy, z+dz
                if q not in walk or q in previous:
                    continue
                if not dx and not dz:
                    if blocks.get(min(p, q)) != 'ladder':
                        continue
                elif dy:
                    a, b, c = q if dy > 0 else p
                    if not blocks.get((a, b-1, c), '').endswith('_stairs'):
                        continue
                previous[q] = p
                queue.append(q)
    assert previous.keys() == walk
    targets = []
    furniture = {}
    for x, y, z, model, face in plot['decor']:
        level = y if model in FLOOR else y - 1
        dx, dz = NORMAL[face]
        if (x+dx,level,z+dz) not in walk:
            raise ValueError(f'No approach in front of {model} at {(x,y,z,face)}')
        if model == 'toilet' and any((x-dx,y+h,z-dz) not in blocks for h in (0,1)):
            raise ValueError(f'No wall behind WC at {(x,y,z)}')
        if model == 'sink' and blocks.get((x,y,z)) == 'tripwire_hook':
            icon = 'sink_hook'
        else:
            icon = model
        furniture.setdefault(level, []).append((x,z,icon,face))
        targets.append((x, level, z, APPLIANCES[model], icon, face))
    for x, y, z, state, table in plot['blocks']:
        if table:
            targets.append((x, y, z, STOCK.get(table.split('/')[-1], 'Commode'), '', ''))
        if '_bed[' in state and 'part=foot' in state:
            targets.append((x, y, z, 'Lit', '', ''))
    plans = []
    for y in sorted({p[1] for p in targets}):
        rows = []
        for x, h, z, label, model, face in sorted(targets, key=lambda p: (p[3],p[0],p[2])):
            if y != h:
                continue
            ends = {(x+dx,y,z+dz) for dx,dz in SIDES}
            if label == 'Lit':
                for a,b,c in list(ends):
                    if blocks.get((a,b,c),'').endswith('_bed'):
                        ends.update((a+dx,b,c+dz) for dx,dz in SIDES)
            if face:
                dx, dz = NORMAL[face]
                ends = {(x+dx,y,z+dz)}
            q = next((p for p in previous if p in ends), None)
            assert q is not None, (label, x, y, z)
            path = []
            while q:
                path.append(q)
                q = previous[q]
            rows.append([x,z,label,path[::-1],model,face])
        # One character per block. No textures or client files are needed.
        cells = {(x,z) for x,h,z in walk if h == y}
        cells.update((x,z) for x,h,z in blocks if h == y and z >= 0)
        left, right = min(a for a,b in cells), max(a for a,b in cells)
        top, bottom = min(b for a,b in cells), max(b for a,b in cells)

        def tile(a, b):
            p = a,y,b
            block = blocks.get(p,'')
            if p in walk:
                if block.endswith('_door'):
                    return 'd'
                return '>' if block == 'ladder' or blocks.get((a,y-1,b),'').endswith('_stairs') else '.'
            if block.endswith('_bed'):
                return 'b'
            if 'glass' in block:
                return 'g'
            if (a, y+1, b) in walk and block.endswith('_stairs'):
                return '>'
            return '#' if block else ' '

        grid = [''.join(tile(a,b) for a in range(left,right+1)) for b in range(top,bottom+1)]
        plans.append(dict(y=y,x=left,z=top,grid=grid,rows=rows,decor=furniture.get(y,[])))
    return plans


def models():
    """The actual resource-pack cuboids, in sixteenths. The viewer supplies flat colours."""
    packs = HERE.parents[1] / 'admin/public/packs'
    filename = json.loads((packs / 'manifest.json').read_text())['filename']
    with ZipFile(packs / filename) as bundle:
        return {Path(name).stem: [[*e['from'], *e['to'], e['faces']['south']['texture'][1:]]
                                 for e in json.loads(bundle.read(name))['elements']]
                for name in sorted(bundle.namelist())
                if name.startswith('assets/duckcatmine/models/item/home/') and name.endswith('.json')}


if __name__ == '__main__':
    plots = json.loads(Path(sys.argv[1]).read_text())
    data = {name: explore(plot) for name, plot in plots.items()}
    text = json.dumps(data, ensure_ascii=False, separators=(',',':')).replace('<',r'\u003c')
    out = HERE.parents[1] / 'docs/interieurs-2060/parcours.html'
    pieces = json.dumps(models(), separators=(',',':')).replace('<',r'\u003c')
    out.write_text((HERE / 'paths.html').read_text().replace('/*PLANS*/', text).replace('/*MODELS*/', pieces))
    print(len(data), 'logements et immeubles,', sum(len(f['rows']) for p in data.values() for f in p), 'accès')
