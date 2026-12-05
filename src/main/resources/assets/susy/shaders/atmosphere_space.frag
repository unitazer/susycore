#version 330 core

in vec3 v_rayDir;
out vec4 FragColor;

uniform vec3 u_planetPos;
uniform float u_planetRadius;
uniform mat4 u_invView;
uniform mat4 u_invProjection;
uniform mat4 u_planetRotation;

uniform int u_lightCount;
uniform vec3 u_lightDir[4];
uniform vec3 u_lightColor[4];
uniform float u_lightIntensity[4];

uniform vec3 u_atmosphereColor;
uniform vec3 u_cloudColor;
uniform float u_cloudTintStrength;
uniform float u_cloudStormDarkness;
uniform float u_atmosphereAlpha;
uniform float u_atmosphereDensity;
uniform int u_atmosphereStyle;
uniform float u_atmosphereTime;
uniform float u_patternOffset;
uniform float u_offset;
uniform int u_useBodyAlphaMask;
uniform float u_impactTime;
uniform int u_nukeShockCount;
uniform float u_cloudLightningStrength;
uniform float u_eveFlashStrength;

const float PI = 3.14159265359;
const float TWO_PI = 6.28318530718;

vec2 raySphere(vec3 ro, vec3 rd, vec3 c, float r) {
    vec3 f = ro - c;
    float b = dot(rd, f);
    float d = b * b - dot(f, f) + r * r;
    if (d < 0.0) return vec2(1e20, -1e20);
    float s = sqrt(d);
    return vec2(-b - s, -b + s);
}

float hash13(vec3 p) {
    p = fract(p * 0.1031);
    p += dot(p, p.zyx + 31.32);
    return fract((p.x + p.y) * p.z);
}

float valueNoise3(vec3 p) {
    vec3 i = floor(p);
    vec3 f = fract(p);
    vec3 u = f * f * (3.0 - 2.0 * f);
    float n000 = hash13(i);
    float n100 = hash13(i + vec3(1.0, 0.0, 0.0));
    float n010 = hash13(i + vec3(0.0, 1.0, 0.0));
    float n110 = hash13(i + vec3(1.0, 1.0, 0.0));
    float n001 = hash13(i + vec3(0.0, 0.0, 1.0));
    float n101 = hash13(i + vec3(1.0, 0.0, 1.0));
    float n011 = hash13(i + vec3(0.0, 1.0, 1.0));
    float n111 = hash13(i + vec3(1.0, 1.0, 1.0));
    float n00 = mix(n000, n100, u.x);
    float n10 = mix(n010, n110, u.x);
    float n01 = mix(n001, n101, u.x);
    float n11 = mix(n011, n111, u.x);
    return mix(mix(n00, n10, u.y), mix(n01, n11, u.y), u.z);
}

float fbm3(vec3 p) {
    float v = 0.0;
    float a = 0.5;
    for (int i = 0; i < 5; i++) {
        v += a * valueNoise3(p);
        p = p * 2.02 + vec3(17.13, -11.7, 9.31);
        a *= 0.55;
    }
    return v;
}

float bandNoise3(vec3 p) {
    float n = fbm3(vec3(p.x * 0.35, p.y * 2.2, p.z * 0.35));
    float m = fbm3(vec3(p.x * 1.4 + 3.1, p.y * 0.8 - 2.7, p.z * 1.4 - 1.3));
    return mix(n, m, 0.35);
}

vec3 rotatedNormal(vec3 normal) {
    return normalize((u_planetRotation * vec4(normal, 0.0)).xyz);
}

vec2 equirectUv(vec3 d) {
    float u = atan(d.z, d.x) / TWO_PI + 0.5;
    float v = acos(clamp(d.y, -1.0, 1.0)) / PI;
    return vec2(u, v);
}

vec3 patternDirection(vec3 d) {
    float spin = (u_patternOffset + u_offset) * TWO_PI;
    float c = cos(spin);
    float s = sin(spin);
    return vec3(d.x * c + d.z * s, d.y, -d.x * s + d.z * c);
}

vec3 spherePattern(vec3 d, float lonScale, float latScale) {
    return vec3(d.x * lonScale, d.y * latScale, d.z * lonScale);
}

float impactSuppression(vec2 uv) {
    if (u_impactTime < 0.0) return 1.0;
    float age = u_atmosphereTime - u_impactTime;
    if (age < 0.0 || age > 120.0) return 1.0;
    float radius = min(0.45, 0.02 + age * 0.0035);
    float fade = 1.0 - smoothstep(40.0, 120.0, age);
    vec2 center = vec2(0.5, 0.5);
    float dist = distance(uv, center);
    float hole = smoothstep(radius, radius + 0.08, dist);
    return mix(1.0 - 0.85 * fade, 1.0, hole);
}

float nukeSuppression() {
    if (u_nukeShockCount <= 0) return 1.0;
    float k = clamp(float(u_nukeShockCount) * 0.08, 0.0, 0.6);
    return 1.0 - k;
}

