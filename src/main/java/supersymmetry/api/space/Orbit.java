package supersymmetry.api.space;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

import supersymmetry.api.util.Quaternion;

public class Orbit {

    public static final double EARTH_RADIUS_AU = 0.0000425;

    private static final int MAX_KEPLER_ITERATIONS = 64;
    private static final double KEPLER_TOLERANCE = 1e-12;

    public final double semiMajorAxisAU;
    public final double eccentricity;
    public final double inclinationRad;
    public final double longitudeOfAscendingNodeRad;
    public final double argumentOfPeriapsisRad;
    public final double meanAnomalyAtEpochRad;
    public final long epochTicks;
    public final long periodTicks;

    public Orbit(double semiMajorAxisAU, double eccentricity, double inclinationRad,
                 double longitudeOfAscendingNodeRad, double argumentOfPeriapsisRad,
                 double meanAnomalyAtEpochRad, long epochTicks, long periodTicks) {
        this.semiMajorAxisAU = semiMajorAxisAU;
        this.eccentricity = eccentricity;
        this.inclinationRad = inclinationRad;
        this.longitudeOfAscendingNodeRad = longitudeOfAscendingNodeRad;
        this.argumentOfPeriapsisRad = argumentOfPeriapsisRad;
        this.meanAnomalyAtEpochRad = meanAnomalyAtEpochRad;
        this.epochTicks = epochTicks;
        this.periodTicks = periodTicks;
    }

    public Orbit(double semiMajorAxisAU, double eccentricity, double inclinationRad,
                 double longitudeOfAscendingNodeRad, double argumentOfPeriapsisRad,
                 double meanAnomalyAtEpochRad, long epochTicks, CelestialObject centralBody) {
        this(semiMajorAxisAU, eccentricity, inclinationRad, longitudeOfAscendingNodeRad, argumentOfPeriapsisRad,
                meanAnomalyAtEpochRad, epochTicks, derivePeriodTicks(semiMajorAxisAU, centralBody));
    }

    public static final double EARTH_YEAR_DAYS = 365.256363004D;
    public static final double MOON_PERIOD_DAYS = 27.321661D;
    public static final double MOON_SEMI_MAJOR_AXIS_AU = 0.00257D;
    private static final double MIN_CENTRAL_MASS = 1.0e-6D;
    public static final double BLOCKS_PER_EARTH_RADIUS = 400000.0D;
    public static final long TICKS_PER_SECOND = 20L;
    public static final long TICKS_PER_DAY = 24L * 60L * 60L * TICKS_PER_SECOND;

    public static long ticksFromDays(double days) {
        return (long) (days * TICKS_PER_DAY);
    }

    public static long ticksFromHours(double hours) {
        return (long) (hours * 60L * 60L * TICKS_PER_SECOND);
    }

    private static long derivePeriodTicks(double semiMajorAxisAU, CelestialObject centralBody) {
        long earthYearTicks = ticksFromDays(EARTH_YEAR_DAYS);
        long moonPeriodTicks = ticksFromDays(MOON_PERIOD_DAYS);
        double a3 = semiMajorAxisAU * semiMajorAxisAU * semiMajorAxisAU;
        double centralMass = Math.max(centralBody.getMass(), MIN_CENTRAL_MASS);
        if (centralBody instanceof Star) {
            return Math.max(1L, Math.round(earthYearTicks * Math.sqrt(a3 / centralMass)));
        }
        double moonA3 = MOON_SEMI_MAJOR_AXIS_AU * MOON_SEMI_MAJOR_AXIS_AU * MOON_SEMI_MAJOR_AXIS_AU;
        return Math.max(1L, Math.round(moonPeriodTicks * Math.sqrt(a3 / (moonA3 * centralMass))));
    }

    public Vec3d computeRelativePosition(double worldTime) {
        double M = meanAnomalyAtEpochRad + 2.0 * Math.PI * (worldTime - epochTicks) / periodTicks;
        M %= 2.0 * Math.PI;

        double E = solveKepler(M, eccentricity);

        double r = semiMajorAxisAU * (1.0 - eccentricity * Math.cos(E));
        double denom = 1.0 - eccentricity * Math.cos(E);
        double cosNu = (Math.cos(E) - eccentricity) / denom;
        double sinNu = Math.sqrt(1.0 - eccentricity * eccentricity) * Math.sin(E) / denom;

        double nu = Math.atan2(sinNu, cosNu);
        double cosWnu = Math.cos(argumentOfPeriapsisRad + nu);
        double sinWnu = Math.sin(argumentOfPeriapsisRad + nu);

        double cosO = Math.cos(longitudeOfAscendingNodeRad);
        double sinO = Math.sin(longitudeOfAscendingNodeRad);
        double cosI = Math.cos(inclinationRad);
        double sinI = Math.sin(inclinationRad);

        double x = r * (cosO * cosWnu - sinO * sinWnu * cosI);
        double z = r * (sinO * cosWnu + cosO * sinWnu * cosI);
        double y = r * sinWnu * sinI;

        return new Vec3d(x, y, z);
    }

