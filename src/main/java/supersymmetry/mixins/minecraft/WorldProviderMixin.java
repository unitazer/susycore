package supersymmetry.mixins.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.WorldClient;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.WorldProvider;
import net.minecraftforge.client.IRenderHandler;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import supersymmetry.api.space.CelestialObjects;
import supersymmetry.api.space.Orbit;
import supersymmetry.api.space.Planetoid;

@Mixin(WorldProvider.class)
public abstract class WorldProviderMixin {

    private static final IRenderHandler EMPTY_RENDERER = new IRenderHandler() {

        @Override
        public void render(float partialTicks, WorldClient world, Minecraft mc) {}
    };

    @Inject(method = "getSkyRenderer", at = @At("HEAD"), cancellable = true, remap = false)
    private void susy$spaceSkyRenderer(CallbackInfoReturnable<IRenderHandler> cir) {
        if (((WorldProvider) (Object) this).getDimension() == 0) {
            cir.setReturnValue(CelestialObjects.RENDERER);
        }
    }

    @Inject(method = "getCloudRenderer", at = @At("HEAD"), cancellable = true, remap = false)
    private void susy$noClouds(CallbackInfoReturnable<IRenderHandler> cir) {
        if (((WorldProvider) (Object) this).getDimension() == 0) {
            cir.setReturnValue(EMPTY_RENDERER);
        }
    }

    @Inject(method = "getSunBrightness", at = @At("HEAD"), cancellable = true, remap = false)
    private void susy$earthSunBrightness(float partialTicks, CallbackInfoReturnable<Float> cir) {
        susy$earthBrightness(partialTicks, cir);
    }

    @Inject(method = "getSunBrightnessFactor", at = @At("HEAD"), cancellable = true, remap = false)
    private void susy$earthSunBrightnessFactor(float partialTicks, CallbackInfoReturnable<Float> cir) {
        susy$earthBrightness(partialTicks, cir);
    }

    private void susy$earthBrightness(float partialTicks, CallbackInfoReturnable<Float> cir) {
        WorldProvider self = (WorldProvider) (Object) this;
        if (self.getDimension() != 0) return;
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.world == null || !mc.world.isRemote || mc.player == null) return;
        Planetoid ground = Planetoid.PLANETOIDS.inverse().get(0);
        if (ground == null) return;
        double worldTime = mc.world.getWorldTime() + partialTicks;
        Vec3d localUp = Orbit.getLocalUp(ground, mc.player.posX, mc.player.posZ, worldTime);
        cir.setReturnValue(Orbit.getSunBrightness(ground, localUp, worldTime));
    }
}
