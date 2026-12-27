"""Audit the walkable volumes and the two archived WorldEdit versions without a server."""
import gzip
import io
import json
from pathlib import Path
import runpy
import unittest
import zipfile

import nbtlib

ROOT = Path(__file__).resolve().parents[1]
habitats = runpy.run_path(str(ROOT/'scripts/habitats2060.py'))
MODELS = [habitats['Model'](h) for h in habitats['HOMES']]


def neighbours(x,z):
    return {(x-1,z), (x+1,z), (x,z-1), (x,z+1)}


def flood(cells, start):
    reached = {start}
    pending = [start]
    while pending:
        for p in (neighbours(*pending.pop()) & cells) - reached:
            pending.append(p)
            reached.add(p)
    return reached


class HabitatsTest(unittest.TestCase):
    def test_partitions_are_distinct_and_connected(self):
        walls = set()
        for m in MODELS:
            with self.subTest(home=m.home.name):
                self.assertEqual(m.cells[1,0], 'A')
                for symbol in habitats['ROOMS']:
                    cells = {p for p, r in m.cells.items() if r==symbol}
                    self.assertTrue(cells)
                    self.assertEqual(cells, flood(cells, min(cells)))
                # Ignore styles, colours, furniture and names. Compare walls in a horizontal slice.
                partition = frozenset((x,z) for (x,y,z), block in m.blocks.items()
                                      if y==3 and 'vine' not in block and (x%6==0 or z%6==0))
                self.assertNotIn(partition,walls)
                walls.add(partition)
        self.assertEqual(20,len(walls))

    def test_closed_perimeter_and_roof(self):
        for m in MODELS:
            with self.subTest(home=m.home.name):
                for i,j in m.cells:
                    for x in range(i*6,i*6+7):
                        for z in range(j*6,j*6+7):
                            self.assertIn((x,0,z),m.blocks)
                            self.assertIn((x,5,z),m.blocks)
                    for dx,dz in ((1,0),(-1,0),(0,1),(0,-1)):
                        if (i+dx,j+dz) in m.cells:
                            continue
                        for offset in range(-3,4):
                            x = i*6+3+3*dx+offset*abs(dz)
                            z = j*6+3+3*dz+offset*abs(dx)
                            for y in range(1,5):
                                self.assertIn((x,y,z),m.blocks)
        self.assertEqual(6,sum(len(m.patios) for m in MODELS))

    def test_walk_from_porch_to_every_room_door_bed_and_barrel(self):
        for m in MODELS:
            with self.subTest(home=m.home.name):
                walkable = {(9,-1)}
                for x in range(25):
                    for z in range(25):
                        if (x,5,z) not in m.blocks and not any(abs(x-u)<=2 and abs(z-v)<=2 for u,v in m.patios):
                            continue
                        feet = m.blocks.get((x,1,z),'')
                        if (x,z) in m.doors:
                            head = m.blocks[x,2,z]
                            self.assertIn('half=lower',feet)
                            self.assertEqual(head,feet.replace('half=lower','half=upper'))
                        elif (feet and not feet.endswith('_carpet')) or (x,2,z) in m.blocks:
                            continue
                        walkable.add((x,z))
                reached = flood(walkable,(9,-1))
                self.assertTrue(m.doors <= reached)
                self.assertTrue(set(m.patios) <= reached)
                for i,j in m.cells:
                    x,z = i*6+3,j*6+3
                    self.assertIn((x,z),reached)
                    self.assertIn('lantern',m.blocks[x,4,z])
                    self.assertIn((x,5,z),m.blocks)
                self.assertEqual(len(m.beds),4 if m.home.district=='verre' else 2)
                for x,z in m.beds:
                    self.assertTrue(neighbours(x,z) & reached)
                    self.assertNotIn((x,2,z),m.blocks)
                    self.assertNotIn((x,3,z),m.blocks)
                self.assertEqual(4,len(m.stocks))
                for x,y,z in m.stocks:
                    self.assertTrue(neighbours(x,z) & reached)
                    self.assertNotIn((x,y+1,z),m.blocks)

    def test_local_tables_and_rarity(self):
        tables = habitats['tables']()
        self.assertEqual(23,len(tables))
        self.assertEqual(set(tables),{key for m in MODELS for key in m.stocks.values()})
        for key,table in tables.items():
            actual = json.loads((habitats['TABLES']/f'{key}.json').read_text())
            self.assertEqual(actual,table)
            common, rare = actual['pools']
            self.assertEqual(13,common['rolls'])
            self.assertEqual(1,rare['rolls'])
            self.assertEqual(25,sum(e['weight'] for e in rare['entries']))
            self.assertEqual(1,rare['entries'][-1]['weight'])
            self.assertNotIn('diamond',str(actual))
        for m in MODELS:
            for (x,y,z),key in m.stocks.items():
                room = m.rooms[x,z]
                expected = {'B':'habitats/bath','K':'habitats/kitchen','N':'habitats/bedroom',
                            'T':m.home.district+'/'+m.home.name}
                self.assertEqual(expected[room],key)

    def test_worldedit_exports_match_every_voxel_and_loot_binding(self):
        for version, number in habitats['VERSIONS'].items():
            with zipfile.ZipFile(habitats['PUBLIC']/f'habitats2060.{version}.zip') as archive:
                self.assertEqual(20,sum(name.endswith('.schem') for name in archive.namelist()))
                for name in archive.namelist():
                    if name.startswith('habitats2060/'):
                        path = habitats['PACK']/name.removeprefix('habitats2060/')
                        self.assertEqual(archive.read(name),path.read_bytes())
                for m in MODELS:
                    with self.subTest(home=m.home.name,version=version):
                        raw = archive.read(f'schematics/{m.home.name}.schem')
                        data = nbtlib.File.parse(io.BytesIO(gzip.decompress(raw)))
                        self.assertEqual(data['DataVersion'],number)
                        self.assertEqual([data['Metadata']['WEOffset'+axis] for axis in 'XYZ'],[-10,-1,0])
                        self.assertEqual([data[key] for key in ('Width','Height','Length')],[27,7,27])
                        palette = {index:block for block,index in data['Palette'].items()}
                        self.assertLess(len(palette),128)  # all state IDs fit single-byte VarInts
                        blocks = {(i%27-1,i//729,i//27%27-1):palette[n]
                                  for i,n in enumerate(data['BlockData']) if palette[n]!='minecraft:air'}
                        self.assertEqual(blocks,{p:b.split('{')[0] for p,b in m.blocks.items()})
                        stocks = {}
                        for e in data['BlockEntities']:
                            x,y,z = e['Pos']
                            self.assertEqual('minecraft:barrel',e['Id'])
                            key = e['LootTable'].removeprefix('duckcatmine:')
                            self.assertIn(f'habitats2060/data/duckcatmine/loot_table/{key}.json',archive.namelist())
                            stocks[x-1,y,z-1] = key
                        self.assertEqual(stocks,m.stocks)

    def test_preview_in_sync(self):
        self.assertEqual((habitats['PUBLIC']/'habitats2060.html').read_text(),habitats['preview'](MODELS))
