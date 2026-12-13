"""LabPBR 1.3 sidecars for the pack's original square textures.

Channel definitions: https://shaderlabs.org/wiki/LabPBR_Material_Standard
"""
from math import isqrt, sqrt
from pathlib import Path
from typing import Callable, NamedTuple


class Texel(NamedTuple):
    rgb: tuple[int, int, int]
    tone: int  # Signed distance from the local median luminance
    x: int
    y: int


class Material(NamedTuple):
    smoothness: int
    f0: int          # Linear reflectance or metal ID (230–255)
    porosity: int    # 65–255 encodes subsurface scattering instead
    depth: int       # Maximum steps below the surface, in 1/1020 texture widths
    finish: Callable[['Material', Texel], 'Material'] | None = None

    def sample(self, texel):
        # Resolve material boundaries before taking the normal derivatives. A
        # painted white tooth and a black eye socket are not tall relief maps.
        surface = self.finish(self, texel) if self.finish else self
        depth = ((32 - texel.tone) * surface.depth + 32) // 64
        gloss = max(0, min(255, surface.smoothness + texel.tone // 4))
        return depth, (gloss, surface.f0, surface.porosity, 255)


def _coat(base, pixel):
    # Scuffs expose the matte primer, which is still dielectric.
    return Material(76, 9, 4, 12) if pixel.tone <= -14 else base


def _rubber(base, pixel):
    # Recesses keep their mould texture. Contact patches wear smoother.
    return Material(25, 8, 0, 27) if pixel.tone <= -7 else base


METAL = Material(169, 230, 0, 9)  # iron
ALUMINIUM = Material(154, 232, 0, 8)
DARK_METAL = Material(117, 230, 0, 9)
PAINT = Material(165, 10, 0, 6, _coat)
RUBBER = Material(54, 8, 0, 16, _rubber)
GLASS = Material(225, 10, 0, 4)


def _islands(luma, size):
    """Treat each connected opaque cutout independently, even for relief scaling."""
    if None not in luma:
        yield range(len(luma))
        return
    seen = bytearray(v is None for v in luma)
    for start in range(len(luma)):
        if seen[start]:
            continue
        seen[start] = 1
        island = [start]
        for i in island:
            x = i % size
            for n in (i - 1 if x else i, i + 1 if x + 1 < size else i, i - size, i + size):
                if 0 <= n < len(luma) and not seen[n]:
                    island.append(n)
                    seen[n] = 1
        yield island


def maps(pixels, material: Material):
    """Derive fine relief from the same pixels as the albedo, with no second random draw."""
    size = isqrt(len(pixels))
    if not size or size * size != len(pixels):
        raise ValueError("Expected a non-empty square texture")

    luma = [(54*r + 183*g + 19*b + 128) // 256 if a else None for r, g, b, a in pixels]
    height = [255] * len(pixels)
    # Alpha 255 is the non-emissive sentinel, even on eyes and invisible texels.
    specular = [(0, 0, 0, 255)] * len(pixels)
    for island in _islands(luma, size):
        median = sorted(luma[i] for i in island)[len(island) // 2]
        for i in island:
            tone = max(-32, min(32, luma[i] - median))
            pixel = Texel(pixels[i][:3], tone, i % size, i // size)
            depth, specular[i] = material.sample(pixel)
            height[i] = 255 - depth
        # Anchor flat surfaces at 255 and avoid zero, which can break POM.
        offset = 255 - max(height[i] for i in island)
        for i in island:
            height[i] = max(1, height[i] + offset)

    normals = []
    for i, value in enumerate(luma):
        if value is None:
            normals.append((128, 128, 255, 255))
            continue
        x, y = i % size, i // size
        h = height[i]
        # Never sample across a UV seam or a transparent cutout.
        left = height[i-1] if x and luma[i-1] is not None else h
        right = height[i+1] if x+1 < size and luma[i+1] is not None else h
        up = height[i-size] if y and luma[i-size] is not None else h
        down = height[i+size] if y+1 < size and luma[i+size] is not None else h
        # Central differences in texture space. DirectX normals point right and down.
        dx, dy = (left - right) * size / 2040, (up - down) * size / 2040
        scale = 127.5 / sqrt(1 + dx*dx + dy*dy)
        ao = 255 - min(24, max(0, left + right + up + down - 4*h))
        normals.append((round(127.5 + dx*scale), round(127.5 + dy*scale), ao, h))
    return normals, specular


def write_maps(albedo: Path, pixels, material: Material, png):
    normal, specular = maps(pixels, material)
    png(albedo.with_name(albedo.stem + '_n.png'), normal)
    png(albedo.with_name(albedo.stem + '_s.png'), specular)
