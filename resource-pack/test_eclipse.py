"""Off-screen regression check of the published lens. Requires ModernGL and EGL."""

import json
from pathlib import Path
import struct
import unittest
import zipfile

import moderngl


class EclipseTest(unittest.TestCase):
    def test_only_eclipse_hides_the_moon_even_with_a_light(self):
        packs = Path(__file__).resolve().parents[1] / 'admin/public/packs'
        manifest = json.loads((packs / 'manifest.json').read_text())
        ctx = moderngl.create_standalone_context(backend='egl', require=330)
        self.addCleanup(ctx.release)
        with zipfile.ZipFile(packs / manifest['filename']) as pack:
            # Adapt the client vertex index and clock to standalone OpenGL.
            stem = 'assets/duckcatmine/shaders/post/lens.'
            vertex = pack.read(stem + 'vsh').decode().replace('gl_VertexIndex', 'gl_VertexID')
            fragment = pack.read(stem + 'fsh').decode().replace(
                '#include <minecraft:globals.glsl>', 'uniform float GameTime;')
            program = ctx.program(vertex_shader=vertex, fragment_shader=fragment)
            program['GameTime'].value = 0.21
            program['DepthSampler'].value = 1
            program['GroundZero'].binding = 0
            exposure = ctx.buffer(reserve=16)
            exposure.bind_to_uniform_block(0)
            triangle = ctx.vertex_array(program, [])
            frame = ctx.simple_framebuffer((9, 9), components=4)
            frame.use()
            # A bright disc centred on the aiming point. The same colour at
            # three blocks represents a lit wall in front of the player.
            pixel = bytes((255, 255, 255, 217))
            scene = ctx.texture((9, 9), 4, b''.join(
                pixel if (x - 4)**2 + (y - 4)**2 <= 4 else bytes(4)
                for y in range(9) for x in range(9)))
            depth = ctx.texture((9, 9), 1, dtype='f4')
            scene.use(0)
            depth.use(1)

            def centre(z):
                depth.write(struct.pack('f', z) * 81)
                triangle.render(vertices=3)
                return frame.read(viewport=(4, 4, 1, 1), components=4)

            for name in ('dusk', 'fever', 'cough', 'hallucinations', 'eclipse', 'eclipse_lit',
                         'eclipse_fever', 'eclipse_lit_fever', 'eclipse_cough', 'eclipse_lit_cough',
                         'eclipse_hallucinations', 'eclipse_lit_hallucinations'):
                with self.subTest(chain=name):
                    chain = json.loads(pack.read(f'assets/duckcatmine/post_effect/{name}.json'))
                    values = chain['passes'][0]['uniforms']['GroundZero'][0]['value']
                    exposure.write(struct.pack('4f', *values))
                    self.assertEqual(centre(.05 / 3), pixel)
                    sky = centre(0)
                    self.assertEqual(sky[3], pixel[3])
                    if name.startswith('eclipse'):
                        self.assertEqual(sky[:3], bytes(3))
                    else:
                        self.assertGreater(max(sky[:3]), 200)


if __name__ == '__main__':
    unittest.main()
