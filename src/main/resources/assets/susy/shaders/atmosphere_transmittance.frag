#version 330 core

in vec2 v_uv;
out vec4 FragColor;

uniform float u_bottomRadius;
uniform float u_topRadius;
uniform vec3 u_rayleighScattering;
uniform float u_rayleighDensityExpScale;
uniform float u_mieScattering;
uniform float u_mieExtinction;
uniform float u_mieDensityExpScale;
uniform vec3 u_ozoneAbsorption;
uniform float u_ozoneLowerKm;
uniform float u_ozonePeakKm;
uniform float u_ozoneUpperKm;

const float PI = 3.14159265358979323846;
const int TRANSMITTANCE_TEXTURE_WIDTH = 256;
const int TRANSMITTANCE_TEXTURE_HEIGHT = 64;
const int SAMPLE_COUNT = 40;

float clampCosine(float mu) {
    return clamp(mu, -1.0, 1.0);
}

float clampRadius(float r) {
    return clamp(r, u_bottomRadius, u_topRadius);
}

float safeSqrt(float a) {
    return sqrt(max(a, 0.0));
}

float distanceToTopAtmosphereBoundary(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_topRadius * u_topRadius;
    return max(-r * mu + safeSqrt(discriminant), 0.0);
}

float distanceToBottomAtmosphereBoundary(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_bottomRadius * u_bottomRadius;
    return max(-r * mu - safeSqrt(discriminant), 0.0);
}

bool rayIntersectsGround(float r, float mu) {
    float discriminant = r * r * (mu * mu - 1.0) + u_bottomRadius * u_bottomRadius;
    return mu < 0.0 && discriminant >= 0.0;
}

float getTextureCoordFromUnitRange(float x, int textureSize) {
    return 0.5 / float(textureSize) + x * (1.0 - 1.0 / float(textureSize));
}

float getUnitRangeFromTextureCoord(float u, int textureSize) {
    return (u - 0.5 / float(textureSize)) / (1.0 - 1.0 / float(textureSize));
}

vec2 getTransmittanceTextureUvFromRMu(float r, float mu) {
    float H = sqrt(u_topRadius * u_topRadius - u_bottomRadius * u_bottomRadius);
    float rho = safeSqrt(r * r - u_bottomRadius * u_bottomRadius);
    float d = distanceToTopAtmosphereBoundary(r, mu);
    float dMin = u_topRadius - r;
    float dMax = rho + H;
    float xMu = (d - dMin) / max(dMax - dMin, 0.000001);
    float xR = rho / H;
    return vec2(getTextureCoordFromUnitRange(xMu, TRANSMITTANCE_TEXTURE_WIDTH),
                getTextureCoordFromUnitRange(xR, TRANSMITTANCE_TEXTURE_HEIGHT));
}

void getRMuFromTransmittanceTextureUv(vec2 uv, out float r, out float mu) {
    float xMu = getUnitRangeFromTextureCoord(uv.x, TRANSMITTANCE_TEXTURE_WIDTH);
    float xR = getUnitRangeFromTextureCoord(uv.y, TRANSMITTANCE_TEXTURE_HEIGHT);
    float H = sqrt(u_topRadius * u_topRadius - u_bottomRadius * u_bottomRadius);
    float rho = H * xR;
    r = sqrt(rho * rho + u_bottomRadius * u_bottomRadius);
    float dMin = u_topRadius - r;
    float dMax = rho + H;
    float d = dMin + xMu * (dMax - dMin);
    mu = d == 0.0 ? 1.0 : (H * H - rho * rho - d * d) / (2.0 * r * d);
    mu = clampCosine(mu);
}

float getRayleighDensity(float altitudeKm) {
    return exp(-max(altitudeKm, 0.0) / u_rayleighDensityExpScale);
}

float getMieDensity(float altitudeKm) {
    return exp(-max(altitudeKm, 0.0) / u_mieDensityExpScale);
}

float getOzoneDensity(float altitudeKm) {
    float density = 0.0;
    if (altitudeKm >= u_ozoneLowerKm && altitudeKm < u_ozonePeakKm) {
        density = (altitudeKm - u_ozoneLowerKm) / max(u_ozonePeakKm - u_ozoneLowerKm, 0.001);
    } else if (altitudeKm >= u_ozonePeakKm && altitudeKm <= u_ozoneUpperKm) {
        density = (u_ozoneUpperKm - altitudeKm) / max(u_ozoneUpperKm - u_ozonePeakKm, 0.001);
    }
    return clamp(density, 0.0, 1.0);
}

vec3 getExtinction(float altitudeKm) {
    float rayleigh = getRayleighDensity(altitudeKm);
    float mie = getMieDensity(altitudeKm);
    float ozone = getOzoneDensity(altitudeKm);
    return u_rayleighScattering * rayleigh + vec3(u_mieExtinction * mie) + u_ozoneAbsorption * ozone;
}

vec3 computeTransmittanceToTopAtmosphereBoundary(float r, float mu) {
    float dx = distanceToTopAtmosphereBoundary(r, mu) / float(SAMPLE_COUNT);
    vec3 opticalDepth = vec3(0.0);
    for (int i = 0; i <= SAMPLE_COUNT; i++) {
        float d_i = float(i) * dx;
        float r_i = safeSqrt(d_i * d_i + 2.0 * r * mu * d_i + r * r);
        float altitudeKm = max(r_i - u_bottomRadius, 0.0);
        vec3 extinction = getExtinction(altitudeKm);
        float weight_i = (i == 0 || i == SAMPLE_COUNT) ? 0.5 : 1.0;
        opticalDepth += extinction * weight_i * dx;
    }
    return exp(-opticalDepth);
}

void main() {
    float r;
    float mu;
    getRMuFromTransmittanceTextureUv(v_uv, r, mu);
    vec3 transmittance = computeTransmittanceToTopAtmosphereBoundary(r, mu);
    FragColor = vec4(transmittance, 1.0);
}
