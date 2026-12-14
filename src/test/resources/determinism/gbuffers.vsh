#version 120
// Visus T0 determinism corpus: a compatibility-profile gbuffers vertex stage.
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform int entityId;
attribute vec4 mc_Entity;
attribute vec4 at_tangent;
attribute vec2 mc_midTexCoord;
varying vec2 texcoord;
varying vec2 lmcoord;
varying vec4 glcolor;
varying vec3 normal;
varying vec4 tangent;
void main() {
	vec4 position = gl_ModelViewMatrix * gl_Vertex;
	vec3 world = (gbufferModelViewInverse * position).xyz + cameraPosition;
	if (mc_Entity.x == 10001.0) position.y += sin(world.x) * 0.05;
	gl_Position = gl_ProjectionMatrix * position;
	texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
	lmcoord = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
	glcolor = gl_Color;
	normal = normalize(gl_NormalMatrix * gl_Normal);
	tangent = vec4(normalize(gl_NormalMatrix * at_tangent.xyz), at_tangent.w);
	gl_FogFragCoord = length(position.xyz);
}
