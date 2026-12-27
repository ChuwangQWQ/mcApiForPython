package com.pycraft.client.data;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.Objects;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class StateReader {
    private StateReader() {
    }

    /**
     * Reads client state. Call from the Minecraft main thread.
     */
    public static JsonObject read(JsonObject args) {
        String scope = scope(args);
        JsonObject result = new JsonObject();

        switch (scope) {
            case "player" -> result.add("player", PlayerReader.read());
            case "level" -> result.add("level", LevelReader.read(args));
            case "options" -> result.add("options", OptionsReader.read());
            case "screen" -> result.add("screen", ScreenReader.read());
            case "camera" -> result.add("camera", CameraReader.read());
            case "gui" -> result.add("gui", GuiReader.read());
            case "input" -> result.add("input", InputReader.read(args));
            default -> throw new IllegalArgumentException("unknown scope: " + scope);
        }
        return result;
    }

    private static String scope(JsonObject args) {
        if (args == null || !args.has("scope")) {
            return "player";
        }
        JsonElement element = args.get("scope");
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException("scope must be a string");
        }
        String scope = element.getAsString();
        if (scope.isBlank()) {
            throw new IllegalArgumentException("scope must not be empty");
        }
        return scope;
    }

    static double round(double value, int decimals) {
        if (!Double.isFinite(value)) {
            return 0.0;
        }
        double factor = Math.pow(10.0, decimals);
        return Math.round(value * factor) / factor;
    }

    static JsonArray vec3(double x, double y, double z) {
        JsonArray array = new JsonArray();
        array.add(round(x, 3));
        array.add(round(y, 3));
        array.add(round(z, 3));
        return array;
    }

    static JsonObject itemStack(ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }

        JsonObject result = new JsonObject();
        result.addProperty("item", registryName(BuiltInRegistries.ITEM, stack.getItem()));
        result.addProperty("count", stack.getCount());

        Component customName = stack.get(DataComponents.CUSTOM_NAME);
        if (customName != null) {
            result.addProperty("custom_name", customName.getString());
        }
        return result;
    }

    static JsonArray inventoryArray(Inventory inventory) {
        JsonArray result = new JsonArray();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            ItemStack stack = inventory.getItem(slot);
            JsonObject serialized = itemStack(stack);
            if (serialized != null) {
                serialized.addProperty("slot", slot);
                result.add(serialized);
            }
        }
        return result;
    }

    static <T> String registryName(Registry<T> registry, T value) {
        try {
            Identifier identifier = registry.getKey(value);
            return Objects.requireNonNullElse(identifier, Identifier.withDefaultNamespace("unknown")).toString();
        } catch (RuntimeException exception) {
            return "unknown";
        }
    }

    static void addNullable(JsonObject object, String property, JsonElement value) {
        object.add(property, value == null ? JsonNull.INSTANCE : value);
    }

    static double getFiniteDouble(JsonObject object, String field, String context) {
        JsonElement element = object.get(field);
        if (element == null
                || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(context + "." + field + " must be a number");
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value)) {
            throw new IllegalArgumentException(context + "." + field + " must be finite");
        }
        return value;
    }

    static int getExactInt(JsonElement element, String context) {
        if (element == null
                || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(context + " must be an integer");
        }
        try {
            return ((JsonPrimitive) element).getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new IllegalArgumentException(context + " must be an integer");
        }
    }
}
