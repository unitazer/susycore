package supersymmetry.client.shaders.space.atmosphere;

import net.minecraft.util.math.Vec3d;

import supersymmetry.api.space.render.AtmosphereParams;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.SpaceLayer;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.space.CubemapPlanetRenderer;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class AtmosphereDiscLayer implements SpaceLayer {

    @Override
    public void render(SpaceRenderContext frame, PlanetRenderContext planet) {
        if (planet.fromSurface) return;
        AtmosphereRenderUtil.renderFullscreen("atmosphere_space.vert", "atmosphere_space.frag", frame, planet,
                AtmosphereDiscLayer::setUniforms);
    }

    private static void setUniforms(int program, SpaceRenderContext frame, PlanetRenderContext planet,
                                    AtmosphereParams params) {
        Vec3d dir = planet.bodyData.direction;
        float spinAngle = (float) planet.bodyData.source.getRotationAngle(planet.bodyData.worldTime);
        float[] rotationMatrix = CubemapPlanetRenderer.buildCubemapRotation(dir, planet.bodyData.spinAxis, spinAngle);

        ShaderUtils.setMat4(program, "u_invView", ShaderUtils.invertMat4(frame.viewMatrix));
        ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
        ShaderUtils.setMat4(program, "u_planetRotation", rotationMatrix);
        ShaderUtils.set3f(program, "u_planetPos", new float[] {
                (float) planet.hostCenterRender.x,
                (float) planet.hostCenterRender.y,
                (float) planet.hostCenterRender.z
        });
        ShaderUtils.set1f(program, "u_planetRadius", planet.hostRadiusRender);
        AtmosphereRenderUtil.setLightUniforms(program, planet);

        ShaderUtils.set3f(program, "u_atmosphereColor", new float[] { params.colorR, params.colorG, params.colorB });
        ShaderUtils.set3f(program, "u_cloudColor", new float[] { params.cloudR, params.cloudG, params.cloudB });
        ShaderUtils.set1f(program, "u_cloudTintStrength", params.cloudTintStrength);
        ShaderUtils.set1f(program, "u_cloudStormDarkness", params.cloudStormDarkness);
        ShaderUtils.set1f(program, "u_atmosphereAlpha", params.alpha);
        ShaderUtils.set1f(program, "u_atmosphereDensity", params.density);
        ShaderUtils.set1i(program, "u_atmosphereStyle", params.style);
        ShaderUtils.set1f(program, "u_atmosphereTime", params.timeSec);
        ShaderUtils.set1f(program, "u_patternOffset", params.patternOffset);
        ShaderUtils.set1f(program, "u_offset", params.offset);
        ShaderUtils.set1i(program, "u_useBodyAlphaMask", params.useBodyAlphaMask);
        ShaderUtils.set1f(program, "u_impactTime", params.impactTime);
        ShaderUtils.set1i(program, "u_nukeShockCount", params.nukeShockCount);
        ShaderUtils.set1f(program, "u_cloudLightningStrength", params.cloudLightningStrength);
        ShaderUtils.set1f(program, "u_eveFlashStrength", params.eveFlashStrength);
    }
}
