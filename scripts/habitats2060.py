"""B02/B07 · Original, offline WorldEdit interiors. No plugin or live world access."""
import gzip
import json
import tempfile
import zipfile
from dataclasses import dataclass
from pathlib import Path
from types import SimpleNamespace

ROOT = Path(__file__).resolve().parents[1]
PACK = ROOT / 'structures/habitats2060'
TABLES = PACK / 'data/duckcatmine/loot_table'
PUBLIC = ROOT / 'site/public'
VERSIONS = {'26.3': 5023, '26.4': 5136}
# Name, façade, timber, textiles, accent.
DISTRICTS = {
    'docks': ('Docks', 'cyan_terracotta', 'spruce', 'cyan', 'oxidized_cut_copper'),
    'forges': ('Forges mortes', 'tuff_bricks', 'dark_oak', 'orange', 'iron_block'),
    'vergers': ('Les Vergers', 'white_terracotta', 'oak', 'lime', 'bricks'),
    'givre': ('Hauts de givre', 'stripped_spruce_wood', 'spruce', 'blue', 'calcite'),
    'verre': ('Verre Noir', 'smooth_quartz', 'birch', 'purple', 'polished_blackstone')
}
ROOMS = {'A': 'Entrée', 'K': 'Cuisine', 'S': 'Séjour', 'N': 'Chambre', 'B': 'Bain', 'T': 'Atelier'}
COLORS = dict(zip(ROOMS, ('#aab5b4', '#d99961', '#f3d9a1', '#acb9e8', '#79c7c6', '#9ac48f')))


@dataclass(frozen=True)
class Home:
    name: str
    district: str
    title: str
    plan: str
    bench: str
    supplies: str  # Common consumables, then a single signature item.


# Letters describe connected room footprints, with dotted cells open to the sky.
HOMES = [
    Home('01-maree', 'docks', 'Le retour du pêcheur', 'TAKK TSSK BSS. BNN.', 'loom', 'string kelp dried_kelp fishing_rod'),
    Home('02-sonde', 'docks', 'Les relevés du chenal', '.ATT KAST KKSS .BNN', 'cartography_table', 'paper ink_sac stick compass'),
    Home('03-quille', 'docks', 'La cale du charpentier', 'KAAT KSST .BST .BNN', 'crafting_table', 'stick spruce_planks spruce_slab iron_axe'),
    Home('04-balise', 'docks', 'Le veilleur des phares', 'TAS. TASS TKSB .KNN', 'redstone_lamp', 'redstone glass_pane copper_ingot repeater'),
    Home('05-soudure', 'forges', 'La soudeuse du dépôt', 'TASS TTKS .BKN ..NN', 'smithing_table', 'iron_nugget coal flint iron_ingot'),
    Home('06-ligne', 'forges', 'La cabine de l’aiguilleur', '.AKK TS.K TSSB TNNB', 'rail', 'stick iron_nugget rail detector_rail'),
    Home('07-bobine', 'forges', 'La bobineuse', 'NAAT NBSK .BSK .SSK', 'loom', 'string gray_dye white_wool shears'),
    Home('08-circuit', 'forges', 'Le dépanneur radio', 'TAA. TSKK NSBK NS..', 'note_block', 'redstone stick copper_ingot comparator'),
    Home('09-ruches', 'vergers', 'La cour des ruches', 'TA.K TSSK .BSK .BNN', 'beehive', 'honeycomb glass_bottle oak_planks honey_bottle'),
    Home('10-semis', 'vergers', 'Les boutures de l’école', 'KAAT KSS. .SSB NNBB', 'composter', 'wheat_seeds beetroot_seeds bone_meal pumpkin_seeds'),
    Home('11-moulin', 'vergers', 'Le dernier meunier', '.ASS KAST KKBT .NNT', 'grindstone[face=floor]', 'wheat wheat_seeds stick bread'),
    Home('12-osier', 'vergers', 'La vannerie', 'TAAK .SSK NNS. .BB.', 'crafting_table', 'stick bamboo string lead'),
    Home('13-col', 'givre', 'Le refuge du pisteur', 'BATT BAS. KKSN .KSN', 'fletching_table', 'flint feather stick arrow'),
    Home('14-antenne', 'givre', 'La station météo', 'SAAT S.BT SKNN SKK.', 'lightning_rod[facing=up]', 'paper glass_pane copper_ingot clock'),
    Home('15-laine', 'givre', 'Le séchoir de laine', '.ABN KSSN K.ST KTTT', 'loom', 'string white_wool blue_dye leather_boots'),
    Home('16-grange', 'givre', 'La réserve de bois', 'KASB KSSB T.SN TT.N', 'crafting_table', 'spruce_planks spruce_slab stick stone_axe'),
    Home('17-luth', 'verre', 'La salle de répétition', 'TAAN TSBN KSSN KK..', 'jukebox', 'string paper stick note_block'),
    Home('18-galerie', 'verre', 'La galerie privée', 'TAAS T.BS TNSS .NKK', 'loom', 'paper white_dye blue_dye painting'),
    Home('19-optique', 'verre', 'L’observatoire', 'SABN SSSN K.TT KK.T', 'cartography_table', 'glass_pane copper_ingot paper spyglass'),
    Home('20-plan', 'verre', 'Le cabinet de l’architecte', '.AAT SSB. SKBN KKNN', 'lectern', 'paper stick ink_sac writable_book')
]

