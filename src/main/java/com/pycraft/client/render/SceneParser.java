package com.pycraft.client.render;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

final class SceneParser {
    private SceneParser() {
    }

    static Scene parseElementByElement(JsonArray elements, java.util.function.BiConsumer<Integer, RuntimeException> logger) {
        List<SceneElement> parsed = new ArrayList<>();
        for (int index = 0; index < elements.size(); index++) {
            JsonElement element = elements.get(index);
            try {
                if (!element.isJsonObject()) {
                    throw new IllegalArgumentException("element must be an object");
                }
                SceneElement sceneElement = parseElement(element.getAsJsonObject());
                if (sceneElement != null) {
                    parsed.add(sceneElement);
                }
            } catch (RuntimeException exception) {
                logger.accept(index, exception);
            }
        }
        return new Scene(parsed);
    }

    private static SceneElement parseElement(JsonObject object) {
        String kind = requiredString(object, "kind").toLowerCase(Locale.ROOT);
        return switch (kind) {
            case "rect" -> new SceneElement.Rect(
                    requiredInt(object, "x"),
                    requiredInt(object, "y"),
                    nonNegative(requiredInt(object, "w"), "w"),
                    nonNegative(requiredInt(object, "h"), "h"),
                    ColorParser.parse(requiredString(object, "color")));
            case "rect_outline", "outline" -> new SceneElement.RectOutline(
                    requiredInt(object, "x"),
                    requiredInt(object, "y"),
                    nonNegative(requiredInt(object, "w"), "w"),
                    nonNegative(requiredInt(object, "h"), "h"),
                    ColorParser.parse(requiredString(object, "color")));
            case "text" -> new SceneElement.Text(
                    requiredInt(object, "x"),
                    requiredInt(object, "y"),
                    requiredString(object, "text"),
                    ColorParser.parse(requiredString(object, "color")),
                    optionalBoolean(object, "shadow", true),
                    textAlign(optionalString(object, "align", "left")));
            case "line" -> parseLine(object);
            case "item" -> parseItem(object);
            case "image" -> parseImage(object);
            case "gradient" -> new SceneElement.Gradient(
                    requiredInt(object, "x"),
                    requiredInt(object, "y"),
                    nonNegative(requiredInt(object, "w"), "w"),
                    nonNegative(requiredInt(object, "h"), "h"),
                    ColorParser.parse(requiredAliasedString(object, "top_color", "color1")),
                    ColorParser.parse(requiredAliasedString(object, "bottom_color", "color2")));
            default -> throw new IllegalArgumentException("unknown element kind: " + kind);
        };
    }

    private static SceneElement parseLine(JsonObject object) {
        int x1 = requiredInt(object, "x1");
        int y1 = requiredInt(object, "y1");
        int x2 = requiredInt(object, "x2");
        int y2 = requiredInt(object, "y2");
        if (x1 != x2 && y1 != y2) {
            throw new IllegalArgumentException("diagonal lines are not supported");
        }
        return new SceneElement.Line(x1, y1, x2, y2, ColorParser.parse(requiredString(object, "color")));
    }

    private static SceneElement parseItem(JsonObject object) {
        Identifier identifier = Identifier.parse(requiredString(object, "item"));
        Optional<Item> item = BuiltInRegistries.ITEM.getOptional(identifier);
        if (item.isEmpty()) {
            throw new IllegalArgumentException("unknown item: " + identifier);
        }
        int count = optionalInt(object, "count", 1);
        if (count < 1 || count > 99) {
            throw new IllegalArgumentException("item count must be between 1 and 99");
        }
        return new SceneElement.Item(
                requiredInt(object, "x"),
                requiredInt(object, "y"),
                new ItemStack(item.get(), count));
    }

    private static SceneElement parseImage(JsonObject object) {
        int width = nonNegative(requiredInt(object, "w"), "w");
        int height = nonNegative(requiredInt(object, "h"), "h");
        int textureWidth = positive(optionalIntAny(object, "texture_width", "textureWidth", width), "texture_width");
        int textureHeight = positive(optionalIntAny(object, "texture_height", "textureHeight", height), "texture_height");
        return new SceneElement.Image(
                requiredInt(object, "x"),
                requiredInt(object, "y"),
                width,
                height,
                Identifier.parse(requiredString(object, "texture")),
                textureWidth,
                textureHeight);
    }

    private static String textAlign(String align) {
        String normalized = align.toLowerCase(Locale.ROOT);
        if (!normalized.equals("left") && !normalized.equals("center") && !normalized.equals("right")) {
            throw new IllegalArgumentException("align must be left, center, or right");
        }
        return normalized;
    }

    private static int nonNegative(int value, String field) {
        if (value < 0) {
            throw new IllegalArgumentException(field + " must be non-negative");
        }
        return value;
    }

    private static int positive(int value, String field) {
        if (value <= 0) {
            throw new IllegalArgumentException(field + " must be positive");
        }
        return value;
    }

    private static String requiredString(JsonObject object, String field) {
        return optionalString(object, field, null);
    }

    private static String requiredAliasedString(JsonObject object, String primary, String fallback) {
        String value = optionalString(object, primary, null);
        return value != null ? value : requiredString(object, fallback);
    }

    private static String optionalString(JsonObject object, String field, String defaultValue) {
        JsonElement element = object.get(field);
        if (element == null) {
            if (defaultValue != null) {
                return defaultValue;
            }
            throw new IllegalArgumentException(field + " is required");
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            throw new IllegalArgumentException(field + " must be a string");
        }
        return element.getAsString();
    }

    private static boolean optionalBoolean(JsonObject object, String field, boolean defaultValue) {
        JsonElement element = object.get(field);
        if (element == null) {
            return defaultValue;
        }
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(field + " must be a boolean");
        }
        return element.getAsBoolean();
    }

    private static int requiredInt(JsonObject object, String field) {
        return exactInt(object.get(field), field);
    }

    private static int optionalInt(JsonObject object, String field, int defaultValue) {
        JsonElement element = object.get(field);
        return element == null ? defaultValue : exactInt(element, field);
    }

    private static int optionalIntAny(
            JsonObject object,
            String primary,
            String fallback,
            int defaultValue) {
        JsonElement element = object.get(primary);
        if (element == null) {
            element = object.get(fallback);
        }
        return element == null ? defaultValue : exactInt(element, primary);
    }

    private static int exactInt(JsonElement element, String field) {
        if (element == null
                || !element.isJsonPrimitive()
                || !element.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
        try {
            return ((JsonPrimitive) element).getAsBigDecimal().intValueExact();
        } catch (ArithmeticException | NumberFormatException exception) {
            throw new IllegalArgumentException(field + " must be an integer");
        }
    }

}
