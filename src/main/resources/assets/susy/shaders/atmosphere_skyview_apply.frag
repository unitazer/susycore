#version 330 core

in vec3 v_rayDir;
out vec4 FragColor;

uniform vec3 u_localUp;
uniform int u_lightCount;
uniform vec3 u_lightDir[4];
uniform sampler2D u_skyViewLUT;

const float PI = 3.14159265358979323846;

#include "atmosphere_tonemap.glsl"

void main() {
    vec3 rd = normalize(v_rayDir);
    vec3 up = normalize(u_localUp);
    vec3 sunDir = vec3(0.0, 1.0, 0.0);
    if (u_lightCount > 0) sunDir = normalize(u_lightDir[0]);
    vec3 sunProj = sunDir - up * dot(sunDir, up);
    float sunProjLen = length(sunProj);
    vec3 forward = sunProjLen > 0.0001 ? sunProj / sunProjLen : normalize(abs(up.y) < 0.999 ? cross(vec3(0.0, 1.0, 0.0), up) : cross(vec3(1.0, 0.0, 0.0), up));
    vec3 right = normalize(cross(forward, up));

    float l = asin(clamp(dot(rd, up), -1.0, 1.0));
    float phi = atan(dot(rd, right), dot(rd, forward));
    float u = fract((phi / PI) * 0.5 + 0.5);
    float v = 0.5 + 0.5 * sign(l) * sqrt(abs(l) / (PI * 0.5));
    vec4 sky = texture(u_skyViewLUT, vec2(u, clamp(v, 0.0, 1.0)));
    vec3 color = tonemap(max(sky.rgb, vec3(0.0)) * 10.0);
    float alpha = 1.0 - clamp(sky.a, 0.0, 1.0);
    FragColor = vec4(color, clamp(alpha, 0.0, 1.0));
}
