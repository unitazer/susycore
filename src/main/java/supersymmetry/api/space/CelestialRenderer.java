package supersymmetry.api.space;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.client.renderer.BufferBuilder;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.client.IRenderHandler;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import org.lwjgl.opengl.GL11;

import supersymmetry.api.space.dimension.WorldProviderSpace;
import supersymmetry.api.space.render.PlanetRenderContext;
import supersymmetry.api.space.render.RingParams;
import supersymmetry.api.space.render.SpaceBodyRenderer;
import supersymmetry.api.space.render.SpaceLayer;
import supersymmetry.api.space.render.SpaceRenderContext;
import supersymmetry.client.shaders.ShaderManager;
import supersymmetry.client.shaders.space.atmosphere.SurfaceAtmosphereLayer;
import supersymmetry.client.shaders.space.ring.RingRenderLayer;
import supersymmetry.client.shaders.util.ShaderUtils;

public class CelestialRenderer extends IRenderHandler {

    private final Map<CelestialObject, SpaceBodyRenderer> renderers = new HashMap<>();
    private final SurfaceAtmosphereLayer surfaceAtmosphereLayer = new SurfaceAtmosphereLayer();
    private final RingRenderLayer ringLayer = new RingRenderLayer();

    public void registerRenderer(CelestialObject body, SpaceBodyRenderer renderer) {
        renderers.put(body, renderer);
    }

    public void registerRenderer(CelestialObject body, SpaceLayer... layers) {
        renderers.put(body, new SpaceBodyRenderer(layers));
    }

    @Override
    @SideOnly(Side.CLIENT)
    public final void render(float partialTicks, WorldClient world, Minecraft mc) {
        ShaderManager.ensureInitialised();

        float[] viewMat = ShaderUtils.getMatrix(GL11.GL_MODELVIEW_MATRIX);
        float[] projMat = ShaderUtils.getMatrix(GL11.GL_PROJECTION_MATRIX);

        // multiply this to make stuff move around faster
        // note that the dimension brightness doesnt depend on this value
        double worldTime = (world.getWorldTime() + partialTicks);// * 500.0;

        int dimId = world.provider.getDimension();
        Planetoid ground = Planetoid.PLANETOIDS.inverse().get(dimId);

        CelestialObject viewerBody;
        Vec3d viewerPos;
        Vec3d localUp;
        Vec3d spinAxis;
        double spinAngle;

        if (ground != null) {
            viewerBody = ground;
            viewerPos = Orbit.computeAbsolutePosition(ground, worldTime);
            localUp = computeLocalUp(mc, ground, worldTime);
            spinAxis = ground.getRotationAxis();
            spinAngle = ground.getRotationAngle(worldTime);
        } else {
            WorldProviderSpace.SpaceConfig spacedim = WorldProviderSpace.get(dimId);
            if (spacedim == null || spacedim.centeredOn == null || spacedim.orbit == null) return;
            viewerBody = spacedim.centeredOn;
            Vec3d centerPos = Orbit.computeAbsolutePosition(viewerBody, worldTime);
            viewerPos = centerPos.add(spacedim.orbit.computeRelativePosition(worldTime));
            Vec3d up = viewerPos.subtract(centerPos);
            if (up.lengthSquared() < 1e-15) return;
            localUp = Orbit.normalizeSafe(up);
            spinAxis = null;
            spinAngle = 0.0;
        }

        Star primary = viewerBody.findPrimaryStar();
        if (primary == null) return;

        List<Star> allStars = findAllStars(primary);

        List<CelestialObject> candidates = collectBodies(ground, primary, allStars);
        if (candidates.isEmpty()) return;

        Map<CelestialObject, Vec3d> positions = computeAllPositions(candidates, worldTime);

        candidates.sort(Comparator.comparingDouble((CelestialObject body) -> positions.get(body)
                .subtract(viewerPos).length()).reversed());

        renderSkyBackground();

        SpaceRenderContext frame = new SpaceRenderContext(worldTime, viewMat, projMat, localUp);

        GlStateManager.disableFog();
        GlStateManager.disableLighting();
        GlStateManager.disableAlpha();
        GlStateManager.disableCull();
        GlStateManager.cullFace(GlStateManager.CullFace.FRONT);
        GlStateManager.enableCull();
        GlStateManager.disableDepth();
        GlStateManager.depthMask(false);
        GlStateManager.enableTexture2D();
        GlStateManager.enableBlend();
        GlStateManager.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);

