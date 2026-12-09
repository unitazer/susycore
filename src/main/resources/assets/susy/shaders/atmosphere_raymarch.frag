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

#include "atmosphere_common.glsl"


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
            vec3 lightColor = u_lightColor[j] * max(u_lightIntensity[j], 0.0) * u_sunIlluminance;

            float rayleighPhaseValue = rayleighPhase(nu);
            float miePhaseValue = miePhase(nu, u_miePhaseG);
            vec3 phaseTimesScattering = rayleighScattering * rayleighPhaseValue + vec3(mieScattering * miePhaseValue);

            vec3 psiMS = getMultiScatter(altitudeKm, muS);
            vec3 multiScatter = psiMS * (rayleighScattering + vec3(mieScattering));

            vec3 S = lightColor * (phaseTimesScattering * sunTransmittance + multiScatter);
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
            vec3 lightColor = u_lightColor[j] * max(u_lightIntensity[j], 0.0) * u_sunIlluminance;
            L += transmittanceToGround * u_groundAlbedo / PI * sunTransmittance * NdL * lightColor;
        }
    }

    vec3 transmittanceTotal = throughput;
    float alpha = 1.0 - clamp(dot(transmittanceTotal, vec3(0.2126, 0.7152, 0.0722)), 0.0, 1.0);
    float exposure = 10.0;
    vec3 color = tonemap(max(L, vec3(0.0)) * exposure);

    FragColor = vec4(color, clamp(alpha, 0.0, 1.0));
}
