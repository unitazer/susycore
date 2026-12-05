package supersymmetry.client.shaders.space.atmosphere;

import supersymmetry.api.space.render.AtmosphereParams;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.SpaceLayer;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class SurfaceAtmosphereLayer implements SpaceLayer {

    @Override
    public void render(SpaceRenderContext frame, PlanetRenderContext planet) {
        if (!planet.fromSurface) return;
        AtmosphereRenderUtil.renderFullscreen("atmosphere_space.vert", "atmosphere_sky.frag", frame, planet,
                SurfaceAtmosphereLayer::setUniforms);
    }

    private static void setUniforms(int program, SpaceRenderContext frame, PlanetRenderContext planet,
                                    AtmosphereParams params) {
        ShaderUtils.setMat4(program, "u_invView", ShaderUtils.invertMat4(frame.viewMatrix));
        ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
        ShaderUtils.set3f(program, "u_localUp", new float[] {
                (float) frame.localUp.x, (float) frame.localUp.y, (float) frame.localUp.z
        });
        AtmosphereRenderUtil.setLightUniforms(program, planet);
        ShaderUtils.set3f(program, "u_atmosphereColor", new float[] { params.colorR, params.colorG, params.colorB });
        ShaderUtils.set1f(program, "u_atmosphereAlpha", params.alpha);
        ShaderUtils.set1f(program, "u_atmosphereDensity", params.density);
        ShaderUtils.set1f(program, "u_atmosphereTime", params.timeSec);
        ShaderUtils.set1i(program, "u_atmosphereStyle", params.style);
    }
}
