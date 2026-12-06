package supersymmetry.api.space.render;

public final class AtmosphereParams {

    public final float bottomRadiusKm;
    public final float topRadiusKm;
    public final float rayleighR;
    public final float rayleighG;
    public final float rayleighB;
    public final float rayleighScaleHeightKm;
    public final float mieScattering;
    public final float mieExtinction;
    public final float mieScaleHeightKm;
    public final float miePhaseG;
    public final float ozoneR;
    public final float ozoneG;
    public final float ozoneB;
    public final float ozoneLowerKm;
    public final float ozonePeakKm;
    public final float ozoneUpperKm;
    public final float groundAlbedo;
    public final float sunIlluminance;

    public AtmosphereParams(float bottomRadiusKm, float topRadiusKm,
                            float rayleighR, float rayleighG, float rayleighB, float rayleighScaleHeightKm,
                            float mieScattering, float mieExtinction, float mieScaleHeightKm, float miePhaseG,
                            float ozoneR, float ozoneG, float ozoneB,
                            float ozoneLowerKm, float ozonePeakKm, float ozoneUpperKm,
                            float groundAlbedo, float sunIlluminance) {
        this.bottomRadiusKm = bottomRadiusKm;
        this.topRadiusKm = topRadiusKm;
        this.rayleighR = rayleighR;
        this.rayleighG = rayleighG;
        this.rayleighB = rayleighB;
        this.rayleighScaleHeightKm = rayleighScaleHeightKm;
        this.mieScattering = mieScattering;
        this.mieExtinction = mieExtinction;
        this.mieScaleHeightKm = mieScaleHeightKm;
        this.miePhaseG = miePhaseG;
        this.ozoneR = ozoneR;
        this.ozoneG = ozoneG;
        this.ozoneB = ozoneB;
        this.ozoneLowerKm = ozoneLowerKm;
        this.ozonePeakKm = ozonePeakKm;
        this.ozoneUpperKm = ozoneUpperKm;
        this.groundAlbedo = groundAlbedo;
        this.sunIlluminance = sunIlluminance;
    }

    public static AtmosphereParams earth() {
        return new AtmosphereParams(
                6360.0f, 6460.0f,
                0.005802f, 0.013558f, 0.033100f, 8.0f,
                0.003996f, 0.00440f + 0.003996f, 1.2f, 0.8f,
                0.000390f, 0.001129f, 0.000051f,
                10.0f, 25.0f, 40.0f,
                0.3f, 1.0f);
    }

    public static AtmosphereParams mars() {
        return new AtmosphereParams(
                3389.5f, 3460.0f,
                0.000069f, 0.000161f, 0.000392f, 11.1f,
                0.009000f, 0.010000f, 11.1f, 0.73f,
                0.0f, 0.0f, 0.0f,
                0.0f, 0.0f, 0.0f,
                0.18f, 0.43f);
    }

    public static AtmosphereParams fromPressure(float pressureFactor) {
        float p = Math.max(0.0f, Math.min(1.5f, pressureFactor));
        return new AtmosphereParams(
                6360.0f, 6420.0f + 40.0f * Math.min(1.0f, p),
                0.005802f * p, 0.013558f * p, 0.033100f * p, 8.0f,
                0.003996f * p, (0.004440f + 0.003996f) * p, 1.2f, 0.8f,
                0.000390f * p, 0.001129f * p, 0.000051f * p,
                10.0f, 25.0f, 40.0f,
                0.1f, Math.min(1.0f, p));
    }
}
