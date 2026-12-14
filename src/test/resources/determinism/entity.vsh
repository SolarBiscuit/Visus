#version 410 compatibility
uniform int entityId;
out vec2 vTex;
out vec4 vColor;
flat out int vId;
void main() {
	gl_Position = gl_ModelViewMatrix * gl_Vertex;
	vTex = gl_MultiTexCoord0.xy;
	vColor = gl_Color;
	vId = entityId;
}