    public static Vec3d computeAbsolutePosition(CelestialObject body, double worldTime) {
        if (body.getParentBody() == null) return Vec3d.ZERO;
        Vec3d parentPos = computeAbsolutePosition(body.getParentBody(), worldTime);
        Orbit orbit = CelestialOrbitRegistry.get(body);
        return orbit == null ? parentPos : parentPos.add(orbit.computeRelativePosition(worldTime));
    }

    private static double solveKepler(double M, double e) {
        double E = M;
        for (int i = 0; i < MAX_KEPLER_ITERATIONS; i++) {
            double dE = (E - e * Math.sin(E) - M) / (1.0 - e * Math.cos(E));
            E -= dE;
            if (Math.abs(dE) < KEPLER_TOLERANCE) break;
        }
        return E;
    }

    public Vec3d computeOrbitalNormal() {
        double cosO = Math.cos(longitudeOfAscendingNodeRad);
        double sinO = Math.sin(longitudeOfAscendingNodeRad);
        double cosI = Math.cos(inclinationRad);
        double sinI = Math.sin(inclinationRad);
        return new Vec3d(sinO * sinI, cosI, -cosO * sinI);
    }

    public static Vec3d rotateAboutAxis(Vec3d v, Vec3d axis, double angle) {
        return Quaternion.fromAxisAngle(axis, angle).rotatePoint(v);
    }

    public static Vec3d rotateToLocalFrame(Vec3d v, Vec3d localUp) {
        Vec3d target = new Vec3d(0, 1, 0);
        double cosA = localUp.dotProduct(target);
        double sinA = Math.sqrt(Math.max(0.0, 1.0 - cosA * cosA));
        if (sinA < 1e-12) {
            if (cosA < 0) return new Vec3d(-v.x, -v.y, -v.z);
            return v;
        }
        return Quaternion.fromAxisAngle(localUp.crossProduct(target), Math.acos(cosA)).rotatePoint(v);
    }

    public static Vec3d toViewDir(Vec3d v, Vec3d localUp) {
        return normalizeSafe(rotateToLocalFrame(v, localUp));
    }

    // Vec3d normalize returns 0 when .length is < 0.001, even tho f64 precision is ~15 digits
    // this took 4 hours to debug
    public static Vec3d normalizeSafe(Vec3d v) {
        double len = v.length();
        if (len < 1e-40) return Vec3d.ZERO;
        return v.scale(1.0 / len);
    }

    public static Vec3d surfacePointToLocalUp(double posX, double posZ, double planetRadius) {
        double scale = BLOCKS_PER_EARTH_RADIUS * planetRadius;
        double phi = posX * Math.PI / scale;
        double theta = posZ * Math.PI / scale;

        return new Vec3d(
                Math.sin(theta) * Math.cos(phi),
                Math.cos(theta),
                Math.sin(theta) * Math.sin(phi));
    }

    public static double computeSolarAltitude(CelestialObject ground, Vec3d localUp, double worldTime) {
        Star sun = ground.findPrimaryStar();
        if (sun == null) return Double.NaN;
        Vec3d sunPos = computeAbsolutePosition(sun, worldTime);
        Vec3d groundPos = computeAbsolutePosition(ground, worldTime);
        Vec3d relative = sunPos.subtract(groundPos);
        Vec3d spinAxis = ground.getRotationAxis();
        if (spinAxis != null) {
            relative = rotateAboutAxis(relative, spinAxis, ground.getRotationAngle(worldTime));
        }
        double distAU = relative.length();
        if (distAU < 1e-15) return Double.NaN;
        return relative.dotProduct(localUp) / distAU;
    }

    public static Vec3d getLocalUp(CelestialObject ground, double x, double z, double worldTime) {
        Vec3d up = surfacePointToLocalUp(x, z, ground.getRadius());
        Vec3d axis = ground.getRotationAxis();
        if (axis == null) return up;
        return rotateAboutAxis(up, axis, -ground.getRotationAngle(worldTime));
    }

