#version 330 core

in vec3 v_rayDir;
out vec4 FragColor;

uniform vec3 u_localUp;
uniform int u_lightCount;
uniform vec3 u_lightDir[4];
uniform vec3 u_lightColor[4];
uniform float u_lightIntensity[4];
uniform vec3 u_atmosphereColor;
uniform float u_atmosphereAlpha;
uniform float u_atmosphereDensity;
uniform float u_atmosphereTime;
uniform int u_atmosphereStyle;

void main() {
    vec3 viewDir = normalize(v_rayDir);
    vec3 up = normalize(u_localUp);

    float height = clamp(dot(viewDir, up), -1.0, 1.0);
    float horizon = 1.0 - smoothstep(-0.05, 0.35, height);
    float zenith = smoothstep(0.0, 0.8, max(height, 0.0));

    vec3 horizonColor = mix(u_atmosphereColor * 1.2, vec3(0.9, 0.75, 0.7), 0.15);
    vec3 zenithColor = u_atmosphereColor * vec3(0.25, 0.45, 0.85);
    vec3 skyColor = mix(horizonColor, zenithColor, zenith);

    vec3 totalLight = vec3(0.0);
    float exposure = 0.0;
    for (int i = 0; i < 4; i++) {
        if (i >= u_lightCount) break;
        vec3 sunDir = normalize(u_lightDir[i]);
        float sunHeight = clamp(dot(sunDir, up), -1.0, 1.0);
        float day = smoothstep(-0.15, 0.2, sunHeight);
        float sunset = smoothstep(-0.2, 0.0, sunHeight) * (1.0 - smoothstep(0.0, 0.35, sunHeight));
        float sunDot = clamp(dot(viewDir, sunDir), 0.0, 1.0);
        float mie = pow(sunDot, 6.0) * 0.35 + pow(sunDot, 64.0) * 1.5;
        vec3 warm = mix(vec3(1.0), vec3(1.0, 0.45, 0.2), clamp(sunset * (0.4 + horizon * 0.9), 0.0, 1.0));
        vec3 lightColor = u_lightColor[i] * max(u_lightIntensity[i], 0.0);
        totalLight += skyColor * lightColor * mix(0.03, 1.0, day);
        totalLight += lightColor * mie * warm * (0.2 + 0.8 * day);
        totalLight += warm * lightColor * sunset * horizon * 0.45;
        exposure += max(u_lightIntensity[i], 0.0) * day;
    }

    float density = clamp(u_atmosphereDensity, 0.0, 1.0);
    float styleDensity = u_atmosphereStyle == 2 ? density * 1.2 : density;
    float alpha = u_atmosphereAlpha * mix(0.12, 0.75, horizon) * clamp(exposure, 0.0, 1.0) *
            clamp(styleDensity, 0.15, 1.0);
    alpha *= smoothstep(-0.18, 0.02, height);

    if (alpha <= 0.001) discard;
    FragColor = vec4(totalLight, clamp(alpha, 0.0, 0.95));
}
