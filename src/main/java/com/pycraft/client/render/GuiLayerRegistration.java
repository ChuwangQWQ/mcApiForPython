package com.pycraft.client.render;

import com.pycraft.PyCraft;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class GuiLayerRegistration {
    private static final Identifier PYTHON_LAYER =
            Identifier.fromNamespaceAndPath(PyCraft.MOD_ID, "python_overlay");

    private GuiLayerRegistration() {
    }

    @SubscribeEvent
    public static void onRegisterGuiLayers(RegisterGuiLayersEvent event) {
        event.registerAboveAll(PYTHON_LAYER, (graphics, deltaTracker) ->
                RenderController.INSTANCE.renderAll(graphics));
    }
}
