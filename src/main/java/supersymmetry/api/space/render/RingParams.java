package supersymmetry.api.space.render;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;

public final class RingParams {

    public static final ResourceLocation DEFAULT_PROFILE = new ResourceLocation("susy",
            "textures/space/saturn_rings_hutchison.png");

    public final double innerRadius;
    public final double outerRadius;
    public final ResourceLocation profileTexture;
    public final Vec3d color;
    public final float alpha;

    public RingParams(double outerRadius, Vec3d color) {
        this(1.2363, outerRadius, DEFAULT_PROFILE, color, 1.0f);
    }

    public RingParams(double innerRadius, double outerRadius, Vec3d color) {
        this(innerRadius, outerRadius, DEFAULT_PROFILE, color, 1.0f);
    }

    public RingParams(double innerRadius, double outerRadius, ResourceLocation profileTexture, Vec3d color,
                      float alpha) {
        this.innerRadius = innerRadius;
        this.outerRadius = outerRadius;
        this.profileTexture = profileTexture;
        this.color = color;
        this.alpha = alpha;
    }
}