void atmosphereLight(vec3 normal, vec3 rd, out float lightFactor, out float sunsetFactor, out vec3 tint) {
    lightFactor = 0.0;
    sunsetFactor = 0.0;
    tint = vec3(0.0);
    float total = 0.0;
    for (int i = 0; i < 4; i++) {
        if (i >= u_lightCount) break;
        vec3 ldir = normalize(u_lightDir[i]);
        float ndl = dot(normal, ldir);
        float day = smoothstep(-0.18, 0.08, ndl);
        float sunset = smoothstep(-0.25, -0.02, ndl) * (1.0 - smoothstep(0.0, 0.28, ndl));
        float viewSun = clamp(dot(-rd, ldir), 0.0, 1.0);
        float mie = pow(viewSun, 6.0) * 0.25 + pow(viewSun, 48.0) * 1.4;
        float w = max(u_lightIntensity[i], 0.0);
        lightFactor += w * (day * 0.95 + 0.05 + mie * (0.25 + 0.75 * day));
        sunsetFactor += w * sunset;
        tint += u_lightColor[i] * w * (0.45 + 0.55 * day + mie * 0.35);
        total += w;
    }
    if (total > 0.001) {
        tint /= total;
        sunsetFactor = clamp(sunsetFactor / max(total, 0.001), 0.0, 1.0);
    } else {
        tint = vec3(1.0);
        lightFactor = 0.0;
        sunsetFactor = 0.0;
    }
    lightFactor = clamp(lightFactor, 0.0, 1.5);
}

vec3 applyStormTint(vec3 cloudColor, float amount) {
    float dark = clamp(u_cloudStormDarkness * amount, 0.0, 0.85);
    return mix(cloudColor, cloudColor * (1.0 - dark), 1.0);
}

void styleClouded(vec3 dir, float limb, float density, inout vec3 color, inout float alpha) {
    float t = u_atmosphereTime * 0.02;
    vec3 p = spherePattern(dir, 8.0 / TWO_PI, 2.0) + vec3(t, 0.0, 0.0);
    float n = fbm3(p);
    float detail = fbm3(p * 2.3 + vec3(1.7, -0.4, 0.6));
    float clouds = smoothstep(0.42, 0.78, mix(n, detail, 0.45));
    float cover = clamp(0.35 + density * 0.55, 0.0, 1.0);
    clouds *= cover;
    vec3 cloudBase = mix(u_cloudColor, u_atmosphereColor * 1.2, u_cloudTintStrength);
    cloudBase = applyStormTint(cloudBase, clouds);
    color = mix(color, cloudBase, clamp(clouds * 0.9, 0.0, 1.0));
    alpha = max(alpha, clouds * u_atmosphereAlpha * (0.55 + 0.45 * limb));
}

void styleHaze(vec3 dir, float limb, float density, inout vec3 color, inout float alpha) {
    float t = u_atmosphereTime * 0.01;
    float haze = fbm3(spherePattern(dir, 6.0 / TWO_PI, 1.25) + vec3(t, -t * 0.3, 0.0));
    haze = smoothstep(0.2, 0.9, haze) * density;
    vec3 hazeColor = mix(u_atmosphereColor, u_cloudColor, 0.2 + 0.3 * haze);
    color = mix(color, hazeColor, clamp(0.25 + 0.55 * haze, 0.0, 1.0));
    alpha = max(alpha, (0.2 + 0.7 * haze) * u_atmosphereAlpha * (0.5 + 0.5 * limb));
}

void styleBands(vec3 dir, float limb, float density, inout vec3 color, inout float alpha) {
    float t = u_atmosphereTime * 0.015;
    float latitude = acos(clamp(dir.y, -1.0, 1.0)) / PI;
    float bands = bandNoise3(spherePattern(dir, 10.0 / TWO_PI, 3.0) + vec3(t * 0.6, 0.0, 0.0));
    float streaks = sin((latitude * 28.0 + bands * 2.0) * PI);
    float mixv = clamp(0.5 + 0.5 * streaks, 0.0, 1.0);
    vec3 bandColor = mix(u_atmosphereColor, u_cloudColor, mixv * (0.35 + 0.45 * density));
    float clouds = smoothstep(0.45, 0.85, bands) * density;
    color = mix(bandColor, applyStormTint(u_cloudColor, clouds), clouds * 0.35);
    alpha = max(alpha, (0.35 + 0.45 * clouds) * u_atmosphereAlpha * (0.45 + 0.55 * limb));
}

void styleShimmer(vec3 dir, float limb, float density, inout vec3 color, inout float alpha) {
    float t = u_atmosphereTime * 0.01;
    float lon = atan(dir.z, dir.x) / TWO_PI;
    float shimmer = 0.5 + 0.5 * sin((lon * 18.0 + t) * TWO_PI
            + fbm3(spherePattern(dir, 5.0 / TWO_PI, 2.5)) * 2.0);
    float veil = mix(0.25, 0.75, shimmer) * density;
    color = mix(color, u_atmosphereColor * (1.0 + 0.15 * shimmer), 0.35 + 0.35 * veil);
    alpha = max(alpha, (0.18 + 0.35 * veil) * u_atmosphereAlpha * (0.6 + 0.4 * limb));
}

