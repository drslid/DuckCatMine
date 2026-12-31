"""Small domestic scenes for ItemDisplay.NONE. South (+Z) is the user-facing edge.

One model and one display per occupied surface, including its loose accessories.
Coordinates use sixteenths of a block from its northwest corner at floor height.
Only the shower needs its pivot half a block up to fit the 32-pixel model bound.
"""

# Reuse original Ground Zero albedos and their LabPBR companions. No new atlas
# or emissive faces: even the indicator lamps take light from the room.
SURFACES = {
    'wood': 'weapons/wood', 'steel': 'weapons/metal', 'dark': 'weapons/dark',
    'brass': 'weapons/brass', 'glass': 'weapons/glass', 'green': 'weapons/olive',
    'black': 'vehicles/black_rubber', 'chrome': 'vehicles/light_gray_metal',
    'white': 'vehicles/white_paint', 'red': 'vehicles/red_paint',
    'yellow': 'vehicles/yellow_paint', 'blue': 'vehicles/blue_paint',
    'clay': 'vehicles/orange_paint', 'linen': 'vehicles/light_gray_paint',
    'screen': 'vehicles/black_paint', 'trim': 'vehicles/black_metal',
    'teal': 'vehicles/cyan_paint', 'walnut': 'vehicles/brown_paint',
}


def cup(b, x, y, z):
    b('white', x, y, z, x+3, y+3, z+3)
    b('wood', x+.5, y+3, z+.5, x+2.5, y+3.2, z+2.5)
    b('white', x+3, y+.7, z+1, x+4, y+2.5, z+2)


def bottle(b, x, z, color):
    b(color, x, 0, z, x+2.5, 5, z+2.5)
    b(color, x+.6, 5, z+.6, x+1.9, 7, z+1.9)
    b('brass', x+.5, 7, z+.5, x+2, 7.5, z+2)
    b('white', x+.2, 1, z+2.5, x+2.3, 3.2, z+2.6)


def microwave(b):
    b('dark', 2, 0, 3, 14, .7, 11)
    b('linen', .5, .7, 2, 15.5, 9.5, 12)
    b('black', 1, 1.2, 12, 11.6, 9, 12.5)
    b('steel', 1.8, 2, 12.5, 10, 8.2, 12.7)
    for i in range(3):
        b('chrome', 2+i, 4+i, 12.7, 3+i, 5+i, 12.8)
    b('chrome', 10.2, 2.7, 12.5, 11, 7.6, 13.5)
    b('dark', 12, 7, 12, 15, 9, 12.3)
    b('white', 12.4, 7.5, 12.3, 14.6, 8.5, 12.4, indicator=True)
    for x in (12.3, 13.7):
        for y in (3.3, 4.5, 5.7):
            b('steel', x, y, 12, x+1, y+.8, 12.3)
    b('red', 12.3, 1.5, 12, 14.7, 2.5, 12.4)
    for x in (12, 13, 14):
        b('steel', x, 9.5, 4, x+.5, 9.6, 8)


def toaster(b):
    b('dark', 1, 0, 4, 10, .8, 10)
    b('red', .5, .8, 3.5, 10.5, 6, 10.5)
    b('chrome', 1, 6, 4, 10, 6.5, 10)
    for z in (4.5, 7.5):
        b('black', 1.5, 6.5, z, 9.5, 6.7, z+2)
        b('yellow', 3, 6.7, z+.4, 8, 9, z+1.6)
        b('wood', 2.5, 9, z+.3, 8.5, 9.6, z+1.7)
    b('black', 10.5, 1.3, 6.5, 10.8, 5.4, 7.5)
    b('steel', 10.8, 4.2, 6, 12, 5.2, 8)
    b('chrome', 7.5, 2, 10.5, 9.5, 4, 11)
    b('white', 1.5, 2, 10.5, 3, 3.2, 10.8, indicator=True)
    cup(b, 11, 0, 10)