COMMON = {
    'kitchen': 'potato bread carrot dried_kelp',
    'bath': 'glass_bottle white_wool paper string',
    'bedroom': 'paper string stick book'
}


def loot(items):
    def item(name):
        return {'type': 'minecraft:item', 'name': 'minecraft:'+name}
    names = items.split()
    ordinary = [item(name) for name in names[:-1]]
    return {'type': 'minecraft:chest', 'pools': [
        {'rolls': 13, 'entries': ordinary},
        {'rolls': 1, 'entries': [dict(e, weight=8) for e in ordinary] + [dict(item(names[-1]), weight=1)]}
    ]}


def tables():
    result = {'habitats/'+key: loot(items) for key, items in COMMON.items()}
    for h in HOMES:
        result[h.district+'/'+h.name] = loot(h.supplies)
    return result


class Model:
    def __init__(self, home):
        self.home = home
        self.blocks = {}
        self.stocks = {}
        self.cells = {}
        self.rooms = {}
        self.patios = {}
        self.doors = set()
        self.beds = set()
        _, self.wall, self.wood, self.color, self.trim = DISTRICTS[home.district]
        rows = home.plan.split()
        assert len(rows) == 4 and all(len(row) == 4 for row in rows)
        for j, row in enumerate(rows):
            for i, room in enumerate(row):
                if room != '.':
                    self.cells[i,j] = room
        self.shell()
        self.courtyards()
        self.furnish()

    def put(self, x, y, z, state):
        self.blocks[x,y,z] = 'minecraft:'+state

    def barrel(self, x, z, key):
        self.stocks[x,1,z] = key
        self.put(x,1,z,'barrel[facing=up]{LootTable:"duckcatmine:'+key+'"}')

    def door(self, x, z, facing):
        self.doors.add((x,z))
        for y, half in enumerate(('lower','upper'), 1):
            self.put(x,y,z,f'{self.wood}_door[facing={facing},half={half}]')

    def shell(self):
        for x in range(-1,26):
            for z in range(-1,26):
                self.put(x,0,z,'gravel' if x in (8,9,10) and z < 1 else 'moss_block')
        joints = set()
        walls = []
        for (i,j), r in self.cells.items():
            for x in range(i*6, i*6+7):
                for z in range(j*6, j*6+7):
                    self.put(x,0,z,self.wood+'_planks' if r not in 'BK' else 'polished_andesite')
                    self.put(x,5,z,'smooth_stone' if r != 'A' else 'light_gray_stained_glass')
                    if x%6 and z%6:
                        self.rooms[x,z] = r
            for dx,dz in ((0,-1),(-1,0),(0,1),(1,0)):
                neighbor = self.cells.get((i+dx,j+dz))
                if neighbor == r or (neighbor and dx+dz < 0):
                    continue
                x, z = i*6+3+3*dx, j*6+3+3*dz
                walls.append((x,z,dx,dz,neighbor,r))
        for x,z,dx,dz,neighbor,r in walls:
            for n in range(-3,4):
                u,v = x+n*abs(dz), z+n*abs(dx)
                for y in range(1,5):
                    block = self.wall
                    if abs(n)==3:
                        block = self.trim
                    elif not neighbor:
                        if y==1:
                            block = 'mossy_stone_bricks' if (u+v)%3 else 'cracked_stone_bricks'
                        if y in (2,3) and abs(n)<2:
                            block = 'light_gray_stained_glass' if r=='B' else 'glass'
                    self.put(u,y,v,block)
                if not neighbor and abs(n)<2:
                    self.put(u+dx,4,v+dz,self.wood+'_slab[type=top]')
                    if n:
                        self.put(u+dx,1,v+dz,self.wood+'_trapdoor[half=top]')
            if neighbor:
                pair = frozenset((r,neighbor))
                if pair not in joints:
                    joints.add(pair)
                    self.door(x,z,'east' if dx else 'south')
        self.door(9,0,'north')
        self.put(9,4,-1,'stone_brick_stairs[facing=south,half=top]')
        for x in (7,11):
            self.put(x,1,-1,self.trim)
            self.put(x,2,-1,'lantern')
        # Colonising plants grow from the edges of the roof, away from the porch.
        for (i,j) in self.cells:
            if (i,j-1) not in self.cells and i != 1:
                x,z = i*6+1,j*6
                self.put(x,6,z,'flowering_azalea_leaves[persistent=true]')
                for y in range(2,5):
                    self.put(x,y,z-1,'vine[south=true]')

    def courtyards(self):
        # Courtyards surrounded on all four sides need a door from the day rooms.
        directions = ((-1,0,'east'),(1,0,'west'),(0,-1,'south'),(0,1,'north'))
        for i in (1,2):
            for j in (1,2):
                adjacent = [self.cells.get((i+a,j+b)) for a,b,_ in directions]
                if (i,j) in self.cells or None in adjacent:
                    continue
                x,z = i*6+3,j*6+3
                side = next(adjacent.index(r) for r in 'SAKT' if r in adjacent)
                dx,dz,facing = directions[side]
                self.door(x+dx*3,z+dz*3,facing)
                self.patios[x,z] = facing
                for a in range(-2,3):
                    self.put(x+a,0,z,'gravel')
                    self.put(x,0,z+a,'gravel')
                self.put(x-1,1,z-1,'water_cauldron[level=3]')
                self.put(x+1,1,z+1,'flowering_azalea')
                self.put(x+1,1,z-1,self.trim)
                self.put(x+1,2,z-1,'lantern')
                self.put(x-1,1,z+1,self.wood+'_stairs[facing=south]')

    def furnish(self):
        seen = set()
        for (i,j), r in self.cells.items():
            x,z = i*6,j*6
            def tile(a,b,state,y=1):
                self.put(x+a,y,z+b,state)
            def stool(a,b,facing):
                tile(a,b,self.wood+'_stairs[facing='+facing+']')
            def cabinet(a,b):
                tile(a,b,'bookshelf')
                tile(a,b,'bookshelf',2)
            tile(3,3,'lantern[hanging=true]',4)
            if r in seen:
                if r=='K':
                    tile(1,1,'polished_andesite')
                    tile(1,2,'polished_andesite')
                    tile(1,1,'potted_fern',2)
                    tile(5,5,'hay_block')
                    stool(4,1,'east')
                    tile(4,2,self.wood+'_slab[type=top]')
                    tile(4,2,'flower_pot',2)
                elif r=='B':
                    tile(1,1,'cauldron')
                    tile(1,2,'white_wool')
                    tile(5,5,'white_glazed_terracotta')
                    tile(5,4,'white_glazed_terracotta')
                elif r=='T':
                    tile(1,1,'crafting_table')
                    tile(2,1,self.trim)
                    tile(5,5,'scaffolding')
                    tile(1,4,self.wood+'_planks')
                    tile(1,4,'candle[candles=2]',2)
                    tile(1,5,self.wood+'_planks')
                elif r=='N':
                    cabinet(5,1)
                    tile(1,1,'cartography_table')
                    stool(1,2,'south')
                    tile(4,4,self.color+'_carpet')
                    tile(4,5,self.color+'_carpet')
                    tile(5,4,self.color+'_carpet')
                    tile(5,5,self.color+'_carpet')
                else:
                    cabinet(1,5)
                    tile(5,1,self.wood+'_planks')
                    tile(5,1,'potted_azalea_bush',2)
                    stool(1,1,'north')
                    tile(2,1,self.color+'_carpet')
                    tile(2,2,self.color+'_carpet')
                    tile(1,2,self.color+'_carpet')
                    tile(4,5,'bookshelf')
                    tile(5,5,self.wood+'_planks')
                    tile(5,5,'candle[candles=3]',2)
                continue
            seen.add(r)
            if r=='N':
                for a in ((2,3) if self.home.district=='verre' else (1,)):
                    for b,part in ((1,'head'),(2,'foot')):
                        tile(a,b,f'{self.color}_bed[facing=north,part={part}]')
                        self.beds.add((x+a,z+b))
                self.barrel(x+5,z+1,'habitats/bedroom')
                cabinet(5,5)
                tile(4,4,self.color+'_carpet')
            elif r=='A':
                stool(1,1,'west')
                tile(1,2,self.wood+'_slab')
                tile(5,5,'flower_pot')
                tile(4,1,'brown_carpet')
                tile(5,1,'brown_carpet')
                tile(5,4,self.wood+'_slab[type=top]')
            elif r=='K':
                self.barrel(x+1,z+1,'habitats/kitchen')
                tile(2,1,'polished_andesite')
                tile(2,1,'potted_cactus',2)
                tile(5,1,'water_cauldron[level=3]')
                tile(1,5,'crafting_table')
                tile(1,4,'polished_andesite')
                tile(1,4,'candle',2)
                stool(2,5,'south')
                tile(5,5,'campfire[lit=false]')
                for y in range(3,7):
                    tile(5,5,'polished_andesite',y)
            elif r=='B':
                tile(1,1,'water_cauldron[level=3]')
                tile(1,2,'white_carpet')
                self.barrel(x+5,z+5,'habitats/bath')
                tile(1,5,'quartz_stairs[facing=west]')
                tile(5,1,'smooth_quartz')
                tile(5,1,'light_blue_stained_glass_pane',2)
                tile(5,2,'white_carpet')
            elif r=='S':
                stool(1,1,'west')
                stool(1,2,'west')
                tile(2,2,self.wood+'_slab[type=top]')
                tile(4,1,self.color+'_carpet')
                tile(5,1,self.color+'_carpet')
                tile(4,2,self.color+'_carpet')
                tile(5,2,self.color+'_carpet')
                stool(5,4,'east')
                cabinet(5,5)
                tile(1,5,'campfire[lit=false]')
                tile(1,5,'stone_brick_slab[type=top]',2)
            elif r=='T':
                tile(1,1,self.home.bench)
                tile(2,1,self.trim)
                tile(2,1,'lantern',2)
                stool(1,2,'south')
                self.barrel(x+5,z+1,self.home.district+'/'+self.home.name)
                # The last owner's work is left unfinished beside their bench.
                prop = {
                    'maree':'dried_kelp_block', 'sonde':'lectern', 'quille':'stripped_spruce_log[axis=x]',
                    'balise':'redstone_torch', 'soudure':'chipped_anvil', 'ligne':'powered_rail',
                    'bobine':'gray_wool', 'circuit':'repeater', 'ruches':'honeycomb_block',
                    'semis':'potted_fern', 'moulin':'hay_block', 'osier':'bamboo_block',
                    'col':'target', 'antenne':'daylight_detector', 'laine':'blue_wool',
                    'grange':'stripped_oak_log[axis=z]', 'luth':'note_block', 'galerie':'red_glazed_terracotta',
                    'optique':'tinted_glass', 'plan':'cartography_table'
                }[self.home.name.split('-')[1]]
                tile(1,5,self.wood+'_planks')
                tile(1,5,prop,2)
                tile(2,5,self.wood+'_slab[type=top]')
                cabinet(5,5)


