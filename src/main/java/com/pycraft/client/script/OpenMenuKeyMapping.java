package com.pycraft.client.script;

import com.pycraft.PyCraft;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class OpenMenuKeyMapping {
    public static final KeyMapping.Category CATEGORY =
            new KeyMapping.Category(Identifier.fromNamespaceAndPath(PyCraft.MOD_ID, "scripts"));

    public static final KeyMapping OPEN_MENU = new KeyMapping(
            "key." + PyCraft.MOD_ID + ".open_script_menu",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_P,
            CATEGORY);
    public static final KeyMapping RELOAD_MOD = new KeyMapping(
            "key." + PyCraft.MOD_ID + ".reload_mod",
            InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_F12,
            CATEGORY);

    private OpenMenuKeyMapping() {
    }

    @SubscribeEvent
    public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
        event.registerCategory(CATEGORY);
        event.register(OPEN_MENU);
        event.register(RELOAD_MOD);
    }
}
