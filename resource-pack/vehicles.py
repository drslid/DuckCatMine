"""Original paint, trim and tyres for the custom-model-data parts in VehicleModel."""
import random

from labpbr import ALUMINIUM, DARK_METAL, METAL, PAINT, RUBBER, write_maps


# Streets.CAR_COLORS plus the van's safety stripe. No overrides of world block textures.
PAINTS = {
    'white': (212, 217, 214), 'black': (31, 33, 39), 'red': (157, 41, 38),
    'blue': (43, 62, 127), 'light_gray': (148, 153, 151), 'green': (64, 87, 42),
    'yellow': (222, 164, 40), 'cyan': (35, 115, 128), 'gray': (65, 69, 76),
    'brown': (104, 67, 45), 'orange': (219, 97, 21),
}
TRIM = {'gray': (108, 116, 121), 'light_gray': (182, 191, 194), 'black': (56, 61, 64)}
TRIM_MATERIALS = {'gray': METAL, 'light_gray': ALUMINIUM, 'black': DARK_METAL}


def pixels(color, material, seed):
    rng = random.Random(seed)
    grain = [rng.randrange(-9, 10) for _ in range(32)]
    result = []
    for y in range(32):
        for x in range(32):
            d = rng.randrange(-4, 5)
            if material.f0 >= 230:
                d += grain[y] + (9 if y in (1, 30) else 0)
            elif material == RUBBER:
                # Four whole chevrons per tile. Opposite shoulders meet at the UV seam.
                shoulder = min(x, 31 - x)
                if (y + shoulder // 2) % 8 < 2 or shoulder in (5, 6):
                    d -= 17
            else:
                edge = min(x, y, 31-x, 31-y)
                d -= 19 if edge == 0 else 0
                if edge <= 2 and rng.randrange(17) == 0:
                    d -= 18
            result.append((*[max(0, min(255, v + d)) for v in color], 255))
    return result


def build_vehicles(assets, png, write_json):
    for color, paint in PAINTS.items():
        block = color + '_concrete'
        parts = {'paint': (paint, PAINT)}
        if color in TRIM:
            parts['metal'] = TRIM[color], TRIM_MATERIALS[color]
        if color == 'black':
            parts['rubber'] = (33, 34, 36), RUBBER
        cases = []
        for role, (base, material) in parts.items():
            name = f'item/vehicles/{color}_{role}'
            path = assets / 'textures' / (name + '.png')
            albedo = pixels(base, material, name)
            png(path, albedo)
            write_maps(path, albedo, material, png)
            write_json(assets / 'models' / (name + '.json'), {
                'parent': 'minecraft:block/cube_all', 'textures': {'all': 'duckcatmine:' + name},
            })
            cases.append({'when': 'duckcatmine:vehicle_' + role,
                          'model': {'type': 'minecraft:model', 'model': 'duckcatmine:' + name}})
        write_json(assets.parent / 'minecraft/items' / (block + '.json'), {'model': {
            'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0,
            'cases': cases, 'fallback': {'type': 'minecraft:model', 'model': 'minecraft:block/' + block},
        }})
