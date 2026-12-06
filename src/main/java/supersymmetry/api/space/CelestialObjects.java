package supersymmetry.api.space;

import net.minecraft.util.ResourceLocation;
import net.minecraft.util.math.Vec3d;
import net.minecraftforge.fml.relauncher.FMLLaunchHandler;
import net.minecraftforge.fml.relauncher.Side;

import supersymmetry.api.image.Cubemap;
import supersymmetry.api.space.render.RingParams;
import supersymmetry.api.space.render.SpaceBodyRenderer;
import supersymmetry.client.shaders.space.CubemapPlanetRenderer;
import supersymmetry.client.shaders.space.SunGlowRenderer;
import supersymmetry.client.shaders.space.atmosphere.AtmosphereDiscLayer;

public class CelestialObjects {

    // Galaxies
    public static Galaxy MILKY_WAY;

    // Star clusters

    // Star systems
    public static StarSystem SOLAR_SYSTEM;

    // Stars
    public static Star SUN;

    // Planetoids
    public static Planetoid EARTH;
    public static Planetoid MOON;
    public static Planetoid MARS;
    public static Planetoid SATURN;

    // Cubemaps
    public static Cubemap SUN_CUBEMAP;
    public static Cubemap EARTH_CUBEMAP;
    public static Cubemap MOON_CUBEMAP;
    public static Cubemap MARS_CUBEMAP;
    public static Cubemap SATURN_CUBEMAP;

    public static CelestialRenderer RENDERER;

    // Earth values (since the other values are relative to it)
    /// kg
    public static final double EARTH_MASS = 5.97217e24;
    /// meters
    public static final double EARTH_RADIUS = 6371000;
    /// seconds
    public static final double EARTH_SIDEREAL_ROTATION_PERIOD = 86164.1;

