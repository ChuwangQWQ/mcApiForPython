package com.pycraft.client.data;

import com.mojang.blaze3d.platform.InputConstants;
import com.pycraft.client.input.KeyNames;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class InputReader {
    private InputReader() {
    }

    public static JsonObject read(JsonObject args) {
        JsonObject result = new JsonObject();
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        JsonArray mouseButtons = new JsonArray();
        JsonArray mouseLabels = new JsonArray();
        for (int button = 0; button <= 7; button++) {
            if (GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), button) == GLFW.GLFW_PRESS) {
                mouseButtons.add(button);
                mouseLabels.add(mouseLabel(button));
            }
        }
        result.add("mouse_buttons", mouseButtons);
        result.add("mouse_labels", mouseLabels);

        JsonArray keys = new JsonArray();
        if (includeKeys(args)) {
            for (int key = 32; key <= 348; key++) {
                if (InputConstants.isKeyDown(minecraft.getWindow(), key)) {
                    String name = KeyNames.fromGlfwCode(key);
                    if (name != null) {
                        keys.add(name);
                    }
                }
            }
        }
        result.add("keys", keys);
        return result;
    }

    private static boolean includeKeys(JsonObject args) {
        if (args == null) {
            return false;
        }
        JsonElement element = args.get("keys");
        return element != null
                && element.isJsonPrimitive()
                && element.getAsJsonPrimitive().isBoolean()
                && element.getAsBoolean();
    }

    private static String mouseLabel(int button) {
        return switch (button) {
            case 0 -> "左键";
            case 1 -> "右键";
            case 2 -> "中键";
            case 3 -> "后侧键";
            case 4 -> "前侧键";
            case 5 -> "鼠标 6";
            case 6 -> "鼠标 7";
            case 7 -> "鼠标 8";
            default -> "鼠标 " + (button + 1);
        };
    }
}
