#version 430
layout(local_size_x = 8, local_size_y = 8) in;
const ivec3 workGroups = ivec3(32, 32, 1);
layout(rgba16f) uniform image2D colorimg0;
uniform sampler2D colortex1;
void main() {
	ivec2 p = ivec2(gl_GlobalInvocationID.xy);
	vec4 c = imageLoad(colorimg0, p) + texelFetch(colortex1, p, 0);
	imageStore(colorimg0, p, c * 0.5);
}