    public static void init() {
        MILKY_WAY = new Galaxy("milky_way", 1., 0., 0., 0., 0., null, GalaxyType.SPIRAL);

        SOLAR_SYSTEM = new StarSystem("solar_system", 1., 0., 0., 0., 0., MILKY_WAY);

        SUN = new Star("sun", 1., 0., 0., 0., 0., SOLAR_SYSTEM, StarType.G);
        SUN.setRadius(109.2);

        EARTH = new Planetoid("earth", 1., 0., 0., 0., 0., SUN, PlanetType.TERRESTRIAL)
                .setDimension(0)
                .setAtmosphereStats(101325., 0.02896968, 288.15, 1004.68506)
                .setLowOrbitAltitude(300000).setRotationPeriod(1);

        MOON = new Planetoid("moon", 0.0123, 0., 1., 0., 0., EARTH, PlanetType.TERRESTRIAL)
                .setDimension(800).setGrowthPolicy(PlanetGrowthPolicy.ATMOSPHERE_REQUIRED)
                .setLowOrbitAltitude(100000).setRotationPeriod(27.321661).setRadius(0.2724);

        MARS = new Planetoid("mars", 0.107, 0., 0., 0., 0., SUN, PlanetType.TERRESTRIAL)
                .setAtmosphereStats(610., 0.04334, 210.0, 730.0)
                .setLowOrbitAltitude(200000).setRotationPeriod(1.02749125).setRadius(0.532);

        SATURN = new Planetoid("saturn", 95.16, 0., 0., 0., 0., SUN, PlanetType.GAS_GIANT)
                .setRotationPeriod(10.7D / 24.0D).setRadius(9.14);

        SATURN.setRingParams(new RingParams(1.2363, 2.3263,
                new ResourceLocation("susy", "textures/space/saturn_rings_hutchison.png"),
                new Vec3d(1.0, 1.0, 1.0), 1.0f));

        SUN_CUBEMAP = new Cubemap(
                new ResourceLocation("susy", "textures/space/sun/cubemap.png"));
        EARTH_CUBEMAP = new Cubemap(
                new ResourceLocation("susy", "textures/space/earth/cubemap.png"));
        MOON_CUBEMAP = new Cubemap(
                new ResourceLocation("susy", "textures/space/moon/cubemap.png"));
        MARS_CUBEMAP = new Cubemap(
                new ResourceLocation("susy", "textures/space/mars/cubemap.png"));
        SATURN_CUBEMAP = new Cubemap(
                new ResourceLocation("susy", "textures/space/saturn/cubemap.png"));

        long earthYearTicks = Orbit.ticksFromDays(Orbit.EARTH_YEAR_DAYS);
        CelestialOrbitRegistry.register(EARTH, new Orbit(
                1.0, 0.0167086, 0.0, 0.0,
                Math.toRadians(288.1), Math.toRadians(357.5), 0L, earthYearTicks));

        long moonPeriodTicks = Orbit.ticksFromDays(Orbit.MOON_PERIOD_DAYS);
        CelestialOrbitRegistry.register(MOON, new Orbit(
                Orbit.MOON_SEMI_MAJOR_AXIS_AU, 0.0549, Math.toRadians(5.145), Math.toRadians(125.08),
                Math.toRadians(318.06), Math.toRadians(38.34), 0L, moonPeriodTicks));

        long marsYearTicks = Orbit.ticksFromDays(686.980D);
        CelestialOrbitRegistry.register(MARS, new Orbit(
                1.523679, 0.0934, Math.toRadians(1.85), Math.toRadians(49.558),
                Math.toRadians(286.502), Math.toRadians(19.412), 0L, marsYearTicks));

        long saturnYearTicks = Orbit.ticksFromDays(10759.22D);
        CelestialOrbitRegistry.register(SATURN, new Orbit(
                9.537, 0.05415, Math.toRadians(2.485), Math.toRadians(113.665),
                Math.toRadians(339.392), Math.toRadians(317.02), 0L, saturnYearTicks));

        MOON.setRotationAxis(CelestialOrbitRegistry.get(MOON).computeOrbitalNormal())
                .setRotationPeriodTicks(moonPeriodTicks);
        setRotation(EARTH, 23.44, 273.85, Orbit.ticksFromDays(1.0));
        long marsDayTicks = Orbit.ticksFromHours(24.6229D);
        setRotation(MARS, 25.19, 352.89, marsDayTicks);
        long saturnDayTicks = Orbit.ticksFromHours(10.7D);
        setRotation(SATURN, 26.73, 79.53, saturnDayTicks);

        if (FMLLaunchHandler.side() == Side.CLIENT) {
            RENDERER = new CelestialRenderer();
            RENDERER.registerRenderer(SUN, new SunGlowRenderer());
            RENDERER.registerRenderer(EARTH, new SpaceBodyRenderer(
                    new CubemapPlanetRenderer(EARTH_CUBEMAP),
                    new AtmosphereDiscLayer()));
            RENDERER.registerRenderer(MOON, new CubemapPlanetRenderer(MOON_CUBEMAP));
            RENDERER.registerRenderer(MARS, new SpaceBodyRenderer(
                    new CubemapPlanetRenderer(MARS_CUBEMAP),
                    new AtmosphereDiscLayer()));
            RENDERER.registerRenderer(SATURN, new CubemapPlanetRenderer(SATURN_CUBEMAP));
        }
    }

    private static void setRotation(Planetoid body, double obliquityDeg, double northPoleEclipticLonDeg,
                                    long periodTicks) {
        double obliquity = Math.toRadians(obliquityDeg);
        double azimuth = Math.toRadians(northPoleEclipticLonDeg);
        body.setRotationAxis(new Vec3d(
                Math.sin(obliquity) * Math.cos(azimuth),
                Math.cos(obliquity),
                Math.sin(obliquity) * Math.sin(azimuth)))
                .setRotationPeriodTicks(periodTicks);
    }
}