def coffee(b):
    b('dark', 1, 0, 2, 11, 1, 13)
    b('chrome', 2, 1, 8, 10, 1.5, 12)
    b('black', 1, 1, 2, 11, 10, 7)
    b('dark', 1, 9, 2, 11, 13, 12)
    b('steel', 2, 9.5, 12, 10, 12.5, 12.4)
    b('white', 3, 10.3, 12.4, 5.5, 11.6, 12.6, indicator=True)
    b('red', 8, 10, 12.4, 9.5, 12, 12.8)
    b('chrome', 4, 8, 8, 8, 9, 12)
    b('steel', 5.5, 7, 9, 6.5, 8, 11)
    b('chrome', 9, 4, 8.5, 9.5, 9, 9.5)
    b('wood', 2.5, 13, 2.5, 9.5, 15, 7.5)
    b('black', 2, 15, 2, 10, 15.5, 8)
    cup(b, 4.5, 1.5, 8.5)
    bottle(b, 12, 4, 'green')


def dishes(b):
    # Half-cleared worktop with a corked bottle, spice jars and washing up.
    bottle(b, 2, 2, 'green')
    for x, color in ((7, 'red'), (11, 'clay')):
        b(color, x, 0, 2, x+3, 3.5, 5)
        b('wood', x, 3.5, 2, x+3, 4.3, 5)
        b('white', x+.5, 1, 5, x+2.5, 2.5, 5.2)
    for i in range(3):
        b('linen', 2.5, i, 7.5, 8.5, i+.5, 13.5)
        b('white', 2, i+.5, 7, 9, i+1, 14)
    b('linen', 3, 3, 8, 8, 3.1, 13)
    cup(b, 11, 0, 9)


def bin(b):
    b('black', 4, 0, 4, 12, 1, 12)
    b('steel', 3.5, 1, 3.5, 12.5, 11.5, 12.5)
    for i in range(4):
        x = 4.5+2*i
        b('chrome', x, 2.5, 12.5, x+1, 11, 12.8)
        b('chrome', 12.5, 2.5, x, 12.8, 11, x+1)
        b('chrome', 3.2, 2.5, x, 3.5, 11, x+1)
    b('black', 3, 11.5, 3, 13, 12.7, 13)
    b('steel', 4, 12.7, 4, 12, 13.2, 12)
    b('black', 6, 13.2, 7, 10, 14, 9)
    b('black', 6, .7, 12, 10, 1.5, 14)


def sink_hook(b):
    # Low porcelain rim. Keep the centre open for the existing tripwire hook.
    b('white', .1, 0, .1, 15.9, 1.5, 3)
    b('white', .1, 0, 13, 15.9, 1.5, 15.9)
    for x in (.1, 13):
        b('white', x, 0, 3, x+2.9, 1.5, 13)
    b('glass', 3, .1, 3, 13, .5, 13)
    b('steel', 7, .5, 7, 9, .7, 9)
    for x, color in ((3.5, 'red'), (10.5, 'blue')):
        b('chrome', x, 1.5, .9, x+2, 3, 2.9)
        b(color, x+.5, 3, 1.4, x+1.5, 3.3, 2.4)
    b('green', 13.5, 1.5, 5, 15.5, 4.5, 7)
    b('chrome', 14, 4.5, 5.5, 15, 5.5, 6.5)
    b('black', 13, 5.5, 5.5, 15, 6, 6.5)


def sink(b):
    sink_hook(b)
    b('dark', 7, 1.5, 1, 9, 8, 3)
    b('dark', 7, 8, 1, 9, 9.5, 8)
    b('chrome', 7, 7, 6, 9, 8, 8)


def toilet(b):
    b('white', 4.5, 0, 4, 11.5, 5.5, 12)
    b('linen', 4, 5.5, 3, 12, 6.5, 13)
    b('white', 3, 6.5, 2, 13, 9, 14)
    b('linen', 3.5, 9, 5.5, 12.5, 9.8, 13.5)
    b('steel', 4.5, 9.8, 6.5, 11.5, 10, 12.5)
    b('glass', 5.5, 10, 7.5, 10.5, 10.2, 11.5)
    # Keep a hairline gap behind the cistern to avoid coplanar faces at the wall.
    b('white', 3, 9, .05, 13, 18, 4)
    b('linen', 2.7, 18, .05, 13.3, 18.8, 4.3)
    b('chrome', 7, 18.8, 1.5, 9, 19.2, 3)
    b('white', 3.5, 9, 4.3, 12.5, 17, 5.3)
    b('linen', 4.5, 10, 5.3, 11.5, 16, 5.6)
    b('steel', 1.5, 11, 1.5, 3, 12, 2.5)
    b('white', .3, 10, .6, 2.6, 13, 3.6)
    b('linen', .3, 8, 3.6, 2.6, 11, 4)


