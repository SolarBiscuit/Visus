#version 330 compatibility

#include "/lib/settings.glsl"

uniform mat4 gbufferModelView;
uniform mat4 gbufferModelViewInverse;
uniform vec3 cameraPosition;
uniform float frameTimeCounter;

in vec2 mc_Entity;

out vec2 uv;
out vec2 light;
out vec4 tint;

void main() {
    uv = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
    light = (gl_TextureMatrix[1] * gl_MultiTexCoord1).xy;
    tint = gl_Color;

    // From the block to the camera's view, and from there to directions of the world.
    vec4 viewPosition = gl_ModelViewMatrix * gl_Vertex;
    vec3 position = (gbufferModelViewInverse * viewPosition).xyz;

#ifdef WAVING_LEAVES
    if (int(mc_Entity.x + 0.5) == 10001) {
        vec3 world = position + cameraPosition;
        float wave = sin(frameTimeCounter * 2.0 + world.x + world.y + world.z);
        position.xz += wave * 0.05 * light.y;
    }
#endif

    gl_Position = gl_ProjectionMatrix * gbufferModelView * vec4(position, 1.0);
}