        BodyRenderData surfaceData = null;
        PlanetRenderContext groundContext = null;
        RingParams groundRingParams = null;
        if (ground != null) {
            List<StarLight> groundLights = new ArrayList<>();
            for (Star star : allStars) {
                Vec3d sunRel = Orbit.computeAbsolutePosition(star, worldTime)
                        .subtract(Orbit.computeAbsolutePosition(ground, worldTime));
                double sunDist = sunRel.length();
                if (sunDist < 1e-15) continue;
                if (spinAxis != null) sunRel = Orbit.rotateAboutAxis(sunRel, spinAxis, spinAngle);
                Vec3d sunDirView = Orbit.normalizeSafe(Orbit.rotateToLocalFrame(sunRel, localUp));
                float intensity = (float) Math.min(1.0, star.getMass() / (sunDist * sunDist));
                groundLights.add(new StarLight(sunDirView, star.getColor(), intensity));
            }

            Vec3d groundSpinAxisView = ground.getRotationAxis();
            if (groundSpinAxisView != null) {
                groundSpinAxisView = Orbit.rotateToLocalFrame(groundSpinAxisView, localUp);
            }

            surfaceData = new BodyRenderData(worldTime, ground, new Vec3d(0, 1, 0), 0.0,
                    180.0, ground.getRadiusAU(), false, groundLights, groundSpinAxisView, viewMat, projMat);

            float planetRadiusView = 1000.0f;
            Vec3d hostCenterRender = new Vec3d(0, -planetRadiusView, 0);
            groundContext = new PlanetRenderContext(surfaceData, hostCenterRender,
                    planetRadiusView, true);
            groundRingParams = ground.getRingParams();
        }

        for (CelestialObject body : candidates) {
            if (body == ground) continue;

            SpaceBodyRenderer renderer = renderers.get(body);
            if (renderer == null) continue;

            Vec3d bodyPos = positions.get(body);
            Vec3d rawRelative = bodyPos.subtract(viewerPos);
            double distAU = rawRelative.length();
            if (distAU < 1e-15) continue;

            Vec3d relative = spinAxis != null ? Orbit.rotateAboutAxis(rawRelative, spinAxis, spinAngle) : rawRelative;
            Vec3d mcDir = Orbit.normalizeSafe(Orbit.rotateToLocalFrame(relative, localUp));
            if (mcDir.lengthSquared() < 1e-12) continue;

            double bodyRadiusAU = body.getRadiusAU();
            RingParams ringParams = body.getRingParams();
            double cullRadiusAU = bodyRadiusAU;
            if (ringParams != null) {
                cullRadiusAU = Math.max(cullRadiusAU, bodyRadiusAU * ringParams.outerRadius);
            }
            double cullScale = (body instanceof Star) ? 25.0 : 1.15;
            cullRadiusAU *= cullScale;
            double angularRatio = Math.min(1.0, bodyRadiusAU / distAU);
            double angularSizeDeg = Math.toDegrees(2.0 * Math.asin(angularRatio));
            double cullAngularRatio = Math.min(1.0, cullRadiusAU / distAU);
            double cullAngularRadiusRad = Math.asin(cullAngularRatio);
            double pixelRadius = Math.tan(cullAngularRadiusRad) * Math.abs(projMat[5]) * mc.displayHeight * 0.5;
            if (pixelRadius < 0.6) continue;
            if (isBehindCamera(mcDir, viewMat, cullAngularRadiusRad)) continue;
            if (!(body instanceof Star) && isOccludedBySphere(viewerPos, rawRelative, body, positions, candidates))
                continue;

            Vec3d bodySpinAxis = body.getRotationAxis();
            if (bodySpinAxis != null) {
                if (spinAxis != null) bodySpinAxis = Orbit.rotateAboutAxis(bodySpinAxis, spinAxis, spinAngle);
                bodySpinAxis = Orbit.rotateToLocalFrame(bodySpinAxis, localUp);
            }

            List<StarLight> lights = computeLights(allStars, body, bodyPos, positions, localUp, spinAxis,
                    spinAngle);

            BodyRenderData data = new BodyRenderData(worldTime, body, mcDir, distAU, angularSizeDeg,
                    bodyRadiusAU, body == primary, lights, bodySpinAxis, viewMat, projMat);

            Vec3d hostCenterRender = new Vec3d(mcDir.x * 100f, mcDir.y * 100f, mcDir.z * 100f);
            float hostRadiusRender = (float) (100f * Math.sin(Math.toRadians(angularSizeDeg / 2.0)));
            PlanetRenderContext planet = new PlanetRenderContext(data, hostCenterRender, hostRadiusRender, false);
            if (ringParams != null) {
                ringLayer.renderBack(frame, planet, ringParams);
            }
            renderer.render(frame, planet);
            if (ringParams != null) {
                ringLayer.renderFront(frame, planet, ringParams);
            }

            if (!body.getFeatures().isEmpty()) {
                for (CelestialFeature feature : body.getFeatures()) {
                    feature.render(data, hostCenterRender, hostRadiusRender, false, localUp);
                }
            }
        }

