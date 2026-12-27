package com.pycraft.client.data;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.Window;
import net.minecraft.client.Minecraft;

public final class GuiReader {
    private GuiReader() {
    }

    public static JsonObject read() {
        JsonObject result = new JsonObject();
        Window window = Minecraft.getInstance().getWindow();
        if (window == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.addProperty("gui_width", window.getGuiScaledWidth());
        result.addProperty("gui_height", window.getGuiScaledHeight());
        result.addProperty("gui_scale", window.getGuiScale());
        result.addProperty("screen_width", window.getWidth());
        result.addProperty("screen_height", window.getHeight());
        return result;
    }
}