void main() {
    vec3 rd = normalize(v_rayDir);
    vec3 ro = vec3(0.0);
    float shell = max(u_planetRadius * 0.04, u_planetRadius * (0.02 + 0.07 * clamp(u_atmosphereDensity, 0.0, 1.0)));
    float atmoRadius = u_planetRadius + shell;
    vec2 atmoHit = raySphere(ro, rd, u_planetPos, atmoRadius);
    if (atmoHit.x > atmoHit.y || atmoHit.y < 0.0) discard;

    vec2 planetHit = raySphere(ro, rd, u_planetPos, u_planetRadius);
    bool hitsPlanet = planetHit.x <= planetHit.y && planetHit.y >= 0.0;

    vec3 color = u_atmosphereColor;
    float alpha = 0.0;

    if (hitsPlanet) {
        float t = planetHit.x > 0.0 ? planetHit.x : planetHit.y;
        vec3 hitPos = rd * t;
        vec3 normal = normalize(hitPos - u_planetPos);
        vec3 dir = patternDirection(rotatedNormal(normal));
        vec2 uv = equirectUv(dir);
        uv.x += u_patternOffset + u_offset;

        float ndv = clamp(dot(normal, -rd), 0.0, 1.0);
        float limb = pow(1.0 - ndv, 1.6);
        float density = clamp(u_atmosphereDensity, 0.0, 1.0);

        alpha = clamp(u_atmosphereAlpha * (0.10 + 0.90 * limb), 0.0, 1.0);

        if (u_atmosphereStyle == 1) {
            styleClouded(dir, limb, density, color, alpha);
        } else if (u_atmosphereStyle == 2) {
            styleHaze(dir, limb, density, color, alpha);
        } else if (u_atmosphereStyle == 3) {
            styleBands(dir, limb, density, color, alpha);
        } else {
            styleShimmer(dir, limb, density, color, alpha);
        }

        float lightFactor;
        float sunsetFactor;
        vec3 lightTint;
        atmosphereLight(normal, rd, lightFactor, sunsetFactor, lightTint);

        vec3 sunsetColor = mix(u_atmosphereColor, vec3(1.0, 0.42, 0.18), 0.75);
        color = mix(color, sunsetColor, clamp(sunsetFactor * (0.35 + 0.65 * limb), 0.0, 1.0));
        color *= mix(vec3(0.03, 0.04, 0.06), lightTint, clamp(lightFactor, 0.0, 1.0));

        float suppression = impactSuppression(uv) * nukeSuppression();
        alpha *= suppression * clamp(0.08 + 0.92 * lightFactor, 0.0, 1.0);

        if (u_cloudLightningStrength > 0.0) {
            float flash = u_cloudLightningStrength * (0.5 + 0.5 * sin(u_atmosphereTime * 30.0));
            color += vec3(0.8, 0.85, 1.0) * flash * 0.15;
        }

        if (u_eveFlashStrength > 0.0) {
            color = mix(color, vec3(1.0, 0.7, 0.35), clamp(u_eveFlashStrength, 0.0, 1.0) * 0.2);
        }

        float mask = 1.0;
        if (u_useBodyAlphaMask == 1) {
            mask = clamp(alpha / max(u_atmosphereAlpha, 0.001), 0.0, 1.0);
        }
        alpha = clamp(alpha * mask, 0.0, 1.0);
    } else {
        vec3 oc = ro - u_planetPos;
        float tClosest = -dot(oc, rd);
        vec3 closest = ro + rd * max(tClosest, 0.0);
        float d = length(closest - u_planetPos);
        float edge = 1.0 - smoothstep(u_planetRadius, atmoRadius, d);
        float glow = pow(clamp(edge, 0.0, 1.0), 1.8);
        vec3 shellNormal = d > 1e-6 ? normalize(closest - u_planetPos) : -rd;

        float lightFactor;
        float sunsetFactor;
        vec3 lightTint;
        atmosphereLight(shellNormal, rd, lightFactor, sunsetFactor, lightTint);

        vec3 glowColor = mix(u_atmosphereColor, vec3(0.8, 0.9, 1.0), 0.2);
        glowColor = mix(glowColor, vec3(1.0, 0.45, 0.2), clamp(sunsetFactor * 0.8, 0.0, 1.0));
        color = glowColor * mix(vec3(0.04, 0.05, 0.07), lightTint, clamp(lightFactor, 0.0, 1.0));
        alpha = clamp(glow * u_atmosphereAlpha * 0.9 * clamp(0.1 + 0.9 * lightFactor, 0.0, 1.0), 0.0, 1.0);
    }

    if (alpha <= 0.001) discard;
    FragColor = vec4(color, alpha);
}
