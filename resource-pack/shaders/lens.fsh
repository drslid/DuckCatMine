#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
layout(std140) uniform GroundZero {
    // Red rim, eclipse density, sickly green, peripheral distortion.
    vec4 Exposure;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

void main() {
    vec2 p = texCoord * 2.0 - 1.0;
    float r2 = dot(p, p);
    float rim = smoothstep(0.10, 1.46, r2);
    // Whole cycles per day, so the movement loops without a flash at midnight.
    float phase = GameTime * 6.2831853;
    float breath = sin(phase * 420.0 - r2 * 4.0);
    float pulse = sin(phase * 960.0 - r2 * 5.0);
    float drift = sin(phase * 108.0 + p.x * 4.0 + p.y * 6.0);
    float mist = sin(phase * 72.0 + p.y * 11.0 + drift * 1.7);
    float night = Exposure.y * (0.84 + 0.09 * drift + 0.07 * mist);

    // Inward refraction around a stable centre. Bound lateral drift by the
    // distance to the edge so no sample can wrap to the opposite side.
    float bend = rim * (Exposure.w * (0.010 + 0.007 * pulse) + night * 0.006);
    vec2 uv = texCoord - 0.5 * p * bend;
    uv.x += rim * Exposure.w * (1.0 - abs(p.x)) * breath * 0.005;
    vec4 scene = texture(InSampler, uv);
    if (Exposure.w > 0.9) {
        // Chromatic separation is reserved for hallucinations. Keep the
        // offset in pixels and never move the central aiming area.
        vec2 shift = p * rim * (1.5 + 0.5 * pulse) / vec2(textureSize(InSampler, 0));
        scene.r = texture(InSampler, uv - shift).r;
        scene.b = texture(InSampler, uv - 2.0 * shift).b;
    }

    // The fever starts green. Blood takes over the outer edge at the next
    // stages, leaving a moving green halo just inside the late tunnel.
    float blood = Exposure.x * rim * (0.92 + 0.08 * pulse);
    float venom = Exposure.z * rim * (0.90 + 0.10 * breath)
                * (1.0 - Exposure.x * smoothstep(0.40, 0.98, rim));
    vec3 color = scene.rgb * (1.0 - blood * vec3(0.12, 0.61, 0.53));
    color *= 1.0 - venom * vec3(0.46, 0.12, 0.55);

    // The server supplies distance fog via the vanilla darkness/blindness
    // effects. This drifting cold veil only absorbs light, never lights a cave.
    float fog = night * smoothstep(0.10, 1.25, r2);
    color *= 1.0 - fog * vec3(0.58, 0.43, 0.25);
    fragColor = vec4(color, scene.a);
}
