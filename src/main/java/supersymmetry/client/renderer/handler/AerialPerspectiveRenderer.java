package supersymmetry.client.renderer.handler;

import net.minecraftforge.client.event.RenderWorldLastEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;

import supersymmetry.client.shaders.space.atmosphere.AtmosphereRenderUtil;

@SideOnly(Side.CLIENT)
public class AerialPerspectiveRenderer {

    @SubscribeEvent
    public static void onRenderWorldLast(RenderWorldLastEvent event) {
        if (!AtmosphereRenderUtil.shouldApplyWorldAerialPerspective()) return;
        AtmosphereRenderUtil.renderWorldAerialPerspective(event.getPartialTicks());
    }
}
