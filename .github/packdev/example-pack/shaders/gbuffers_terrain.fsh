#version 330 compatibility

uniform sampler2D gtexture;
uniform sampler2D lightmap;
uniform float alphaTestRef;

in vec2 uv;
in vec2 light;
in vec4 tint;

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
    color = texture(gtexture, uv) * tint;
    if (color.a < alphaTestRef) discard;

    vec3 brightness = texture(lightmap, light).rgb;
    vec3 torch = mix(vec3(1.0), vec3(1.2, 0.9, 0.6), light.x);
    color.rgb *= brightness * torch;
}