def shower(b):
    b('white', .1, 0, .1, 15.9, .75, 15.9)
    b('linen', 1, .75, 1, 15, .95, 15)
    for x in (6, 7.5, 9):
        b('steel', x, .95, 6, x+1, 1.05, 10)
    b('chrome', 7.5, 13, .5, 8.5, 31.5, 1.5)
    b('chrome', 7.5, 30.5, 1.5, 8.5, 31.5, 8)
    b('dark', 5, 29.5, 5, 11, 30.5, 11)
    b('chrome', 5.5, 29, 5.5, 10.5, 29.5, 10.5)
    b('dark', 5, 13, .2, 11, 14.5, 2)
    for x, color in ((4, 'blue'), (11, 'red')):
        b('chrome', x, 12.7, .1, x+1, 14.8, 2.1)
        b(color, x, 13.3, 2.1, x+1, 14.2, 2.3)
    b('wood', .2, 18, .2, 4.8, 18.6, 3)
    for x, color in ((.7, 'green'), (2.8, 'white')):
        b(color, x, 18.6, 1, x+1.5, 22, 2.5)
        b('black', x+.3, 22, 1.3, x+1.2, 22.8, 2.2)
    # Open rail and towel, leaving the front of the shower walkable.
    for z in (.5, 13):
        b('steel', 14.75, .75, z, 15.5, 30, z+.7)
    b('chrome', 14.75, 30, .5, 15.5, 30.7, 13.7)
    b('chrome', 14.75, 18, 1.2, 15.5, 18.75, 13)
    b('glass', 14, 7, 3, 15.8, 18.9, 9)
    b('white', 13.9, 8, 3, 15.9, 8.75, 9)


def bedside(b):
    b('wood', 2, 0, 3, 8, 1, 9)
    b('brass', 4.5, 1, 5.5, 5.5, 8, 6.5)
    b('linen', 1.5, 8, 2.5, 8.5, 12.5, 9.5)
    b('white', 2, 12.5, 3, 8, 13, 9)
    b('brass', 4.5, 13, 5.5, 5.5, 13.5, 6.5)
    # Travel clock and two cloth-bound diaries.
    b('green', 10, 0, 4, 15, 5, 6)
    b('white', 10.5, .5, 6, 14.5, 4.5, 6.2)
    b('black', 12.3, 2.3, 6.2, 12.7, 4.1, 6.4)
    b('black', 12.3, 2.3, 6.2, 13.6, 2.7, 6.4)
    for i, color in enumerate(('wood', 'red')):
        x, y = 7-i, i*1.5
        b(color, x, y, 9, x+7, y+1.5, 14)
        b('white', x+.5, y+.3, 14, x+6.5, y+1.2, 14.1)


def radio(b):
    b('wood', 1, 0, 3, 15, 8, 9)
    b('black', 1.5, .5, 9, 14.5, 7.5, 9.3)
    for x in (2, 3.5, 5, 6.5, 8):
        b('steel', x, 1.5, 9.3, x+.7, 6.5, 9.6)
    b('linen', 9.5, 5, 9.3, 14, 6.5, 9.5)
    b('red', 11, 5, 9.5, 11.5, 6.5, 9.7)
    for x in (10, 12.5):
        b('chrome', x, 2, 9.3, x+1.5, 3.5, 10)
    b('steel', 2, 8, 4, 3, 11, 5)
    b('chrome', 2.25, 11, 4.25, 2.75, 15.5, 4.75)
    for x in (5, 11):
        b('black', x, 8, 5, x+1, 10, 7)
    b('black', 5, 10, 5, 12, 11, 7)
    b('white', 2, 0, 10, 10, .35, 15)
    for z in (11, 12, 13):
        b('steel', 3, .35, z, 8, .45, z+.4)


