#version 410 compatibility
layout(triangles) in;
layout(triangle_strip, max_vertices = 3) out;
uniform int entityId;
in vec2 vTex[];
in vec4 vColor[];
out vec2 gTex;
out vec4 gColor;
void main() {
	for (int i = 0; i < 3; i++) {
		gl_Position = gl_ProjectionMatrix * gl_in[i].gl_Position;
		gTex = vTex[i];
		gColor = vColor[i] * (entityId == 5 ? 0.5 : 1.0);
		EmitVertex();
	}
	EndPrimitive();
}
