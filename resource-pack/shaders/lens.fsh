#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
layout(std140) uniform GroundZero {
    // Infection and eclipse strengths in [0,1]. One chain even when both are active.
    vec2 Exposure;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = texCoord * 2.0 - 1.0;
    float r2 = dot(p, p);
    float rim = smoothstep(0.10, 1.55, r2);
    // Integer cycles per game day keep the breathing motion continuous at midnight.
    float pulse = sin(GameTime * 6.2831853 * 840.0 - r2 * 4.0);
    float tide = sin(GameTime * 6.2831853 * 240.0 + p.y * 5.0);
    float fever = Exposure.x * (0.90 + 0.10 * pulse);
    float night = Exposure.y * (0.94 + 0.06 * tide);

    // Inward sampling only. Leave the crosshair sharp, never fetch outside the screen.
    float bend = rim * (Exposure.x * (0.009 + 0.007 * pulse)
                      + Exposure.y * (0.006 + 0.004 * tide));
    vec4 scene = texture(InSampler, texCoord - 0.5 * p * bend);
    vec3 falloff = fever * vec3(0.17, 0.48, 0.44) + night * vec3(0.37, 0.26, 0.12);
    fragColor = vec4(scene.rgb * (1.0 - rim * min(falloff, vec3(0.62))), scene.a);
}
