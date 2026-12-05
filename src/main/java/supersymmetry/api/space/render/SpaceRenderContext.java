package supersymmetry.api.space.render;

import net.minecraft.util.math.Vec3d;

public final class SpaceRenderContext {

    public final double worldTime;
    public final float[] viewMatrix;
    public final float[] projectionMatrix;
    public final Vec3d localUp;

    public SpaceRenderContext(double worldTime, float[] viewMatrix, float[] projectionMatrix, Vec3d localUp) {
        this.worldTime = worldTime;
        this.viewMatrix = viewMatrix;
        this.projectionMatrix = projectionMatrix;
        this.localUp = localUp;
    }
}
