#version 330 compatibility
#include "/lib/settings.glsl"

uniform sampler2D colortex0;
in vec2 uv;

#include "/lib/light.glsl"

/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 color;

void main() {
	color = texture(colortex0, uv);
	color.rgb = applyLight(color.rgb,
		uv);
}
