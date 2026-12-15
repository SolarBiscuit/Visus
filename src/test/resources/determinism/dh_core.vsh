#version 330 core
uniform mat4 gbufferModelViewInverse;
out vec4 glcolor;
out vec2 lmcoord;
void main() {
	glcolor = vec4(1.0);
	lmcoord = vec2(0.5);
	gl_Position = vec4(0.0, 0.0, 0.0, 1.0);
}
