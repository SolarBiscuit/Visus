#version 330 compatibility

#include "/lib/settings.glsl"

uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform mat4 gbufferProjectionInverse;
uniform vec3 fogColor;
uniform float far;

in vec2 uv;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(colortex0, uv);

    float depth = texture(depthtex0, uv).r;
    if (depth == 1.0) return; // the sky

    // From the screen back to a place in front of the camera, in blocks.
    vec4 place = gbufferProjectionInverse * vec4(vec3(uv, depth) * 2.0 - 1.0, 1.0);
    float blocksAway = length(place.xyz / place.w);

    float fog = smoothstep(far * FOG_START, far, blocksAway);
    color.rgb = mix(color.rgb, fogColor, fog);
}