    public static float getSunBrightness(CelestialObject ground, Vec3d localUp, double worldTime) {
        double solarAltitude = computeSolarAltitude(ground, localUp, worldTime);
        if (Double.isNaN(solarAltitude)) return 0.0f;
        return (float) MathHelper.clamp(solarAltitude * 4.0, 0.0, 1.0);
    }

    public static boolean isEclipse(CelestialObject ground, double worldTime) {
        CelestialObject sun = ground.findPrimaryStar();
        if (sun == null) return false;

        Vec3d sunPos = computeAbsolutePosition(sun, worldTime);
        Vec3d groundPos = computeAbsolutePosition(ground, worldTime);
        Vec3d toSun = sunPos.subtract(groundPos);
        double distToSun = toSun.length();
        if (distToSun < 1e-15) return false;
        Vec3d toSunDir = toSun.scale(1.0 / distToSun);
        double angularRadiusSun = sun.getRadiusAU() / distToSun;

        for (CelestialObject child : ground.getChildBodies()) {
            if (isOccluding(child, groundPos, toSunDir, distToSun, angularRadiusSun, worldTime))
                return true;
        }

        CelestialObject parent = ground.getParentBody();
        if (parent != null && !(parent instanceof Star)) {
            if (isOccluding(parent, groundPos, toSunDir, distToSun, angularRadiusSun, worldTime))
                return true;
        }

        return false;
    }

    private static boolean isOccluding(
                                       CelestialObject occluder,
                                       Vec3d observerPos,
                                       Vec3d toSunDir,
                                       double distToSun,
                                       double angularRadiusSun,
                                       double worldTime) {
        Vec3d oPos = computeAbsolutePosition(occluder, worldTime);
        Vec3d toOccluder = oPos.subtract(observerPos);
        double distToOccluder = toOccluder.length();
        if (distToOccluder < 1e-15) return false;

        double projDist = toOccluder.dotProduct(toSunDir);
        if (projDist <= 0 || projDist >= distToSun) return false;

        Vec3d perp = toOccluder.subtract(toSunDir.scale(projDist));
        double distPerp = perp.length();

        double angularRadiusOccluder = occluder.getRadiusAU() / distToOccluder;
        double angularSeparation = distPerp / distToOccluder;

        return angularSeparation < angularRadiusOccluder + angularRadiusSun;
    }

    public static List<Star> findStars(CelestialObject body) {
        Star primary = body.findPrimaryStar();
        List<Star> stars = new ArrayList<>();
        if (primary == null) return stars;
        stars.add(primary);
        collectChildStars(primary.getParentBody(), stars);
        return stars;
    }

    private static void collectChildStars(CelestialObject system, List<Star> stars) {
        if (system == null) return;
        for (CelestialObject child : system.getChildBodies()) {
            if (child instanceof Star && !stars.contains(child)) {
                stars.add((Star) child);
            }
            collectChildStars(child, stars);
        }
    }

    public static double planetRadiusBlocks(double planetRadiusEarthRadii) {
        return BLOCKS_PER_EARTH_RADIUS * planetRadiusEarthRadii / Math.PI;
    }

    public static double altitudeBlocks(double posY) {
        // TODO use per dimension sea level maybe if thats a thing
        return posY - 64.0;
    }

    public static Vec3d observerPositionAU(CelestialObject ground, double posX, double posY, double posZ,
                                           double worldTime) {
        Vec3d groundPos = computeAbsolutePosition(ground, worldTime);
        Vec3d zenith = getLocalUp(ground, posX, posZ, worldTime);
        double radiusBlocks = planetRadiusBlocks(ground.getRadius());
        double h = Math.max(-radiusBlocks * 0.25, altitudeBlocks(posY));
        double observerRadiusAU = ground.getRadiusAU() * (1.0 + h / radiusBlocks);
        return groundPos.add(zenith.scale(observerRadiusAU));
    }

