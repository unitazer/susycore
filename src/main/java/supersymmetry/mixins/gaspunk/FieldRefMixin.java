package supersymmetry.mixins.gaspunk;

import net.minecraft.util.ResourceLocation;
import net.minecraftforge.registries.IForgeRegistryEntry;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(targets = "ladylib.registration.internal.FieldRef", remap = false)
public class FieldRefMixin {

    @Redirect(method = "nameAndGet", at = @At(value = "INVOKE", target = "Lnet/minecraftforge/registries/IForgeRegistryEntry;setRegistryName(Lnet/minecraft/util/ResourceLocation;)Lnet/minecraftforge/registries/IForgeRegistryEntry;"), remap = false)
    private IForgeRegistryEntry susy$skipIfNamed(IForgeRegistryEntry instance, ResourceLocation name) {
        if (instance.getRegistryName() != null) {
            return instance;
        }
        instance.setRegistryName(name);
        return instance;
    }
}
