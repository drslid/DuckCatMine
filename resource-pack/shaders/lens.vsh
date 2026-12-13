#version 330
#extension GL_ARB_separate_shader_objects : require

// Full-screen triangle. The built-in program changed names between 26.3 and 26.4.
layout(location = 0) out vec2 texCoord;
void main() {
    texCoord = vec2(gl_VertexIndex == 1 ? 2.0 : 0.0, gl_VertexIndex == 2 ? 2.0 : 0.0);
    gl_Position = vec4(texCoord * 2.0 - 1.0, 0.0, 1.0);
}
