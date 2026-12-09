package supersymmetry.client.shaders.space.atmosphere;

import java.nio.ByteBuffer;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.shader.Framebuffer;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import supersymmetry.api.space.BodyRenderData;
import supersymmetry.api.space.Planetoid;
import supersymmetry.api.space.StarLight;
import supersymmetry.api.space.render.AtmosphereParams;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class AtmosphereRenderUtil {

    private static final FloatBuffer FLOAT_BUF_16 = BufferUtils.createFloatBuffer(16);
    private static final FloatBuffer FLOAT_BUF_4 = BufferUtils.createFloatBuffer(4);
    private static final IntBuffer INT_BUF_16 = BufferUtils.createIntBuffer(16);
    private static final ByteBuffer BYTE_BUF_16 = BufferUtils.createByteBuffer(16);
    private static final float AERIAL_MAX_DISTANCE_KM = 4.0F;

    private static int skyViewTexture = 0;
    private static int aerialPerspectiveTexture = 0;
    private static int aerialPerspectiveFbo = 0;
    private static int depthCopyTexture = 0;
    private static int depthCopyFbo = 0;
    private static int depthCopyWidth = 0;
    private static int depthCopyHeight = 0;
    private static boolean depthCopyHasStencil = false;
    private static boolean volumetricShadowsEnabled = false;

    @FunctionalInterface
    interface UniformSetter {

        void set(int program, SpaceRenderContext frame, PlanetRenderContext planet, AtmosphereParams params);
    }

    private AtmosphereRenderUtil() {}

    public static void renderWorldAerialPerspective(float partialTicks) {
        if (!shouldApplyWorldAerialPerspective()) return;
        GroundAtmosphere.Context context = GroundAtmosphere.create(partialTicks);
        if (context == null) return;
        AtmosphereLuts.Entry luts = AtmosphereLuts.get(context.params);
        if (!luts.valid) return;
        if (!renderAerialPerspectiveLut(context.frame, context.planet, context.params, luts)) return;
        applyAerialPerspective(context.frame);
    }

    public static boolean isWorldAtmosphereActive() {
        return GroundAtmosphere.isActive();
    }

    public static boolean shouldApplyWorldAerialPerspective() {
        return isWorldAtmosphereActive() && !isVolumetricShadowsEnabled();
    }

    private static int ensureDepthCopy(Framebuffer mcFbo) {
        int width = mcFbo.framebufferWidth;
        int height = mcFbo.framebufferHeight;
        if (width <= 0 || height <= 0 || !mcFbo.useDepth) return 0;
        boolean stencil = mcFbo.isStencilEnabled();
        int prevFbo = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        int prevReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        int prevDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int prevTexture = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        try {
            if (depthCopyTexture == 0 || depthCopyWidth != width || depthCopyHeight != height ||
                    depthCopyHasStencil != stencil) {
                resetDepthCopy();
                depthCopyTexture = GL11.glGenTextures();
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthCopyTexture);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
                if (stencil) {
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_DEPTH24_STENCIL8, width, height, 0,
                            GL30.GL_DEPTH_STENCIL, GL30.GL_UNSIGNED_INT_24_8, (java.nio.ByteBuffer) null);
                } else {
                    GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL14.GL_DEPTH_COMPONENT24, width, height, 0,
                            GL11.GL_DEPTH_COMPONENT, GL11.GL_FLOAT, (java.nio.ByteBuffer) null);
                }
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
                depthCopyFbo = GL30.glGenFramebuffers();
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, depthCopyFbo);
                GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER,
                        stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT,
                        GL11.GL_TEXTURE_2D, depthCopyTexture, 0);
                GL11.glDrawBuffer(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
                int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
                if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                    resetDepthCopy();
                    return 0;
                }
                depthCopyWidth = width;
                depthCopyHeight = height;
                depthCopyHasStencil = stencil;
            }
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, depthCopyFbo);
            int status = GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER);
            if (status != GL30.GL_FRAMEBUFFER_COMPLETE) {
                resetDepthCopy();
                return 0;
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, mcFbo.framebufferObject);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, depthCopyFbo);
            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
                    stencil ? (GL11.GL_DEPTH_BUFFER_BIT | GL11.GL_STENCIL_BUFFER_BIT) : GL11.GL_DEPTH_BUFFER_BIT,
                    GL11.GL_NEAREST);
            return depthCopyTexture;
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTexture);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, prevFbo);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevReadFbo);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDrawFbo);
        }
    }

    private static void resetDepthCopy() {
        if (depthCopyTexture != 0) {
            GL11.glDeleteTextures(depthCopyTexture);
            depthCopyTexture = 0;
        }
        if (depthCopyFbo != 0) {
            GL30.glDeleteFramebuffers(depthCopyFbo);
            depthCopyFbo = 0;
        }
        depthCopyWidth = 0;
        depthCopyHeight = 0;
        depthCopyHasStencil = false;
    }

    private static void applyAerialPerspective(SpaceRenderContext frame) {
        ensureDynamicLuts();
        int program = ShaderManager.getRawProgram("lut.vert", "aerial_perspective_apply.frag");
        if (program <= 0) return;
        Framebuffer mcFbo = Minecraft.getMinecraft().getFramebuffer();
        if (mcFbo == null) return;

        GlState state = captureState();
        int depthTexture = ensureDepthCopy(mcFbo);
        if (depthTexture <= 0) {
            state.restore();
            return;
        }
        bindFramebuffer(mcFbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        GL11.glColorMask(true, true, true, true);
        GL11.glViewport(0, 0, mcFbo.framebufferWidth, mcFbo.framebufferHeight);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, depthTexture);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int prevTex2 = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, aerialPerspectiveTexture);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(program);
        ShaderUtils.set1i(program, "u_depth", 1);
        ShaderUtils.set1i(program, "u_aerialPerspective", 2);
        ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
        ShaderUtils.set1f(program, "u_maxDistanceKm", AERIAL_MAX_DISTANCE_KM);
        ShaderUtils.set1f(program, "u_strength", 1.0f);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, prevTex2);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        state.restore();
    }

    public static AtmosphereParams resolve(BodyRenderData data) {
        if (data == null || !(data.source instanceof Planetoid)) return null;
        return resolve((Planetoid) data.source);
    }

    public static AtmosphereParams resolve(Planetoid planetoid) {
        if (planetoid == null || planetoid.getSurfacePressure() <= 0.0D) return null;
        String key = planetoid.getTranslationKey();
        if ("susy.earth".equals(key) || "earth".equals(key)) {
            return AtmosphereParams.earth();
        }
        if ("susy.mars".equals(key) || "mars".equals(key)) {
            return AtmosphereParams.mars();
        }
        return AtmosphereParams.fromPressure((float) (planetoid.getSurfacePressure() / 101325.0D));
    }

    public static void ensureDynamicLuts() {
        if (skyViewTexture == 0) {
            skyViewTexture = AtmosphereLuts.createTexture2D(AtmosphereLuts.SKY_VIEW_WIDTH,
                    AtmosphereLuts.SKY_VIEW_HEIGHT);
            int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, skyViewTexture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        }
        if (aerialPerspectiveTexture == 0) {
            aerialPerspectiveTexture = AtmosphereLuts.createTexture3D(AtmosphereLuts.AERIAL_PERSPECTIVE_WIDTH,
                    AtmosphereLuts.AERIAL_PERSPECTIVE_HEIGHT, AtmosphereLuts.AERIAL_PERSPECTIVE_DEPTH);
        }
        if (aerialPerspectiveFbo == 0) {
            aerialPerspectiveFbo = GL30.glGenFramebuffers();
        }
    }

    public static void destroyDynamicLuts() {
        if (skyViewTexture != 0) {
            GL11.glDeleteTextures(skyViewTexture);
            skyViewTexture = 0;
        }
        if (aerialPerspectiveTexture != 0) {
            GL11.glDeleteTextures(aerialPerspectiveTexture);
            aerialPerspectiveTexture = 0;
        }
        if (aerialPerspectiveFbo != 0) {
            GL30.glDeleteFramebuffers(aerialPerspectiveFbo);
            aerialPerspectiveFbo = 0;
        }
        if (depthCopyTexture != 0) {
            GL11.glDeleteTextures(depthCopyTexture);
            depthCopyTexture = 0;
        }
        if (depthCopyFbo != 0) {
            GL30.glDeleteFramebuffers(depthCopyFbo);
            depthCopyFbo = 0;
        }
        depthCopyWidth = 0;
        depthCopyHeight = 0;
        depthCopyHasStencil = false;
    }

    public static boolean renderSkyViewLut(SpaceRenderContext frame, PlanetRenderContext planet,
                                           AtmosphereParams params,
                                           AtmosphereLuts.Entry luts) {
        ensureDynamicLuts();
        int program = ShaderManager.getRawProgram("lut.vert", "atmosphere_skyview.frag");
        if (program <= 0) return false;
        GlState state = captureState();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, aerialPerspectiveFbo);
        GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, skyViewTexture,
                0);
        if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
            state.restore();
            return false;
        }
        GL11.glViewport(0, 0, AtmosphereLuts.SKY_VIEW_WIDTH, AtmosphereLuts.SKY_VIEW_HEIGHT);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColorMask(true, true, true, true);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.transmittance);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int prevTex2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.multiScatter);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL20.glUseProgram(program);
        setCommonUniforms(program, frame, planet, params);
        ShaderUtils.set3f(program, "u_localUp", new float[] {
                (float) frame.localUp.x, (float) frame.localUp.y, (float) frame.localUp.z
        });
        ShaderUtils.set1i(program, "u_transmittanceLUT", 1);
        ShaderUtils.set1i(program, "u_multiScatterLUT", 2);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        state.restore();
        return true;
    }

    public static boolean renderAerialPerspectiveLut(SpaceRenderContext frame, PlanetRenderContext planet,
                                                     AtmosphereParams params, AtmosphereLuts.Entry luts) {
        ensureDynamicLuts();
        int program = ShaderManager.getRawProgram("lut.vert", "atmosphere_aerial_perspective.frag");
        if (program <= 0) return false;
        GlState state = captureState();
        GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, aerialPerspectiveFbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDisable(GL11.GL_BLEND);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glColorMask(true, true, true, true);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int prevTex2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        for (int slice = 0; slice < AtmosphereLuts.AERIAL_PERSPECTIVE_DEPTH; slice++) {
            GL30.glFramebufferTextureLayer(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, aerialPerspectiveTexture, 0,
                    slice);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                GL20.glUseProgram(0);
                GL13.glActiveTexture(GL13.GL_TEXTURE2);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
                GL13.glActiveTexture(GL13.GL_TEXTURE1);
                GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
                GL13.glActiveTexture(GL13.GL_TEXTURE0);
                state.restore();
                return false;
            }
            GL11.glViewport(0, 0, AtmosphereLuts.AERIAL_PERSPECTIVE_WIDTH, AtmosphereLuts.AERIAL_PERSPECTIVE_HEIGHT);
            GL13.glActiveTexture(GL13.GL_TEXTURE1);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.transmittance);
            GL13.glActiveTexture(GL13.GL_TEXTURE2);
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.multiScatter);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            GL20.glUseProgram(program);
            setCommonUniforms(program, frame, planet, params);
            ShaderUtils.setMat4(program, "u_invView", ShaderUtils.invertMat4(frame.viewMatrix));
            ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
            ShaderUtils.set1f(program, "u_sliceFraction",
                    (slice + 0.5f) / (float) AtmosphereLuts.AERIAL_PERSPECTIVE_DEPTH);
            ShaderUtils.set1f(program, "u_maxDistanceKm", AERIAL_MAX_DISTANCE_KM);
            ShaderUtils.set1i(program, "u_transmittanceLUT", 1);
            ShaderUtils.set1i(program, "u_multiScatterLUT", 2);
            ShaderUtils.drawFullScreenQuad();
        }
        GL20.glUseProgram(0);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        state.restore();
        return true;
    }

    public static int getSkyViewTexture() {
        return skyViewTexture;
    }

    public static int getAerialPerspectiveTexture() {
        return aerialPerspectiveTexture;
    }

    public static float getAerialMaxDistanceKm() {
        return AERIAL_MAX_DISTANCE_KM;
    }

    public static boolean isVolumetricShadowsEnabled() {
        return volumetricShadowsEnabled;
    }

    public static void setVolumetricShadowsEnabled(boolean value) {
        volumetricShadowsEnabled = value;
    }

    public static void renderSkyView(SpaceRenderContext frame, PlanetRenderContext planet) {
        if (!ShaderManager.shadersAllowed()) return;
        AtmosphereParams params = resolve(planet.bodyData);
        if (params == null) return;
        if (frame.viewMatrix == null || frame.projectionMatrix == null) return;
        AtmosphereLuts.Entry luts = AtmosphereLuts.get(params);
        if (!luts.valid) return;
        if (!renderSkyViewLut(frame, planet, params, luts)) return;

        int program = ShaderManager.getRawProgram("atmosphere_space.vert", "atmosphere_skyview_apply.frag");
        if (program <= 0) return;
        Framebuffer mcFbo = Minecraft.getMinecraft().getFramebuffer();
        GlState state = captureState();
        bindFramebuffer(mcFbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glViewport(0, 0, mcFbo == null ? Minecraft.getMinecraft().displayWidth : mcFbo.framebufferWidth,
                mcFbo == null ? Minecraft.getMinecraft().displayHeight : mcFbo.framebufferHeight);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL13.glActiveTexture(GL13.GL_TEXTURE3);
        int prevTex3 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, skyViewTexture);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(program);
        ShaderUtils.setMat4(program, "u_invView", ShaderUtils.invertMat4(frame.viewMatrix));
        ShaderUtils.setMat4(program, "u_invProjection", ShaderUtils.invertMat4(frame.projectionMatrix));
        ShaderUtils.set3f(program, "u_localUp", new float[] {
                (float) frame.localUp.x, (float) frame.localUp.y, (float) frame.localUp.z
        });
        setLightUniforms(program, planet);
        ShaderUtils.set1i(program, "u_skyViewLUT", 3);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);

        GL13.glActiveTexture(GL13.GL_TEXTURE3);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex3);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        state.restore();
    }

    public static void renderFullscreen(String vertexShader, String fragmentShader,
                                        SpaceRenderContext frame, PlanetRenderContext planet,
                                        UniformSetter uniforms) {
        if (!ShaderManager.shadersAllowed()) return;
        AtmosphereParams params = resolve(planet.bodyData);
        if (params == null) return;
        int program = ShaderManager.getRawProgram(vertexShader, fragmentShader);
        if (program <= 0) return;
        if (frame.viewMatrix == null || frame.projectionMatrix == null) return;

        AtmosphereLuts.Entry luts = AtmosphereLuts.get(params);
        if (!luts.valid) return;

        Framebuffer mcFbo = Minecraft.getMinecraft().getFramebuffer();
        GlState state = captureState();
        bindFramebuffer(mcFbo);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_ALPHA_TEST);
        GL11.glViewport(0, 0, mcFbo == null ? Minecraft.getMinecraft().displayWidth : mcFbo.framebufferWidth,
                mcFbo == null ? Minecraft.getMinecraft().displayHeight : mcFbo.framebufferHeight);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.transmittance);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        int prevTex2 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.multiScatter);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(program);
        uniforms.set(program, frame, planet, params);
        ShaderUtils.set1i(program, "u_transmittanceLUT", 1);
        ShaderUtils.set1i(program, "u_multiScatterLUT", 2);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex2);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex1);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        state.restore();
    }

    public static void setCommonUniforms(int program, SpaceRenderContext frame, PlanetRenderContext planet,
                                         AtmosphereParams params) {
        float angularRadiusRad = (float) Math.toRadians(planet.bodyData.angularSizeDeg / 2.0);
        float sinAngular = (float) Math.sin(angularRadiusRad);
        float centerDistKm = sinAngular > 0.0001f ? params.bottomRadiusKm / sinAngular : params.bottomRadiusKm;
        float centerLen = (float) planet.hostCenterRender.length();
        float scale = centerLen > 0.0001f ? centerDistKm / centerLen : 0.0f;
        float[] planetPosKm = new float[] {
                (float) planet.hostCenterRender.x * scale,
                (float) planet.hostCenterRender.y * scale,
                (float) planet.hostCenterRender.z * scale
        };
        ShaderUtils.set3f(program, "u_planetPosKm", planetPosKm);
        ShaderUtils.set1f(program, "u_bottomRadiusKm", params.bottomRadiusKm);
        ShaderUtils.set1f(program, "u_topRadiusKm", params.topRadiusKm);
        ShaderUtils.set3f(program, "u_rayleighScattering",
                new float[] { params.rayleighR, params.rayleighG, params.rayleighB });
        ShaderUtils.set1f(program, "u_rayleighDensityExpScale", params.rayleighScaleHeightKm);
        ShaderUtils.set1f(program, "u_mieScattering", params.mieScattering);
        ShaderUtils.set1f(program, "u_mieExtinction", params.mieExtinction);
        ShaderUtils.set1f(program, "u_mieDensityExpScale", params.mieScaleHeightKm);
        ShaderUtils.set1f(program, "u_miePhaseG", params.miePhaseG);
        ShaderUtils.set3f(program, "u_ozoneAbsorption", new float[] { params.ozoneR, params.ozoneG, params.ozoneB });
        ShaderUtils.set1f(program, "u_ozoneLowerKm", params.ozoneLowerKm);
        ShaderUtils.set1f(program, "u_ozonePeakKm", params.ozonePeakKm);
        ShaderUtils.set1f(program, "u_ozoneUpperKm", params.ozoneUpperKm);
        ShaderUtils.set3f(program, "u_groundAlbedo",
                new float[] { params.groundAlbedo, params.groundAlbedo, params.groundAlbedo });
        ShaderUtils.set1f(program, "u_sunIlluminance", params.sunIlluminance);
        ShaderUtils.set1i(program, "u_fromSurface", planet.fromSurface ? 1 : 0);
        setQualityUniforms(program, planet);
        setLightUniforms(program, planet);
    }

    public static void setQualityUniforms(int program, PlanetRenderContext planet) {
        boolean fancy = Minecraft.getMinecraft().gameSettings.fancyGraphics;
        int primarySteps;
        if (planet.fromSurface) {
            primarySteps = fancy ? 40 : 20;
        } else {
            double size = planet.bodyData != null ? planet.bodyData.angularSizeDeg : 1.0;
            if (size < 0.5) {
                primarySteps = 10;
            } else if (size < 2.0) {
                primarySteps = fancy ? 20 : 12;
            } else {
                primarySteps = fancy ? 40 : 20;
            }
        }
        ShaderUtils.set1i(program, "u_primarySteps", primarySteps);
    }

    public static void setLightUniforms(int program, PlanetRenderContext planet) {
        int count = 0;
        float[] dirs = new float[12];
        float[] colors = new float[12];
        float[] intensities = new float[4];
        if (planet.bodyData != null && planet.bodyData.lights != null) {
            for (StarLight light : planet.bodyData.lights) {
                if (count >= 4) break;
                dirs[count * 3] = (float) light.direction.x;
                dirs[count * 3 + 1] = (float) light.direction.y;
                dirs[count * 3 + 2] = (float) light.direction.z;
                colors[count * 3] = (float) light.color.x;
                colors[count * 3 + 1] = (float) light.color.y;
                colors[count * 3 + 2] = (float) light.color.z;
                intensities[count] = light.intensity;
                count++;
            }
        }
        if (count == 0) {
            dirs[0] = 0.0f;
            dirs[1] = 1.0f;
            dirs[2] = 0.0f;
            colors[0] = 1.0f;
            colors[1] = 1.0f;
            colors[2] = 1.0f;
            intensities[0] = 1.0f;
            count = 1;
        }
        ShaderUtils.set1i(program, "u_lightCount", count);
        setVec3Array(program, "u_lightDir", dirs);
        setVec3Array(program, "u_lightColor", colors);
        setFloatArray(program, "u_lightIntensity", intensities, 4);
    }

    private static void setVec3Array(int program, String name, float[] values) {
        int loc = GL20.glGetUniformLocation(program, name);
        if (loc < 0) return;
        FLOAT_BUF_16.clear();
        FLOAT_BUF_16.put(values, 0, 12);
        FLOAT_BUF_16.flip();
        GL20.glUniform3(loc, FLOAT_BUF_16);
    }

    private static void setFloatArray(int program, String name, float[] values, int count) {
        int loc = GL20.glGetUniformLocation(program, name);
        if (loc < 0) return;
        FLOAT_BUF_4.clear();
        FLOAT_BUF_4.put(values, 0, count);
        FLOAT_BUF_4.flip();
        GL20.glUniform1(loc, FLOAT_BUF_4);
    }

    private static void bindFramebuffer(Framebuffer framebuffer) {
        if (framebuffer != null) {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer.framebufferObject);
            GL11.glViewport(0, 0, framebuffer.framebufferWidth, framebuffer.framebufferHeight);
        } else {
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            GL11.glViewport(0, 0, Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
        }
    }

    private static GlState captureState() {
        GlState state = new GlState();
        state.program = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        state.framebuffer = GL11.glGetInteger(GL30.GL_FRAMEBUFFER_BINDING);
        INT_BUF_16.clear();
        GL11.glGetInteger(GL11.GL_VIEWPORT, INT_BUF_16);
        state.viewport0 = INT_BUF_16.get(0);
        state.viewport1 = INT_BUF_16.get(1);
        state.viewport2 = INT_BUF_16.get(2);
        state.viewport3 = INT_BUF_16.get(3);
        state.scissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        state.depth = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        state.blend = GL11.glIsEnabled(GL11.GL_BLEND);
        state.cull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        state.alphaTest = GL11.glIsEnabled(GL11.GL_ALPHA_TEST);
        state.depthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        BYTE_BUF_16.clear();
        GL11.glGetBoolean(GL11.GL_COLOR_WRITEMASK, BYTE_BUF_16);
        state.colorMaskR = BYTE_BUF_16.get(0) != 0;
        state.colorMaskG = BYTE_BUF_16.get(1) != 0;
        state.colorMaskB = BYTE_BUF_16.get(2) != 0;
        state.colorMaskA = BYTE_BUF_16.get(3) != 0;
        state.blendSrc = GL11.glGetInteger(GL11.GL_BLEND_SRC);
        state.blendDst = GL11.glGetInteger(GL11.GL_BLEND_DST);
        state.activeTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        return state;
    }

    private static final class GlState {

        int program;
        int framebuffer;
        int viewport0;
        int viewport1;
        int viewport2;
        int viewport3;
        boolean scissor;
        boolean depth;
        boolean blend;
        boolean cull;
        boolean alphaTest;
        boolean depthMask;
        boolean colorMaskR;
        boolean colorMaskG;
        boolean colorMaskB;
        boolean colorMaskA;
        int blendSrc;
        int blendDst;
        int activeTexture;

        private void restore() {
            GL20.glUseProgram(program);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
            GL11.glViewport(viewport0, viewport1, viewport2, viewport3);
            setEnabled(GL11.GL_SCISSOR_TEST, scissor);
            setEnabled(GL11.GL_DEPTH_TEST, depth);
            setEnabled(GL11.GL_BLEND, blend);
            setEnabled(GL11.GL_CULL_FACE, cull);
            setEnabled(GL11.GL_ALPHA_TEST, alphaTest);
            GL11.glDepthMask(depthMask);
            GL11.glColorMask(colorMaskR, colorMaskG, colorMaskB, colorMaskA);
            GL11.glBlendFunc(blendSrc, blendDst);
            GL13.glActiveTexture(activeTexture);
        }

        private static void setEnabled(int cap, boolean enabled) {
            if (enabled) {
                GL11.glEnable(cap);
            } else {
                GL11.glDisable(cap);
            }
        }
    }
}
