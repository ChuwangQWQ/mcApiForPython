package com.pycraft.client.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

public final class ScreenReader {
    private ScreenReader() {
    }

    public static JsonObject read() {
        JsonObject result = new JsonObject();
        Screen screen = Minecraft.getInstance().screen;
        if (screen == null) {
            result.addProperty("available", false);
            return result;
        }

        result.addProperty("available", true);
        result.addProperty("type", screen.getClass().getName());
        result.addProperty("title", screen.getTitle().getString());

        if (screen instanceof AbstractContainerScreen<?> containerScreen) {
            result.addProperty("is_container", true);
            AbstractContainerMenu menu = containerScreen.getMenu();
            result.addProperty("container_size", menu.slots.size());

            JsonArray slots = new JsonArray();
            for (Slot slot : menu.slots) {
                ItemStack stack = slot.getItem();
                JsonObject serialized = StateReader.itemStack(stack);
                if (serialized != null) {
                    serialized.addProperty("slot", slot.index);
                    serialized.addProperty("x", slot.x);
                    serialized.addProperty("y", slot.y);
                    slots.add(serialized);
                }
            }
            result.add("slots", slots);
        } else {
            result.addProperty("is_container", false);
        }
        return result;
    }
}
