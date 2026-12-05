package supersymmetry.client.shaders.space.atmosphere;

import java.nio.FloatBuffer;

import net.minecraft.client.Minecraft;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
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
            return AtmosphereParams.earthDefault(data.worldTime);
        }
        return defaultForPlanetoid(planetoid, data.worldTime);
    }

    public static void renderFullscreen(String vertexShader, String fragmentShader,
                                        SpaceRenderContext frame, PlanetRenderContext planet,
                                        UniformSetter uniforms) {
        if (!ShaderManager.shadersAllowed()) return;
        AtmosphereParams params = resolve(planet.bodyData);
        if (params == null || params.alpha <= 0.0f) return;
        int program = ShaderManager.getRawProgram(vertexShader, fragmentShader);
        if (program <= 0) return;
        if (frame.viewMatrix == null || frame.projectionMatrix == null) return;

        GL11.glPushAttrib(GL11.GL_ALL_ATTRIB_BITS);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glColorMask(true, true, true, true);
        GL11.glDisable(GL11.GL_DEPTH_TEST);
        GL11.glDepthMask(false);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glViewport(0, 0, Minecraft.getMinecraft().displayWidth, Minecraft.getMinecraft().displayHeight);
        GL11.glEnable(GL11.GL_BLEND);
        GL11.glBlendFunc(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA);

        GL20.glUseProgram(program);
        uniforms.set(program, frame, planet, params);
        ShaderUtils.drawFullScreenQuad();
        GL20.glUseProgram(0);

        GL11.glPopAttrib();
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

    private static AtmosphereParams defaultForPlanetoid(Planetoid planetoid, double worldTime) {
        float pressureFactor = (float) Math.max(0.0, Math.min(1.0, planetoid.getSurfacePressure() / 101325.0));
        float alpha = 0.35f + 0.5f * pressureFactor;
        float density = 0.25f + 0.5f * pressureFactor;
        float timeSec = (float) (worldTime / 20.0);
        return new AtmosphereParams(
                0.55f, 0.7f, 0.95f,
                1.0f, 1.0f, 1.0f,
                0.0f, 0.0f,
                alpha, density, 0,
                timeSec, 0.0f, 0.0f,
                0,
                -1.0f, 0,
                0.0f, 0.0f);
    }
}
