package supersymmetry.api.space.render;

public final class AtmosphereParams {

    public final float colorR;
    public final float colorG;
    public final float colorB;
    public final float cloudR;
    public final float cloudG;
    public final float cloudB;
    public final float cloudTintStrength;
    public final float cloudStormDarkness;
    public final float alpha;
    public final float density;
    public final int style;
    public final float timeSec;
    public final float patternOffset;
    public final float offset;
    public final int useBodyAlphaMask;
    public final float impactTime;
    public final int nukeShockCount;
    public final float cloudLightningStrength;
    public final float eveFlashStrength;

    public AtmosphereParams(float colorR, float colorG, float colorB,
                            float cloudR, float cloudG, float cloudB,
                            float cloudTintStrength, float cloudStormDarkness,
                            float alpha, float density, int style,
                            float timeSec, float patternOffset, float offset,
                            int useBodyAlphaMask,
                            float impactTime, int nukeShockCount,
                            float cloudLightningStrength, float eveFlashStrength) {
        this.colorR = colorR;
        this.colorG = colorG;
        this.colorB = colorB;
        this.cloudR = cloudR;
        this.cloudG = cloudG;
        this.cloudB = cloudB;
        this.cloudTintStrength = cloudTintStrength;
        this.cloudStormDarkness = cloudStormDarkness;
        this.alpha = alpha;
        this.density = density;
        this.style = style;
        this.timeSec = timeSec;
        this.patternOffset = patternOffset;
        this.offset = offset;
        this.useBodyAlphaMask = useBodyAlphaMask;
        this.impactTime = impactTime;
        this.nukeShockCount = nukeShockCount;
        this.cloudLightningStrength = cloudLightningStrength;
        this.eveFlashStrength = eveFlashStrength;
    }

    public static AtmosphereParams earthDefault(double worldTime) {
        float timeSec = (float) (worldTime / 20.0);
        return new AtmosphereParams(
                0.35f, 0.62f, 1.0f,
                1.0f, 1.0f, 1.0f,
                0.0f, 0.0f,
                0.85f, 0.75f, 1,
                timeSec, 0.0f, 0.0f,
                0,
                -1.0f, 0,
                0.0f, 0.0f);
    }
}
