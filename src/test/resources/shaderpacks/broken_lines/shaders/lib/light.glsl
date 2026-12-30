#include "/lib/curve.glsl"

vec3 applyLight(vec3 albedo, vec2 at) {
	float shade = SCALE(at.x);
	return albedo * curve(shade) * undeclaredName;
}
