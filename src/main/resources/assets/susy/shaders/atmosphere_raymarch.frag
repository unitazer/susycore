#version 330 core

in vec3 v_rayDir;
out vec4 FragColor;

uniform vec3 u_planetPosKm;
uniform float u_bottomRadiusKm;
uniform float u_topRadiusKm;
uniform mat4 u_invView;
uniform mat4 u_invProjection;

uniform int u_lightCount;
uniform vec3 u_lightDir[4];
uniform vec3 u_lightColor[4];
uniform float u_lightIntensity[4];

uniform vec3 u_rayleighScattering;
uniform float u_rayleighDensityExpScale;
uniform float u_mieScattering;
uniform float u_mieExtinction;
uniform float u_mieDensityExpScale;
uniform float u_miePhaseG;
uniform vec3 u_ozoneAbsorption;
uniform float u_ozoneLowerKm;
uniform float u_ozonePeakKm;
uniform float u_ozoneUpperKm;
uniform vec3 u_groundAlbedo;
uniform float u_sunIlluminance;

uniform int u_primarySteps;
uniform int u_fromSurface;
uniform sampler2D u_transmittanceLUT;
uniform sampler2D u_multiScatterLUT;

const float PI = 3.14159265358979323846;
const int TRANSMITTANCE_TEXTURE_WIDTH = 256;
const int TRANSMITTANCE_TEXTURE_HEIGHT = 64;
const int MULTISCATTER_TEXTURE_SIZE = 32;

float clampCosine(float mu) { return clamp(mu, -1.0, 1.0); }
float clampRadius(float r) { return clamp(r, u_bottomRadiusKm, u_topRadiusKm); }
float safeSqrt(float a) { return sqrt(max(a, 0.0)); }

vec2 raySphere(vec3 ro, vec3 rd, vec3 center, float radius) {
    vec3 oc = ro - center;
    float b = dot(oc, rd);
    float c = dot(oc, oc) - radius * radius;
    float h = b * b - c;
    if (h < 0.0) return vec2(1e9, -1e9);
    h = sqrt(h);
    return vec2(-b - h, -b + h);
}

float distanceToTopAtmosphereBoundary(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_topRadiusKm * u_topRadiusKm;
    return max(-r * mu + safeSqrt(discriminant), 0.0);
}

float distanceToBottomAtmosphereBoundary(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_bottomRadiusKm * u_bottomRadiusKm;
    return max(-r * mu - safeSqrt(discriminant), 0.0);
}

bool rayIntersectsGround(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_bottomRadiusKm * u_bottomRadiusKm;
    return mu < 0.0 && discriminant >= 0.0;
}

float getTextureCoordFromUnitRange(float x, int textureSize) {
    return 0.5 / float(textureSize) + x * (1.0 - 1.0 / float(textureSize));
}

vec2 getTransmittanceTextureUvFromRMu(float r, float mu) {
    float H = sqrt(u_topRadiusKm * u_topRadiusKm - u_bottomRadiusKm * u_bottomRadiusKm);
    float rho = safeSqrt(r * r - u_bottomRadiusKm * u_bottomRadiusKm);
    float d = distanceToTopAtmosphereBoundary(r, mu);
    float dMin = u_topRadiusKm - r;
    float dMax = rho + H;
    float xMu = (d - dMin) / max(dMax - dMin, 0.000001);
    float xR = rho / H;
    return vec2(getTextureCoordFromUnitRange(xMu, TRANSMITTANCE_TEXTURE_WIDTH),
                getTextureCoordFromUnitRange(xR, TRANSMITTANCE_TEXTURE_HEIGHT));
}


vec3 getTransmittanceToTopAtmosphereBoundary(float r, float mu);

vec3 getTransmittance(float r, float mu, float d, bool rayRMuIntersectsGround) {
    float r_d = clampRadius(safeSqrt(d * d + 2.0 * r * mu * d + r * r));
    float mu_d = clampCosine((r * mu + d) / r_d);
    if (rayRMuIntersectsGround) {
        return min(getTransmittanceToTopAtmosphereBoundary(r_d, -mu_d) /
                   max(getTransmittanceToTopAtmosphereBoundary(r, -mu), vec3(0.000001)),
                   vec3(1.0));
    }
    return min(getTransmittanceToTopAtmosphereBoundary(r, mu) /
               max(getTransmittanceToTopAtmosphereBoundary(r_d, mu_d), vec3(0.000001)),
               vec3(1.0));
}

