package supersymmetry.client.shaders.space.planet;

import static supersymmetry.client.shaders.util.ShaderUtils.invertMat4;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GlStateManager;

import org.lwjgl.opengl.*;

import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.util.GlStateSnapshot;
import supersymmetry.client.shaders.util.ShaderUtils;

public class PlanetSurfaceRenderer {

    public float sunAngularRadius = 0.00935f; // radians, Earth's sun

    public void render(float[] capturedView, float[] capturedProj,
                       float[] sunDir, float[] sunColor,
                       float[] planetPos,  // render units xyz
                       float planetRadius, // render units
                       float[] rotationMatrix, // column-major float[16]
                       int[] faceTexIds) {
        // 6 GL texture IDs: +X,-X,+Y,-Y,+Z,-Z

        if (!ShaderManager.shadersAllowed())
            return;
        int prog = ShaderManager.getRawProgram("planet_surface.vert", "planet_surface.frag");
        if (prog <= 0)
            return;

        try (var _ = GlStateSnapshot.capture()) {
            int[] prevTex = new int[6];
            for (int i = 0; i < 6; i++) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
                prevTex[i] = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            }
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.colorMask(true, true, true, true);
            GlStateManager.disableDepth();
            GlStateManager.depthMask(false);
            GlStateManager.disableCull();
            GlStateManager.viewport(0, 0, Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
            GlStateManager.enableBlend();
            GlStateManager.tryBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

            for (int i = 0; i < 6; i++) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
                GlStateManager.bindTexture(faceTexIds[i]);
            }
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);

            GL20.glUseProgram(prog);

            for (int i = 0; i < 6; i++) {
                ShaderUtils.set1i(prog, "u_face" + i, i);
            }

            ShaderUtils.set3f(prog, "u_planetPos", planetPos);
            ShaderUtils.set1f(prog, "u_planetRadius", planetRadius);
            ShaderUtils.set3f(prog, "u_sunDir", sunDir);
            ShaderUtils.set3f(prog, "u_sunColor", sunColor);
            ShaderUtils.set1f(prog, "u_sunAngularRadius", sunAngularRadius);
            ShaderUtils.setMat4(prog, "u_invView", invertMat4(capturedView));
            ShaderUtils.setMat4(prog, "u_invProjection", invertMat4(capturedProj));
            ShaderUtils.setMat4(prog, "u_planetRotation", rotationMatrix);

            ShaderUtils.drawFullScreenQuad();

            GL20.glUseProgram(0);
            for (int i = 5; i >= 0; i--) {
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0 + i);
                GlStateManager.bindTexture(prevTex[i]);
            }
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
        }

    }
}
