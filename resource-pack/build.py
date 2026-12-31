#!/usr/bin/env python3
"""Build DuckCatMine's original, mod-free horror assets. Python stdlib + FFmpeg/Vorbis only."""
from __future__ import annotations
import argparse, base64, hashlib, html, json, math, random, shutil, struct, subprocess, tempfile, wave, zipfile, zlib
from pathlib import Path

ROOT = Path(__file__).resolve().parent
VERSION = "1.16.0"
MIN_FORMAT = [97, 1]  # Minecraft Java 26.3
MAX_FORMAT = [104, 0]  # Minecraft Java 26.4
ROSTER = {
    "spitter": ("Cracheur d’acide", (83, 106, 62), (215, 244, 82)),
    "jumper": ("Bondisseur", (109, 84, 73), (248, 186, 92)),
    "crawler": ("Rampant", (111, 104, 91), (238, 224, 177)),
    "stalker": ("Traqueur décharné", (145, 150, 137), (240, 230, 208)),
    "bloated": ("Boursouflé", (82, 107, 100), (189, 215, 110)),
    "breaker": ("Briseur", (103, 89, 83), (255, 158, 100)),
    "abomination": ("Abomination", (92, 70, 77), (235, 72, 44)),
    "nemesis": ("Némésis", (176, 160, 160), (236, 52, 36)),
    "smiler": ("Souriant", (138, 132, 120), (255, 246, 214)),
    "resonant": ("Le Résonant", (69, 40, 26), (176, 86, 39)),
}
CLOTH = {"spitter": (61, 74, 52), "jumper": (88, 64, 52), "crawler": (72, 76, 84), "stalker": (96, 92, 82), "bloated": (70, 88, 96),
         "breaker": (52, 70, 104), "abomination": (46, 40, 44), "nemesis": (24, 24, 27), "smiler": (54, 44, 44)}

def write_json(path: Path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, separators=(",", ":")), encoding="utf-8")

def png(path: Path, pixels: list[tuple[int, int, int, int]], size=None):
    size = size or int(len(pixels) ** 0.5)
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    rows = b"".join(b"\0" + bytes(c for px in pixels[y*size:(y+1)*size] for c in px) for y in range(size))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", size, size, 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))

def png_rect(path: Path, pixels, width: int, height: int):
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    rows = b"".join(b"\0" + bytes(c for px in pixels[y*width:(y+1)*width] for c in px) for y in range(height))
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 6, 0, 0, 0))
                     + chunk(b"IDAT", zlib.compress(rows, 9)) + chunk(b"IEND", b""))

def texture(path: Path, base, eye, seed: int, face=False, kind=""):
    """Original 32 px skin: mottled shading, veins, bruises and scars; the face adds eyes, a torn mouth and teeth."""
    rng = random.Random(seed)
    coarse = [[rng.randrange(-22, 23) for _ in range(9)] for _ in range(9)]
    def smooth(x, y):
        fx, fy = x / 4, y / 4; ix, iy = int(fx), int(fy); tx, ty = fx - ix, fy - iy
        a = coarse[iy][ix] * (1 - tx) + coarse[iy][ix + 1] * tx; b = coarse[iy + 1][ix] * (1 - tx) + coarse[iy + 1][ix + 1] * tx
        return a * (1 - ty) + b * ty
    veins = {(int(16 + 12 * math.sin(t * .37 + seed)), int(t)) for t in range(32)} | {(int(t), int(9 + 6 * math.cos(t * .5 + seed))) for t in range(32)}
    bruise = (rng.randrange(6, 26), rng.randrange(6, 26), rng.randrange(3, 6))
    pixels = []
    for y in range(32):
        for x in range(32):
            delta = smooth(x, y) + rng.randrange(-8, 9)
            color = [max(0, min(255, c + delta)) for c in base]
            if (x, y) in veins: color = [int(c * .62) for c in color]; color[2] = min(255, color[2] + 12)
            if (x - bruise[0]) ** 2 + (y - bruise[1]) ** 2 < bruise[2] ** 2: color = [int(color[0] * .7 + 40), int(color[1] * .55), int(color[2] * .7 + 20)]
            if (x*3+y*5+seed) % 53 < 1: color = [58, 39, 36]
            if face:
                if kind == "smiler":
                    if 6 <= y <= 12 and (4 <= x <= 12 or 19 <= x <= 27): color = [12, 10, 10]
                    if 8 <= y <= 10 and (7 <= x <= 9 or 22 <= x <= 24): color = list(eye)
                    if 17 <= y <= 28 and abs(x - 15.5) <= 14 - max(0, (y - 22)) * 1.4: color = [20, 8, 10]
                    if y in (18, 27) and 3 <= x <= 28 and x % 3 != 0: color = list(eye)
                    if 18 <= y <= 27 and x in (2, 29) : color = [120, 20, 24]
                elif kind == "nemesis":
                    if 7 <= y <= 11 and (6 <= x <= 12): color = [20, 16, 16]
                    if 8 <= y <= 10 and 8 <= x <= 10: color = list(eye)
                    if 7 <= y <= 12 and 19 <= x <= 26: color = [90, 60, 64]
                    if y % 3 == 0 and 18 <= x <= 27 and 5 <= y <= 14: color = [40, 20, 22]
                    if 19 <= y <= 25 and 6 <= x <= 26: color = [52, 14, 18]
                    if (y in (19, 25)) and 6 <= x <= 26 and x % 2 == 0: color = [222, 214, 186]
                    if x in (15, 16) and 2 <= y <= 30 and y % 2: color = [70, 30, 34]
                else:
                    if 6 <= y <= 11 and (5 <= x <= 11 or 20 <= x <= 26): color = [24, 22, 20]
                    if 8 <= y <= 10 and (8 <= x <= 10 or 21 <= x <= 23): color = list(eye)
                    if 18 <= y <= 27 and 6 <= x <= 26: color = [42, 21, 24]
                    if (19 <= y <= 21 or 25 <= y <= 27) and 8 <= x <= 24 and x % 4 < 2: color = [210, 198, 158]
                    if x in (16, 17) and 11 <= y <= 17: color = [48, 41, 36]
                    if 13 <= y <= 15 and 24 <= x <= 29: color = [96, 28, 30]
            pixels.append((*[int(c) for c in color], 255))
    png(path, pixels)
    return pixels

