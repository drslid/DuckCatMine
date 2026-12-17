#!/usr/bin/env python3
"""Mix four 12-second road demonstrations and the original six-second metro excerpt."""
import argparse
from array import array
import json
from pathlib import Path
import subprocess
from zipfile import ZipFile

from motors import RATE

ROOT = Path(__file__).resolve().parents[1]
ROAD = [('start', 1, .85), ('idle', 1, .49), ('idle', 1, .49),
        ('rev', 24 / 26, .80), ('rev', 24 / 22, .87),
        ('drive', 24 / 20, .74), ('drive', 1, .68), ('drive', 24 / 28, .59),
        ('idle', 1, .49), ('stop', 1, .58)]
TRAIN = [('idle', 1, .38)] * 2 + [('start', 1, .76)] + [('drive', 1, .76)] * 4 + [('stop', 1, .76), ('idle', 1, .38)]


def preview(ffmpeg):
    tracks = array('f')
    folder = ROOT / 'admin/public/packs'
    with ZipFile(folder / json.loads((folder / 'manifest.json').read_text())['filename']) as pack:
        for model in ('sedan', 'motorbike', 'van', 'jeep', 'metro'):
            train = model == 'metro'
            mix = array('f', [0]) * (RATE * (6 if train else 12))
            tick = 0
            for action, pitch, volume in TRAIN if train else ROAD:
                raw = pack.read(f'assets/duckcatmine/sounds/vehicle/{model}/{action}.ogg')
                decoded = subprocess.run([ffmpeg, '-v', 'error', '-i', 'pipe:0', '-af',
                                          f'asetrate={round(RATE*pitch)},aresample={RATE}', '-f', 'f32le', 'pipe:1'],
                                         input=raw, stdout=subprocess.PIPE, check=True)
                for i, value in enumerate(array('f', decoded.stdout), round(tick * RATE / 20)):
                    if i >= len(mix):
                        break
                    mix[i] += volume * value
                tick += round((12 if train else 24) / pitch)
            if not train:
                # Cut after exactly 12 seconds without a click between models.
                for i in range(round(.08 * RATE)):
                    mix[-1 - i] *= i / (.08 * RATE)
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
