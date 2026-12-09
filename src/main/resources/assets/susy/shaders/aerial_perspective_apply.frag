#version 330 core

#include "atmosphere_tonemap.glsl"

in vec2 v_uv;
out vec4 FragColor;

uniform sampler2D u_depth;
uniform sampler3D u_aerialPerspective;
uniform mat4 u_invProjection;
uniform float u_maxDistanceKm;
uniform float u_strength;

void main() {
    float depth = texture(u_depth, v_uv).r;
    if (depth >= 0.99999) {
        discard;
    }
    vec4 ndc = vec4(v_uv * 2.0 - 1.0, depth * 2.0 - 1.0, 1.0);
    vec4 view = u_invProjection * ndc;
    view /= view.w;
    float distanceBlocks = length(view.xyz);
    float distanceKm = distanceBlocks * 0.001;
    float slice = clamp(sqrt(max(distanceKm / max(u_maxDistanceKm, 0.0001), 0.0)), 0.0, 1.0);
    vec4 ap = texture(u_aerialPerspective, vec3(v_uv, slice));
    vec3 color = tonemap(max(ap.rgb, vec3(0.0)) * 10.0) * clamp(u_strength, 0.0, 1.0);
    float alpha = (1.0 - clamp(ap.a, 0.0, 1.0)) * clamp(u_strength, 0.0, 1.0);
    FragColor = vec4(color, clamp(alpha, 0.0, 1.0));
}
