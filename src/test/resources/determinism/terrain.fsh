#version 330 compatibility
uniform sampler2D gtexture;
uniform sampler2D lightmap;
in vec2 texcoord;
in vec2 lmcoord;
in vec4 glcolor;
flat in int blockId;
/* RENDERTARGETS: 0,1 */
layout(location = 0) out vec4 outColor;
layout(location = 1) out vec4 outData;
void main() {
	vec4 color = texture(gtexture, texcoord) * glcolor;
	if (color.a < 0.1) discard;
	outColor = color * texture(lightmap, lmcoord);
	outData = vec4(float(blockId) / 65535.0, 0.0, 0.0, 1.0);
}
