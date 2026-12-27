package com.pycraft.client.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;

public final class OptionsReader {
    private OptionsReader() {
    }

    public static JsonObject read() {
        JsonObject result = new JsonObject();
        Minecraft minecraft = Minecraft.getInstance();
        Options options = minecraft.options;
        if (options == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.addProperty("fov", options.fov().get());
        result.addProperty("sensitivity", StateReader.round(options.sensitivity().get(), 3));
        result.addProperty("render_distance", options.renderDistance().get());
        result.addProperty("gamma", StateReader.round(options.gamma().get(), 2));
        result.addProperty("gui_scale", options.guiScale().get());
        result.addProperty("attack_indicator", options.attackIndicator().get().name());

        JsonArray keyMappings = new JsonArray();
        for (KeyMapping mapping : options.keyMappings) {
            JsonObject key = new JsonObject();
            key.addProperty("name", mapping.getName());
            key.addProperty("bound", mapping.getKey().getName());
            keyMappings.add(key);
        }
        result.add("key_mappings", keyMappings);
        return result;
    }
}
