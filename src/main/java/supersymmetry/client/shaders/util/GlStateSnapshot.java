package supersymmetry.client.shaders.util;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;

import net.minecraft.client.renderer.GlStateManager;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
//this unfortunately seems to me like the lesser evil,
//GlStateManager has a static gl state cache which breaks when GL11.gl(Push/Pop)Attrib is used, it even got a comment
//saying Do not use (see MinecraftForge issue #1637)
//and obviously you often need to have a function that does something with a specifc state but doesnt affect what comes
//after it, so you need to save the current state, do your thing, and set state to the previous saved one everywhere
//this issue doesnt exist on modern graphics apis 
//
// AutoCloseable allows for this nice syntax:
//        try (var _ = GlStateSnapshot.capture()) { gl state moddifying code here }
// 
public final class GlStateSnapshot implements AutoCloseable {

    private static final IntBuffer INT_BUF_16 = BufferUtils.createIntBuffer(16);
    private static final ByteBuffer BYTE_BUF_16 = BufferUtils.createByteBuffer(16);

    private final int program;
    private final int framebuffer;
    private final int viewport0;
    private final int viewport1;
    private final int viewport2;
    private final int viewport3;
    private final boolean scissor;
    private final boolean depth;
    private final boolean blend;
    private final boolean cull;
    private final boolean alphaTest;
    private final boolean depthMask;
    private final boolean colorMaskR;
    private final boolean colorMaskG;
    private final boolean colorMaskB;
    private final boolean colorMaskA;
    private final int blendSrcRgb;
    private final int blendDstRgb;
    private final int blendSrcAlpha;
    private final int blendDstAlpha;
    private final int activeTexture;

    private GlStateSnapshot(int program, int framebuffer, int viewport0, int viewport1, int viewport2, int viewport3,
                            boolean scissor, boolean depth, boolean blend, boolean cull, boolean alphaTest,
                            boolean depthMask, boolean colorMaskR, boolean colorMaskG, boolean colorMaskB,
                            boolean colorMaskA,
                            int blendSrcRgb, int blendDstRgb, int blendSrcAlpha, int blendDstAlpha, int activeTexture) {
        this.program = program;
        this.framebuffer = framebuffer;
        this.viewport0 = viewport0;
        this.viewport1 = viewport1;
        this.viewport2 = viewport2;
        this.viewport3 = viewport3;
        this.scissor = scissor;
        this.depth = depth;
        this.blend = blend;
        this.cull = cull;
        this.alphaTest = alphaTest;
        this.depthMask = depthMask;
        this.colorMaskR = colorMaskR;
        this.colorMaskG = colorMaskG;
        this.colorMaskB = colorMaskB;
        this.colorMaskA = colorMaskA;
        this.blendSrcRgb = blendSrcRgb;
        this.blendDstRgb = blendDstRgb;
        this.blendSrcAlpha = blendSrcAlpha;
        this.blendDstAlpha = blendDstAlpha;
        this.activeTexture = activeTexture;
    }

    public static GlStateSnapshot capture() {
        INT_BUF_16.clear();
        GL11.glGetInteger(GL11.GL_VIEWPORT, INT_BUF_16);
        int viewport0 = INT_BUF_16.get(0);
        int viewport1 = INT_BUF_16.get(1);
        int viewport2 = INT_BUF_16.get(2);
        int viewport3 = INT_BUF_16.get(3);
        BYTE_BUF_16.clear();
        GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK, BYTE_BUF_16);
        return new GlStateSnapshot(
                GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM),
                GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING),
                viewport0, viewport1, viewport2, viewport3,
                GL11.glIsEnabled(GL11.GL_SCISSOR_TEST),
                GL11.glIsEnabled(GL11.GL_DEPTH_TEST),
                GL11.glIsEnabled(GL11.GL_BLEND),
                GL11.glIsEnabled(GL11.GL_CULL_FACE),
                GL11.glIsEnabled(GL11.GL_ALPHA_TEST),
                GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK),
                BYTE_BUF_16.get(0) != 0,
                BYTE_BUF_16.get(1) != 0,
                BYTE_BUF_16.get(2) != 0,
                BYTE_BUF_16.get(3) != 0,
                GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_DST_RGB),
                GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA),
                GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA),
                GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE));
    }

    @Override
    public void close() {
        restore();
    }

    public void restore() {
        GL20.glUseProgram(program);
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
        GlStateManager.viewport(viewport0, viewport1, viewport2, viewport3);
        setEnabledRaw(GL11.GL_SCISSOR_TEST, scissor);
        if (depth) GlStateManager.enableDepth(); else GlStateManager.disableDepth();
        GlStateManager.depthMask(depthMask);
        if (blend) GlStateManager.enableBlend(); else GlStateManager.disableBlend();
        GlStateManager.tryBlendFuncSeparate(blendSrcRgb, blendDstRgb, blendSrcAlpha, blendDstAlpha);
        if (cull) GlStateManager.enableCull(); else GlStateManager.disableCull();
        if (alphaTest) GlStateManager.enableAlpha(); else GlStateManager.disableAlpha();
        GlStateManager.colorMask(colorMaskR, colorMaskG, colorMaskB, colorMaskA);
        GlStateManager.setActiveTexture(activeTexture);
    }

    private static void setEnabledRaw(int cap, boolean enabled) {
        if (enabled) {
            GL11.glEnable(cap);
        } else {
            GL11.glDisable(cap);
        }
    }
}
