package supersymmetry.client.shaders.space.ring;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

import supersymmetry.api.space.Orbit;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.RingParams;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.util.GlStateSnapshot;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class RingRenderLayer {

    public void renderBack(SpaceRenderContext frame, PlanetRenderContext planet, RingParams params) {
        render(frame, planet, params, 0);
    }

    public void renderFront(SpaceRenderContext frame, PlanetRenderContext planet, RingParams params) {
        render(frame, planet, params, 1);
    }

    private void render(SpaceRenderContext frame, PlanetRenderContext planet, RingParams params, int mode) {
        if (!ShaderManager.shadersAllowed()) return;
        if (frame == null || frame.viewMatrix == null || frame.projectionMatrix == null) return;
        if (planet == null || params == null) return;
        if (params.outerRadius <= params.innerRadius) return;

        int program = ShaderManager.getRawProgram("ring.vert", "ring.frag");
        if (program <= 0) return;

        Vec3d normal = resolveNormal(planet);
        float outer = (float) (params.outerRadius * planet.hostRadiusRender);
        float inner = (float) (params.innerRadius * planet.hostRadiusRender);
        float profileInner = inner;
        float profileOuter = outer;

        try (var _ = GlStateSnapshot.capture()) {
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            Minecraft.getMinecraft().getTextureManager().bindTexture(params.profileTexture);
            int texId = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);

            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.disableCull();
            GlStateManager.viewport(0, 0, Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.bindTexture(texId);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_CLAMP);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_CLAMP);

            GL20.glUseProgram(program);
            ShaderUtils.setMat4(program, "u_invView", ShaderUtils.invertMat4(frame.viewMatrix));
            ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
            ShaderUtils.set3f(program, "u_planetPos", new float[] {
                    (float) planet.hostCenterRender.x,
                    (float) planet.hostCenterRender.y,
                    (float) planet.hostCenterRender.z
            });
            ShaderUtils.set1f(program, "u_planetRadius", planet.hostRadiusRender);
            ShaderUtils.set3f(program, "u_ringNormal",
                    new float[] { (float) normal.x, (float) normal.y, (float) normal.z });
            ShaderUtils.set1f(program, "u_ringInner", inner);
            ShaderUtils.set1f(program, "u_ringOuter", outer);
            ShaderUtils.set1f(program, "u_profileInner", profileInner);
            ShaderUtils.set1f(program, "u_profileOuter", profileOuter);
            ShaderUtils.set3f(program, "u_ringColor", new float[] {
                    (float) params.color.x, (float) params.color.y, (float) params.color.z
            });
            ShaderUtils.set1f(program, "u_ringAlpha", params.alpha);
            ShaderUtils.set1i(program, "u_mode", mode);
            ShaderUtils.set1i(program, "u_profileTex", 0);
            ShaderUtils.set1f(program, "u_time", 0.0f);

            Vec3d sunDir = null;
            float sunIntensity = 0.0f;
            if (planet.bodyData.lights != null && !planet.bodyData.lights.isEmpty()) {
                sunDir = planet.bodyData.lights.get(0).direction;
                sunIntensity = (float) planet.bodyData.lights.get(0).intensity;
            }
            if (sunDir != null) {
                ShaderUtils.set3f(program, "u_sunDir",
                        new float[] { (float) sunDir.x, (float) sunDir.y, (float) sunDir.z });
                ShaderUtils.set1f(program, "u_sunIntensity", sunIntensity);
                ShaderUtils.set1i(program, "u_hasSun", 1);
            } else {
                ShaderUtils.set3f(program, "u_sunDir", new float[] { 0.0f, 1.0f, 0.0f });
                ShaderUtils.set1f(program, "u_sunIntensity", 0.0f);
                ShaderUtils.set1i(program, "u_hasSun", 0);
            }

            ShaderUtils.drawFullScreenQuad();

            GL20.glUseProgram(0);
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.bindTexture(prevTex0);
        }

    }

    private static Vec3d resolveNormal(PlanetRenderContext planet) {
        Vec3d axis = planet.bodyData.spinAxis;
        if (axis == null || axis.lengthSquared() < 1e-12) {
            axis = planet.bodyData.source.getRotationAxis();
        }
        if (axis == null || axis.lengthSquared() < 1e-12) {
            axis = new Vec3d(0.0, 1.0, 0.0);
        }
        return Orbit.normalizeSafe(axis);
    }
}
