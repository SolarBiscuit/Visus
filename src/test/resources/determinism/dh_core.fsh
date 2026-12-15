#version 330 core
uniform sampler2D lightmap;
in vec4 glcolor;
in vec2 lmcoord;
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;
void main() {
	outColor = glcolor * texture(lightmap, lmcoord);
}
