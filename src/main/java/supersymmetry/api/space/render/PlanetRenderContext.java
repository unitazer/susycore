package supersymmetry.api.space.render;

import net.minecraft.util.math.Vec3d;

import supersymmetry.api.space.BodyRenderData;

public final class PlanetRenderContext {

    public final BodyRenderData bodyData;
    public final Vec3d hostCenterRender;
    public final float hostRadiusRender;
    public final boolean fromSurface;

    public PlanetRenderContext(BodyRenderData bodyData, Vec3d hostCenterRender, float hostRadiusRender,
                               boolean fromSurface) {
        this.bodyData = bodyData;
        this.hostCenterRender = hostCenterRender;
        this.hostRadiusRender = hostRadiusRender;
        this.fromSurface = fromSurface;
    }
}