def tv(b):
    # Pedestal against the wall, smoked panel facing the room. Keep the screen dark.
    b('dark', 3, 0, .3, 13, .6, 6)
    b('trim', 6.5, .6, 1, 9.5, 2.5, 3)
    b('trim', 2, 3, .15, 14, 9, 1)
    b('dark', .1, 2.5, 1, 15.9, 12, 2.3)
    b('screen', .5, 3.2, 2.3, 15.5, 11.6, 2.5)
    b('trim', .3, 2.6, 2.3, 15.7, 3, 2.6)
    b('red', 14.4, 2.7, 2.6, 14.9, 2.9, 2.7)
    # A forgotten remote with a bright power key and a square navigation ring.
    b('dark', 10, 0, 7, 13, .75, 14)
    b('red', 10.4, .75, 7.4, 11.2, 1, 8.2)
    b('linen', 10.5, .75, 9, 12.5, 1, 11)
    b('trim', 11, 1, 9.5, 12, 1.1, 10.5)
    for x in (10.4, 11.8):
        b('steel', x, .75, 11.7, x+.8, 1, 13.5)


def table(b):
    # Low, open-sided coffee table. A book in the bottom rack and a mug left on top.
    for x in (1, 13):
        for z in (3, 11):
            b('walnut', x, 0, z, x+2, 7, z+2)
    b('wood', 3, 1.5, 3, 13, 2.3, 13)
    b('red', 4, 2.3, 6, 11, 4, 12)
    b('white', 4.5, 2.6, 12, 10.5, 3.7, 12.1)
    b('walnut', 1, 6, 5, 15, 7, 11)
    b('wood', .2, 7, 2, 15.8, 8.5, 14)
    b('linen', 2, 8.5, 7, 7, 8.7, 12)
    cup(b, 3, 8.7, 8)
    # A succulent in a fluted terracotta pot.
    b('clay', 9.5, 8.5, 5.5, 13.5, 11, 9.5)
    b('clay', 9, 11, 5, 14, 12, 10)
    b('walnut', 9.5, 12, 5.5, 13.5, 12.1, 9.5)
    b('green', 10.5, 12.1, 6.5, 12.5, 15.5, 8.5)
    b('green', 9, 12.6, 7, 14, 14, 8)
    b('green', 11, 13, 5.5, 12, 14.5, 9.5)


def sofa(b):
    # Armless sections share a continuous plinth. Recess each cushion at the seam.
    b('dark', 1, 0, 1, 15, 2, 13)
    b('walnut', .02, 2, .05, 15.98, 4, 14)
    b('wood', .02, 4, .05, 15.98, 5, 14.5)
    b('teal', .05, 5, .05, 15.95, 15, 2.5)
    b('linen', .2, 5, 2.5, 15.8, 5.7, 14.5)
    b('white', .2, 5.7, 2.5, 15.8, 8, 14.5)
    b('white', .2, 8, 2.5, 15.8, 14.5, 5)
    b('linen', .2, 14.5, 2.5, 15.8, 14.9, 5)
    # Contrasting throw pillow with a woven stripe.
    b('teal', 2, 8, 5, 7.5, 13, 7)
    b('brass', 2, 9, 7, 7.5, 9.6, 7.1)
    b('linen', 2, 10, 7, 7.5, 10.3, 7.1)


MODELS = (microwave, toaster, coffee, dishes, bin, sink, sink_hook, toilet, shower, bedside, radio,
          tv, table, sofa)


def build_furniture(assets, box, write_json):
    cases = []
    for draw in MODELS:
        elements, textures = [], {}
        base = 0 if draw is shower else 8

        def cuboid(surface, x, y, z, X, Y, Z, *, indicator=False):
            textures[surface] = 'duckcatmine:item/' + SURFACES[surface]
            cube = box((x, y+base, z), (X, Y+base, Z), '#' + surface)
            if indicator:
                cube['faces']['south']['tintindex'] = 0
            elements.append(cube)

        draw(cuboid)
        textures['particle'] = next(iter(textures.values()))
        name = draw.__name__
        write_json(assets / f'models/item/home/{name}.json',
                   {'textures': textures, 'elements': elements})
        model = {'type': 'minecraft:model', 'model': f'duckcatmine:item/home/{name}'}
        if any('tintindex' in e['faces']['south'] for e in elements):
            model['tints'] = [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': 0x303030}]
        cases.append({'when': 'duckcatmine:' + name, 'model': model})
    write_json(assets / 'items/home.json', {'model': {
        'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0,
        'cases': cases, 'fallback': {'type': 'minecraft:empty'},
    }})
