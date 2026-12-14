#version 330 compatibility
uniform mat4 gbufferModelViewInverse;
in vec4 mc_Entity;
in vec2 mc_midTexCoord;
in vec4 at_midBlock;
out vec2 texcoord;
out vec2 lmcoord;
out vec4 glcolor;
flat out int blockId;
void main() {
	vec4 position = gl_ModelViewMatrix * gl_Vertex;
	gl_Position = gl_ProjectionMatrix * position;
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
	glcolor = gl_Color;
	blockId = int(mc_Entity.x + 0.5) + int(at_midBlock.w);
}
