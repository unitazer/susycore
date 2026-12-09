package supersymmetry.client.shaders.space.atmosphere;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.math.Vec3d;

import org.lwjgl.opengl.GL11;

import supersymmetry.api.space.BodyRenderData;
import supersymmetry.api.space.Orbit;
import supersymmetry.api.space.Planetoid;
import supersymmetry.api.space.Star;
import supersymmetry.api.space.StarLight;
import supersymmetry.api.space.render.AtmosphereParams;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.util.ShaderUtils;

public final class GroundAtmosphere {

    private static final float PLANET_RADIUS_VIEW = 1000.0F;

    private GroundAtmosphere() {}

    public static boolean isActive() {
        return activeEntry() != null;
    }

    static Context create(float partialTicks) {
        ActiveEntry active = activeEntry();
        if (active == null) return null;

        float[] viewMat = ShaderUtils.getMatrix(GL11.GL_MODELVIEW_MATRIX);
        float[] projMat = ShaderUtils.getMatrix(GL11.GL_PROJECTION_MATRIX);
        if (viewMat == null || projMat == null) return null;

        Minecraft mc = Minecraft.getMinecraft();
        WorldClient world = mc.world;
        double worldTime = world.getWorldTime() + partialTicks;
        Vec3d localUp = mc.player == null ? new Vec3d(0.0D, 1.0D, 0.0D) :
                Orbit.getLocalUp(active.ground, mc.player.posX, mc.player.posZ, worldTime);
        List<StarLight> lights = lights(active.ground, worldTime, localUp);
        Vec3d spinAxisView = active.ground.getRotationAxis() == null ? null :
                Orbit.rotateToLocalFrame(active.ground.getRotationAxis(), localUp);
        BodyRenderData bodyData = new BodyRenderData(worldTime, active.ground, localUp, 0.0D,
                180.0D, active.ground.getRadiusAU(), false, lights, spinAxisView, viewMat, projMat);
        PlanetRenderContext planet = new PlanetRenderContext(bodyData,
                new Vec3d(0.0D, -PLANET_RADIUS_VIEW, 0.0D), PLANET_RADIUS_VIEW, true);
        SpaceRenderContext frame = new SpaceRenderContext(worldTime, viewMat, projMat, localUp);
        return new Context(frame, planet, active.params);
    }

    private static ActiveEntry activeEntry() {
        if (!ShaderManager.shadersAllowed()) return null;
        Minecraft mc = Minecraft.getMinecraft();
        WorldClient world = mc.world;
        if (world == null || world.provider == null) return null;
        Planetoid ground = Planetoid.PLANETOIDS.inverse().get(world.provider.getDimension());
        AtmosphereParams params = AtmosphereRenderUtil.resolve(ground);
        if (params == null) return null;
        return new ActiveEntry(ground, params);
    }

    private static List<StarLight> lights(Planetoid ground, double worldTime, Vec3d localUp) {
        List<StarLight> lights = new ArrayList<>();
        Star primary = ground.findPrimaryStar();
        if (primary != null) {
            Vec3d groundPos = Orbit.computeAbsolutePosition(ground, worldTime);
            Vec3d spinAxis = ground.getRotationAxis();
            double spinAngle = ground.getRotationAngle(worldTime);
            for (Star star : Orbit.findStars(primary)) {
                Vec3d sunRel = Orbit.computeAbsolutePosition(star, worldTime).subtract(groundPos);
                double sunDist = sunRel.length();
                if (sunDist < 1.0E-15D) continue;
                if (spinAxis != null) {
                    sunRel = Orbit.rotateAboutAxis(sunRel, spinAxis, spinAngle);
                }
                Vec3d sunDirView = Orbit.normalizeSafe(Orbit.rotateToLocalFrame(sunRel, localUp));
                float intensity = Orbit.perceivedBrightness(star.getMass() / (sunDist * sunDist));
                lights.add(new StarLight(sunDirView, star.getColor(), intensity));
            }
        }
        if (lights.isEmpty()) {
            lights.add(new StarLight(new Vec3d(0.0D, 1.0D, 0.0D), new Vec3d(1.0D, 1.0D, 1.0D), 1.0F));
        }
        return lights;
    }

    static final class Context {

        final SpaceRenderContext frame;
        final PlanetRenderContext planet;
        final AtmosphereParams params;

        private Context(SpaceRenderContext frame, PlanetRenderContext planet, AtmosphereParams params) {
            this.frame = frame;
            this.planet = planet;
            this.params = params;
        }
    }

    private static final class ActiveEntry {

        final Planetoid ground;
        final AtmosphereParams params;

        private ActiveEntry(Planetoid ground, AtmosphereParams params) {
            this.ground = ground;
            this.params = params;
        }
    }
}