vec3 getTransmittanceToSun(float r, float muS) {
    if (rayIntersectsGround(r, muS)) return vec3(0.0);
    return getTransmittanceToTopAtmosphereBoundary(r, muS);
}

float rayleighPhase(float cosTheta) {
    return 3.0 / (16.0 * PI) * (1.0 + cosTheta * cosTheta);
}

float miePhase(float cosTheta, float g) {
    float g2 = g * g;
    float denom = 1.0 + g2 - 2.0 * g * cosTheta;
    return 3.0 / (8.0 * PI) * ((1.0 - g2) * (1.0 + cosTheta * cosTheta)) /
           ((2.0 + g2) * pow(max(denom, 1e-4), 1.5));
}

float getRayleighDensity(float altitudeKm) { return exp(-max(altitudeKm, 0.0) / u_rayleighDensityExpScale); }
float getMieDensity(float altitudeKm) { return exp(-max(altitudeKm, 0.0) / u_mieDensityExpScale); }
float getOzoneDensity(float altitudeKm) {
    float density = 0.0;
    if (altitudeKm >= u_ozoneLowerKm && altitudeKm < u_ozonePeakKm) {
        density = (altitudeKm - u_ozoneLowerKm) / max(u_ozonePeakKm - u_ozoneLowerKm, 0.001);
    } else if (altitudeKm >= u_ozonePeakKm && altitudeKm <= u_ozoneUpperKm) {
        density = (u_ozoneUpperKm - altitudeKm) / max(u_ozoneUpperKm - u_ozonePeakKm, 0.001);
    }
    return clamp(density, 0.0, 1.0);
}

void getScattering(float altitudeKm, out vec3 rayleighScattering, out float mieScattering) {
    rayleighScattering = u_rayleighScattering * getRayleighDensity(altitudeKm);
    mieScattering = u_mieScattering * getMieDensity(altitudeKm);
}

vec3 getExtinction(float altitudeKm) {
    float rayleigh = getRayleighDensity(altitudeKm);
    float mie = getMieDensity(altitudeKm);
    float ozone = getOzoneDensity(altitudeKm);
    return u_rayleighScattering * rayleigh + vec3(u_mieExtinction * mie) + u_ozoneAbsorption * ozone;
}

vec3 tonemap(vec3 x) {
    return x / (vec3(1.0) + x);
}

vec3 getTransmittanceToTopAtmosphereBoundary(float r, float mu) {
    vec2 uv = getTransmittanceTextureUvFromRMu(r, mu);
    return texture(u_transmittanceLUT, uv).rgb;
}

vec3 getMultiScatter(float altitudeKm, float muS) {
    float u = 0.5 + 0.5 * muS;
    float v = clamp(altitudeKm / max(u_topRadiusKm - u_bottomRadiusKm, 0.001), 0.0, 1.0);
    vec2 uv = vec2(getTextureCoordFromUnitRange(u, MULTISCATTER_TEXTURE_SIZE),
                   getTextureCoordFromUnitRange(v, MULTISCATTER_TEXTURE_SIZE));
    return texture(u_multiScatterLUT, uv).rgb;
}

