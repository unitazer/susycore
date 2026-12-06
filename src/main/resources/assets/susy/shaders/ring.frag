#version 330 core

in vec3 v_rayDir;
out vec4 fragColor;

uniform vec3 u_planetPos;
uniform float u_planetRadius;
uniform vec3 u_ringNormal;
uniform float u_ringInner;
uniform float u_ringOuter;
uniform float u_profileInner;
uniform float u_profileOuter;
uniform vec3 u_ringColor;
uniform float u_ringAlpha;
uniform int u_mode;
uniform sampler2D u_profileTex;
uniform float u_time;
uniform vec3 u_sunDir;
uniform float u_sunIntensity;
uniform int u_hasSun;

float saturate(float v) { return clamp(v, 0.0, 1.0); }

vec3 tonemap(vec3 x) {
    return x / (1.0 + x);
}

vec2 raySphere(vec3 ro, vec3 rd, vec3 center, float radius) {
    vec3 oc = ro - center;
    float b = dot(oc, rd);
    float c = dot(oc, oc) - radius * radius;
    float h = b * b - c;
    if (h < 0.0) return vec2(-1.0);
    h = sqrt(h);
    return vec2(-b - h, -b + h);
}

vec3 ringTint(float t) {

    vec3 cRing = vec3(0.86, 0.84, 0.90);
    vec3 bRing = vec3(1.04, 0.99, 0.90);
    vec3 cd    = vec3(0.92, 0.90, 0.88);
    vec3 aRing = vec3(0.98, 0.96, 0.90);
    vec3 fRing = vec3(0.95, 0.93, 0.92);

    vec3 tint = cRing;
    tint = mix(tint, bRing, smoothstep(0.10, 0.28, t));
    tint = mix(tint, bRing, smoothstep(0.28, 0.62, t));
    tint = mix(tint, cd,    smoothstep(0.62, 0.69, t));
    tint = mix(tint, aRing, smoothstep(0.69, 0.76, t));
    tint = mix(tint, aRing, smoothstep(0.76, 0.95, t));
    tint = mix(tint, fRing, smoothstep(0.95, 1.00, t));
    return tint;
}

void main() {
    vec3 rd = normalize(v_rayDir);
    vec3 n = normalize(u_ringNormal);
    float denom = dot(rd, n);
    if (abs(denom) < 1e-5) discard;

    float tRing = dot(u_planetPos, n) / denom;
    if (tRing <= 0.0) discard;

    vec3 hit = rd * tRing;
    vec3 rel = hit - u_planetPos;
    float r = length(rel);
    float aaR = max(fwidth(r), u_planetRadius * 0.0004);
    if (r < u_ringInner - aaR || r > u_ringOuter + aaR) discard;

    vec2 tPlanet = raySphere(vec3(0.0), rd, u_planetPos, u_planetRadius);
    bool planetHit = tPlanet.x > 0.0;
    bool behindPlanet = planetHit && tRing > tPlanet.x + u_planetRadius * 0.002;

    if (u_mode == 0 && !behindPlanet) discard;
    if (u_mode == 1 && behindPlanet) discard;

    float profileSpan = max(0.0001, (u_profileOuter - u_profileInner));
    float profileT = clamp((r - u_profileInner) / profileSpan, 0.0, 1.0);
    vec4 profile = texture(u_profileTex, vec2(profileT, 0.5));

    float fwT = fwidth(profileT);
    if (fwT > 1e-5) {
        vec2 duv = vec2(clamp(fwT * 0.35, 0.0, 0.02), 0.0);
        vec2 duv2 = vec2(clamp(fwT * 0.75, 0.0, 0.04), 0.0);
        vec4 p0 = texture(u_profileTex, vec2(clamp(profileT - duv.x, 0.0, 1.0), 0.5));
        vec4 p1 = texture(u_profileTex, vec2(clamp(profileT + duv.x, 0.0, 1.0), 0.5));
        vec4 p2 = texture(u_profileTex, vec2(clamp(profileT - duv2.x, 0.0, 1.0), 0.5));
        vec4 p3 = texture(u_profileTex, vec2(clamp(profileT + duv2.x, 0.0, 1.0), 0.5));
        profile = profile * 0.40 + (p0 + p1) * 0.20 + (p2 + p3) * 0.10;
    }

    if (profile.a <= 0.001) discard;

    float micro = 0.97 + 0.03 * sin(r / max(u_planetRadius, 0.0001) * 180.0);
    float micro2 = 0.985 + 0.015 * sin(r / max(u_planetRadius, 0.0001) * 620.0 + 0.7);

    vec3 base = profile.rgb;
    float luma = dot(base, vec3(0.299, 0.587, 0.114));
    base = mix(vec3(luma), base, 1.25);
    vec3 color = base * ringTint(profileT) * u_ringColor * micro * micro2;

    float light = (u_mode == 0) ? 0.82 : 1.0;
    if (u_hasSun == 1) {
        vec3 l = normalize(u_sunDir);
        float ndl = abs(dot(n, l));
        light *= (0.25 + 0.75 * ndl) * max(u_sunIntensity, 0.0);
        vec3 shadowOrigin = hit + l * (u_planetRadius * 0.002);
        vec2 sh = raySphere(shadowOrigin, l, u_planetPos, u_planetRadius);
        if (sh.x > 0.0) {
            light *= 0.08;
        }
    }

    float alpha = profile.a * u_ringAlpha;

    float edge = smoothstep(u_ringInner - aaR, u_ringInner + aaR, r) *
                 (1.0 - smoothstep(u_ringOuter - aaR, u_ringOuter + aaR, r));
    alpha *= edge;

    fragColor = vec4(tonemap(max(color * light, 0.0) * 10.0), saturate(alpha));
}
