package supersymmetry.mixins.gregtech;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.OpenGlHelper;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import gregtech.client.utils.RenderUtil;

@Mixin(value = RenderUtil.class, remap = false)
public class RenderUtilMixin {

    @Inject(method = "hookDepthBuffer", at = @At("HEAD"), cancellable = true)
    private static void susy$hookDepthBuffer(Framebuffer fbo, int depthBuffer, CallbackInfo ci) {
        if (depthBuffer >= 0) return;
        Minecraft mc = Minecraft.getMinecraft();
        Framebuffer main = mc.getFramebuffer();
        if (main == null) return;
        OpenGlHelper.glBindFramebuffer(OpenGlHelper.GL_FRAMEBUFFER, main.framebufferObject);
        int attachment = main.isStencilEnabled() ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : OpenGlHelper.GL_DEPTH_ATTACHMENT;
        int type = GL30.glGetFramebufferAttachmentParameteri(OpenGlHelper.GL_FRAMEBUFFER, attachment,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_TYPE);
        int name = GL30.glGetFramebufferAttachmentParameteri(OpenGlHelper.GL_FRAMEBUFFER, attachment,
                GL30.GL_FRAMEBUFFER_ATTACHMENT_OBJECT_NAME);
        if (type == GL11.GL_NONE || name <= 0) return;
        if (type == GL11.GL_TEXTURE) {
            RenderUtil.hookDepthTexture(fbo, name);
        } else {
            RenderUtil.hookDepthBuffer(fbo, name);
        }
        ci.cancel();
    }
}
