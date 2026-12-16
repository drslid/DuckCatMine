#!/usr/bin/env python3
"""Mix five six-second listening examples from the published pack for the field guide."""
import argparse
from array import array
import json
from pathlib import Path
import subprocess
from zipfile import ZipFile

from motors import RATE

ROOT = Path(__file__).resolve().parents[1]
ROAD = [('start', 1, .85), ('idle', 1, .49), ('idle', 1, .49),
        ('rev', .88, .75), ('rev', 1.18, .82), ('rev', .96, .85),
        ('drive', 1.08, .68), ('drive', .85, .58), ('stop', 1, .58)]
TRAIN = [('idle', 1, .38)] * 2 + [('start', 1, .76)] + [('drive', 1, .76)] * 4 + [('stop', 1, .76), ('idle', 1, .38)]


def preview(ffmpeg):
    tracks = array('f')
    folder = ROOT / 'admin/public/packs'
    with ZipFile(folder / json.loads((folder / 'manifest.json').read_text())['filename']) as pack:
        for model in ('sedan', 'motorbike', 'van', 'jeep', 'metro'):
            mix = array('f', [0]) * (RATE * 6)
            tick = 0
            for action, pitch, volume in TRAIN if model == 'metro' else ROAD:
                raw = pack.read(f'assets/duckcatmine/sounds/vehicle/{model}/{action}.ogg')
                decoded = subprocess.run([ffmpeg, '-v', 'error', '-i', 'pipe:0', '-af',
                                          f'asetrate={round(RATE*pitch)},aresample={RATE}', '-f', 'f32le', 'pipe:1'],
                                         input=raw, stdout=subprocess.PIPE, check=True)
                for i, value in enumerate(array('f', decoded.stdout), round(tick * RATE / 20)):
                    mix[i] += volume * value
                tick += round(12 / pitch)
            tracks.extend(mix)
    assert max(map(abs, tracks)) < .98
    out = ROOT / 'site/public/audio/moteurs-ground-zero.mp3'
    out.parent.mkdir(parents=True, exist_ok=True)
    subprocess.run([ffmpeg, '-y', '-v', 'error', '-f', 'f32le', '-ar', str(RATE), '-ac', '1', '-i', 'pipe:0',
                    '-c:a', 'libmp3lame', '-b:a', '96k', '-fflags', '+bitexact', '-flags:a', '+bitexact',
                    str(out)], input=tracks.tobytes(), check=True)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('--ffmpeg', default='ffmpeg')
    preview(parser.parse_args().ffmpeg)
