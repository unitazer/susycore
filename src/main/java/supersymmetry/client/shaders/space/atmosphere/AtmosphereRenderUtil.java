package supersymmetry.client.shaders.space.atmosphere;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;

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

    @FunctionalInterface
    interface UniformSetter {

        void set(int program, SpaceRenderContext frame, PlanetRenderContext planet, AtmosphereParams params);
    }

    private AtmosphereRenderUtil() {}

    public static AtmosphereParams resolve(BodyRenderData data) {
        if (data == null || data.source == null) return null;
        if (!(data.source instanceof Planetoid)) return null;
        Planetoid planetoid = (Planetoid) data.source;
        if (planetoid.getSurfacePressure() <= 0.0) return null;
        String key = planetoid.getTranslationKey();
        if ("susy.earth".equals(key) || "earth".equals(key)) {
            return AtmosphereParams.earth();
        }
        if ("susy.mars".equals(key) || "mars".equals(key)) {
            return AtmosphereParams.mars();
        }
        float pressureFactor = (float) (planetoid.getSurfacePressure() / 101325.0);
        return AtmosphereParams.fromPressure(pressureFactor);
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

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glViewport(0, 0, Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.transmittance);
        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, luts.multiScatter);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL20.glUseProgram(program);
        uniforms.set(program, frame, planet, params);
        ShaderUtils.set1i(program, "u_transmittanceLUT", 1);
        ShaderUtils.set1i(program, "u_multiScatterLUT", 2);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);

        GL13.glActiveTexture(GL13.GL_TEXTURE2);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE1);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);

        GL11.glPopAttrib();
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
}
