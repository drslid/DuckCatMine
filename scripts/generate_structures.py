#!/usr/bin/env python3
"""Build original Ground Zero streetside structures with nbtlib 2.0.4.

Coordinates are local, facing north (towards decreasing z). The street surface
is y=0. Only carved space below grade and required clearances need explicit
air. The vanilla structure format permits extra metadata alongside each block.
"""
import argparse
import gzip
import io
from pathlib import Path

from nbtlib import Compound, File, Int, List, String

OUTPUT = Path(__file__).resolve().parents[1] / 'apocalypse/src/main/resources/structures'
DATA_VERSION = 5136  # Minecraft Java 26.4
PANE = 'glass_pane[east=true,west=true]'
SIDE = 'glass_pane[north=true,south=true]'
BARS = 'iron_bars[east=true,west=true]'
RAIL = 'iron_bars[north=true,south=true]'
CONCRETE = 'light_gray_concrete'
SILL = 'smooth_stone_slab[type=top]'
EAVES = 'waxed_weathered_cut_copper_slab[type=top]'
LEAVES = 'azalea_leaves[persistent=true]'


def state(name):
    block, _, props = name.partition('[')
    entry = Compound(Name=String('minecraft:' + block))
    if props:
        entry['Properties'] = Compound({k: String(v) for k, v in
                                        (pair.split('=') for pair in props[:-1].split(','))})
    return entry


class Plan:
    def __init__(self, width, depth, basement=0):
        self.width, self.depth, self.basement = width, depth, basement
        self.blocks = {}

    def put(self, x, y, z, name, loot=None):
        if not (0 <= x < self.width and 0 <= z < self.depth and -self.basement <= y < 40):
            raise ValueError(f'Outside plot {(x, y, z)}')
        if self.blocks.get((x, y, z), (None, None))[1]:
            raise ValueError(f'Burying loot at {(x, y, z)}')
        self.blocks[x, y, z] = name, loot

    def fill(self, x, y, z, end_x, end_y, end_z, name):
        if x > end_x or y > end_y or z > end_z:
            raise ValueError(f'Reversed cuboid at {(x, y, z)}')
        for u in range(x, end_x + 1):
            for h in range(y, end_y + 1):
                for v in range(z, end_z + 1):
                    self.put(u, h, v, name)

    def walls(self, x, y, z, end_x, end_y, end_z, name):
        for v in (z, end_z):
            self.fill(x, y, v, end_x, end_y, v, name)
        for u in (x, end_x):
            self.fill(u, y, z + 1, u, end_y, end_z - 1, name)

    def door(self, x, y, z, material='spruce', facing='north'):
        for h, half in enumerate(('lower', 'upper')):
            self.put(x, y + h, z, f'{material}_door[facing={facing},half={half}]')

    def loot(self, x, y, z, table=None, block='barrel', facing='north'):
        self.put(x, y, z, f'{block}[facing={facing}]', table)

    def bed(self, x, y, z, color='white'):
        for i, part in enumerate(('head', 'foot')):
            self.put(x, y, z + i, f'{color}_bed[facing=north,part={part}]')

    def stairs(self, x, floor, z, facing, height=5, block='stone_brick_stairs'):
        """Two lanes with a clear head even where an upper slab crosses a flight."""
        dx, dz = {'west': (-1, 0), 'north': (0, -1), 'south': (0, 1)}[facing]
        for i in range(height):
            u, y, v = x + i * dx, floor + i + 1, z + i * dz
            for lane in (0, 1):
                a, b = u + abs(dz) * lane, v + abs(dx) * lane
                self.put(a, y, b, f'{block}[facing={facing}]')
                self.fill(a, y + 1, b, a, y + 3, b, 'air')

    def condenser(self, x, y, z):
        self.fill(x, y, z, x + 1, y, z + 1, 'light_gray_concrete')
        self.fill(x, y + 1, z, x + 1, y + 1, z + 1, 'iron_trapdoor')
        self.fill(x, y, z - 1, x + 1, y, z - 1, 'iron_trapdoor[open=true,facing=north]')

    def ivy(self, x, y, z, lengths, *, side=False):
        """A broken fringe of foliage. Mature tips keep the authored clearance below."""
        for i, length in enumerate(lengths):
            u, v = (x, z + i) if side else (x + i, z)
            self.put(u, y, v, 'moss_block' if length else LEAVES)
            if length > 2 and (u, y + 1, v) not in self.blocks:
                self.put(u, y + 1, v, LEAVES)
            for h in range(1, length + 1):
                block = 'cave_vines[age=25]' if h == length else 'cave_vines_plant'
                self.put(u, y - h, v, block)

    def thicket(self, x, floor, z, depths):
        """Rooted clumps spread back from the crumbling lip of a roof or pavement."""
        for i, depth in enumerate(depths):
            for j in range(depth):
                u, v = x + i, z + j
                self.put(u, floor, v, 'moss_block')
                self.put(u, floor + 1, v, LEAVES if j + 1 < depth else 'moss_carpet')
                if j + 3 < depth:
                    self.put(u, floor + 2, v, LEAVES)

    def collapse(self, right, floor, front, widths):
        """Tear away the top storey at a corner, leaving the walkable slab intact."""
        roof = floor + 5
        for i, width in enumerate(widths):
            x, z = right - width, front + i
            self.fill(x + 1, floor + 1, z, right, roof + 1, z, 'air')
            self.put(x, roof, z, 'cracked_stone_bricks' if i % 2 else 'andesite')
            self.fill(x, roof + 1, z, x, roof + 1 + i % 2, z, 'iron_bars')
            self.put(right, floor, z, 'cracked_stone_bricks')
        self.fill(right, floor + 1, front, right, floor + 2, front, 'cracked_stone_bricks')
        self.fill(right, floor + 3, front, right, floor + 4, front, 'iron_bars')
        self.put(right - 1, floor + 1, front, 'andesite_slab')
        self.put(right, floor + 1, front + 1, 'stone_brick_slab')

    def encode(self, mirrored=False):
        palette, blocks = {}, List[Compound]()
        top = max(y for _, y, _ in self.blocks)
        for (x, y, z), (name, loot) in sorted(self.blocks.items(), key=lambda it: it[0][::-1]):
            if mirrored:
                x = self.width - 1 - x
                name = (name.replace('east', '@').replace('west', 'east').replace('@', 'west')
                        .replace('left', '@').replace('right', 'left').replace('@', 'right'))
            entry = Compound(pos=List[Int]([x, y + self.basement, z]),
                             state=Int(palette.setdefault(name, len(palette))))
            if loot:
                entry['city_loot'] = String(loot)
            blocks.append(entry)
        data = File(dict(DataVersion=Int(DATA_VERSION), city_floor=Int(self.basement),
                         size=List[Int]([self.width, top + self.basement + 1, self.depth]),
                         palette=List[Compound]([state(name) for name in palette]),
                         blocks=blocks, entities=List[Compound]()))
        buf = io.BytesIO()
        data.write(buf)
        return gzip.compress(buf.getvalue(), compresslevel=9, mtime=0)


