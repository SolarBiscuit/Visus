#version 410 compatibility
uniform sampler2D gtexture;
uniform int entityId;
in vec2 gTex;
in vec4 gColor;
/* RENDERTARGETS: 0 */
layout(location = 0) out vec4 outColor;
void main() {
	outColor = texture(gtexture, gTex) * gColor + vec4(float(entityId) * 0.0);
}
