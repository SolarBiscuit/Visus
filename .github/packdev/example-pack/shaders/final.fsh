#version 330 compatibility

#include "/lib/settings.glsl"

uniform sampler2D colortex0;

in vec2 uv;

layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);
    vec3 warm = color.rgb * vec3(1.0, 0.8, 0.6);
    color.rgb = mix(color.rgb, warm, WARMTH);
}
