package supersymmetry.mixins.gaspunk;

import net.minecraft.item.Item;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.event.RegistryEvent;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import ladysnake.gaspunk.init.ModItems;

@Mixin(value = ModItems.class, remap = false)
public class ModItems_RegistryMixin {

    @Inject(method = "addItems", at = @At("HEAD"), remap = false)
    private static void susy$registerMissingItems(RegistryEvent.Register<Item> event, CallbackInfo ci) {
        // Ladylib 2.3 AutoRegistrar initializes in preInit, but RegistryEvent.Register fires before preInit.
        // On this (lwjgl3ify/modern Java) runtime that leaves Gaspunk items unregistered and crashes
        // ClientProxy.postInit when it registers item color handlers.
        register(event, ModItems.ASH, "gaspunk", "ash");
        register(event, ModItems.DIFFUSER, "gaspunk", "diffuser");
        register(event, ModItems.EMPTY_GRENADE, "gaspunk", "empty_grenade");
        register(event, ModItems.GAS_MASK, "gaspunk", "gas_mask");
        register(event, ModItems.GAS_TUBE, "gaspunk", "gas_tube");
        register(event, ModItems.GRENADE, "gaspunk", "grenade");
        register(event, ModItems.SMOKE_POWDER, "gaspunk", "smoke_powder");
        register(event, ModItems.SULFUR, "gaspunk", "sulfur");

        register(event, ladysnake.pathos.item.ModItems.EMPTY_SYRINGE, "pathos", "empty_syringe");
        register(event, ladysnake.pathos.item.ModItems.FILLED_SYRINGE, "pathos", "filled_syringe");
    }

    private static void register(RegistryEvent.Register<Item> event, Item item, String modId, String name) {
        if (item == null) {
            return;
        }
        if (item.getRegistryName() == null) {
            item.setRegistryName(new ResourceLocation(modId, name));
        }
        if (!ForgeRegistries.ITEMS.containsKey(item.getRegistryName())) {
            event.getRegistry().register(item);
        }
    }
}
