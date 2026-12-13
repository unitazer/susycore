package supersymmetry;

import net.minecraftforge.common.config.Config;

@Config(modid = Supersymmetry.MODID, name = Supersymmetry.MODID + "/" + Supersymmetry.MODID)
public class SusyConfig {

    @Config.Comment({ "Whether or not to disable Long-Distance Item Pipe recipes.", "Default: true" })
    @Config.RequiresMcRestart
    public static boolean disableLdItemPipes = true;

    @Config.Comment({ "Ban certain items from space." })
    @Config.RequiresMcRestart
    public static String[] bannedSpaceItems = {};

    @Config.Comment({ "Minimum sample rate for speaker audio playback in Hz.", "Default: 128" })
    @Config.RangeInt(min = 0)
    public static int speakerMinRate = 128;

    @Config.Comment({ "Maximum sample rate for speaker audio playback in Hz.", "Default: 22050" })
    @Config.RangeInt(min = 1)
    public static int speakerMaxRate = 22050;

    @Config.Comment({ "Maximum duration of a single speaker audio chunk in seconds.", "Default: 2.0" })
    @Config.RangeDouble(min = 0.05)
    public static double speakerMaxDuration = 2.0;

    @Config.Comment({ "Minimum duration of a single speaker audio chunk in seconds.", "Default: 0.03" })
    @Config.RangeDouble(min = 0.0)
    public static double speakerMinDuration = 0.03;

    @Config.Comment({
            "Enable missing model generation. Disable vintage fix and UT fancy missing models for this to work.",
            "Default: false" })
    @Config.RequiresMcRestart
    public static boolean enableMissingModelGen = false;

    // Remove this with Techguns. Techguns particle culling distance. This is a client-side only config, but it is
    // stored in the server config file.
    @Config.Comment({
            "Distance in blocks beyond which Techguns' client-side particles are not drawn.",
            "Techguns draws its whole particle list every frame without distance culling, and its trail effects keep",
            "running after their parent entity leaves the client world, so invisible particles accumulate. This is suboptimal.",
            "0 disables the cull.",
            "Default: 128" })
    @Config.RangeDouble(min = 0.0)
    public static double techgunsParticleCullDistance = 128.0;

    @Config.Comment("Atmosphere rendering settings")
    public static Atmosphere atmosphere = new Atmosphere();

    public static class Atmosphere {

        @Config.Comment({"Transmittance LUT width.", "Default: 256"})
        @Config.RangeInt(min = 16)
        public static int transmittanceWidth = 256;

        @Config.Comment({"Transmittance LUT height.", "Default: 64"})
        @Config.RangeInt(min = 16)
        public static int transmittanceHeight = 64;

        @Config.Comment({"Multi-scatter LUT size.", "Default: 32"})
        @Config.RangeInt(min = 8)
        public static int multiScatterSize = 32;

        @Config.Comment({"Sky-view LUT width.", "Default: 512"})
        @Config.RangeInt(min = 16)
        public static int skyViewWidth = 512;

        @Config.Comment({"Sky-view LUT height.", "Default: 256"})
        @Config.RangeInt(min = 16)
        public static int skyViewHeight = 256;

        @Config.Comment({"Aerial perspective LUT width.", "Default: 96"})
        @Config.RangeInt(min = 8)
        public static int aerialPerspectiveWidth = 96;

        @Config.Comment({"Aerial perspective LUT height.", "Default: 96"})
        @Config.RangeInt(min = 8)
        public static int aerialPerspectiveHeight = 96;

        @Config.Comment({"Aerial perspective LUT depth slices.", "Default: 32"})
        @Config.RangeInt(min = 4)
        public static int aerialPerspectiveDepth = 32;

        @Config.Comment({"Max aerial perspective distance in km.", "Default: 4.0"})
        @Config.RangeDouble(min = 0.1)
        public static double aerialMaxDistanceKm = 4.0;

        @Config.Comment({"Primary raymarch steps for surface (fancy).", "Default: 40"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsSurfaceFancy = 40;

        @Config.Comment({"Primary raymarch steps for surface (fast).", "Default: 20"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsSurfaceFast = 20;

        @Config.Comment({"Primary raymarch steps for tiny bodies (angular size < 0.5).", "Default: 10"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsTiny = 10;

        @Config.Comment({"Primary raymarch steps for small bodies (0.5 <= angular size < 2.0, fancy).", "Default: 20"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsSmallFancy = 20;

        @Config.Comment({"Primary raymarch steps for small bodies (0.5 <= angular size < 2.0, fast).", "Default: 12"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsSmallFast = 12;

        @Config.Comment({"Primary raymarch steps for large bodies (angular size >= 2.0, fancy).", "Default: 40"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsLargeFancy = 20;

        @Config.Comment({"Primary raymarch steps for large bodies (angular size >= 2.0, fast).", "Default: 20"})
        @Config.RangeInt(min = 1)
        public static int primaryStepsLargeFast = 20;

        @Config.Comment({"Angular size threshold for tiny bodies.", "Default: 0.5"})
        @Config.RangeDouble(min = 0.0)
        public static double tinyBodyAngularSizeDeg = 0.5;

        @Config.Comment({"Angular size threshold for small bodies.", "Default: 2.0"})
        @Config.RangeDouble(min = 0.0)
        public static double smallBodyAngularSizeDeg = 2.0;
    }
}
