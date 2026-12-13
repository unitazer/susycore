package supersymmetry.client.shaders.space.atmosphere;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.renderer.GlStateManager;

import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

import supersymmetry.SusyConfig;
import supersymmetry.api.space.render.AtmosphereParams;
import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.util.GlStateSnapshot;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class AtmosphereLuts {

    private static final Map<Key, Entry> CACHE = new HashMap<>();

    private AtmosphereLuts() {}

    public static Entry get(AtmosphereParams params) {
        Key key = key(params);
        Entry entry = CACHE.get(key);
        if (entry != null && entry.valid) return entry;
        if (entry != null) entry.delete();
        entry = build(params);
        if (entry.valid) {
            CACHE.put(key, entry);
        }
        return entry;
    }

    public static void clear() {
        for (Entry entry : CACHE.values()) {
            entry.delete();
        }
        CACHE.clear();
    }

    private static Entry build(AtmosphereParams params) {
        Entry entry = new Entry();
        entry.transmittance = createTexture(SusyConfig.Atmosphere.transmittanceWidth, SusyConfig.Atmosphere.transmittanceHeight);
        entry.multiScatter = createTexture(SusyConfig.Atmosphere.multiScatterSize, SusyConfig.Atmosphere.multiScatterSize);
        boolean okT = renderTransmittance(entry.transmittance, params);
        boolean okM = okT && renderMultiScatter(entry.multiScatter, entry.transmittance, params);
        entry.valid = okT && okM;
        return entry;
    }

    private static int createTexture(int width, int height) {
        return createTexture2D(width, height);
    }

    public static int createTexture2D(int width, int height) {
        int prevTex = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        int tex = GL11.glGenTextures();
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, tex);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL30.GL_RGBA16F, width, height, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
                (ByteBuffer) null);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, prevTex);
        return tex;
    }

    public static int createTexture3D(int width, int height, int depth) {
        int prevTex = GL11.glGetInteger(GL12.GL_TEXTURE_BINDING_3D);
        int tex = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, tex);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_RGBA16F, width, height, depth, 0, GL11.GL_RGBA, GL11.GL_FLOAT,
                (ByteBuffer) null);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, prevTex);
        return tex;
    }

    private static boolean renderTransmittance(int texture, AtmosphereParams params) {
        return renderToTexture(texture, SusyConfig.Atmosphere.transmittanceWidth, SusyConfig.Atmosphere.transmittanceHeight, "lut.vert",
                "atmosphere_transmittance.frag",
                program -> setMediumUniforms(program, params));
    }

    private static boolean renderMultiScatter(int texture, int transmittanceTexture, AtmosphereParams params) {
        return renderToTexture(texture, SusyConfig.Atmosphere.multiScatterSize, SusyConfig.Atmosphere.multiScatterSize, "lut.vert",
                "atmosphere_multiscatter.frag",
                program -> {
                    setMediumUniforms(program, params);
                    GL13.glActiveTexture(GL13.GL_TEXTURE1);
                    GL11.glBindTexture(GL11.GL_TEXTURE_2D, transmittanceTexture);
                    GL13.glActiveTexture(GL13.GL_TEXTURE0);
                    ShaderUtils.set1i(program, "u_transmittanceLUT", 1);
                });
    }

    private static boolean renderToTexture(int texture, int width, int height, String vert, String frag,
                                           ProgramConfigurer configurer) {
        int program = ShaderManager.getRawProgram(vert, frag);
        if (program <= 0) return false;
        try (var _ = GlStateSnapshot.capture()) {
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
            int prevTex1 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            int prevTex0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
            int fbo = GL30.glGenFramebuffers();
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, fbo);
            GL30.glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            if (GL30.glCheckFramebufferStatus(GL30.GL_FRAMEBUFFER) != GL30.GL_FRAMEBUFFER_COMPLETE) {
                GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
                GL30.glDeleteFramebuffers(fbo);
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
                GlStateManager.bindTexture(prevTex1);
                GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
                GlStateManager.bindTexture(prevTex0);
                return false;
            }
            GlStateManager.viewport(0, 0, width, height);
            GL11.glDisable(GL11.GL_SCISSOR_TEST);
            GlStateManager.disableDepth();
            GlStateManager.disableBlend();
            GlStateManager.disableCull();
            GlStateManager.disableAlpha();
            GlStateManager.colorMask(true, true, true, true);
            GL20.glUseProgram(program);
            configurer.configure(program);
            ShaderUtils.drawFullScreenQuad();
            GL20.glUseProgram(0);
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE1);
            GlStateManager.bindTexture(prevTex1);
            GlStateManager.setActiveTexture(GL13.GL_TEXTURE0);
            GlStateManager.bindTexture(prevTex0);
            GL30.glBindFramebuffer(GL30.GL_FRAMEBUFFER, 0);
            GL30.glDeleteFramebuffers(fbo);
            return true;
        }
    }

    private static void setMediumUniforms(int program, AtmosphereParams params) {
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
    }

    private static Key key(AtmosphereParams p) {
        return new Key(new float[] {
                p.bottomRadiusKm, p.topRadiusKm,
                p.rayleighR, p.rayleighG, p.rayleighB, p.rayleighScaleHeightKm,
                p.mieScattering, p.mieExtinction, p.mieScaleHeightKm, p.miePhaseG,
                p.ozoneR, p.ozoneG, p.ozoneB,
                p.ozoneLowerKm, p.ozonePeakKm, p.ozoneUpperKm,
                p.groundAlbedo
        });
    }

    @FunctionalInterface
    private interface ProgramConfigurer {

        void configure(int program);
    }

    public static final class Entry {

        public int transmittance;
        public int multiScatter;
        public boolean valid;

        private void delete() {
            if (transmittance != 0) GL11.glDeleteTextures(transmittance);
            if (multiScatter != 0) GL11.glDeleteTextures(multiScatter);
        }
    }

    private static final class Key {

        private final int[] bits;
        private final int hash;

        private Key(float[] values) {
            this.bits = new int[values.length];
            for (int i = 0; i < values.length; i++) {
                this.bits[i] = Float.floatToIntBits(values[i]);
            }
            this.hash = Arrays.hashCode(this.bits);
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof Key)) return false;
            return Arrays.equals(bits, ((Key) o).bits);
        }

        @Override
        public int hashCode() {
            return hash;
        }
    }
}