def fabric(path: Path, base, seed: int):
    """Worn cloth: woven lines, stains and frayed holes."""
    rng = random.Random(seed); pixels = []
    holes = [(rng.randrange(32), rng.randrange(32), rng.randrange(2, 4)) for _ in range(3)]
    for y in range(32):
        for x in range(32):
            d = rng.randrange(-9, 10) + (6 if (x + y) % 4 == 0 else 0) - (8 if y % 6 == 0 else 0)
            color = [max(0, min(255, c + d)) for c in base]
            if any((x - hx) ** 2 + (y - hy) ** 2 < r * r for hx, hy, r in holes): color = [int(c * .35) for c in color]
            if (x * 7 + y * 3 + seed) % 41 < 2: color = [int(color[0] * .6 + 40), int(color[1] * .5), int(color[2] * .5)]
            pixels.append((*color, 255))
    png(path, pixels)
    return pixels

def blood(path: Path, seed: int):
    rng = random.Random(seed); pixels = []
    for y in range(32):
        for x in range(32):
            v = rng.randrange(-14, 15)
            color = (max(0, min(255, 104 + v + (24 if (x * y + seed) % 13 == 0 else 0))), max(0, 18 + v // 3), max(0, 24 + v // 3))
            pixels.append((*color, 255))
    png(path, pixels)
    return pixels

SURVIVORS = {  # shirt, trousers, hat (or None), accent
    "engineer": ((230, 126, 34), (52, 73, 94), (241, 196, 15), (250, 220, 60)),
    "scientist": ((244, 246, 247), (90, 98, 110), None, (120, 190, 230)),
    "guard": ((31, 58, 95), (28, 40, 51), (120, 124, 128), (230, 200, 80)),
    "explorer": ((142, 123, 86), (107, 91, 62), (123, 91, 58), (70, 110, 60)),
}

def skin(path: Path, shirt, trousers, hat, accent, seed: int, infected=False):
    """Original 64×64 player skin for a survivor; the infected variant is pale green with blood stains."""
    rng = random.Random(seed)
    # Draw the same palette in both states so a bite never re-rolls the survivor's identity.
    flesh = rng.choice([(222, 182, 150), (198, 150, 112), (150, 104, 74), (240, 200, 170)])
    if infected:
        flesh = (112, 140, 96)
    hair = rng.choice([(48, 34, 24), (92, 60, 30), (20, 20, 22), (170, 130, 70)])
    img = [[(0, 0, 0, 0)] * 64 for _ in range(64)]
    def fill(x0, y0, x1, y1, color, jitter=8):
        for y in range(y0, y1):
            for x in range(x0, x1):
                d = rng.randrange(-jitter, jitter + 1)
                img[y][x] = (*[max(0, min(255, c + d)) for c in color], 255)
    fill(0, 0, 32, 16, flesh, 5)                      # head
    fill(8, 0, 16, 8, hair); fill(24, 8, 32, 16, hair) # top and back of the head
    for x0 in (0, 16): fill(x0, 8, x0 + 8, 10, hair)   # sides
    fill(8, 8, 16, 10, hair)                           # fringe
    for x in (10, 13): img[12][x] = (255, 255, 255, 255); img[12][x + 1] = ((140, 30, 30, 255) if infected else (40, 60, 90, 255))
    for x in range(10, 14): img[14][x] = (110, 50, 50, 255)
    if hat:
        fill(8, 0, 16, 8, hat, 4); fill(8, 8, 16, 9, hat, 4); fill(0, 8, 8, 9, hat, 4); fill(16, 8, 32, 9, hat, 4)
        fill(40, 0, 48, 8, hat, 4); fill(40, 8, 64, 10, hat, 4)  # hat layer brim
    fill(16, 16, 40, 32, shirt)                        # body
    fill(40, 16, 56, 32, shirt); fill(32, 48, 48, 64, shirt)  # arms (sleeves)
    fill(40, 28, 56, 32, flesh, 5); fill(32, 60, 48, 64, flesh, 5)  # hands
    fill(0, 16, 16, 32, trousers); fill(16, 48, 32, 64, trousers)   # legs
    fill(0, 29, 16, 32, (40, 32, 26)); fill(16, 61, 32, 64, (40, 32, 26))  # shoes
    fill(20, 20, 28, 21, accent, 3)                    # collar / badge line
    if accent and hat is None: fill(21, 22, 23, 25, accent, 2)  # pen in the lab coat pocket
    if infected:
        for _ in range(60):
            x, y = rng.randrange(64), rng.randrange(16, 64)
            if img[y][x][3]: img[y][x] = (110, 20, 24, 255)
        for _ in range(20):
            x, y = rng.randrange(8, 16), rng.randrange(8, 16); img[y][x] = (90, 30, 30, 255)
    png(path, [px for row in img for px in row], size=64)

def box(start, end, texture="#skin", angle=0, axis="z", origin=(8, 16, 8), front=None, light=0):
    faces = {face: {"uv": [0, 0, 16, 16], "texture": texture} for face in ["north", "south", "east", "west", "up", "down"]}
    if front: faces["south"]["texture"] = front
    value = {"from": list(start), "to": list(end), "faces": faces}
    if angle: value["rotation"] = {"origin": list(origin), "axis": axis, "angle": angle, "rescale": False}
    if light: value["light_emission"] = light
    return value

def thumbnail(path: Path, elements, assets: Path, kind: str, label: str, texture_paths=None):
    """Actual model faces and original textures, baked to a small standalone SVG for the panel."""
    def project(v):
        x,y,z=v
        return ((x-z)*.86,(x+z)*.4-y)
    faces=[]
    for element in elements:
        x,y,z=element['from'];X,Y,Z=element['to']
        points=[[x,y,z],[X,y,z],[X,y,Z],[x,y,Z],[x,Y,z],[X,Y,z],[X,Y,Z],[x,Y,Z]]
        rotation=element.get('rotation')
        if rotation:
            axis=rotation['axis'];o=rotation['origin'];a=math.radians(rotation['angle']);c=math.cos(a);s=math.sin(a)
            result=[]
            for p in points:
                a,b,d=[p[i]-o[i] for i in range(3)]
                q=(a,b*c-d*s,b*s+d*c) if axis=='x' else (a*c+d*s,b,-a*s+d*c) if axis=='y' else (a*c-b*s,a*s+b*c,d)
                result.append([q[i]+o[i] for i in range(3)])
            points=result
        for indices,side,shade in [([7,6,5,4],'up',0),([5,6,2,1],'east',.22),([7,6,2,3],'south',.06)]:
            vertices=[points[i] for i in indices]
            faces.append((sum(v[0]+v[2]+v[1]*.08 for v in vertices)/4,[project(v) for v in vertices],element['faces'][side]['texture'][1:],shade))
    all_points=[v for _,points,_,_ in faces for v in points]
    minx=min(x for x,y in all_points);maxx=max(x for x,y in all_points);miny=min(y for x,y in all_points);maxy=max(y for x,y in all_points)
    size=max(maxx-minx,maxy-miny)+6;ox=(minx+maxx-size)/2;oy=(miny+maxy-size)/2
    svg=[f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{ox:.2f} {oy:.2f} {size:.2f} {size:.2f}" role="img"><title>{html.escape(label)}</title><defs>']
    for key,file in (texture_paths or {k:assets/'textures/item/horror'/f'{kind}_{k}.png' for k in TEXTURE_KEYS}).items():
        data=base64.b64encode(file.read_bytes()).decode()
        svg.append(f'<image id="{key}" width="32" height="32" href="data:image/png;base64,{data}" image-rendering="pixelated"/>')
    svg.append('</defs>')
    for _,points,key,shade in sorted(faces,key=lambda f:f[0]):
        p,q,r,s=points;a=(q[0]-p[0])/32;b=(q[1]-p[1])/32;c=(s[0]-p[0])/32;d=(s[1]-p[1])/32
        svg.append(f'<use href="#{key}" transform="matrix({a:.5f} {b:.5f} {c:.5f} {d:.5f} {p[0]:.3f} {p[1]:.3f})"/>')
        if shade:svg.append('<polygon points="'+' '.join(f'{x:.3f},{y:.3f}' for x,y in points)+f'" opacity="{shade}"/>')
    svg.append('</svg>');path.parent.mkdir(parents=True,exist_ok=True);path.write_text(''.join(svg),encoding='utf-8')

from creatures import MATERIALS, RESONANT_MATERIALS, geometry, rebase, resonant_textures
from labpbr import write_maps
from vehicles import build_vehicles
from furniture import build_furniture
TEXTURE_KEYS = ["skin","face","wound","bone","eye","cloth","blood"]

# Original mono recordings synthesized deterministically. The first two labels are FR and EN.
CITY_SOUNDS = {
    "siren": ("Une sirène au loin", "A distant siren wails", 5.1, 80),
    "cable": ("Un câble grince au vent", "A cable groans in the wind", 3.6, 26),
    "timber": ("Des poutres craquent", "Timbers creak", 1.65, 16),
    "static": ("Une radio grésille", "A radio crackles", 2.0, 20),
    "fever": ("Une respiration courte", "Laboured breathing", 2.4, 8),
}


def city_sample(name, t, noise, filtered):
    tau = math.tau
    if name == 'siren':
        # Phase integral of a slowing mechanical sweep, plus its reflection one street away.
        def horn(t):
            phase = tau * 432 * t - 305 * math.cos(tau * .34 * t)
            return .48 * math.sin(phase) + .11 * math.sin(2 * phase)
        return (horn(t) + .31 * horn(t - .21)) * min(1, t / .7)
    if name == 'cable':
        # A gust puts the wire under tension, then the loose fixing knocks twice.
        phase = tau * (124*t + 23*t*t - 4.8*t*t*t + .13*math.sin(21*t))
        gust = min(1., t / .5) * math.exp(-((t - 1.1) / .95)**2)
        wire = .20*math.sin(phase) + .09*math.sin(2.07*phase) + .05*math.sin(3.96*phase)
        knock = sum(math.exp(-abs(t-beat)*24) for beat in (1.72, 2.08))
        return gust * (wire + .8*filtered) + knock * (.27*math.sin(7.1*phase) + .18*noise)
    if name == 'timber':
        bend = math.sin(tau * (109*t - 18*t*t + .15*math.sin(27*t)))
        return (bend * .31 + filtered) * sum(math.exp(-abs(t-beat)*21) for beat in (.12,.28,.37,.45,.75,.9,1.3))
    if name == 'static':
        gate = .16 if .25 < t < .38 or .85 < t < 1.25 else .8
        return gate * (.29 * noise + filtered + .2 * math.sin(tau*842*t) * (t < .12 or 1.48 < t < 1.61))
    inhale = math.sin(math.pi * t / .92)**2 if t < .92 else 0
    exhale = math.sin(math.pi * (t - 1) / 1.4)**2 if t > 1 else 0
    return (3 * filtered + .15 * noise) * (inhale + .85 * exhale) + .18 * math.sin(tau * 83*t) * exhale


def resonant_screech(rate):
    """Two detuned bronze tines answer a rising rasp, then ring out in the dark."""
    duration = 1.2
    rng = random.Random('resonant_screech')
    phase = fork = rasp = low = 0.
    samples = []
    for n in range(round(duration * rate)):
        t = n / rate
        rise = min(1., t / .22)
        attack = min(1., t / .045)
        release = min(1., (duration - t) / .32)
        strike = math.exp(-7 * abs(t - .24)) + .66 * math.exp(-9 * abs(t - .56))
        noise = rng.uniform(-1, 1)
        low += .24 * (noise - low)
        # Integrate frequency, keeping the pitch continuous between the two cries.
        hz = 292 + 672 * rise * (2-rise) - 590 * max(0., t-.24)
        hz += 138 * math.exp(-((t-.53)/.065)**2) + 32*math.sin(math.tau*12*t) + 55*low
        phase += math.tau * hz / rate
        rasp += math.tau * (hz * .32 + 22*low) / rate
        fork += math.tau * (1480 + 34*math.sin(21*t)) / rate
        throat = math.sin(phase + .63 * math.sin(rasp)) + .52*math.sin(2.07*phase)
        ring = math.sin(fork) + .64*math.sin(1.019*fork)
        voice = strike * (.36*throat + .18*math.sin(rasp) + .29*low + .06*noise)
        voice += .17*ring * rise * math.exp(-2.8 * max(0., t-.25))
        samples.append(round(32767 * .79 * math.tanh(voice*1.25) * attack * release**2))
    return samples


def sound(path: Path, name: str, ffmpeg: str, work: Path):
    if name == 'resonant_screech':
        return encode(path, resonant_screech(22050), 22050, ffmpeg, work)
    gun=name in ('pistol','shotgun','smg','rocket_launch','rocket_impact')
    duration = {'pistol':.22,'shotgun':.4,'smg':.16,'rocket_launch':.8,'rocket_impact':1.2,'nemesis_roar':3.2,'smiler_laugh':1.6}.get(name,0.65 if name in ('spit','jump') else 1.5)
    if name in CITY_SOUNDS:
        duration = CITY_SOUNDS[name][2]
    rate = 22050; rng = random.Random(name); filtered = 0.0; samples = []
    for n in range(int(rate*duration)):
        t = n/rate; noise = rng.uniform(-1, 1); filtered = .94*filtered+.06*noise
        envelope = min(1, t/.045)*max(0, 1-t/duration)**.65
        if name in CITY_SOUNDS:
            value = city_sample(name, t, noise, filtered) * envelope
            samples.append(round(max(-.92, min(.92, value)) * 32767))
            continue
        frequency = {"charge":73,"spit":220,"jump":95,"breath":42,"burst":55,"growl":48,'pistol':95,'shotgun':55,'smg':110,'rocket_launch':65,'rocket_impact':38,'nemesis_roar':52,'smiler_laugh':260}[name]
        tone = math.sin(2*math.pi*frequency*t + 2.8*math.sin(t*19))
        grit = .5*math.sin(2*math.pi*frequency*2.37*t) + .5*math.sin(2*math.pi*frequency*3.1*t)
        value = (noise*.55+filtered*2) if name in ("spit", "burst") else tone*.32+grit*.2+filtered*2.5
        if gun:value=(noise*.65+filtered*2+tone*.4)*math.exp(-t*(11 if name in ('pistol','smg','shotgun') else 3))
        if name=='nemesis_roar':
            # A low tearing roar that rises into a strained, inhuman scream, with a growling sub layer.
            rise=min(1,t/2.2);f=frequency*(1+2.6*rise**2)
            scream=math.sin(2*math.pi*f*t+5*math.sin(2*math.pi*7*t))+.6*math.sin(2*math.pi*f*1.51*t)+.35*math.sin(2*math.pi*f*2.03*t)
            sub=math.sin(2*math.pi*38*t)*(1-rise*.5)
            value=(scream*.32+sub*.35+filtered*3.2+noise*.18*rise)*(.75+.25*math.sin(2*math.pi*23*t))
        if name=='smiler_laugh':
            # Staccato giggle: bright bursts, each sliding down in pitch.
            beat=(t*7.5)%1;f=frequency*(1.25-.35*beat)*(1+.08*math.sin(t*3))
            value=(math.sin(2*math.pi*f*t)+.4*math.sin(2*math.pi*f*2*t)+.15*noise)*max(0,1-beat*2.2)*.8
        value *= envelope * (.55+.25*math.sin(t*31)**2)
        samples.append(int(max(-.92,min(.92,value))*32767))
    encode(path, samples, rate, ffmpeg, work)


def encode(path, samples, rate, ffmpeg, work):
    wav = work / (path.stem + ".wav")
    with wave.open(str(wav), "wb") as f:
        f.setparams((1, 2, rate, 0, "NONE", "not compressed")); f.writeframes(struct.pack("<"+"h"*len(samples), *samples))
    path.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([ffmpeg,"-y","-v","error","-i",str(wav),"-fflags","+bitexact","-flags:a","+bitexact","-c:a","libvorbis","-q:a","3","-ar",str(rate),"-ac","1",str(path)],check=True)

def build_effects(assets: Path):
    # One combined pass and one vanilla blit. No end_of_frame hook or core shader override.
    programs = assets / 'shaders/post'
    programs.mkdir(parents=True, exist_ok=True)
    for name in ('lens.vsh', 'lens.fsh'):
        shutil.copyfile(ROOT / 'shaders' / name, programs / name)
    main = 'minecraft:main'

    def render(source, dest, fragment, block, param, value):
        inputs = [{'sampler_name': 'In', 'target': source, 'bilinear': source == main}]
        if source == main:
            # Keep silhouette boundaries sharp. Only the colour input is filtered.
            inputs.append({'sampler_name': 'Depth', 'target': main, 'use_depth_buffer': True})
        return {
            'vertex_shader': 'duckcatmine:post/lens', 'fragment_shader': fragment,
            'inputs': inputs,
            'output': dest,
            'uniforms': {block: [{'name': param, 'type': f'vec{len(value)}', 'value': value}]},
        }

    # Keep the IDs used by the previous pack and GroundZeroLens. One uniform
    # supplies the complete state, even when a player switches on a lamp.
    #                    redness, green tint, distortion
    symptoms = {
        '':              (0., 0., 0.),
        'fever':         (.15, .55, .10),
        'cough':         (.60, .46, .42),
        'hallucinations': (1., .86, 1.),
    }
    for stage, (red, green, warp) in symptoms.items():
        for sky, night in [('', 0.), ('eclipse', .86), ('eclipse_lit', .34)]:
            name = '_'.join(filter(None, (sky, stage))) or 'dusk'
            write_json(assets / 'post_effect' / (name + '.json'), {
                'targets': {'swap': {}},
                'passes': [
                    render(main, 'swap', 'duckcatmine:post/lens', 'GroundZero', 'Exposure', [red, night, green, warp]),
                    render('swap', main, 'minecraft:post/blit', 'BlitConfig', 'ColorModulate', [1., 1., 1., 1.]),
                ],
            })


def backpack(assets: Path):
    """Waxed olive canvas, orange rescue straps, roll mat and two side pockets."""
    # Reuse the PBR olive fabric, rubber webbing and brass accents.
    palette = dict(canvas="olive", web="grip", lid="wood", buckle="metal", tag="warning", particle="olive")
    textures = {k:"duckcatmine:item/weapons/"+v for k,v in palette.items()}
    parts = []
    def block(lo, hi, color):
        parts.append({"from":lo,"to":hi,"faces":{f:{"texture":"#"+color,"uv":[0,0,16,16]} for f in ("north","south","west","east","up","down")}})
    block([3,1,5],[13,13,11],"canvas")
    block([3,1,5],[13,2,11],"web")
    block([3,9,10],[13,13,12],"lid")
    block([2,12,6],[14,15,10],"web")
    block([2,12.5,6.5],[14,14.5,9.5],"lid")
    block([4,2,11],[12,7,13],"canvas")
    block([4,6,11],[12,7,13.2],"web")
    block([6,3,13],[10,5,13.25],"tag")
    for x in (4,10):
        block([x,7,11],[x+2,12,12.4],"web")
        block([x,8,12.4],[x+2,9,12.7],"buckle")
        block([x,12,5.8],[x+2,15.2,10.2],"tag")
        block([x,3,4],[x+2,12,5],"web")
    for x in (1,13):
        block([x,2,6],[x+2,8,10],"canvas")
        block([x,7,6],[x+2,8,10.2],"lid")
    write_json(assets/"models/item/weapons/backpack.json",{"textures":textures,"elements":parts,
        "display":{"gui":{"rotation":[22,30,0],"scale":[.86,.86,.86]}}})


def build(output: Path, ffmpeg: str):
    output = output.resolve(); output.mkdir(parents=True,exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="pack-build-",dir=output) as temporary:
        work=Path(temporary);pack=work/"pack";assets=pack/"assets"/"duckcatmine";preview=[]
        write_json(pack/"pack.mcmeta",{"pack":{"min_format":MIN_FORMAT,"max_format":MAX_FORMAT,"description":"DuckCatMine · Ground Zero — bestiaire, véhicules, sons et effets visuels"}})
        shutil.copyfile(ROOT.parent/"LICENSE",pack/"LICENSE.txt")
        backpack(assets)
        rig=json.loads((ROOT.parent/"apocalypse/src/main/resources/horror-rigs.json").read_text(encoding="utf-8"))
        for index,(kind,(label,base,eye)) in enumerate(ROSTER.items()):
            materials = RESONANT_MATERIALS if kind == "resonant" else MATERIALS
            paths = {key: assets / "textures/item/horror" / f"{kind}_{key}.png" for key in materials}
            if kind == "resonant":
                pixels = resonant_textures(base, eye)
                for key, surface in pixels.items():
                    png(paths[key], surface)
            else:
                pixels = {
                    "skin": texture(paths["skin"], base, eye, index*71, kind=kind),
                    "face": texture(paths["face"], base, eye, index*71, True, kind=kind),
                    "cloth": fabric(paths["cloth"], CLOTH[kind], index*53),
                    "blood": blood(paths["blood"], index*31),
                }
                for key, color in [("wound",(78,31,36)), ("bone",(188,179,141)), ("eye",eye)]:
                    rng = random.Random(index*17 + len(key))
                    pixels[key] = [(*[max(0,min(255,c+rng.randrange(-10,11))) for c in color],255) for _ in range(1024)]
                    png(paths[key], pixels[key])
            for key, albedo in pixels.items():
                write_maps(paths[key], albedo, materials[key], png)
            parts=geometry(kind,box)
            textures = {key: f"duckcatmine:item/horror/{kind}_{key}" for key in materials}
            textures["particle"] = textures["basalt" if kind == "resonant" else "skin"]
            thumbnail(ROOT.parent/'admin/public/horror'/f'{kind}.svg',[element for group in parts.values() for element in group],assets,kind,label,paths)
            for part,elements in parts.items():
                model=kind+"_"+part
                write_json(assets/"items"/(model+".json"),{"model":{"type":"minecraft:model","model":"duckcatmine:item/"+model}})
                write_json(assets/"models/item"/(model+".json"),{"gui_light":"side","textures":textures,"elements":rebase(elements,rig["models"][kind]["pivots"][part])})
            preview.append({"id":kind,"name":label,"skin":base,"eyes":eye,"parts":parts,"pivots":rig["models"][kind]["pivots"]})
        for index,(role,(shirt,trousers,hat,accent)) in enumerate(SURVIVORS.items()):
            skin(assets/"textures/entity/survivor"/(role+".png"),shirt,trousers,hat,accent,900+index)
            skin(assets/"textures/entity/survivor"/(role+"_infected.png"),shirt,trousers,hat,accent,900+index,True)
        # Panel portraits of the infected drawn on vanilla bodies (no pack model): simple voxel bodies, same textures style.
        def cube(f,t,top,side,front):
            return {"from":f,"to":t,"faces":{"up":{"texture":"#"+top},"east":{"texture":"#"+side},"south":{"texture":"#"+front}}}
        def body(shape):
            if shape in ("human","howler"):
                head=([3,24,3],[13,34,13]) if shape=="howler" else ([4,24,4],[12,32,12])
                return [cube([4,0,6],[8,12,10],"cloth","cloth","cloth"),cube([8,0,6],[12,12,10],"cloth","cloth","cloth"),
                        cube([4,12,6],[12,24,10],"cloth","cloth","blood"),cube([0,20,6],[4,24,18],"skin","skin","wound"),
                        cube([12,20,6],[16,24,18],"skin","wound","skin"),cube(head[0],head[1],"skin","skin","face")]
            if shape=="wolf":
                return [cube([2,6,0],[8,12,12],"skin","skin","skin"),cube([1,8,12],[9,15,18],"skin","skin","face"),
                        cube([3,8,18],[7,11,21],"skin","wound","blood"),cube([1,15,13],[3,17,15],"skin","skin","skin"),
                        cube([7,15,13],[9,17,15],"skin","skin","skin"),cube([4,9,-5],[6,11,0],"skin","skin","skin")]+[
                        cube([x,0,z],[x+2,6,z+2],"skin","skin","skin") for x in (2,6) for z in (1,9)]
            return [cube([0,10,0],[10,20,16],"skin","wound","skin"),cube([1,14,16],[9,22,22],"skin","skin","face"),
                    cube([0,22,18],[2,24,19],"bone","bone","bone"),cube([8,22,18],[10,24,19],"bone","bone","bone")]+[
                    cube([x,0,z],[x+3,10,z+3],"skin","skin","skin") for x in (0,7) for z in (0,13)]
        native=work/"native"
        NATIVE={"walker":("Errant",(96,122,84),(222,40,30),(70,78,96),"human"),
                "pursuer":("Poursuivant",(110,118,80),(240,200,40),(92,60,48),"human"),
                "runner":("Sprinteur",(128,112,92),(250,60,40),(40,70,120),"human"),
                "howler":("Hurleur",(140,104,104),(255,90,60),(80,40,40),"howler"),
                "infected_wolf":("Loup infecté",(92,90,88),(255,60,30),(70,60,55),"wolf"),
                "infected_livestock":("Bête infectée",(120,92,70),(240,50,40),(90,70,60),"cow"),
                "infected_black_wolf":("Loup noir infecté",(32,34,41),(255,46,26),(47,42,50),"wolf")}
        for index,(kind,(label,base,eye,cloth,shape)) in enumerate(NATIVE.items()):
            paths={key:native/f"{kind}_{key}.png" for key in TEXTURE_KEYS}
            texture(paths["skin"],base,eye,500+index*71,kind=kind)
            texture(paths["face"],base,eye,500+index*71,True,kind=kind)
            fabric(paths["cloth"],cloth,500+index*53)
            blood(paths["blood"],500+index*31)
            for key,color in [("wound",(78,31,36)),("bone",(188,179,141)),("eye",eye)]:png(paths[key],[(*color,255)]*1024)
            thumbnail(ROOT.parent/'admin/public/horror'/f'{kind}.svg',body(shape),assets,kind,label,paths)
        # HUD radar font. A glyph's top row t (radar pixels, map circle in rows 0-56) has ascent -8-t. The map is made of
        # 1 px cells (one glyph per row); markers are 4x-resolution glyphs so arrows, dots and the N stay sharp.
        png(assets/"textures/font/radar_cell.png",[(255,255,255,255)])
        rows=73
        providers=[{"type":"space","advances":{**{chr(0xE300+b):-(1<<b) for b in range(8)},**{chr(0xE310+b):1<<b for b in range(8)}}}]
        for r in range(rows):providers.append({"type":"bitmap","file":"duckcatmine:font/radar_cell.png","ascent":-8-r,"height":1,"chars":[chr(0xE200+r)]})
        glyphs=["111101101101111","010110010010111","111001111100111","111001111001111","101101111001001","111100111001111",
                "111100111101111","111001010010010","111101111101111","111101111001111","000010000010000","000111111101101","111110101011111",
                "011100010001110","100100110101101"]
        strip=[(255,255,255,255) if glyphs[i//3][y*3+i%3]=="1" else (0,0,0,0) for y in range(5) for i in range(len(glyphs)*3)]
        png_rect(assets/"textures/font/radar_digits.png",strip,len(glyphs)*3,5)
        for base,top in [(0xE400,75),(0xE420,82)]:
            providers.append({"type":"bitmap","file":"duckcatmine:font/radar_digits.png","ascent":-8-top,"height":5,"chars":["".join(chr(base+i) for i in range(len(glyphs)))]})
        S=3  # texture pixels per GUI pixel (ring glyphs stay within a 256 px font atlas sheet)
        def raster(w,h,inside,box=None):
            """w x h GUI px glyph, 4x4 supersampled per texture pixel; inside(x, y) -> RGBA or None in GUI px, only inside box."""
            bx0,by0,bx1,by1=box or (0,0,w,h)
            out=[]
            for ty in range(h*S):
                for tx in range(w*S):
                    if not (bx0<=tx/S<=bx1 and by0<=ty/S<=by1):
                        out.append((0,0,0,0));continue
                    acc=[0,0,0,0]
                    for sy in range(4):
                        for sx in range(4):
                            c=inside((tx+(sx+.5)/4)/S,(ty+(sy+.5)/4)/S)
                            if c:acc=[acc[i]+c[i]*(c[3] if i<3 else 1) for i in range(3)]+[acc[3]+c[3]]
                    a=acc[3]/16
                    out.append((0,0,0,0) if a<=0 else (round(acc[0]/acc[3]),round(acc[1]/acc[3]),round(acc[2]/acc[3]),round(a)))
            out[-1]=out[-1] if out[-1][3] else (0,0,0,1)  # keeps the advance at the full glyph width
            return out
        def poly(points,x,y):
            hit=False
            for i in range(len(points)):
                (x1,y1),(x2,y2)=points[i],points[i-1]
                if (y1>y)!=(y2>y) and x<(x2-x1)*(y-y1)/(y2-y1)+x1:hit=not hit
            return hit
        WHITE,DARK=(255,255,255,255),(16,18,20,230)
        def disc(cx,cy,r,ring):
            def f(x,y):
                d=math.hypot(x-cx,y-cy)
                return WHITE if d<=r else DARK if d<=r+ring else None
            return f
        R,RING,X0,WIDE,K=28,34.5,-10,78,64
        for k in range(K):
            a=2*math.pi*k/K;ux,uy=math.sin(a),-math.cos(a);cx,cy=R+.5+RING*ux,R+.5+RING*uy
            top=math.floor(cy)-5
            def arrow(x,y,cx=cx,cy=cy,ux=ux,uy=uy,top=top):
                gx,gy=x+X0,y+top;px,py=-uy,ux
                pts=[(cx+ux*4,cy+uy*4),(cx-ux*3+px*3.4,cy-uy*3+py*3.4),(cx-ux*1.2,cy-uy*1.2),(cx-ux*3-px*3.4,cy-uy*3-py*3.4)]
                return WHITE if poly(pts,gx,gy) else None
            png_rect(assets/f"textures/font/radar_arrow_{k}.png",raster(WIDE,10,arrow,(cx-X0-5,cy-top-5,cx-X0+5,cy-top+5)),WIDE*S,10*S)
            providers.append({"type":"bitmap","file":f"duckcatmine:font/radar_arrow_{k}.png","ascent":-8-top,"height":10,"chars":[chr(0xE500+k)]})
            ncx,ncy=R+.5+(RING-1.5)*ux,R+.5+(RING-1.5)*uy;ntop=math.floor(ncy)-5
            def north(x,y,ncx=ncx,ncy=ncy,ntop=ntop):
                gx,gy=x+X0-ncx,y+ntop-ncy
                if abs(gx)<=1.9 and abs(gy)<=2.6 and (abs(gx)>=1.1 or abs(gx-gy*.73)<=.55):return WHITE
                return DARK if math.hypot(gx,gy)<=4.2 else None
            png_rect(assets/f"textures/font/radar_north_{k}.png",raster(WIDE,10,north,(ncx-X0-5,ncy-ntop-5,ncx-X0+5,ncy-ntop+5)),WIDE*S,10*S)
            providers.append({"type":"bitmap","file":f"duckcatmine:font/radar_north_{k}.png","ascent":-8-ntop,"height":10,"chars":[chr(0xE540+k)]})
        for size,base,name in [(3,0xE600,"small"),(5,0xE680,"big")]:
            png_rect(assets/f"textures/font/radar_dot_{name}.png",raster(size,size,disc(size/2,size/2,size/2-.55,.55)),size*S,size*S)
            for t in range(-3,71):
                providers.append({"type":"bitmap","file":f"duckcatmine:font/radar_dot_{name}.png","ascent":-8-t,"height":size,"chars":[chr(base+t+3)]})
        self_arrow=[(4.5,.6),(8,8.2),(4.5,6.2),(1,8.2)]
        def me(x,y):
            if poly(self_arrow,x,y):return WHITE
            return DARK if any(poly(self_arrow,x+dx,y+dy) for dx,dy in [(.7,0),(-.7,0),(0,.7),(0,-.7)]) else None
        png_rect(assets/"textures/font/radar_self.png",raster(9,9,me),9*S,9*S)
        providers.append({"type":"bitmap","file":"duckcatmine:font/radar_self.png","ascent":-8-24,"height":9,"chars":[chr(0xE6F0)]})
        write_json(assets/"font/radar.json",{"providers":providers})
        # The radar rides an empty pink boss bar whose background is transparent in this pack.
        png_rect(pack/"assets/minecraft/textures/gui/sprites/boss_bar/pink_background.png",[(0,0,0,0)]*(182*5),182,5)
        # In Ground Zero the experience bar is the water gauge: blue instead of green (the pack is removed outside).
        def bar(fill,edge):
            return [edge if y in (0,4) or x in (0,181) else fill for y in range(5) for x in range(182)]
        png_rect(pack/"assets/minecraft/textures/gui/sprites/hud/experience_bar_background.png",bar((24,38,64,255),(10,16,30,255)),182,5)
        png_rect(pack/"assets/minecraft/textures/gui/sprites/hud/experience_bar_progress.png",
                 [(150,215,255,255) if y==1 else px for y,row in enumerate([bar((56,140,240,255),(18,62,130,255))[i*182:(i+1)*182] for i in range(5)]) for px in row],182,5)
        # Iris reads the active material convention from the vanilla namespace.
        marker = pack / 'assets/minecraft/optifine/texture.properties'
        marker.parent.mkdir(parents=True, exist_ok=True)
        marker.write_bytes(b'format=lab-pbr/1.3\n')
        build_effects(assets)
        build_vehicles(assets, png, write_json)
        build_furniture(assets, box, write_json)
        from weapons import build_weapons
        weapons=build_weapons(assets,ROOT.parent/'admin/public/weapons',png,box,write_json,thumbnail)
        sounds={}
        for name in ["charge","spit","jump","breath","burst","growl","pistol","shotgun","smg","rocket_launch","rocket_impact","nemesis_roar","smiler_laugh","resonant_screech"]:
            sound(assets/"sounds/horror"/(name+".ogg"),name,ffmpeg,work)
            sounds["horror."+name]={"subtitle":"duckcatmine.subtitle."+name,"sounds":[{"name":"duckcatmine:horror/"+name,"attenuation_distance":96 if name in ("nemesis_roar", "resonant_screech") else 24}]}
        import motors
        motor_fr, motor_en = {}, {}
        for model, action, (fr, en) in motors.events():
            key = f"vehicle.{model}.{action}"
            motor_fr[key], motor_en[key] = fr, en
            name = f"vehicle/{model}/{action}"
            dest = assets / "sounds" / (name + ".ogg")
            if model == "metro" or action == "horn":
                encode(dest, list(motors.samples(model, action)), motors.RATE, ffmpeg, work)
            else:
                # These are mastered loops. Preserve the exact boundaries and avoid a second lossy encode.
                dest.parent.mkdir(parents=True, exist_ok=True)
                shutil.copyfile(ROOT / "engines" / model / (action + ".ogg"), dest)
            distance = 64 if action == "horn" else 24 if action == "idle" or model == "metro" else 40
            sounds[key] = {"subtitle": "duckcatmine.subtitle." + key,
                           "sounds": [{"name": "duckcatmine:" + name, "attenuation_distance": distance}]}
        write_json(assets/"sounds.json",sounds)
        city = {}
        for name, (_, _, _, distance) in CITY_SOUNDS.items():
            sound(assets / "sounds/city" / (name + ".ogg"), name, ffmpeg, work)
            city["duckcatmine.city." + name] = {
                "subtitle": "duckcatmine.subtitle.city." + name,
                "sounds": [{"name": "duckcatmine:city/" + name, "attenuation_distance": distance}],
            }
        write_json(pack / "assets/minecraft/sounds.json", city)
        labels={"charge":"Un infecté prépare une attaque","spit":"Crachat d’acide","jump":"Un infecté bondit","breath":"Une respiration inquiétante","burst":"Un nuage toxique se répand","growl":"Un briseur gronde"}
        labels.update(pistol='Tir de pistolet',shotgun='Tir de fusil à pompe',smg='Rafale de mitraillette',rocket_launch='Départ de roquette',rocket_impact='Explosion de roquette',nemesis_roar='Le Némésis rugit',smiler_laugh='Un rire dans le noir',resonant_screech='Le Résonant pousse un cri strident')
        labels.update({"city." + k: v[0] for k, v in CITY_SOUNDS.items()})
        labels.update(motor_fr)
        write_json(assets/"lang/fr_fr.json",{"duckcatmine.subtitle."+k:v for k,v in labels.items()})
        write_json(assets/"lang/en_us.json",{"duckcatmine.subtitle."+k:v for k,v in {**motor_en, **{"city." + n: e[1] for n, e in CITY_SOUNDS.items()}, "charge":"An infected prepares an attack","spit":"Acid spits","jump":"An infected leaps","breath":"Uneasy breathing","burst":"A toxic cloud spreads","growl":"A breaker growls","pistol":"Pistol shot","shotgun":"Shotgun blast","smg":"Submachine gun burst","rocket_launch":"Rocket launch","rocket_impact":"Rocket impact","nemesis_roar":"The Nemesis roars","smiler_laugh":"Laughter in the dark","resonant_screech":"The Resonant shrieks"}.items()})
        temporary_zip=work/"pack.zip"
        with zipfile.ZipFile(temporary_zip,"w",zipfile.ZIP_DEFLATED,compresslevel=9) as z:
            for path in sorted(pack.rglob("*")):
                if not path.is_file():continue
                info=zipfile.ZipInfo(path.relative_to(pack).as_posix(),date_time=(2026,1,1,0,0,0));info.compress_type=zipfile.ZIP_DEFLATED;info.external_attr=0o644<<16
                z.writestr(info,path.read_bytes())
        data=temporary_zip.read_bytes();sha1=hashlib.sha1(data).hexdigest();name="duckcatmine-horror-"+sha1[:16]+".zip"
        if len(data) >= 1024*1024: raise ValueError("Resource pack exceeds its lightweight budget")
        (output/name).write_bytes(data)
        write_json(output/"manifest.json",{"version":VERSION,"minecraft":"26.4","postEffects":True,"dusk":True,"vehicleSounds":True,"recordedEngines":True,"resonant":True,"furniture":True,"lounge":True,"format":MAX_FORMAT,"filename":name,"sha1":sha1,"size":len(data),"path":"/packs/"+name,"license":"GPL-3.0-only"})
        write_json(output/"preview.json",{"version":VERSION,"models":preview,"weapons":weapons})
        print(json.dumps({"file":str(output/name),"size":len(data),"sha1":sha1,"models":len(preview),"sounds":len(sounds)+len(city)},ensure_ascii=False))

if __name__=="__main__":
    parser=argparse.ArgumentParser();parser.add_argument("--out",type=Path,default=ROOT/"dist");parser.add_argument("--ffmpeg",default=shutil.which("ffmpeg"));args=parser.parse_args()
    if not args.ffmpeg:parser.error("FFmpeg with libvorbis is required to rebuild the original sounds")
    build(args.out,args.ffmpeg)