    public static boolean isEclipsed(CelestialObject ground, Star star, Vec3d observerPos, double worldTime) {
        Vec3d sunPos = computeAbsolutePosition(star, worldTime);
        Vec3d toSun = sunPos.subtract(observerPos);
        double distToSun = toSun.length();
        if (distToSun < 1e-15) return false;
        Vec3d toSunDir = toSun.scale(1.0 / distToSun);
        double angularRadiusSun = star.getRadiusAU() / distToSun;

        for (CelestialObject child : ground.getChildBodies()) {
            if (isOccluding(child, observerPos, toSunDir, distToSun, angularRadiusSun, worldTime))
                return true;
        }

        CelestialObject parent = ground.getParentBody();
        if (parent != null && !(parent instanceof Star)) {
            if (isOccluding(parent, observerPos, toSunDir, distToSun, angularRadiusSun, worldTime))
                return true;
        }

        return false;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = MathHelper.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    public static double solarVisibility(CelestialObject ground, Star star, Vec3d zenith, double altitudeB,
                                         Vec3d observerPos, double worldTime) {
        Vec3d sunPos = computeAbsolutePosition(star, worldTime);
        Vec3d toSun = sunPos.subtract(observerPos);
        double distToSun = toSun.length();
        if (distToSun < 1e-15) return 0.0;
        Vec3d sunDir = toSun.scale(1.0 / distToSun);

        double sinAlt = zenith.dotProduct(sunDir);
        double r = planetRadiusBlocks(ground.getRadius());
        double h = Math.max(0.0, altitudeB);
        double ratio = MathHelper.clamp(r / (r + h), 0.0, 1.0);
        double horizonDip = Math.acos(ratio);
        double sunAngularRadius = star.getRadiusAU() / distToSun;
        double altAngle = Math.asin(MathHelper.clamp(sinAlt, -1.0, 1.0));
        double horizonVisibility = smoothstep(-horizonDip - sunAngularRadius, -horizonDip + sunAngularRadius, altAngle);
        if (horizonVisibility <= 0.0) return 0.0;
        if (isEclipsed(ground, star, observerPos, worldTime)) return 0.0;
        return horizonVisibility;
    }

    // W/m^2
    public static double solarIrradiance(CelestialObject ground, double posX, double posY, double posZ,
                                         double worldTime) {
        List<Star> stars = findStars(ground);
        if (stars.isEmpty()) return 0.0;
        Vec3d zenith = getLocalUp(ground, posX, posZ, worldTime);
        Vec3d observerPos = observerPositionAU(ground, posX, posY, posZ, worldTime);
        double altitudeB = altitudeBlocks(posY);
        double total = 0.0;
        for (Star star : stars) {
            Vec3d sunPos = computeAbsolutePosition(star, worldTime);
            Vec3d toSun = sunPos.subtract(observerPos);
            double distAU = toSun.length();
            if (distAU < 1e-15) continue;
            Vec3d sunDir = toSun.scale(1.0 / distAU);
            double visibility = solarVisibility(ground, star, zenith, altitudeB, observerPos, worldTime);
            if (visibility <= 0.0) continue;
            double luminosityRelative = Math.pow(Math.max(0.0, star.getMass()), 3.5);
            double irradiance = 1361.0 * luminosityRelative / (distAU * distAU);
            double incidence = Math.max(0.0, zenith.dotProduct(sunDir));
            total += irradiance * visibility * incidence;
        }
        return total;
    }

    // W/m^2
    public static double solarIrradianceDirect(CelestialObject ground, double posX, double posY, double posZ,
                                               double worldTime) {
        List<Star> stars = findStars(ground);
        if (stars.isEmpty()) return 0.0;
        Vec3d zenith = getLocalUp(ground, posX, posZ, worldTime);
        Vec3d observerPos = observerPositionAU(ground, posX, posY, posZ, worldTime);
        double altitudeB = altitudeBlocks(posY);
        double total = 0.0;
        for (Star star : stars) {
            Vec3d sunPos = computeAbsolutePosition(star, worldTime);
            Vec3d toSun = sunPos.subtract(observerPos);
            double distAU = toSun.length();
            if (distAU < 1e-15) continue;
            double visibility = solarVisibility(ground, star, zenith, altitudeB, observerPos, worldTime);
            if (visibility <= 0.0) continue;
            double luminosityRelative = Math.pow(Math.max(0.0, star.getMass()), 3.5);
            total += 1361.0 * luminosityRelative / (distAU * distAU) * visibility;
        }
        return total;
    }

    public static float solarBrightnessPerceived(CelestialObject ground, double posX, double posY, double posZ,
                                                 double worldTime) {
        double irradiance = solarIrradianceDirect(ground, posX, posY, posZ, worldTime);
        double normalized = irradiance / 1361.0;
        double compressed = normalized / (normalized + 0.35);
        return (float) MathHelper.clamp(compressed, 0.0, 1.0);
    }
}
