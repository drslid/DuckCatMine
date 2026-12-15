#version 330
#extension GL_ARB_separate_shader_objects : require

#include <minecraft:globals.glsl>

uniform sampler2D InSampler;
uniform sampler2D DepthSampler;
layout(std140) uniform GroundZero {
    // Red rim, eclipse density, sickly green, peripheral distortion.
    vec4 Exposure;
};
layout(location = 0) in vec2 texCoord;
layout(location = 0) out vec4 fragColor;

// Both supported clients use reversed depth, a 0.05 near plane and zero for
// clear sky. Use soft bands rather than assuming any particular render distance.
vec3 dusk(vec3 source, float depth, float drift) {
    // Both eclipse chains (with and without a light) occlude the sky.
    // Do not dim geometry or change the light level of the player's torch.
    if (Exposure.y > 0.0) return depth == 0.0 ? vec3(0.0) : source;

    float distanceZ = 0.05 / max(depth, 0.0001);
    float street = smoothstep(4.0, 30.0, distanceZ);
    float haze = smoothstep(16.0, 124.0, distanceZ);
    float sky = 1.0 - smoothstep(0.0, 0.00020, depth);
    float light = dot(source, vec3(0.2126, 0.7152, 0.0722));

    // Warm weathered stone, plum shadows. Hold back the tint on foliage.
    float leaves = smoothstep(0.02, 0.15, source.g - max(source.r, source.b));
    vec3 grade = mix(vec3(0.86, 0.72, 0.95), vec3(1.09, 0.76, 0.71), light);
    vec3 streetColor = mix(source, source * grade, street * (1.0 - 0.70 * leaves));
    vec3 smoke = vec3(0.90, 0.18, 0.34) * (0.94 + 0.06 * drift);
    streetColor = mix(streetColor, smoke, 0.44 * haze * smoothstep(0.0, 0.34, light));

    // The original sky supplies the clouds, sun and changing daylight. Keep
    // black black, retaining the silhouettes of roofs, trees and unlit tunnels.
    float chroma = smoothstep(0.04, 0.35, abs(source.b - source.r));
    vec3 horizon = mix(vec3(0.42, 0.15, 0.33), vec3(1.25, 0.16, 0.23), chroma);
    horizon = mix(horizon, vec3(1.0, 0.52, 0.31), smoothstep(0.77, 1.0, light));
    horizon *= light * (1.35 - 0.35 * light);
    return mix(streetColor, horizon, sky * 0.94);
}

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

    scene.rgb = dusk(scene.rgb, texture(DepthSampler, uv).r, drift);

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
