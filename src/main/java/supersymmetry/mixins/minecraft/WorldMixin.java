package supersymmetry.mixins.minecraft;

import net.minecraft.client.Minecraft;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.minecraft.world.WorldProvider;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import supersymmetry.api.space.Orbit;
import supersymmetry.api.space.Planetoid;
import supersymmetry.api.space.dimension.WorldProviderSpace;
import supersymmetry.common.world.WorldProviderPlanet;

@Mixin(World.class)
public abstract class WorldMixin {

    @Shadow
    @Final
    public WorldProvider provider;

    @Inject(method = "getCelestialAngle", at = @At("HEAD"), cancellable = true)
    private void susy$celestialAngleFollowsSun(float partialTicks, CallbackInfoReturnable<Float> cir) {
        var self = (World) (Object) this;
        var custom = provider instanceof WorldProviderPlanet || provider instanceof WorldProviderSpace ||
                provider.getDimension() == 0;
        if (!self.isRemote || !custom) {
            return;
        }
        float sun;
        if (provider.getDimension() == 0) {
            var mc = Minecraft.getMinecraft();
            if (mc.player == null) {
                return;
            }
            var ground = Planetoid.PLANETOIDS.inverse().get(0);
            if (ground == null) {
                return;
            }
            var worldTime = self.getWorldTime() + partialTicks;
            Vec3d localUp = Orbit.getLocalUp(ground, mc.player.posX, mc.player.posZ, worldTime);
            sun = Orbit.getSunBrightness(ground, localUp, worldTime);
        } else {
            sun = provider.getSunBrightness(partialTicks);
        }
        cir.setReturnValue(0.5F - 0.5F * MathHelper.clamp(sun / 0.05f, 0.0F, 1.0F));
    }
}