def snapshot(m):
    """Render a floor plan from actual block coordinates, taking windows at eye level."""
    layers = []
    for z in range(-1,26):
        floor, details = '', ''
        for x in range(-1,26):
            name = m.blocks.get((x,1,z), '').split('[')[0]
            block = m.blocks.get((x,2,z), '')
            room = m.rooms.get((x,z))
            if room is None and not name:
                room = m.rooms.get((x-1,z)) or m.rooms.get((x,z-1))
            if not room and (x,5,z) in m.blocks and not name:
                room = m.rooms.get((x-1,z-1))
            floor += room or '.'
            if (x,z) in m.doors:
                symbol = 'd'
            elif 'glass' in block:
                symbol = '='
            elif (x,1,z) in m.stocks:
                symbol = '+'
            elif (x,z) in m.beds:
                symbol = 'b'
            elif (x,z)==(9,-1):
                symbol = 'v'
            elif not name or 'carpet' in name:
                symbol = '.'
            else:
                symbol = 'f' if room else '#'
            details += symbol
        layers.append([floor,details])
    return {'name':m.home.name, 'title':m.home.title, 'district':DISTRICTS[m.home.district][0],
            'doors':len(m.doors), 'beds':len(m.beds)//2, 'patios':len(m.patios), 'layers':layers}


def preview(models):
    data = {'homes':[snapshot(m) for m in models], 'palette':COLORS, 'rooms':ROOMS}
    return (PACK/'view.html').read_text(encoding='utf-8').replace(
        '__PLANS__', json.dumps(data, ensure_ascii=False, separators=(',',':')))


def write_archive(models, version, destination):
    import mcschematic
    import nbtlib
    with tempfile.TemporaryDirectory() as work, zipfile.ZipFile(destination, 'w') as archive:
        def add(name, data):
            archive.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)
        add('README.md', (PACK/'README.md').read_bytes())
        add('habitats2060/pack.mcmeta', (PACK/'pack.mcmeta').read_bytes())
        for key in tables():
            file = (TABLES/key).with_suffix('.json')
            add('habitats2060/'+file.relative_to(PACK).as_posix(), file.read_bytes())
        for model in models:
            structure = mcschematic.MCSchematic()
            for (x,y,z), state in model.blocks.items():
                structure.setBlock((x-9,y-1,z+1), state)
            name = model.home.name
            structure.save(work, name, SimpleNamespace(value=VERSIONS[version]))
            file = Path(work)/(name+'.schem')
            doc = nbtlib.load(file)
            if len(doc['BlockEntities']) != len(model.stocks):
                raise ValueError(f'Incomplete loot bindings for {name}')
            add('schematics/'+file.name, gzip.compress(gzip.decompress(file.read_bytes()), mtime=0))


if __name__ == '__main__':
    models = [Model(h) for h in HOMES]
    for key, loot_table in tables().items():
        file = (TABLES/key).with_suffix('.json')
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(json.dumps(loot_table, indent=2)+'\n', encoding='utf-8')
    (PUBLIC/'habitats2060.html').write_text(preview(models), encoding='utf-8')
    for version in VERSIONS:
        write_archive(models, version, PUBLIC/f'habitats2060.{version}.zip')
        print(version, len(models), 'models', sum(len(m.stocks) for m in models), 'stocks')
