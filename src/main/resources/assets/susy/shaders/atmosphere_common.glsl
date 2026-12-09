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

vec3 getTransmittanceToTopAtmosphereBoundary(float r, float mu) {
    vec2 uv = getTransmittanceTextureUvFromRMu(r, mu);
    return texture(u_transmittanceLUT, uv).rgb;
}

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
    float rClamped = max(r, u_bottomRadiusKm);
    float r2 = rClamped * rClamped;
    float bottom2 = u_bottomRadiusKm * u_bottomRadiusKm;
    float muH = -safeSqrt(max(1.0 - bottom2 / max(r2, 0.000001), 0.0));
    float horizonFade = smoothstep(muH - 0.02, muH + 0.02, muS);
    if (horizonFade <= 0.0) return vec3(0.0);
    return getTransmittanceToTopAtmosphereBoundary(rClamped, muS) * horizonFade;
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

vec3 getMultiScatter(float altitudeKm, float muS) {
    float u = 0.5 + 0.5 * muS;
    float v = clamp(altitudeKm / max(u_topRadiusKm - u_bottomRadiusKm, 0.001), 0.0, 1.0);
    vec2 uv = vec2(getTextureCoordFromUnitRange(u, MULTISCATTER_TEXTURE_SIZE),
                   getTextureCoordFromUnitRange(v, MULTISCATTER_TEXTURE_SIZE));
    return texture(u_multiScatterLUT, uv).rgb;
}

#include "atmosphere_tonemap.glsl"