def gable(p, x, y, z, right, back, roof, wall, across=False):
    """Eaves extend past the gable wall, with a different ridge axis on the garage."""
    span = right - x if across else back - z
    for i in range(span // 2 + 1):
        a, b = i, span - i
        for offset, face in ((a, 'east' if across else 'south'), (b, 'west' if across else 'north')):
            block = roof + ('_slab' if a == b else f'_stairs[facing={face}]')
            if across:
                p.fill(x + offset, y + i, z, x + offset, y + i, back, block)
            else:
                p.fill(x, y + i, z + offset, right, y + i, z + offset, block)
        if b - a > 1:
            if across:
                for v in (z + 1, back - 1):
                    p.fill(x + a + 1, y + i, v, x + b - 1, y + i, v, wall)
            else:
                for u in (x + 1, right - 1):
                    p.fill(u, y + i, z + a + 1, u, y + i, z + b - 1, wall)


def front_room(p, resident):
    """Keep the hall at x=6..8 and the route to the kitchen at z=6 clear."""
    if resident == 'gardener':
        # The conservatory has spread indoors from the broken bay window.
        p.fill(2, 1, 3, 5, 1, 3, 'spruce_planks')
        for x, plant in enumerate(('fern', 'azalea_bush', 'dandelion', 'dead_bush'), 2):
            p.put(x, 2, 3, 'potted_' + plant)
        p.put(2, 1, 4, 'composter[level=3]')
        p.put(2, 1, 5, 'crafting_table')
        p.fill(4, 1, 5, 5, 1, 5, 'birch_stairs[facing=south]')
        p.put(3, 1, 4, 'moss_carpet')
        p.put(2, 4, 6, 'moss_block')
        p.put(2, 3, 6, 'cave_vines[age=25]')
    elif resident == 'scout':
        # A map room improvised behind the shutters, with a radio on the desk.
        p.fill(2, 1, 3, 2, 3, 3, 'bookshelf')
        p.put(3, 1, 3, 'cartography_table')
        p.fill(4, 1, 3, 5, 1, 3, 'dark_oak_planks')
        p.put(4, 2, 3, 'note_block')
        p.put(4, 3, 3, 'iron_bars')
        p.put(5, 2, 3, 'lantern')
        p.put(4, 1, 4, 'dark_oak_stairs[facing=south]')
        p.fill(2, 1, 4, 2, 1, 5, 'red_wool')
        p.put(2, 1, 6, 'crafting_table')
        p.fill(2, 3, 4, 2, 3, 6, 'spruce_slab')
        p.put(3, 1, 5, 'red_carpet')
    elif resident == 'tailor':
        # Half-finished cloth on the cutting table, bolts on the wall.
        p.put(2, 1, 3, 'loom[facing=east]')
        p.fill(3, 1, 3, 4, 1, 3, 'birch_slab[type=top]')
        p.fill(3, 2, 3, 4, 2, 3, 'cyan_carpet')
        p.put(3, 1, 4, 'birch_stairs[facing=south]')
        p.fill(2, 1, 5, 2, 1, 6, 'oak_planks')
        for z, color in ((5, 'cyan'), (6, 'pink')):
            p.put(2, 2, z, color + '_wool')
            p.put(2, 3, z, 'oak_slab')
        p.put(5, 1, 3, 'crafting_table')
        p.fill(4, 1, 4, 4, 1, 5, 'pink_carpet')
    elif resident == 'collector':
        # An abandoned listening room, with the speakers flanking a broken TV.
        p.fill(2, 1, 3, 2, 1, 6, 'dark_oak_planks')
        p.put(2, 2, 4, 'black_concrete')
        p.put(2, 2, 5, 'cracked_deepslate_tiles')
        for z in (3, 6):
            p.put(2, 2, z, 'note_block')
        p.fill(5, 1, 4, 5, 1, 5, 'spruce_stairs[facing=east]')
        p.put(3, 1, 4, 'oak_slab')
        p.put(4, 1, 5, 'orange_carpet')
        p.fill(5, 1, 3, 5, 3, 3, 'bookshelf')
        p.put(5, 4, 4, 'cobweb')
    else:
        raise ValueError(f'No home interior for {resident}')


def orchard(p):
    """Slate mansard with paired copper dormers. An old drying loft for the orchard."""
    gable(p, 9, 5, 0, 14, 13, 'deepslate_tile', 'bricks', across=True)
    timber = 'stripped_spruce_log'
    p.fill(1, 5, 1, 8, 5, 1, timber + '[axis=x]')
    p.fill(5, 4, 0, 9, 4, 0, 'waxed_weathered_cut_copper_stairs[facing=south]')
    p.fill(3, 1, 1, 4, 1, 1, 'moss_block')
    p.put(3, 2, 1, 'azalea')
    p.put(4, 2, 1, 'fern')
    p.put(4, 8, 2, 'air')
    p.fill(10, 4, 0, 13, 4, 0, EAVES)
    p.ivy(0, 9, 1, (4, 2, 0, 1))

    p.walls(0, 10, 1, 10, 10, 13, EAVES)
    p.walls(1, 11, 2, 9, 12, 12, 'deepslate_tiles')
    for z, facing in ((2, 'south'), (12, 'north')):
        p.fill(1, 13, z, 9, 13, z, f'deepslate_tile_stairs[facing={facing}]')
    for x, facing in ((1, 'east'), (9, 'west')):
        p.fill(x, 13, 3, x, 13, 11, f'deepslate_tile_stairs[facing={facing}]')
    p.fill(2, 14, 3, 8, 14, 11, 'deepslate_tiles')
    p.fill(3, 15, 4, 7, 15, 10, 'deepslate_tile_slab')
    for x in (3, 7):
        for side in (x - 1, x + 1):
            p.fill(side, 11, 1, side, 12, 2, timber)
        p.fill(x, 11, 1, x, 12, 1, PANE)
        p.fill(x, 11, 2, x, 12, 2, 'air')
        gable(p, x - 2, 13, 0, x + 2, 3, 'waxed_weathered_cut_copper', 'white_terracotta', across=True)
    p.fill(4, 11, 12, 6, 12, 12, PANE)
    p.fill(2, 11, 10, 2, 16, 10, 'bricks')
    p.put(2, 17, 10, 'mud_brick_wall')
    p.put(2, 14, 10, 'cracked_stone_bricks')

    p.fill(2, 11, 4, 2, 12, 5, 'hay_block')
    p.put(3, 11, 5, 'hay_block[axis=x]')
    p.loot(3, 11, 6, 'stockpile', facing='east')
    p.fill(7, 11, 5, 8, 11, 5, 'oak_planks')
    p.put(7, 12, 5, 'potted_fern')
    p.put(8, 12, 5, 'potted_dead_bush')
    p.put(8, 11, 6, 'composter[level=4]')
    p.fill(2, 13, 7, 8, 13, 7, timber + '[axis=x]')
    p.put(3, 12, 7, 'lantern[hanging=true]')
    p.put(2, 12, 9, 'cobweb')
    p.put(2, 11, 9, 'smoker[facing=east]')


def lockdown(p):
    """A low reinforced garage, crenellated parapets and a raised radio lookout."""
    plate = 'polished_deepslate'
    p.fill(9, 5, 0, 14, 5, 13, plate)
    p.walls(10, 6, 1, 13, 6, 12, 'stone_bricks')
    p.condenser(11, 6, 8)
    p.fill(10, 4, 0, 12, 4, 0, 'yellow_concrete')
    p.put(11, 4, 0, 'black_concrete')
    p.fill(1, 5, 1, 8, 5, 1, 'stone_bricks')
    p.fill(3, 7, 1, 5, 8, 1, BARS)
    p.fill(5, 4, 0, 9, 4, 1, plate)
    for x in (5, 9):
        p.fill(x, 1, 0, x, 3, 0, 'polished_andesite')
        p.put(x, 4, 0, 'chiseled_stone_bricks')
    p.ivy(0, 9, 1, (2, 1, 0))

    # One continuous room under two roof heights. The lookout's front and
    # side slits let a player see both the street and the neighbouring lane.
    p.fill(0, 10, 1, 10, 10, 1, plate)
    p.walls(1, 11, 2, 9, 12, 12, 'stone_bricks')
    p.fill(1, 13, 2, 9, 13, 12, plate)
    p.walls(1, 14, 2, 9, 14, 12, 'stone_bricks')
    for x in (2, 4, 6, 8):
        p.put(x, 14, 12, 'stone_brick_slab')
    for z in (4, 6, 8, 10):
        p.put(9, 14, z, 'stone_brick_slab')
    p.fill(2, 13, 3, 5, 14, 7, 'air')
    p.walls(1, 13, 2, 6, 14, 8, 'stone_bricks')
    for x in (1, 6):
        p.fill(x, 10, 2, x, 14, 2, 'polished_andesite')
        p.fill(x, 13, 4, x, 13, 6, SIDE)
    p.fill(2, 12, 2, 5, 13, 2, PANE)
    p.fill(2, 12, 1, 5, 12, 1, BARS)
    p.fill(1, 12, 4, 1, 12, 6, SIDE)
    p.fill(4, 12, 12, 6, 12, 12, PANE)
    p.fill(0, 15, 1, 7, 15, 9, plate)
    p.fill(2, 16, 3, 5, 16, 7, 'polished_andesite_slab')
    p.fill(2, 16, 5, 2, 19, 5, 'iron_bars')
    p.fill(1, 18, 5, 3, 18, 5, BARS)
    p.put(2, 20, 5, 'lightning_rod')
    p.put(5, 14, 2, 'cracked_stone_bricks')

    p.fill(2, 11, 3, 5, 11, 3, 'dark_oak_planks')
    p.put(2, 12, 3, 'note_block')
    p.put(2, 13, 3, 'iron_bars')
    p.put(3, 11, 3, 'cartography_table')
    p.put(4, 11, 4, 'dark_oak_stairs[facing=south]')
    p.put(5, 12, 3, 'lantern')
    p.loot(3, 11, 6, 'survivor', 'chest', 'east')
    p.fill(2, 11, 6, 2, 12, 7, 'red_wool')
    p.fill(2, 11, 10, 3, 11, 11, 'green_wool')
    p.put(2, 12, 11, 'cobweb')
    p.put(7, 11, 3, 'fletching_table')


def heath(p):
    """Steep chalet with exposed trusses, a cross gable and a weaver's loft."""
    beam = 'dark_oak_log'
    joist = beam + '[axis=x]'
    gable(p, 9, 10, 4, 14, 11, 'brick', 'spruce_planks')
    p.fill(1, 5, 1, 9, 5, 1, joist)
    p.fill(1, 9, 1, 9, 9, 1, joist)
    p.fill(1, 6, 1, 1, 8, 1, beam)
    p.fill(10, 5, 3, 13, 5, 3, joist)
    p.fill(10, 6, 4, 13, 6, 4, 'spruce_fence[east=true,west=true]')
    p.fill(9, 6, 4, 9, 9, 4, beam)
    p.fill(13, 6, 4, 13, 9, 4, beam)
    p.put(12, 8, 5, 'air')

    # Each step of the main roof rises two blocks. Solid risers close the
    # gaps under the tiles, even beside the tall window in the front truss.
    for i in range(5):
        y = 10 + 2 * i
        for x, facing in ((i, 'east'), (10 - i, 'west')):
            p.fill(x, y - 1, 1, x, y - 1, 13, 'bricks')
            p.fill(x, y, 1, x, y, 13, f'brick_stairs[facing={facing}]')
        for z in (2, 12):
            p.fill(i + 1, y - 1, z, 9 - i, y, z, 'spruce_planks')
    p.fill(5, 19, 1, 5, 19, 13, beam + '[axis=z]')
    p.ivy(7, 9, 1, (1, 0, 4, 3))
    p.ivy(10, 10, 4, (2, 0, 3, 1))
    for z in (2, 12):
        p.fill(3, 12, z, 7, 13, z, PANE)
        p.fill(4, 14, z, 6, 15, z, PANE)
        p.fill(5, 11, z, 5, 17, z, beam)
        p.fill(2, 11, z, 8, 11, z, joist)
        p.fill(3, 14, z, 7, 14, z, joist)
    p.fill(3, 15, 7, 7, 15, 7, joist)
    p.fill(5, 16, 7, 5, 18, 7, beam)
    p.fill(3, 14, 6, 3, 14, 8, 'glass')
    p.fill(5, 13, 7, 5, 14, 7, 'iron_chain')
    p.put(5, 12, 7, 'lantern[hanging=true]')
    p.fill(2, 11, 10, 2, 15, 10, 'stone_bricks')
    p.put(2, 16, 10, 'brick_wall')

    p.fill(2, 11, 3, 4, 11, 3, 'spruce_planks')
    p.put(2, 11, 4, 'loom[facing=east]')
    for x, color in enumerate(('cyan', 'white', 'pink'), 2):
        p.put(x, 12, 3, color + '_wool')
    p.loot(3, 11, 6, 'cellar', 'chest', 'east')
    p.fill(7, 11, 4, 7, 11, 6, 'birch_slab[type=top]')
    p.fill(7, 12, 4, 7, 12, 5, 'cyan_carpet')
    p.put(7, 12, 6, 'flower_pot')
    p.put(6, 11, 4, 'birch_stairs[facing=west]')
    p.fill(2, 11, 8, 3, 11, 8, 'pink_wool')
    p.put(2, 12, 8, 'cobweb')


def hill(p):
    """Stepped concrete and glass. A collector has left a rooftop listening studio."""
    trim = 'gray_concrete'
    slab = 'smooth_quartz_slab[type=top]'
    p.fill(0, 5, 1, 9, 5, 1, trim)
    p.fill(9, 5, 3, 14, 5, 3, slab)
    p.fill(5, 4, 0, 9, 4, 1, slab)
    for x in (2, 5):
        p.fill(x, 1, 1, x, 4, 1, 'waxed_exposed_cut_copper')
        p.fill(x, 6, 1, x, 9, 1, 'waxed_exposed_cut_copper')
    p.fill(7, 6, 2, 8, 8, 2, 'gray_stained_glass')
    p.fill(1, 9, 1, 9, 9, 1, trim)
    p.fill(0, 10, 1, 10, 10, 1, slab)
    p.fill(10, 10, 4, 14, 10, 11, 'smooth_quartz')
    p.fill(10, 9, 4, 14, 9, 4, trim)
    p.fill(13, 6, 4, 13, 8, 4, 'orange_terracotta')
    p.put(12, 8, 5, 'air')
    p.ivy(10, 10, 4, (2, 0, 3))
    p.condenser(11, 11, 7)
    p.thicket(1, 10, 2, (2, 1, 2, 1))
    p.fill(5, 11, 2, 9, 11, 2, 'glass_pane[east=true,west=true]')

    p.walls(1, 11, 4, 9, 13, 12, 'calcite')
    p.fill(2, 11, 4, 7, 12, 4, 'light_blue_stained_glass')
    p.fill(1, 11, 5, 1, 12, 8, 'light_blue_stained_glass')
    p.fill(4, 12, 12, 7, 12, 12, PANE)
    p.fill(8, 11, 3, 9, 13, 4, 'orange_terracotta')
    p.fill(0, 13, 3, 9, 13, 6, 'smooth_quartz')
    p.walls(1, 14, 7, 9, 14, 12, trim)
    p.fill(2, 14, 7, 8, 14, 7, 'light_blue_stained_glass')
    p.fill(0, 15, 6, 10, 15, 13, 'smooth_quartz')
    p.fill(3, 15, 8, 6, 15, 10, 'light_blue_stained_glass')
    p.thicket(6, 13, 3, (1, 2, 1))
    p.ivy(0, 13, 3, (2, 1, 0), side=True)

    p.fill(2, 11, 10, 2, 12, 11, 'bookshelf')
    p.fill(3, 11, 11, 6, 11, 11, 'dark_oak_planks')
    p.fill(4, 12, 11, 5, 12, 11, 'black_concrete')
    for x in (3, 6):
        p.put(x, 12, 11, 'note_block')
    p.fill(4, 11, 9, 5, 11, 9, 'birch_stairs[facing=north]')
    p.loot(3, 11, 6, 'hardware', facing='east')
    p.fill(6, 11, 5, 8, 11, 5, 'oak_planks')
    p.put(8, 12, 5, 'lantern')
    p.put(7, 12, 5, 'daylight_detector')
    p.put(8, 11, 6, 'crafting_table')


def workshop_trim(p, timber, tile, accent, *, front, glazing):
    """Continue each trade's materials from pavement to landing. Keep the two guest routes clear."""
    p.fill(1, 5, 1, 9, 5, 1, timber)
    p.fill(6, 9, 1, 9, 9, 1, timber)
    p.fill(6, 0, 3, 8, 0, 9, tile)
    p.fill(7, 0, 3, 7, 0, 8, accent)
    p.fill(2, 0, 3, 5, 0, 5, timber)
    p.fill(2, 4, 6, 8, 4, 6, timber)
    p.put(6, 3, 6, 'lantern[hanging=true]')
    p.fill(2, 5, 8, 8, 5, 8, timber)
    p.fill(3, 5, 8, 7, 5, 8, tile)
    p.fill(2, 5, 5, 4, 5, 6, accent)
    p.put(2, 6, 6, timber)
    p.put(3, 9, 6, 'lantern[hanging=true]')
    p.fill(6, 5, 3, 8, 5, 6, tile)
    p.fill(6, 6, 2, 8, 6, 2, accent)
    p.put(6, 6, 4, 'quartz_stairs[facing=west]')
    # A lit workbench at the rear of the cellar, without encroaching on CellarStock.
    p.put(5, -3, 11, 'lantern')
    p.fill(2, -4, 8, 2, -4, 10, timber)
    p.fill(11, -4, 3, 12, -4, 3, tile)
    p.put(12, -2, 3, 'cobweb')
    # Keep the utility box at z=7. High lights above the cellar stairs borrow
    # daylight without exposing the garage bench at street level.
    p.fill(13, 4, front, 13, 4, 12, timber)
    for z in (front, 7, 12):
        p.fill(13, 2, z, 13, 4, z, tile)
        p.put(13, 1, z, 'cracked_stone_bricks')
        p.put(14, 4, z, accent)
    for z in (front + 1, 9):
        p.fill(13, 3, z, 13, 3, z + 1, glazing)
        p.fill(14, 2, z, 14, 2, z + 1, SILL)
    p.fill(13, 4, 1 + front, 13, 4, 2 + front, accent)
    p.fill(14, 1, 8, 14, 1, 11, 'moss_block')
    p.put(14, 2, 8, LEAVES)
    p.put(14, 2, 11, LEAVES)
    p.put(14, 3, 11, LEAVES)
    p.fill(13, 2, 12, 13, 3, 12, 'mossy_stone_bricks')
    # The return wall faces the back garden.
    p.fill(10, 4, 12, 12, 4, 12, timber)
    p.fill(11, 3, 12, 12, 3, 12, glazing)
    p.fill(10, 1, 13, 11, 1, 13, LEAVES)
    p.put(10, 2, 13, LEAVES)


def baker(p):
    """A half-timbered bakehouse, striped awning and brick ovens under double flues."""
    timber = 'dark_oak_planks'
    workshop_trim(p, timber, 'smooth_sandstone', 'red_terracotta', front=1, glazing='yellow_stained_glass')
    for x in (1, 6, 9):
        p.fill(x, 6, 1, x, 9, 1, 'stripped_dark_oak_log')
    p.fill(2, 9, 1, 5, 9, 1, 'stripped_dark_oak_log[axis=x]')
    p.fill(7, 7, 2, 8, 8, 2, 'yellow_stained_glass')
    p.put(4, 8, 2, 'air')
    for x in range(1, 6):
        stripe = 'white' if x % 2 == 0 else 'red'
        p.put(x, 4, 1, stripe + '_wool')
        p.put(x, 4, 0, stripe + '_wool')
        p.put(x, 3, 0, stripe + '_carpet' if x == 3 else 'dark_oak_slab[type=top]')
    p.fill(1, 1, 1, 1, 3, 1, 'dark_oak_fence')
    # The low shed roof slopes back over the workshop. Its paired flues carry up beyond the house.
    for step in range(4):
        z = 3 * step
        p.fill(10, 5 + step, z, 14, 5 + step, z + 2, 'bricks')
        p.fill(10, 5 + step, z, 14, 5 + step, z, 'brick_stairs[facing=south]')
        if step:
            p.fill(13, 5, z, 13, 4 + step, z + 2, 'red_terracotta')
    p.fill(9, 8, 12, 14, 8, 13, 'bricks')
    p.fill(9, 5, 12, 13, 7, 12, 'red_terracotta')
    p.fill(13, 5, 6, 13, 5, 12, timber)
    p.fill(13, 6, 10, 13, 6, 11, 'yellow_stained_glass')
    p.ivy(14, 8, 11, (4, 1), side=True)
    for x, top in ((11, 16), (12, 14)):
        p.fill(x, 6, 3, x, top, 3, 'bricks')
        p.put(x, 10, 3, 'cracked_stone_bricks')
        p.put(x, top, 3, 'polished_blackstone')
        p.put(x, top + 1, 3, 'mud_brick_wall')
    p.ivy(10, 5, 0, (1, 0, 1, 3))

    # Red tile hipped roof. Close each row beneath the eaves and inset the two display windows.
    p.walls(1, 11, 2, 9, 12, 12, 'smooth_sandstone')
    p.walls(0, 13, 1, 10, 13, 13, 'brick_slab[type=top]')
    for i in range(4):
        p.walls(1 + i, 13 + i, 2 + i, 9 - i, 13 + i, 12 - i, 'bricks')
    p.fill(5, 17, 6, 5, 17, 8, 'brick_slab')
    for x in (3, 7):
        p.fill(x - 1, 11, 1, x + 1, 12, 1, timber)
        p.fill(x, 11, 1, x, 12, 1, PANE)
        p.fill(x, 11, 2, x, 12, 2, 'air')
        p.fill(x - 1, 10, 1, x + 1, 10, 1, 'dark_oak_slab[type=top]')
        p.fill(x - 1, 13, 0, x + 1, 13, 2, 'dark_oak_stairs[facing=south]')
    p.fill(4, 11, 12, 6, 12, 12, PANE)
    # A serving counter below the window, abandoned cakes and cooling trays.
    p.fill(2, 1, 3, 5, 1, 3, 'smooth_sandstone')
    p.put(3, 2, 3, 'cake[bites=4]')
    p.put(4, 2, 3, 'cake')
    p.put(5, 2, 3, 'potted_fern')
    p.put(2, 1, 4, 'composter[level=3]')
    p.put(2, 1, 5, 'crafting_table')
    p.fill(4, 1, 5, 5, 1, 5, 'spruce_stairs[facing=north,half=top]')
    p.put(5, 2, 5, 'iron_trapdoor')
    p.fill(2, -3, 8, 2, -3, 9, 'hay_block[axis=x]')
    p.fill(11, -3, 3, 12, -3, 3, 'white_wool')
    p.fill(2, 11, 3, 3, 11, 4, 'hay_block')
    p.fill(2, 12, 3, 2, 12, 5, 'white_wool')
    p.put(2, 11, 5, 'hay_block')
    p.loot(3, 11, 6, 'stockpile', facing='east')
    p.put(2, 11, 9, 'smoker[facing=east]')
    p.fill(2, 12, 9, 2, 14, 9, 'bricks')
    p.fill(7, 11, 4, 8, 11, 6, 'birch_planks')
    p.put(8, 12, 4, 'lantern')
    p.put(7, 12, 6, 'flower_pot')
    p.fill(2, 13, 7, 8, 13, 7, timber)
    p.put(3, 12, 7, 'lantern[hanging=true]')


def clockmaker(p):
    """Verdigris bell tower with a five-block dial and a workshop open to the rafters."""
    metal = 'waxed_weathered_cut_copper'
    workshop_trim(p, 'dark_oak_planks', 'polished_tuff', 'waxed_exposed_cut_copper',
                  front=1, glazing='gray_stained_glass')
    p.fill(9, 5, 0, 14, 5, 13, 'polished_deepslate')
    p.walls(10, 6, 1, 13, 6, 12, metal + '_slab')
    p.fill(11, 5, 5, 12, 5, 10, 'gray_stained_glass')
    p.fill(10, 4, 0, 13, 4, 0, metal + '_stairs[facing=south]')
    p.fill(1, 6, 1, 1, 9, 1, 'polished_tuff')
    p.fill(3, 7, 1, 5, 8, 1, BARS)
    p.fill(2, 9, 1, 9, 9, 1, metal)
    p.fill(6, 7, 1, 8, 8, 1, 'waxed_exposed_copper_grate')
    p.ivy(9, 5, 0, (2, 0, 1, 0, 2))
    p.walls(1, 11, 2, 9, 13, 12, 'tuff_bricks')
    p.fill(0, 14, 1, 10, 14, 13, metal)
    p.fill(1, 15, 2, 9, 15, 12, metal + '_slab')
    p.fill(4, 12, 12, 6, 12, 12, PANE)
    p.fill(1, 12, 4, 1, 13, 6, SIDE)
    p.fill(2, 12, 2, 5, 13, 2, PANE)
    # Tower with a square base and four diminishing copper caps.
    p.fill(2, 14, 3, 6, 15, 7, 'air')
    p.walls(1, 14, 2, 7, 19, 8, 'polished_tuff')
    for x in (1, 7):
        p.fill(x, 15, 4, x, 18, 6, 'yellow_stained_glass')
        p.fill(x, 10, 1, x, 19, 1, 'chiseled_tuff_bricks')
    for y, row in enumerate((' ... ', '.....', '..###', '..#..', ' .#. '), 15):
        for x, mark in enumerate(row, 2):
            p.put(x, y, 1, {' ': metal, '.': 'smooth_quartz', '#': 'polished_blackstone'}[mark])
    p.put(4, 17, 0, 'waxed_chiseled_copper')
    for i in range(4):
        p.fill(i, 20 + i, 1 + i, 8 - i, 20 + i, 9 - i, metal)
        p.walls(i, 20 + i, 1 + i, 8 - i, 20 + i, 9 - i, metal + '_slab')
    p.put(4, 24, 5, 'lightning_rod')
    # Dead clocks on the wall, a vice and loose components on the bench.
    p.fill(2, 1, 3, 2, 3, 3, 'bookshelf')
    p.put(3, 1, 3, 'cartography_table')
    p.fill(4, 1, 3, 5, 1, 3, 'dark_oak_planks')
    p.put(4, 2, 3, 'note_block')
    p.put(2, 2, 5, 'grindstone[facing=south]')
    p.put(5, 2, 3, 'lantern')
    p.fill(2, 1, 4, 2, 1, 5, 'spruce_planks')
    p.put(2, 1, 6, 'crafting_table')
    p.put(2, 2, 4, 'waxed_chiseled_copper')
    p.put(2, 3, 5, 'chiseled_tuff')
    p.put(4, 1, 4, 'dark_oak_stairs[facing=south]')
    p.fill(2, -3, 8, 2, -3, 10, 'waxed_exposed_copper_grate')
    p.fill(11, -3, 3, 12, -3, 3, 'waxed_chiseled_copper')
    # Two hanging counterweights flank a maintenance catwalk over the storage floor.
    p.fill(2, 16, 5, 6, 16, 5, 'dark_oak_planks')
    for x, y in ((2, 12), (6, 13)):
        p.fill(x, y + 1, 5, x, 15, 5, 'iron_chain')
        p.put(x, y, 5, 'waxed_exposed_cut_copper')
    p.put(4, 15, 5, 'lantern[hanging=true]')
    p.fill(2, 11, 3, 5, 11, 3, 'spruce_planks')
    p.put(2, 12, 3, 'note_block')
    p.put(3, 11, 3, 'cartography_table')
    p.put(4, 12, 3, 'waxed_copper_grate')
    p.put(5, 12, 3, 'lantern')
    p.loot(3, 11, 6, 'survivor', 'chest', 'east')
    p.put(7, 11, 3, 'fletching_table')
    p.fill(2, 11, 10, 2, 12, 11, 'bookshelf')
    p.fill(4, 11, 11, 6, 11, 11, metal + '_stairs[facing=south]')
    p.put(5, 12, 11, 'cobweb')


def mariner(p):
    """An overturned hull over the chart room. The wing supports a striped harbour light."""
    hull = 'dark_oak_planks'
    workshop_trim(p, hull, 'birch_planks', 'cyan_terracotta', front=4, glazing='blue_stained_glass')
    p.fill(2, 9, 1, 8, 9, 1, 'stripped_birch_log[axis=x]')
    p.fill(6, 7, 2, 8, 8, 2, 'blue_stained_glass')
    p.fill(5, 4, 0, 9, 4, 0, 'dark_prismarine_stairs[facing=south]')
    p.fill(9, 5, 3, 14, 5, 3, 'dark_prismarine')
    p.fill(10, 6, 4, 12, 6, 4, BARS)
    for x in (9, 13):
        p.fill(x, 6, 4, x, 9, 4, 'stripped_birch_log')
        p.fill(x, 1, 3, x, 4, 3, 'iron_chain')
    p.put(12, 8, 5, 'air')
    p.fill(9, 10, 4, 14, 10, 11, 'dark_prismarine')
    p.ivy(10, 10, 4, (1, 3, 0, 1))
    # A continuous rail surrounds the lantern room. The lens sits behind amber panes.
    for h in range(11, 17):
        p.fill(10, h, 6, 13, h, 9, 'red_concrete' if h in (13, 14) else 'white_concrete')
        if h in (12, 15):
            p.put(11, h, 6, 'gray_stained_glass')
    p.fill(9, 17, 5, 14, 17, 10, 'polished_deepslate')
    for z in (5, 10):
        p.fill(10, 18, z, 13, 18, z, BARS)
    for x in (9, 14):
        p.fill(x, 18, 6, x, 18, 9, RAIL)
        for z in (5, 10):
            p.put(x, 18, z, 'polished_deepslate_wall')
    p.walls(10, 18, 6, 13, 19, 9, 'yellow_stained_glass')
    for x in (10, 13):
        for z in (6, 9):
            p.fill(x, 18, z, x, 19, z, 'polished_deepslate')
    p.fill(11, 18, 7, 12, 19, 8, 'shroomlight')
    for i in range(3):
        p.fill(9 + i, 20 + i, 5 + i, 14 - i, 20 + i, 10 - i, 'dark_prismarine')
    p.put(12, 23, 8, 'lightning_rod')

    # The upper courses narrow towards the keel. Two ribs cross the room.
    p.walls(1, 11, 2, 9, 12, 12, 'stripped_birch_log')
    for z in (2, 12):
        p.fill(3, 11, z, 7, 12, z, PANE)
        p.fill(5, 11, z, 5, 12, z, 'dark_oak_log')
    p.fill(1, 13, 2, 1, 13, 12, hull)
    p.fill(9, 13, 2, 9, 13, 12, hull)
    for i, inset in enumerate((0, 1, 3)):
        for edge, face in ((inset, 'east'), (10 - inset, 'west')):
            p.fill(edge, 13 + i, 1, edge, 13 + i, 13, 'dark_oak_stairs[facing=' + face + ']')
        for z in (2, 12):
            p.fill(inset + 1, 13 + i, z, 9 - inset, 13 + i, z, 'cyan_terracotta')
    for x in (2, 8):
        p.fill(x, 14, 1, x, 14, 13, hull)
    p.fill(4, 15, 1, 6, 15, 13, hull)
    p.fill(5, 16, 1, 5, 16, 13, 'stripped_spruce_log[axis=z]')
    for z in (4, 9):
        p.fill(2, 13, z, 8, 13, z, 'stripped_spruce_log[axis=x]')
        p.put(5, 14, z, 'dark_oak_log')
        p.put(2, 12, z, 'lantern[hanging=true]')
    # A model schooner and workbench, with coils of rope down below.
    p.put(2, 1, 3, 'loom[facing=east]')
    p.fill(3, 1, 3, 4, 1, 3, 'dark_prismarine')
    p.put(5, 1, 3, 'crafting_table')
    p.fill(3, 2, 3, 4, 2, 3, 'spruce_slab[type=top]')
    p.put(3, 3, 3, 'birch_fence')
    p.put(4, 3, 3, 'white_wool')
    p.put(2, 1, 5, 'cartography_table')
    p.put(2, 1, 6, 'bookshelf')
    p.fill(4, 1, 5, 5, 1, 5, 'birch_stairs[facing=south]')
    p.put(2, 2, 6, 'sea_pickle[waterlogged=false]')
    p.fill(2, -3, 8, 2, -3, 10, 'stripped_oak_log[axis=x]')
    p.fill(12, -3, 3, 12, -1, 3, 'iron_chain')
    p.fill(2, 11, 3, 4, 11, 3, 'bookshelf')
    p.put(2, 11, 4, 'loom[facing=east]')
    p.put(3, 12, 3, 'potted_dead_bush')
    p.loot(3, 11, 6, 'cellar', 'chest', 'east')
    p.fill(6, 11, 5, 7, 11, 7, 'spruce_planks')
    p.put(6, 11, 6, 'cartography_table')
    p.put(7, 12, 5, 'lantern')
    p.put(7, 12, 7, 'sea_pickle[waterlogged=false]')
    p.put(5, 11, 6, 'dark_oak_stairs[facing=west]')
    p.fill(2, 11, 9, 2, 11, 11, 'blue_wool')
    p.put(2, 12, 11, 'cobweb')


def painter(p):
    """Split-level white studio with a broad, north-lit sawtooth roof over a recessed gallery."""
    dark = 'polished_blackstone'
    white = 'smooth_quartz'
    glass = 'light_blue_stained_glass'
    workshop_trim(p, 'birch_planks', white, 'yellow_terracotta', front=4, glazing=glass)
    p.fill(0, 5, 1, 9, 5, 1, dark)
    p.fill(9, 5, 3, 14, 5, 3, 'smooth_quartz_slab[type=top]')
    p.fill(7, 6, 2, 8, 8, 2, 'gray_stained_glass')
    p.fill(8, 6, 1, 8, 9, 1, 'yellow_concrete')
    p.fill(1, 6, 1, 1, 10, 1, 'blue_concrete')
    p.fill(5, 4, 0, 9, 4, 1, 'smooth_quartz_slab[type=top]')
    p.fill(0, 10, 1, 10, 10, 1, dark)
    p.fill(10, 10, 4, 14, 10, 11, dark)
    p.fill(10, 9, 4, 13, 9, 4, 'red_concrete')
    p.put(12, 8, 5, 'air')
    p.ivy(10, 10, 4, (3, 0, 1))
    p.fill(10, 11, 6, 13, 11, 9, 'moss_block')
    p.fill(11, 12, 6, 13, 12, 6, LEAVES)
    p.put(13, 12, 7, 'flowering_azalea')
    # The three glass sails are backed by opaque south-facing slopes.
    p.walls(1, 11, 4, 9, 13, 12, white)
    p.fill(2, 11, 4, 8, 13, 4, glass)
    p.fill(4, 12, 12, 7, 12, 12, PANE)
    for x, color in ((1, 'blue'), (5, 'yellow'), (8, 'red')):
        p.fill(x, 11, 3, x, 13, 3, color + '_concrete')
    p.fill(1, 11, 2, 9, 11, 2, PANE)
    for z in (4, 7, 10):
        p.fill(1, 14, z, 9, 15, z, glass)
        for x in (1, 9):
            p.fill(x, 14, z, x, 15, z + 1, dark)
            p.fill(x, 12, z + 1, x, 13, z + 2, glass)
        for step in range(3):
            y = 16 - step
            p.fill(0, y, z + step, 10, y, z + step, white)
            p.fill(0, y, z + step, 0, y, z + step, dark)
        p.fill(1, 13, z, 9, 13, z, 'birch_planks')
        if z > 4:
            p.put(2, 12, z, 'lantern[hanging=true]')
    # Broken frames in the salon, pigment samples and a second canvas by the attic window.
    p.fill(2, 1, 3, 2, 1, 6, 'birch_planks')
    p.fill(2, 2, 4, 2, 3, 5, 'white_wool')
    p.put(2, 3, 5, 'blue_wool')
    p.put(2, 2, 4, 'red_wool')
    for z in (3, 6):
        p.put(2, 2, z, 'note_block')
    p.fill(4, 1, 3, 5, 1, 3, 'yellow_terracotta')
    p.put(5, 2, 3, 'flower_pot')
    p.put(5, 1, 5, 'birch_stairs[facing=east]')
    p.put(3, 1, 5, 'yellow_carpet')
    p.put(12, 6, 8, 'cartography_table')
    p.fill(2, 11, 8, 2, 11, 11, 'bookshelf')
    p.fill(3, 11, 11, 6, 11, 11, 'birch_planks')
    for x in (3, 6):
        p.put(x, 12, 11, 'note_block')
    p.fill(4, 12, 11, 5, 13, 11, 'white_wool')
    p.put(4, 13, 11, 'light_blue_wool')
    p.put(5, 12, 11, 'green_wool')
    p.loot(3, 11, 6, 'hardware', facing='east')
    p.fill(6, 11, 5, 8, 11, 5, 'oak_planks')
    p.put(8, 12, 5, 'lantern')
    p.put(8, 11, 6, 'crafting_table')
    p.put(7, 12, 5, 'daylight_detector')
    for i, color in enumerate(('blue', 'yellow', 'red')):
        p.put(2, -3, 8 + i, color + '_wool')
        p.put(3 + i, 10, 9, color + '_terracotta')
    p.put(11, -3, 3, 'flower_pot')
    p.put(12, -3, 3, 'potted_fern')


def potter(p):
    """Sun-baked courtyard with a pergola, bottle kiln and stepped glazed cupola."""
    clay = 'terracotta'
    brick = 'mud_bricks'
    blue = 'waxed_oxidized_cut_copper'
    workshop_trim(p, 'acacia_planks', 'smooth_red_sandstone', 'cyan_terracotta',
                  front=4, glazing='cyan_stained_glass')
    p.fill(1, 5, 1, 9, 5, 1, 'chiseled_red_sandstone')
    p.fill(7, 7, 2, 8, 8, 2, 'cyan_stained_glass')
    p.fill(6, 9, 1, 9, 9, 1, blue + '_slab[type=top]')
    for x in (1, 6, 9):
        p.fill(x, 6, 1, x, 8, 1, 'cut_red_sandstone')
    # Pergola and potted trees in the courtyard over the setback of the original garage.
    for x in (10, 13):
        p.fill(x, 1, 1, x, 4, 1, 'stripped_acacia_log')
        p.fill(x, 5, 1, x, 5, 4, 'stripped_acacia_log[axis=z]')
        p.put(x, 1, 2, clay)
        p.put(x, 2, 2, LEAVES)
        p.put(x, 3, 2, 'flowering_azalea_leaves[persistent=true]')
    for z in range(1, 5):
        p.fill(11, 5, z, 12, 5, z, 'acacia_slab[type=top]')
    p.put(11, 5, 1, 'acacia_planks')
    p.put(11, 4, 1, 'lantern[hanging=true]')
    p.fill(10, 6, 4, 13, 6, 4, 'mud_brick_wall')
    p.put(12, 8, 5, 'air')
    p.fill(9, 10, 4, 14, 10, 11, 'red_sandstone')
    p.ivy(10, 10, 4, (2, 0, 3, 1))
    # The high kiln neck has cooling slots and a double crown.
    p.fill(10, 11, 6, 13, 13, 9, brick)
    for x in (10, 13):
        for z in (6, 9):
            p.fill(x, 11, z, x, 13, z, 'red_sandstone')
    p.fill(11, 11, 6, 12, 12, 6, 'polished_blackstone')
    p.fill(11, 11, 5, 12, 11, 5, BARS)
    p.fill(10, 14, 6, 13, 14, 9, 'mud_brick_slab')
    p.fill(11, 14, 7, 12, 17, 8, 'bricks')
    p.fill(11, 16, 7, 12, 16, 8, 'chiseled_red_sandstone')
    p.fill(11, 18, 7, 12, 18, 8, 'mud_brick_wall')
    # A ribbed blue cupola standing on a pierced, chamfered sandstone drum.
    p.walls(1, 11, 2, 9, 13, 12, 'smooth_sandstone')
    for z in (2, 12):
        for x in (3, 5, 7):
            p.fill(x, 11, z, x, 12, z, 'cyan_stained_glass')
            p.put(x, 13, z, 'chiseled_sandstone')
    p.fill(0, 14, 1, 10, 14, 13, 'red_sandstone')
    p.walls(0, 14, 1, 10, 14, 13, 'red_sandstone_slab[type=top]')
    p.fill(3, 14, 5, 7, 14, 9, 'air')
    for x in range(2, 9):
        edge = abs(5 - x)
        depth = 1 if edge == 3 else 3
        p.fill(x, 15, 7 - depth, x, 16, 7 + depth, 'cut_sandstone')
        p.fill(x, 17, 7 - depth, x, 17, 7 + depth, blue)
        if edge < 3:
            p.fill(x, 18, 5, x, 18, 9, blue)
        if edge < 2:
            p.fill(x, 19, 6, x, 19, 8, blue)
        if edge < 3:
            p.fill(x, 15, 5, x, 16, 9, 'air')
        if x in (4, 6):
            for z in (4, 10):
                p.fill(x, 15, z, x, 16, z, 'yellow_stained_glass')
    for x in (2, 8):
        p.fill(x, 15, 7, x, 16, 7, 'yellow_stained_glass')
    p.fill(5, 14, 7, 5, 16, 7, 'iron_chain')
    p.put(5, 13, 7, 'lantern[hanging=true]')
    p.put(5, 20, 7, 'waxed_chiseled_copper')

    # A tiled wheel in the window, racks of unfired clay below and a glazing bench upstairs.
    p.put(2, 1, 3, 'loom[facing=east]')
    p.put(3, 1, 3, 'cyan_glazed_terracotta')
    p.put(3, 2, 3, 'flower_pot')
    p.put(3, 1, 4, 'acacia_stairs[facing=south]')
    p.put(5, 1, 3, 'crafting_table')
    for z, pot in ((4, 'flower_pot'), (5, 'potted_dead_bush'), (6, 'potted_cactus')):
        p.put(2, 1, z, clay)
        p.put(2, 2, z, pot)
        p.put(2, 3, z, 'acacia_slab')
        p.put(2, -3, z + 4, 'clay')
    p.fill(11, -3, 3, 12, -3, 3, 'bricks')
    p.fill(2, 11, 3, 2, 11, 5, 'bricks')
    p.put(2, 11, 4, 'loom[facing=east]')
    p.put(2, 12, 5, 'flower_pot')
    p.loot(3, 11, 6, 'cellar', 'chest', 'east')
    p.fill(7, 11, 4, 8, 11, 6, 'mud_bricks')
    for z, color in ((4, 'cyan'), (5, 'brown'), (6, 'orange')):
        p.put(8, 12, z, color + '_glazed_terracotta')
        p.put(7, 12, z, 'flower_pot')
    p.fill(2, 11, 9, 3, 11, 11, clay)
    p.put(3, 12, 11, 'cobweb')


def loft_ladder(p):
    """Face the wall from the end of the landing. Walk forward into a recess at the top."""
    p.fill(8, 6, 10, 8, 10, 10, 'ladder[facing=west]')
    p.put(8, 9, 11, 'lantern[hanging=true]')
    p.put(9, 10, 10, 'spruce_planks')
    p.fill(9, 11, 10, 9, 12, 10, 'air')
    p.fill(10, 10, 10, 10, 12, 10, 'spruce_planks')
    p.put(10, 12, 10, 'glass')
    p.fill(9, 13, 10, 10, 13, 10, EAVES)


def house(wall, roof, beam, *, resident, cottage=False, fortified=False):
    """An L with a projecting garage, or a T with a crosswing and deeper front porch."""
    p = Plan(15, 14, 5)
    front = 4 if cottage else 1
    # Boiler room below the drive. The stair pitch is independent of the street grade.
    p.fill(1, -5, 2, 13, -5, 12, 'deepslate_tiles')
    p.walls(1, -4, 2, 13, -1, 12, 'stone_bricks')
    p.fill(2, -4, 3, 12, -1, 11, 'air')
    p.fill(2, -4, 4, 2, -3, 5, 'waxed_oxidized_copper')
    p.fill(2, -2, 4, 2, -1, 4, 'lightning_rod')
    p.fill(3, -4, 4, 3, -4, 5, 'blast_furnace[facing=east]')
    p.fill(7, -4, 3, 7, -1, 8, 'cracked_stone_bricks')
    p.door(7, -4, 6, 'dark_oak', 'east')
    p.fill(4, -4, 11, 6, -4, 11, 'spruce_planks')
    p.fill(4, -2, 11, 6, -2, 11, 'spruce_slab')
    p.loot(3, -4, 11, 'survivor' if fortified else 'cellar', 'chest')
    p.put(8, -4, 3, 'crafting_table')
    p.put(9, -4, 3, 'stonecutter')
    p.put(10, -1, 4, 'lantern[hanging=true]')
    p.put(3, -1, 10, 'cobweb')

    # Main footprint, masonry plinth and attached service wing.
    p.fill(0, 0, 0, 14, 0, 13, 'grass_block')
    p.fill(1, 0, 2, 13, 0, 12, 'stone_bricks')
    p.fill(2, 0, 3, 8, 0, 11, 'spruce_planks')
    p.fill(10, 0, 0, 13, 0, 11, 'andesite')
    p.fill(6, 0, 0, 8, 0, 1, 'polished_andesite')
    p.walls(1, 1, 2, 9, 9, 12, wall)
    p.walls(9, 1, front, 13, 4, 12, 'bricks')
    p.fill(1, 5, 2, 9, 5, 12, 'dark_oak_planks')
    p.fill(1, 10, 2, 9, 10, 12, 'spruce_planks')
    for u in (1, 9):
        for v in (2, 12):
            p.fill(u, 1, v, u, 9, v, beam)
    for h in (2, 7):
        p.fill(3, h, 2, 5, h + 1, 2, PANE)
        p.fill(3, h - 1, 1, 5, h - 1, 1, SILL)
        for u in (2, 6):
            p.fill(u, h, 1, u, h + 1, 1, 'spruce_trapdoor[open=true,facing=north]')
        for v in (4, 8):
            p.fill(1, h, v, 1, h + 1, v + 1, SIDE)
        p.fill(4, h, 12, 6, h + 1, 12, PANE)
    # Porch, mail slot, utility meter, garden fence, rainwater chain and planters.
    for u in (5, 9):
        p.fill(u, 1, 0, u, 3, 0, 'dark_oak_fence')
    p.fill(5, 4, 0, 9, 4, 1, roof + '_stairs[facing=south]')
    # Stop at the porch edge. The door alone cuts through the front wall at z=2.
    p.fill(6, 1, 0, 8, 3, 1, 'air')
    p.door(7, 1, 2, 'dark_oak')
    p.put(8, 3, 1, 'lantern[hanging=true]')
    p.fill(0, 1, 0, 3, 1, 0, 'spruce_fence[east=true,west=true]')
    p.put(3, 2, 0, 'red_terracotta')
    p.put(3, 3, 0, 'iron_trapdoor')
    p.fill(0, 1, 2, 0, 9, 2, 'iron_chain')
    p.fill(0, 1, 6, 0, 2, 7, LEAVES)
    p.fill(0, 3, 7, 0, 6 if fortified else 4, 7, 'vine[east=true]')
    p.put(14, 2, 7, 'polished_andesite')
    p.put(14, 3, 7, 'iron_trapdoor')
    if fortified:
        p.fill(3, 2, 1, 5, 2, 1, 'spruce_trapdoor[open=true,facing=north]')
        p.fill(4, 3, 1, 6, 3, 1, 'oak_trapdoor[open=true,facing=north]')
        p.put(6, 1, 6, 'red_carpet')
    # Garage shutters, tools and steps to the cellar.
    p.fill(10, 1, front, 12, 3, front, 'iron_block')
    p.fill(10, 3, front, 12, 3, front, PANE)
    p.door(9, 1, 5, 'oak', 'east')
    p.put(13, 1, 5, 'crafting_table')
    p.loot(10, 1, 6, 'garage')
    p.fill(10, 3, 9, 10, 3, 11, 'spruce_slab')
    p.stairs(11, -5, 10, 'north', block='polished_andesite_stairs')
    p.fill(11, 0, 7, 12, 0, 10, 'air')
    p.fill(10, 1, 7, 10, 1, 10, RAIL)
    p.put(10, 1, 11, 'iron_bars[north=true,east=true]')
    p.fill(11, 1, 11, 12, 1, 11, BARS)
    if resident in ('gardener', 'scout', 'tailor', 'collector'):
        front_room(p, resident)
    # A coat rack and shoe cabinet just inside the front door.
    p.put(8, 1, 3, 'spruce_slab')
    p.put(8, 3, 3, 'tripwire_hook[facing=west]')
    p.fill(2, 1, 7, 6, 4, 7, 'white_terracotta')
    p.door(5, 1, 7)
    # Galley kitchen, cold cupboard and breakfast table.
    p.fill(2, 0, 8, 5, 0, 11, 'polished_diorite')
    p.loot(2, 1, 8, 'kitchen', facing='east')
    p.put(2, 2, 9, 'tripwire_hook[facing=east]')
    p.put(2, 2, 10, 'iron_trapdoor[half=top]')
    p.put(2, 1, 9, 'water_cauldron[level=2]')
    p.put(2, 1, 10, 'furnace[facing=east]')
    p.fill(2, 1, 11, 2, 2, 11, 'iron_block')
    p.fill(2, 3, 8, 2, 3, 10, 'birch_slab')
    p.put(6, 1, 8, 'oak_fence')
    p.put(6, 2, 8, 'oak_pressure_plate')
    p.put(6, 1, 9, 'oak_stairs[facing=south]')
    # Leave a full landing at both ends. Starting at x=8 forced a sideways
    # jump onto the first tread because the garage wall occupies x=9.
    p.fill(8, 0, 9, 8, 0, 11, 'polished_andesite')
    p.fill(2, 5, 9, 2, 5, 11, 'spruce_planks')
    p.stairs(7, 0, 10, 'west', block='spruce_stairs')
    # Support the back stringer and leave the kitchen aisle at x=3 clear.
    for x in range(4, 7):
        p.fill(x, 1, 11, x, 7 - x, 11, 'stripped_spruce_log')
    p.fill(4, 6, 9, 6, 6, 9, 'spruce_fence[east=true,west=true]')
    p.put(7, 6, 9, 'spruce_fence[south=true,west=true]')
    p.fill(7, 6, 10, 7, 6, 11, 'spruce_fence[north=true,south=true]')
    # Upstairs landing with separate bedroom and tiled bathroom.
    p.fill(2, 6, 7, 8, 9, 7, 'birch_planks')
    p.fill(5, 6, 3, 5, 9, 6, 'birch_planks')
    p.door(3, 6, 7)
    p.door(8, 6, 7)
    p.bed(2, 6, 3, 'red' if fortified else 'blue')
    p.loot(4, 6, 3, 'bedroom', 'chest', 'south')
    p.fill(4, 6, 5, 4, 8, 6, 'dark_oak_planks')
    p.put(4, 8, 4, 'chiseled_bookshelf[facing=west]')
    p.fill(4, 6, 5, 4, 7, 6, 'spruce_trapdoor[open=true,facing=east]')
    p.put(2, 6, 6, 'spruce_planks')
    p.put(2, 7, 6, 'potted_fern' if resident in ('gardener', 'tailor', 'baker', 'mariner', 'potter') else 'lantern')
    p.fill(6, 5, 3, 8, 5, 7, 'polished_diorite')
    p.fill(6, 6, 3, 7, 6, 3, 'quartz_stairs[facing=north]')
    p.put(8, 6, 3, 'water_cauldron[level=3]')
    p.put(8, 7, 3, 'tripwire_hook[facing=west]')
    p.put(6, 8, 3, 'tripwire_hook[facing=east]')
    p.fill(6, 7, 4, 6, 8, 4, 'light_blue_stained_glass_pane[east=true,west=true]')
    p.put(6, 7, 6, 'quartz_slab')
    p.put(6, 6, 6, 'quartz_stairs[facing=west]')
    p.loot(8, 6, 5, 'bathroom')
    # Keep both former crosswing footprints and their upper bedroom.
    if cottage:
        # A T-shaped upper storey projects to the right of the main gable.
        p.fill(9, 5, 4, 13, 5, 12, 'spruce_planks')
        p.walls(9, 6, 5, 13, 9, 10, wall)
        p.fill(10, 7, 5, 12, 8, 5, PANE)
        p.fill(13, 7, 7, 13, 8, 8, SIDE)
        p.fill(10, 6, 12, 13, 6, 12, BARS)
        p.put(13, 6, 11, RAIL)
        p.door(9, 6, 9, 'birch', 'west')
        p.door(11, 6, 10, 'spruce', 'south')
        p.bed(12, 6, 6, 'cyan')
        p.loot(10, 6, 6, 'bedroom', facing='south')
        p.fill(12, 6, 9, 12, 8, 9, 'bookshelf')
        p.put(12, 6, 8, 'cartography_table' if resident == 'collector' else 'crafting_table')
        p.put(10, 8, 6, 'oak_slab')
        p.put(10, 6, 8, 'cyan_carpet')
        p.fill(9, 10, 5, 13, 10, 10, 'spruce_planks')
    {'gardener': orchard, 'scout': lockdown, 'tailor': heath, 'collector': hill,
     'baker': baker, 'clockmaker': clockmaker, 'mariner': mariner, 'painter': painter, 'potter': potter}[resident](p)
    loft_ladder(p)
    return p


def police():
    p = Plan(21, 17)
    p.fill(0, 0, 0, 20, 0, 16, 'polished_andesite')
    p.walls(0, 1, 0, 20, 4, 13, 'stone_bricks')
    p.fill(0, 5, 0, 20, 5, 13, CONCRETE)
    p.fill(0, 4, 0, 20, 4, 0, 'blue_concrete')
    p.fill(8, 4, 0, 12, 4, 2, 'yellow_concrete')
    for u in (2, 6, 13, 17):
        p.fill(u, 2, 0, u + 1, 3, 0, PANE)
    for u in (0, 20):
        p.fill(u, 2, 3, u, 3, 6, RAIL)
    p.fill(10, 1, 0, 10, 3, 8, 'air')
    p.door(10, 1, 0, 'dark_oak')
    # Counters outside the protected service flight (x1..9, z5..6).
    p.fill(2, 1, 3, 7, 1, 3, 'dark_oak_planks')
    p.fill(2, 2, 3, 5, 3, 3, 'gray_stained_glass')
    p.put(6, 3, 3, 'gray_stained_glass')
    p.loot(1, 1, 1, 'police', facing='east')
    p.fill(12, 1, 3, 12, 4, 9, CONCRETE)
    p.door(12, 1, 6, 'oak', 'west')
    for u in (14, 18):
        for v in (2, 6):
            p.fill(u, 1, v, u + 1, 1, v, 'dark_oak_planks')
            p.put(u, 2, v, 'black_concrete')
            p.put(u + 1, 1, v + 1, 'oak_stairs[facing=south]')
    p.loot(19, 1, 9, 'police')
    # Armory has a single access, monitored by the scenario. Parked bays behind.
    p.fill(12, 1, 10, 19, 4, 10, 'deepslate_bricks')
    p.fill(12, 1, 11, 12, 4, 12, 'deepslate_bricks')
    p.door(16, 1, 10, 'iron')
    p.loot(13, 1, 12, 'armory', 'chest')
    p.loot(19, 1, 12, 'armory')
    p.fill(14, 2, 12, 18, 2, 12, BARS)
    for u in (11, 15, 19):
        p.fill(u, 0, 14, u, 0, 16, 'white_concrete')
    p.put(18, 1, 14, 'cauldron')
    p.put(19, 1, 14, 'moss_block')
    # Interview booth, one-way glass and custody block. Safe spawns at (2,14),(6,14).
    p.fill(1, 1, 8, 7, 4, 8, CONCRETE)
    p.fill(7, 1, 8, 7, 4, 10, CONCRETE)
    p.fill(1, 1, 10, 7, 4, 10, CONCRETE)
    p.fill(2, 2, 10, 4, 3, 10, 'tinted_glass')
    p.door(6, 1, 10)
    p.put(3, 1, 9, 'dark_oak_slab')
    p.put(2, 1, 9, 'oak_stairs[facing=west]')
    p.put(4, 1, 9, 'oak_stairs[facing=east]')
    p.fill(1, 1, 13, 7, 4, 13, 'air')
    p.fill(0, 5, 12, 8, 5, 16, CONCRETE)
    for u in (0, 4, 8):
        p.fill(u, 1, 12, u, 4, 16, 'stone_bricks')
    p.fill(1, 1, 12, 7, 4, 12, BARS)
    p.fill(0, 1, 16, 8, 4, 16, 'stone_bricks')
    for u in (1, 5):
        p.fill(u, 3, 16, u + 2, 3, 16, BARS)
        p.put(u, 1, 15, 'cauldron')
        p.fill(u + 2, 1, 13, u + 2, 1, 15, 'spruce_slab')
    p.condenser(3, 6, 6)
    p.fill(16, 6, 5, 16, 10, 5, 'iron_bars')
    p.fill(15, 10, 5, 17, 10, 5, BARS)
    p.put(16, 11, 5, 'polished_blackstone')
    p.put(16, 12, 5, 'redstone_torch')
    # A missing section of parapet above reception. Keep the armory and cells sealed.
    p.fill(1, 5, 0, 4, 5, 1, 'air')
    p.fill(2, 4, 0, 3, 4, 0, BARS)
    p.put(3, 3, 0, 'air')
    p.put(4, 4, 0, 'cracked_stone_bricks')
    p.fill(14, 2, 1, 17, 4, 1, 'gray_stained_glass')
    p.ivy(14, 5, 0, (1, 0, 2, 3))
    p.thicket(14, 5, 1, (1, 3, 2, 4, 1))
    p.ivy(0, 5, 8, (1, 3, 0, 1), side=True)
    return p


def hospital():
    p = Plan(33, 29)
    p.walls(0, 1, 0, 32, 14, 28, 'light_gray_concrete')
    for h in range(0, 16, 5):
        p.fill(0, h, 0, 32, h, 28, 'gray_concrete')
        p.fill(1, h, 1, 31, h, 27, 'polished_diorite')
        if h == 15:
            continue
        # CityRenovator and BuildingUpgrade only recognise unstained panes on the shell.
        for u in range(2, 30, 5):
            for v in (0, 28):
                p.fill(u, h + 2, v, u + 2, h + 3, v, PANE)
        for u in (0, 32):
            for v in range(2, 25, 5):
                p.fill(u, h + 2, v, u, h + 3, v + 2, SIDE)
        for u in (6, 12, 20, 26):
            p.fill(u, h + 1, 0, u, h + 4, 0, 'polished_andesite')
        # Main transverse corridor, two operating suites, four wards upstairs.
        p.fill(1, h + 1, 16, 25, h + 4, 16, CONCRETE)
        p.fill(1, h, 14, 30, h, 14, 'cyan_terracotta')
        for u in (1, 9, 17):
            p.fill(u + 7, h + 1, 17, u + 7, h + 4, 27, CONCRETE)
            p.fill(u + 3, h + 1, 16, u + 4, h + 3, 16, 'air')
            p.fill(u, h + 2, 16, u + 2, h + 3, 16, PANE)
            if h == 0:
                p.fill(u + 2, 1, 21, u + 3, 1, 23, 'smooth_quartz_slab[type=top]')
                p.fill(u + 2, 4, 21, u + 3, 4, 22, 'iron_trapdoor')
                p.put(u + 5, 1, 22, 'iron_block')
                p.put(u + 5, 2, 22, 'black_concrete')
                p.put(u + 1, 1, 27, 'water_cauldron[level=3]')
                p.put(u + 4, 1, 23, 'red_carpet')
            else:
                for v in (18, 24):
                    p.bed(u + 1, h + 1, v, 'white')
                    p.bed(u + 5, h + 1, v, 'light_blue')
                    p.put(u + 2, h + 1, v, 'quartz_slab')
                    p.fill(u + 4, h + 1, v, u + 4, h + 2, v, 'iron_bars')
            p.loot(u + 6, h + 1, 27, 'hospital')
        # A continuous return aisle to the east of the stairway.
        p.fill(25, h + 1, 16, 25, h + 4, 27, 'light_blue_terracotta')
        p.fill(27, h + 1, 16, 28, h + 4, 17, 'air')
        if h:
            p.fill(1, h + 1, 10, 31, h + 4, 10, CONCRETE)
            for u in (1, 9, 17, 25):
                if u != 25:
                    p.fill(u + 7, h + 1, 1, u + 7, h + 4, 9, CONCRETE)
                p.door(u + 3, h + 1, 10, 'birch')
                p.bed(u + 1, h + 1, 3)
                p.put(u + 5, h + 1, 2, 'cauldron')
                p.put(u + 5, h + 1, 8, 'oak_stairs[facing=east]')
            p.fill(8, h + 4, 12, 9, h + 4, 12, 'sea_lantern')
            p.put(14, h + 1, 11, 'cauldron')
            p.put(14, h + 2, 11, 'cobweb')
    # Pharmacy shutters, sealed except for the door into the corridor.
    p.fill(21, 1, 1, 21, 4, 10, CONCRETE)
    p.fill(22, 1, 10, 31, 4, 10, CONCRETE)
    p.door(24, 1, 10, 'iron')
    p.fill(26, 2, 10, 30, 3, 10, 'light_gray_stained_glass')
    for u in (23, 26, 29):
        p.fill(u, 1, 3, u, 2, 6, 'bookshelf')
        p.loot(u, 1, 7, 'hospital', 'chest', 'south')
    # Emergency threshold, interrupted triage and turn to the service stairs.
    p.fill(15, 1, 0, 17, 3, 13, 'air')
    p.fill(9, 1, 2, 16, 3, 2, 'air')
    p.fill(12, 1, 5, 12, 1, 9, 'smooth_quartz')
    p.fill(12, 1, 9, 14, 1, 9, 'smooth_quartz')
    p.put(12, 2, 7, 'black_concrete')
    p.loot(13, 1, 6, 'hospital', facing='east')
    for v in (3, 7, 11):
        p.fill(1, 1, v, 4, 1, v, 'dark_oak_stairs[facing=north]')
    for u, v in ((6, 4), (19, 7), (7, 12)):
        p.bed(u, 1, v)
        p.put(u + 1, 1, v, 'red_carpet')
    # Recess the glazed lobby behind a colonnade. The two service lanes are at x=9,10.
    p.fill(8, 1, 0, 20, 3, 2, 'air')
    for u in (8, 12, 20):
        p.fill(u, 1, 0, u, 3, 0, 'quartz_pillar')
        p.put(u, 1, 0, 'polished_andesite')
    p.fill(11, 1, 3, 14, 3, 3, 'gray_stained_glass')
    p.fill(18, 1, 3, 20, 3, 3, 'gray_stained_glass')
    p.fill(8, 4, 0, 20, 4, 0, 'gray_concrete')
    p.put(14, 4, 1, 'shroomlight')
    p.put(18, 4, 1, 'iron_trapdoor')
    p.ivy(8, 5, 0, (0, 2, 3, 1))
    p.ivy(18, 5, 0, (1, 3, 0))
    # The light source sits *behind* the red glass. No power source near the pharmacy.
    p.fill(13, 8, 0, 19, 14, 0, 'polished_blackstone')
    for z, material in ((0, 'red_stained_glass'), (1, 'shroomlight')):
        p.fill(14, 11, z, 18, 11, z, material)
        p.fill(16, 9, z, 16, 13, z, material)
    for h in (0, 5, 10):
        p.stairs(27, h, 19, 'south')
        for u in (26, 29):
            p.fill(u, h + 6, 20, u, h + 6, 22, RAIL)
    # Flush landing pad around the extraction point at (16,15,14).
    p.walls(0, 16, 0, 32, 16, 28, BARS)
    p.fill(8, 15, 6, 24, 15, 22, 'gray_concrete')
    for u in range(-8, 9):
        for v in range(-8, 9):
            if 49 <= u * u + v * v <= 64:
                p.put(16 + u, 15, 14 + v, 'yellow_concrete')
    for u in (13, 19):
        p.fill(u, 15, 10, u, 15, 18, 'white_concrete')
    p.fill(14, 15, 14, 18, 15, 14, 'white_concrete')
    p.condenser(3, 16, 5)
    p.condenser(4, 16, 22)
    for u, h in ((13, 20), (23, 18)):
        p.fill(u, 16, 2, u, h - 1, 2, 'iron_bars')
        p.put(u, h, 2, 'polished_blackstone')
        p.put(u, h + 1, 2, 'redstone_torch')
    p.collapse(32, 10, 0, (6, 5, 4, 4, 2, 1))
    # Two sunken window bays with creepers. Leave the pad and eastern return aisle free.
    p.fill(1, 9, 1, 6, 14, 1, CONCRETE)
    p.fill(2, 12, 1, 4, 13, 1, PANE)
    p.ivy(1, 15, 0, (2, 4, 1, 0, 6, 2))
    p.thicket(1, 15, 1, (3, 4, 2, 3, 2, 1))
    p.fill(31, 10, 11, 31, 14, 16, CONCRETE)
    p.fill(31, 12, 12, 31, 13, 14, SIDE)
    p.ivy(32, 15, 11, (1, 3, 0, 2, 5, 2), side=True)
    p.thicket(28, 15, 12, (2, 4, 2, 5))
    p.thicket(27, 10, 0, (1, 2, 3, 1))
    p.fill(32, 6, 2, 32, 10, 2, 'cracked_stone_bricks')
    p.fill(32, 4, 15, 32, 9, 15, 'mossy_stone_bricks')
    p.fill(5, 5, 0, 5, 8, 0, 'mossy_stone_bricks')
    p.put(5, 4, 0, 'cracked_stone_bricks')
    p.fill(32, 7, 20, 32, 8, 23, 'air')
    p.put(32, 9, 21, 'cracked_stone_bricks')
    p.put(32, 7, 23, 'iron_bars')
    p.put(3, 7, 0, 'air')
    p.put(4, 8, 0, 'air')
    return p


def supermarket():
    p = Plan(31, 25)
    p.fill(0, 0, 0, 30, 0, 24, 'gray_concrete')
    p.fill(0, 0, 6, 30, 0, 24, 'smooth_stone')
    for u in (1, 5, 9, 21, 25, 29):
        p.fill(u, 0, 1, u, 0, 4, 'white_concrete')
    p.walls(0, 1, 6, 30, 5, 24, CONCRETE)
    p.fill(0, 6, 6, 30, 6, 24, 'smooth_stone')
    p.fill(0, 5, 5, 30, 5, 6, 'red_concrete')
    p.fill(12, 4, 4, 20, 4, 6, 'yellow_concrete')
    for u in (1, 5, 9, 19, 23, 27):
        p.fill(u, 1, 6, u + 2, 3, 6, PANE)
    # Fallen tills, food, camping and tools in separate aisles.
    for u in (3, 8, 21, 26):
        p.fill(u, 1, 8, u + 2, 1, 8, 'red_concrete')
        p.put(u + 1, 2, 8, 'polished_blackstone')
        p.put(u + 2, 2, 8, 'heavy_weighted_pressure_plate')
    p.put(8, 2, 8, 'air')
    p.put(8, 1, 9, 'black_concrete')
    p.put(18, 1, 7, 'cauldron')
    for u in (2, 5, 8, 11, 14, 18, 21, 24, 27):
        p.fill(u, 1, 11, u, 2, 15, 'bookshelf' if u < 18 else 'oak_planks')
        p.fill(u, 3, 11, u, 3, 15, 'spruce_slab')
        for v in range(11, 16, 2):
            p.put(u, 2, v, 'hay_block' if u < 18 else 'chiseled_copper')
        p.loot(u, 1, 10, 'hardware' if u in (21, 24) else 'supermarket')
        if u % 2:
            p.fill(u, 5, 11, u, 5, 15, 'iron_trapdoor')
            p.put(u, 5, 13, 'sea_lantern')
    p.fill(1, 1, 17, 29, 5, 17, 'stone_bricks')
    p.fill(15, 1, 6, 17, 3, 21, 'air')
    p.fill(14, 1, 20, 16, 3, 21, 'air')
    p.fill(16, 1, 0, 16, 3, 6, 'air')
    # Cold room and delivery platform outside the service stair's landing.
    p.fill(6, 1, 18, 6, 5, 23, 'iron_block')
    p.door(3, 1, 17, 'birch')
    p.fill(1, 1, 19, 1, 2, 22, 'packed_ice')
    p.loot(4, 1, 23, 'supermarket')
    p.fill(21, 1, 24, 26, 3, 24, 'air')
    p.fill(21, 4, 24, 26, 4, 24, 'iron_block')
    for u in (19, 27):
        p.fill(u, 1, 21, u + 1, 1, 22, 'stripped_oak_wood')
        p.put(u, 2, 22, 'hay_block')
    p.condenser(6, 7, 11)
    p.condenser(24, 7, 11)
    # Part of the shopfront has caved in over the tills. The central aisle stays open.
    p.fill(5, 1, 6, 7, 3, 6, 'air')
    p.fill(5, 6, 6, 8, 6, 7, 'air')
    p.fill(6, 5, 5, 7, 5, 6, 'air')
    p.put(7, 4, 6, 'air')
    p.put(6, 4, 6, BARS)
    p.put(5, 1, 5, 'stone_brick_slab')
    p.put(6, 1, 6, 'mossy_stone_bricks')
    p.put(6, 2, 6, 'iron_bars')
    p.ivy(0, 5, 5, (2, 4, 0, 3, 1))
    p.ivy(22, 5, 5, (1, 0, 2, 4, 2, 1))
    p.thicket(0, 6, 6, (3, 4, 3, 1))
    p.thicket(22, 6, 6, (1, 4, 2, 3, 4, 2))
    p.thicket(22, 0, 2, (1, 3, 2, 3))
    p.fill(30, 2, 11, 30, 4, 14, RAIL)
    p.fill(30, 1, 15, 30, 4, 15, 'cracked_stone_bricks')
    p.ivy(30, 6, 16, (1, 3, 0, 2), side=True)
    return p


def station():
    p = Plan(35, 35, 2)
    p.fill(0, 0, 0, 34, 0, 34, 'gray_concrete')
    # Keep pump coordinates on the historical columns seen by VehicleService.
    for u in (5, 9, 13, 17):
        p.fill(u, 0, 5, u, 0, 14, 'white_concrete')
    for u in (4, 17):
        for v in (4, 13):
            p.fill(u, 1, v, u, 4, v, 'polished_andesite')
            p.put(u, 2, v, 'red_concrete')
    p.fill(3, 5, 3, 18, 5, 14, 'smooth_stone')
    p.walls(3, 5, 3, 18, 5, 14, 'red_concrete')
    for u in (7, 11, 15):
        p.put(u, 1, 9, 'iron_block')
        p.put(u, 2, 9, 'andesite_wall')
        p.put(u, 3, 9, 'red_concrete')
        p.put(u, 5, 9, 'sea_lantern')
        p.fill(u + 1, 1, 9, u + 1, 3, 9, 'iron_chain')
        p.put(u, 1, 10, 'black_carpet')
    p.fill(30, 1, 3, 30, 8, 3, 'iron_bars')
    p.fill(28, 6, 3, 32, 8, 3, 'red_concrete')
    p.fill(29, 7, 3, 31, 7, 3, 'yellow_concrete')
    # Corner convenience shop and separate workshop around an open courtyard.
    for left, right in ((0, 14), (21, 34)):
        p.walls(left, 1, 21, right, 5, 34, 'white_concrete')
        p.fill(left, 6, 21, right, 6, 34, 'smooth_stone')
        p.fill(left, 5, 20, right, 5, 21, 'red_concrete')
        p.fill(left + 3, 2, 34, right - 2, 3, 34, PANE)
        for u in (left, right):
            p.fill(u, 2, 25, u, 3, 31, SIDE)
        p.condenser(left + 3, 7, 29)
    p.fill(22, 1, 21, 33, 3, 21, PANE)
    p.door(27, 1, 21, 'birch')
    p.fill(29, 1, 24, 32, 1, 24, 'oak_planks')
    p.loot(33, 1, 23, 'gas_station', facing='west')
    p.loot(22, 1, 33, 'gas_station')
    for u in (23, 26, 29):
        p.fill(u, 1, 27, u, 2, 31, 'bookshelf')
    p.fill(2, 1, 21, 6, 4, 21, 'air')
    p.fill(9, 1, 21, 12, 4, 21, 'air')
    # Recessed inspection pit with steps at both ends.
    p.fill(9, -2, 24, 11, -2, 30, 'deepslate_tiles')
    p.fill(9, -1, 24, 11, 0, 30, 'air')
    for u in (9, 10, 11):
        for v, sign, facing in ((24, 1, 'north'), (30, -1, 'south')):
            p.put(u, 0, v, f'polished_andesite_stairs[facing={facing}]')
            p.put(u, -1, v + sign, f'polished_andesite_stairs[facing={facing}]')
    for u in (2, 6):
        p.fill(u, 1, 27, u, 4, 27, 'blue_concrete')
        p.fill(u, 2, 25, u, 2, 29, 'yellow_concrete')
    p.fill(3, 2, 25, 5, 2, 29, 'iron_block')
    p.fill(3, 3, 25, 5, 3, 29, 'waxed_exposed_cut_copper')
    p.fill(3, 4, 26, 5, 4, 28, 'gray_stained_glass')
    for u in (3, 5):
        for v in (26, 28):
            p.put(u, 3, v, 'black_concrete')
    p.put(1, 1, 32, 'smithing_table')
    p.put(2, 1, 32, 'anvil')
    p.loot(4, 1, 33, 'garage')
    p.loot(13, 1, 33, 'gas_station', 'chest')
    p.put(19, 1, 19, 'cauldron')
    p.put(20, 1, 19, 'moss_block')
    # Split the canopy over an empty patch of tarmac, away from the three pumps.
    p.fill(16, 5, 11, 18, 5, 12, 'air')
    p.fill(17, 5, 13, 18, 5, 14, 'air')
    p.put(17, 5, 13, 'iron_bars')
    p.put(16, 5, 13, 'cracked_stone_bricks')
    p.ivy(3, 5, 3, (3, 2, 0, 1))
    p.ivy(0, 5, 20, (4, 2, 0, 1))
    p.ivy(31, 5, 20, (1, 2, 3, 1))
    p.thicket(3, 5, 4, (4, 2, 3, 1))
    p.thicket(30, 6, 21, (2, 1, 3, 4, 2))
    p.put(24, 3, 21, 'air')
    p.fill(19, 0, 18, 21, 0, 19, 'moss_block')
    p.put(20, 1, 18, LEAVES)
    p.put(20, 2, 19, LEAVES)
    return p


def firehouse():
    p = Plan(29, 25)
    p.fill(0, 0, 0, 28, 0, 24, 'polished_andesite')
    p.walls(0, 1, 4, 28, 6, 24, 'bricks')
    p.fill(0, 7, 4, 28, 7, 24, 'stone_bricks')
    p.fill(0, 6, 3, 28, 6, 4, 'white_concrete')
    p.fill(1, 1, 4, 8, 5, 4, 'air')
    p.fill(11, 1, 4, 16, 5, 4, 'air')
    for u in (1, 8, 11, 16):
        p.fill(u, 0, 0, u, 0, 18, 'yellow_concrete')
    # Red appliance with a ladder rack, shutters and a cracked windscreen.
    p.fill(3, 1, 7, 6, 1, 16, 'polished_blackstone_slab[type=top]')
    p.fill(3, 2, 7, 6, 4, 16, 'red_concrete')
    for u in (3, 6):
        for v in (8, 14, 15):
            p.put(u, 1, v, 'black_concrete')
        p.fill(u, 3, 11, u, 3, 15, 'iron_block')
        p.fill(u, 3, 8, u, 3, 9, SIDE)
        p.put(u, 2, 7, 'yellow_stained_glass')
        p.put(u, 5, 8, 'blue_stained_glass')
    p.fill(3, 3, 7, 5, 3, 7, PANE)
    for u in (4, 5):
        p.fill(u, 5, 9, u, 5, 16, 'rail[shape=north_south]')
    p.fill(17, 1, 4, 17, 6, 23, CONCRETE)
    p.door(17, 1, 13, 'oak', 'east')
    p.fill(18, 1, 10, 27, 6, 10, CONCRETE)
    p.door(21, 1, 10)
    p.fill(19, 2, 4, 26, 4, 4, PANE)
    p.door(25, 1, 4)
    for u in (19, 22):
        p.fill(u, 1, 6, u, 2, 8, 'spruce_planks')
        p.loot(u + 1, 1, 8, 'hardware')
    for u in (2, 6, 14):
        p.loot(u, 1, 23, 'firestation')
        p.fill(u, 3, 23, u + 1, 3, 23, 'iron_trapdoor')
    p.put(9, 1, 23, 'smithing_table')
    p.put(11, 1, 23, 'grindstone')
    p.walls(11, 8, 5, 28, 11, 24, 'bricks')
    for u in (12, 17, 22):
        p.fill(u, 9, 5, u + 3, 10, 5, PANE)
        p.fill(u, 9, 24, u + 3, 10, 24, PANE)
    p.fill(21, 8, 6, 21, 11, 23, CONCRETE)
    p.door(21, 8, 19, 'oak', 'west')
    for u in (12, 15, 18):
        p.bed(u, 8, 8, 'red')
        p.bed(u, 8, 20, 'red')
        p.loot(u + 1, 8, 7, 'firestation', facing='south')
    p.fill(11, 12, 5, 28, 12, 24, 'deepslate_tiles')
    p.stairs(24, 0, 13, 'south', height=7)
    for u in (23, 26):
        p.fill(u, 8, 16, u, 8, 18, RAIL)
    p.condenser(15, 13, 15)
    p.fill(3, 8, 14, 3, 12, 14, 'iron_bars')
    p.put(3, 13, 14, 'polished_blackstone')
    p.put(3, 14, 14, 'redstone_torch')
    p.collapse(28, 7, 5, (4, 4, 2, 1))
    p.ivy(1, 6, 3, (1, 3, 2, 0))
    p.ivy(18, 6, 3, (0, 2, 4, 1, 2))
    p.ivy(12, 12, 4, (1, 3, 0, 4, 2))
    p.thicket(0, 7, 4, (4, 2, 3, 1))
    p.thicket(12, 12, 5, (1, 3, 1, 4, 2, 1))
    p.ivy(28, 12, 18, (2, 4, 0, 3, 1), side=True)
    p.fill(28, 2, 17, 28, 6, 17, 'cracked_stone_bricks')
    for z in (10, 18):
        p.fill(28, 3, z, 28, 4, z + 3, RAIL)
    p.put(19, 10, 5, 'air')
    p.put(20, 10, 5, 'air')
    p.put(18, 11, 5, 'cracked_stone_bricks')
    return p


def quarantine():
    p = Plan(21, 21)
    p.fill(0, 0, 0, 20, 0, 20, 'coarse_dirt')
    p.fill(8, 0, 0, 12, 0, 20, 'gray_concrete')
    for v in (1, 18):
        for u in (0, 13):
            p.fill(u, 1, v, u + 7, 1, v, 'sandstone')
            p.fill(u + 1, 2, v, u + 6, 2, v, BARS)
            p.put(u + 2, 3, v, 'cobweb')
        p.fill(8, 0, v, 12, 0, v, 'yellow_concrete')
    for left, cloth in ((1, 'green_wool'), (13, 'white_wool')):
        for i in range(4):
            for u in {left + i, left + 6 - i}:
                p.fill(u, 3 + i, 5, u, 3 + i, 14, cloth)
        for u in (left, left + 6):
            p.fill(u, 1, 5, u, 2, 14, cloth)
        p.fill(left + 1, 1, 14, left + 5, 3, 14, cloth)
        for u in (left + 1, left + 5):
            p.fill(u, 1, 5, u, 3, 5, 'spruce_fence')
        p.bed(left + 1, 1, 9, 'gray')
        p.loot(left + 5, 1, 13, 'hospital' if left == 13 else 'military', 'chest')
        p.put(left + 3, 1, 13, 'crafting_table')
    p.fill(15, 6, 9, 17, 6, 9, 'red_wool')
    p.fill(16, 6, 8, 16, 6, 10, 'red_wool')
    p.put(5, 1, 16, 'campfire[lit=false]')
    p.fill(0, 1, 9, 0, 6, 9, 'iron_bars')
    p.put(0, 7, 9, 'polished_blackstone')
    p.put(0, 8, 9, 'redstone_torch')
    p.loot(2, 1, 3, 'military')
    p.loot(4, 1, 3, 'military')
    p.fill(5, 1, 3, 5, 2, 3, 'hay_block')
    p.fill(6, 1, 3, 6, 1, 4, 'moss_block')
    p.fill(2, 4, 8, 2, 4, 10, 'air')
    p.put(3, 5, 9, 'air')
    p.fill(17, 0, 2, 20, 0, 3, 'moss_block')
    p.fill(18, 1, 2, 20, 1, 2, LEAVES)
    p.put(19, 2, 2, LEAVES)
    p.put(18, 1, 3, 'moss_carpet')
    return p


def carriage():
    p = Plan(7, 4)
    p.fill(0, 0, 0, 6, 0, 3, 'polished_deepslate')
    p.walls(0, 1, 0, 6, 3, 3, 'iron_block')
    p.fill(0, 4, 0, 6, 4, 3, 'deepslate_bricks')
    for v in (0, 3):
        p.fill(1, 2, v, 5, 2, v, PANE)
        p.fill(0, 3, v, 6, 3, v, 'orange_concrete')
    p.fill(3, 1, 0, 3, 3, 2, 'air')
    p.fill(4, 1, 2, 5, 1, 2, 'dark_oak_stairs[facing=south]')
    p.put(1, 2, 0, 'air')
    p.put(5, 3, 1, 'cobweb')
    p.fill(1, 2, 2, 1, 3, 2, 'air')
    p.loot(1, 1, 2, 'sublevel', 'chest')
    return p


def wreck(body):
    p = Plan(4, 3)
    for v in (0, 2):
        p.fill(0, 0, v, 3, 0, v, 'black_concrete')
        p.fill(1, 1, v, 2, 1, v, PANE)
        p.put(0, 1, v, body)
        p.put(3, 1, v, 'waxed_exposed_cut_copper_stairs[facing=west]')
        p.fill(1, 2, v, 2, 2, v, 'stone_slab')
    p.fill(0, 0, 1, 3, 0, 1, body)
    p.put(0, 1, 1, 'polished_blackstone')
    p.put(1, 1, 1, 'dark_oak_stairs[facing=west]')
    p.fill(1, 2, 1, 2, 2, 1, 'stone_slab')
    p.put(1, 1, 0, 'air')
    if body == 'mossy_stone_bricks':
        p.put(3, 1, 1, 'moss_block')
        p.put(3, 2, 1, 'moss_carpet')
        p.put(2, 2, 1, LEAVES)
        p.put(2, 1, 0, LEAVES)
        p.put(1, 1, 0, 'moss_carpet')
    else:
        p.put(3, 1, 1, 'waxed_weathered_cut_copper')
    return p


def library():
    yield 'houses/orchard', house('white_terracotta', 'deepslate_tile', 'stripped_spruce_log', resident='gardener').encode()
    yield 'houses/lockdown', house('bricks', 'dark_oak', 'polished_andesite', resident='scout', fortified=True).encode(True)
    yield 'houses/heath', house('spruce_planks', 'brick', 'dark_oak_log', resident='tailor', cottage=True).encode()
    yield 'houses/hill', house('calcite', 'spruce', 'bricks', resident='collector', cottage=True).encode(True)
    yield 'houses/baker', house('smooth_sandstone', 'dark_oak', 'stripped_dark_oak_log', resident='baker').encode()
    yield 'houses/clockmaker', house('tuff_bricks', 'waxed_weathered_cut_copper', 'polished_tuff',
                                    resident='clockmaker', fortified=True).encode(True)
    yield 'houses/mariner', house('cyan_terracotta', 'dark_prismarine', 'stripped_birch_log',
                                resident='mariner', cottage=True).encode()
    yield 'houses/painter', house('smooth_quartz', 'quartz', 'polished_blackstone',
                                resident='painter', cottage=True).encode(True)
    yield 'houses/potter', house('smooth_red_sandstone', 'red_sandstone', 'mud_bricks',
                               resident='potter', cottage=True).encode()
    yield 'police/watch', police().encode()
    yield 'hospital/emergency', hospital().encode()
    yield 'shops/market', supermarket().encode()
    yield 'gasstation/forecourt', station().encode()
    yield 'firestation/ladder', firehouse().encode()
    yield 'military/triage', quarantine().encode()
    yield 'subway/derailed', carriage().encode()
    yield 'wrecks/umber', wreck('brown_terracotta').encode()
    yield 'wrecks/lichen', wreck('mossy_stone_bricks').encode(True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--out', type=Path, default=OUTPUT)
    args = parser.parse_args()
    for path, data in library():
        destination = args.out / (path + '.nbt')
        destination.parent.mkdir(parents=True, exist_ok=True)
        destination.write_bytes(data)
        print(f'{destination} ({len(data)} bytes)')
