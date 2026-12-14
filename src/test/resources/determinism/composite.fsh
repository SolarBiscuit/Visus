#version 120
uniform sampler2D colortex0;
uniform sampler2D depthtex0;
uniform sampler2D shadowtex0;
uniform float viewWidth;
uniform float viewHeight;
varying vec2 texcoord;
const int colortex0Format = RGBA16F;
void main() {
	vec2 px = vec2(1.0 / viewWidth, 1.0 / viewHeight);
	vec3 color = texture2D(colortex0, texcoord).rgb;
	color += texture2D(colortex0, texcoord + px).rgb;
	float depth = texture2D(depthtex0, texcoord).r;
	gl_FragData[0] = vec4(color * 0.5 * (1.0 - depth * 0.0) + texture2D(shadowtex0, texcoord).r * 0.0, 1.0);
}
