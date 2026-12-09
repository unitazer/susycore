#version 330 core

in vec2 v_uv;
out vec4 FragColor;

uniform float u_bottomRadiusKm;
uniform float u_topRadiusKm;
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
uniform sampler2D u_transmittanceLUT;

const float PI = 3.14159265358979323846;
const int TRANSMITTANCE_TEXTURE_WIDTH = 256;
const int TRANSMITTANCE_TEXTURE_HEIGHT = 64;
const int SAMPLE_COUNT = 20;
const int SQRT_SAMPLE_COUNT = 8;

float clampCosine(float mu) { return clamp(mu, -1.0, 1.0); }
float safeSqrt(float a) { return sqrt(max(a, 0.0)); }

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

vec3 getScattering(float altitudeKm, out vec3 mieScattering) {
    float rayleigh = getRayleighDensity(altitudeKm);
    float mie = getMieDensity(altitudeKm);
    mieScattering = vec3(u_mieScattering * mie);
    return u_rayleighScattering * rayleigh + mieScattering;
}

vec3 getExtinction(float altitudeKm) {
    float rayleigh = getRayleighDensity(altitudeKm);
    float mie = getMieDensity(altitudeKm);
    float ozone = getOzoneDensity(altitudeKm);
    return u_rayleighScattering * rayleigh + vec3(u_mieExtinction * mie) + u_ozoneAbsorption * ozone;
}

vec3 getTransmittanceToTopAtmosphereBoundary(float r, float mu) {
    vec2 uv = getTransmittanceTextureUvFromRMu(r, mu);
    return texture(u_transmittanceLUT, uv).rgb;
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

void main() {
    float muS = v_uv.x * 2.0 - 1.0;
    float altitude = clamp(v_uv.y, 0.0, 1.0) * (u_topRadiusKm - u_bottomRadiusKm);
    float r = u_bottomRadiusKm + altitude;
    vec3 sunDir = normalize(vec3(safeSqrt(1.0 - muS * muS), muS, 0.0));

    vec3 L2nd = vec3(0.0);
    vec3 fms = vec3(0.0);
    const float isotropicPhase = 1.0 / (4.0 * PI);
    const float sphereSolidAngle = 4.0 * PI;
    float sampleCount = float(SQRT_SAMPLE_COUNT * SQRT_SAMPLE_COUNT);
    float uniformSolidAngle = sphereSolidAngle / sampleCount;

    for (int i = 0; i < SQRT_SAMPLE_COUNT; i++) {
        for (int j = 0; j < SQRT_SAMPLE_COUNT; j++) {
            float u = (float(i) + 0.5) / float(SQRT_SAMPLE_COUNT);
            float v = (float(j) + 0.5) / float(SQRT_SAMPLE_COUNT);
            float cosTheta = 2.0 * u - 1.0;
            float sinTheta = safeSqrt(1.0 - cosTheta * cosTheta);
            float phi = 2.0 * PI * v;
            vec3 omega = vec3(cos(phi) * sinTheta, cosTheta, sin(phi) * sinTheta);

            float muView = omega.y;
            bool intersectsGround = rayIntersectsGround(r, muView);
            float tMax = intersectsGround ? distanceToBottomAtmosphereBoundary(r, muView)
                                          : distanceToTopAtmosphereBoundary(r, muView);

            float dx = tMax / float(SAMPLE_COUNT);
            float t = 0.0;
            vec3 transmittanceToSample = vec3(1.0);
            vec3 Lf = vec3(0.0);
            vec3 L = vec3(0.0);

            for (int k = 0; k < SAMPLE_COUNT; k++) {
                float dt = dx;
                float d_i = t + dt * 0.5;
                float r_i = safeSqrt(d_i * d_i + 2.0 * r * muView * d_i + r * r);
                float muS_i = clampCosine((r * muS + d_i * dot(omega, sunDir)) / r_i);

                vec3 extinction = getExtinction(r_i - u_bottomRadiusKm);
                vec3 sampleTransmittance = exp(-extinction * dt);
                vec3 mieScattering = vec3(0.0);
                vec3 scattering = getScattering(r_i - u_bottomRadiusKm, mieScattering);

                vec3 transmittanceToSun = getTransmittanceToSun(r_i, muS_i);

                vec3 S = scattering * isotropicPhase * transmittanceToSun;
                vec3 Sint = (S - S * sampleTransmittance) / max(extinction, vec3(0.000001));
                L += transmittanceToSample * Sint;

                vec3 Sf = scattering;
                vec3 Sfint = (Sf - Sf * sampleTransmittance) / max(extinction, vec3(0.000001));
                Lf += transmittanceToSample * Sfint;

                transmittanceToSample *= sampleTransmittance;
                t += dt;
            }

            if (intersectsGround) {
                vec3 hitPos = vec3(0.0, r, 0.0) + omega * tMax;
                float rHit = length(hitPos);
                vec3 nHit = hitPos / rHit;
                float muSHit = dot(nHit, sunDir);
                vec3 transmittanceToSun = getTransmittanceToSun(rHit, muSHit);
                float NdL = clamp(dot(nHit, sunDir), 0.0, 1.0);
                L += transmittanceToSample * u_groundAlbedo / PI * transmittanceToSun * NdL;
            }

            L2nd += L * uniformSolidAngle * isotropicPhase;
            fms += Lf * uniformSolidAngle * isotropicPhase;
        }
    }

    vec3 Fms = 1.0 / (vec3(1.0) - min(fms, vec3(0.999)));
    vec3 psi = L2nd * Fms;
    FragColor = vec4(psi, 1.0);
}