void main() {
    vec3 rd = normalize(v_rayDir);
    vec3 ro = vec3(0.0);

    vec2 atmoHit = raySphere(ro, rd, u_planetPosKm, u_topRadiusKm);
    if (atmoHit.x > atmoHit.y || atmoHit.y < 0.0) {
        FragColor = vec4(0.0);
        return;
    }

    vec2 planetHit = raySphere(ro, rd, u_planetPosKm, u_bottomRadiusKm);
    float tMin = max(atmoHit.x, 0.0);
    float tMax = atmoHit.y;
    bool hitsPlanet = false;
    if (planetHit.x < planetHit.y && planetHit.y > 0.0) {
        if (planetHit.x > 0.001) {
            hitsPlanet = true;
            tMax = planetHit.x;
        } else if (dot(rd, ro - u_planetPosKm) < 0.0) {
            if (u_fromSurface == 0) {
                hitsPlanet = true;
                tMax = 0.0;
            }
        }
    }
    if (tMax <= tMin) {
        if (u_fromSurface == 1) {
            FragColor = vec4(0.0);
            return;
        }
        discard;
    }

    vec3 r0 = ro - u_planetPosKm;
    float r = length(r0);
    if (r < u_bottomRadiusKm + 0.001) {
        r0 = r0 / max(r, 0.0001) * (u_bottomRadiusKm + 0.001);
        r = u_bottomRadiusKm + 0.001;
    }
    float mu = dot(r0, rd) / r;
    bool rayRMuIntersectsGround = rayIntersectsGround(r, mu);

    int steps = max(u_primarySteps, 4);
    float dt = (tMax - tMin) / float(steps);
    float t = tMin;
    vec3 L = vec3(0.0);
    vec3 throughput = vec3(1.0);

    for (int i = 0; i < 64; i++) {
        if (i >= steps) break;
        float d_i = t + dt * 0.5;
        vec3 p = ro + rd * d_i;
        vec3 pRel = p - u_planetPosKm;
        float r_i = length(pRel);
        vec3 up = pRel / r_i;
        float altitudeKm = r_i - u_bottomRadiusKm;

        vec3 rayleighScattering;
        float mieScattering;
        getScattering(altitudeKm, rayleighScattering, mieScattering);
        vec3 extinction = getExtinction(altitudeKm);
        vec3 sampleTransmittance = exp(-extinction * dt);

        for (int j = 0; j < 4; j++) {
            if (j >= u_lightCount) break;
            vec3 lightDir = normalize(u_lightDir[j]);
            float muS = dot(up, lightDir);
            float nu = dot(rd, lightDir);
            vec3 sunTransmittance = getTransmittanceToSun(r_i, muS);
            vec3 shadow = rayIntersectsGround(r_i, muS) ? vec3(0.0) : vec3(1.0);
            vec3 lightColor = u_lightColor[j] * max(u_lightIntensity[j], 0.0) * u_sunIlluminance;

            float rayleighPhaseValue = rayleighPhase(nu);
            float miePhaseValue = miePhase(nu, u_miePhaseG);
            vec3 phaseTimesScattering = rayleighScattering * rayleighPhaseValue + vec3(mieScattering * miePhaseValue);

            vec3 psiMS = getMultiScatter(altitudeKm, muS);
            vec3 multiScatter = psiMS * (rayleighScattering + vec3(mieScattering));

            vec3 S = lightColor * (phaseTimesScattering * sunTransmittance * shadow + multiScatter);
            vec3 Sint = (S - S * sampleTransmittance) / max(extinction, vec3(0.000001));
            L += throughput * Sint;
        }

        throughput *= sampleTransmittance;
        t += dt;
    }

    if (hitsPlanet && u_fromSurface == 1) {
        vec3 hitPos = ro + rd * tMax;
        vec3 hitRel = hitPos - u_planetPosKm;
        float rHit = length(hitRel);
        vec3 nHit = hitRel / rHit;
        vec3 transmittanceToGround = getTransmittance(r, mu, tMax, true);
        for (int j = 0; j < 4; j++) {
            if (j >= u_lightCount) break;
            vec3 lightDir = normalize(u_lightDir[j]);
            float muS = dot(nHit, lightDir);
            float NdL = clamp(dot(nHit, lightDir), 0.0, 1.0);
            vec3 sunTransmittance = getTransmittanceToSun(rHit, muS);
            vec3 shadow = rayIntersectsGround(rHit, muS) ? vec3(0.0) : vec3(1.0);
            vec3 lightColor = u_lightColor[j] * max(u_lightIntensity[j], 0.0) * u_sunIlluminance;
            L += transmittanceToGround * u_groundAlbedo / PI * sunTransmittance * shadow * NdL * lightColor;
        }
    }

    vec3 transmittanceTotal = throughput;
    float alpha = 1.0 - clamp(dot(transmittanceTotal, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    float exposure = 10.0;
    vec3 color = tonemap(max(L, vec3(0.0)) * exposure);

    FragColor = vec4(color, clamp(alpha, 0.0, 1.0));
}