        if (ground != null) {
            if (groundRingParams != null) {
                ringLayer.renderBack(frame, groundContext, groundRingParams);
            }
            surfaceAtmosphereLayer.render(frame, groundContext);
            if (groundRingParams != null) {
                ringLayer.renderFront(frame, groundContext, groundRingParams);
            }

            if (!ground.getFeatures().isEmpty()) {
                for (CelestialFeature feature : ground.getFeatures()) {
                    float planetRadiusView = 1000.0f;
                    Vec3d hostCenterRender = new Vec3d(0, -planetRadiusView, 0);
                    feature.render(surfaceData, hostCenterRender, planetRadiusView, true, localUp);
                }
            }
        }

        GlStateManager.cullFace(GlStateManager.CullFace.BACK);
        GlStateManager.disableBlend();
        GlStateManager.enableDepth();
        GlStateManager.depthMask(true);
        GlStateManager.enableCull();
        GlStateManager.enableAlpha();
        GlStateManager.enableTexture2D();
        GlStateManager.enableFog();
        GlStateManager.enableLighting();
    }

    private void renderSkyBackground() {
        boolean blendEnabled = GL11.glIsEnabled(GL11.GL_BLEND);
        GlStateManager.disableTexture2D();
        GlStateManager.disableBlend();
        GlStateManager.disableCull();
        GlStateManager.color(0.0f, 0.0f, 0.0f, 1.0f);

        Tessellator tess = Tessellator.getInstance();
        BufferBuilder buf = tess.getBuffer();

        GlStateManager.depthMask(false);

        buf.begin(GL11.GL_QUADS, DefaultVertexFormats.POSITION);

        buf.pos(-100, -100, -100).endVertex();
        buf.pos(-100, -100, 100).endVertex();
        buf.pos(100, -100, 100).endVertex();
        buf.pos(100, -100, -100).endVertex();

        buf.pos(-100, 100, 100).endVertex();
        buf.pos(-100, 100, -100).endVertex();
        buf.pos(100, 100, -100).endVertex();
        buf.pos(100, 100, 100).endVertex();

        buf.pos(-100, -100, -100).endVertex();
        buf.pos(-100, 100, -100).endVertex();
        buf.pos(100, 100, -100).endVertex();
        buf.pos(100, -100, -100).endVertex();

        buf.pos(100, -100, -100).endVertex();
        buf.pos(100, 100, -100).endVertex();
        buf.pos(100, 100, 100).endVertex();
        buf.pos(100, -100, 100).endVertex();

        buf.pos(-100, -100, 100).endVertex();
        buf.pos(100, -100, 100).endVertex();
        buf.pos(100, 100, 100).endVertex();
        buf.pos(-100, 100, 100).endVertex();

        buf.pos(-100, -100, -100).endVertex();
        buf.pos(-100, -100, 100).endVertex();
        buf.pos(-100, 100, 100).endVertex();
        buf.pos(-100, 100, -100).endVertex();

        tess.draw();

        GlStateManager.enableCull();
        GlStateManager.depthMask(true);
        GlStateManager.enableTexture2D();
        if (blendEnabled) {
            GlStateManager.enableBlend();
        } else {
            GlStateManager.disableBlend();
        }
        GlStateManager.color(1f, 1f, 1f, 1f);
    }

    private static boolean isBehindCamera(Vec3d dir, float[] viewMat, double angularRadiusRad) {
        double vx = viewMat[0] * dir.x + viewMat[4] * dir.y + viewMat[8] * dir.z;
        double vy = viewMat[1] * dir.x + viewMat[5] * dir.y + viewMat[9] * dir.z;
        double vz = viewMat[2] * dir.x + viewMat[6] * dir.y + viewMat[10] * dir.z;
        double depth = -vz;
        double radius = Math.sqrt(vx * vx + vy * vy + vz * vz) * Math.tan(angularRadiusRad);
        return depth < -radius;
    }

    private List<StarLight> computeLights(List<Star> allStars, CelestialObject target,
                                          Vec3d targetPos, Map<CelestialObject, Vec3d> positions,
                                          Vec3d localUp, Vec3d spinAxis, double spinAngle) {
        List<StarLight> lights = new ArrayList<>();
        for (Star star : allStars) {
            if (star == target) continue;
            Vec3d starPos = positions.get(star);
            if (starPos == null) continue;

            Vec3d starRel = starPos.subtract(targetPos);
            double dist = starRel.length();
            if (dist < 1e-15) continue;

            if (spinAxis != null) starRel = Orbit.rotateAboutAxis(starRel, spinAxis, spinAngle);
            Vec3d lightDir = Orbit.normalizeSafe(Orbit.rotateToLocalFrame(starRel, localUp));
            float intensity = (float) Math.min(1.0, star.getMass() / (dist * dist));

            lights.add(new StarLight(lightDir, star.getColor(), intensity));
        }
        return lights;
    }

    private List<CelestialObject> collectBodies(Planetoid ground, Star primary, List<Star> allStars) {
        List<CelestialObject> bodies = new ArrayList<>();
        for (Star star : allStars) {
            bodies.add(star);
            for (CelestialObject child : star.getChildBodies()) {
                if (child == ground) continue;
                bodies.add(child);
                if (ground == null) {
                    addDescendants(child, bodies);
                }
            }
        }
        if (ground != null) {
            addDescendants(ground, bodies);
        }
        return bodies;
    }

    private static void addDescendants(CelestialObject node, List<CelestialObject> result) {
        for (CelestialObject child : node.getChildBodies()) {
            result.add(child);
            addDescendants(child, result);
        }
    }

    private Map<CelestialObject, Vec3d> computeAllPositions(List<CelestialObject> bodies, double worldTime) {
        Map<CelestialObject, Vec3d> positions = new HashMap<>();
        for (CelestialObject body : bodies) {
            positions.put(body, Orbit.computeAbsolutePosition(body, worldTime));
        }
        return positions;
    }

    private List<Star> findAllStars(Star primary) {
        List<Star> stars = new ArrayList<>();
        stars.add(primary);
        collectChildStars(primary.getParentBody(), stars);
        return stars;
    }

    private void collectChildStars(CelestialObject system, List<Star> stars) {
        if (system == null) return;
        for (CelestialObject child : system.getChildBodies()) {
            if (child instanceof Star && !stars.contains(child)) stars.add((Star) child);
            collectChildStars(child, stars);
        }
    }

    private boolean isOccludedBySphere(Vec3d viewerPos, Vec3d targetRel,
                                       CelestialObject target,
                                       Map<CelestialObject, Vec3d> positions,
                                       List<CelestialObject> bodies) {
        double targetDist = targetRel.length();
        if (targetDist < 1e-15) return false;
        Vec3d targetDir = targetRel.scale(1.0 / targetDist);

        for (CelestialObject other : bodies) {
            if (other == target) continue;

            Vec3d otherRel = positions.get(other).subtract(viewerPos);
            double otherDist = otherRel.length();
            if (otherDist >= targetDist || otherDist < 1e-15) continue;

            double dot = targetDir.dotProduct(otherRel);
            if (dot <= 0) continue;

            double separation = targetDir.crossProduct(otherRel).length();
            if (separation < other.getRadiusAU()) return true;
        }
        return false;
    }

    private Vec3d computeLocalUp(Minecraft mc, Planetoid ground, double worldTime) {
        if (mc.player == null) {
            return new Vec3d(0.0, 1.0, 0.0);
        }
        return Orbit.getLocalUp(ground, mc.player.posX, mc.player.posZ, worldTime);
    }
}
