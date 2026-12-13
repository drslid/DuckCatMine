"""LabPBR 1.3 sidecars for the pack's original square textures.

Channel definitions: https://shaderlabs.org/wiki/LabPBR_Material_Standard
"""
from math import isqrt, sqrt
from pathlib import Path
from typing import NamedTuple


class Material(NamedTuple):
    smoothness: int
    f0: int          # Linear reflectance or metal ID (230–255)
    porosity: int    # 65–255 encodes subsurface scattering instead
    depth: int       # Maximum steps below the surface, in 1/1020 texture widths


METAL = Material(169, 230, 0, 9)  # iron
PAINT = Material(145, 10, 0, 8)
RUBBER = Material(48, 8, 2, 20)
GLASS = Material(225, 10, 0, 4)


def maps(pixels, material: Material):
    """Derive fine relief from the same pixels as the albedo, with no second random draw."""
    size = isqrt(len(pixels))
    if not size or size * size != len(pixels):
        raise ValueError("Expected a non-empty square texture")

    luma = [(54*r + 183*g + 19*b + 128) // 256 if a else None for r, g, b, a in pixels]
    visible = [v for v in luma if v is not None]
    mean = sum(visible) // max(len(visible), 1)
    # Keep painted highlights and shadows from displacing the whole face of a cube.
    tones = [max(-32, min(32, v - mean)) if v is not None else 0 for v in luma]
    depth = [((32 - t) * material.depth + 32) // 64 for t in tones]
    # Keep the tallest point at the mesh surface, including a completely flat texture.
    surface = min(depth)
    height = [255 - (d - surface) for d in depth]

    normals, specular = [], []
    for i, tone in enumerate(tones):
        if luma[i] is None:
            normals.append((128, 128, 255, 255))
            specular.append((0, 0, 0, 255))
            continue
        x, y = i % size, i // size
        h = height[i]
        # Clamp at UV and cutout edges. Neighbouring islands must not cast a bevel.
        left = height[i-1] if x and luma[i-1] is not None else h
        right = height[i+1] if x+1 < size and luma[i+1] is not None else h
        up = height[i-size] if y and luma[i-size] is not None else h
        down = height[i+size] if y+1 < size and luma[i+size] is not None else h
        # Central differences in texture space. DirectX normals point right and down.
        dx, dy = (left - right) * size / 2040, (up - down) * size / 2040
        scale = 127.5 / sqrt(1 + dx*dx + dy*dy)
        ao = 255 - min(24, max(0, left + right + up + down - 4*h))
        normals.append((round(127.5 + dx*scale), round(127.5 + dy*scale), ao, h))
        gloss = max(0, min(255, material.smoothness + tone // 4))
        # LabPBR reserves alpha 255 for non-emissive surfaces, including eyes.
        specular.append((gloss, material.f0, material.porosity, 255))
    return normals, specular


def write_maps(albedo: Path, pixels, material: Material, png):
    normal, specular = maps(pixels, material)
    png(albedo.with_name(albedo.stem + '_n.png'), normal)
    png(albedo.with_name(albedo.stem + '_s.png'), specular)
