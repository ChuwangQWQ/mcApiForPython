package com.pycraft.client.script.param;

import com.google.gson.JsonObject;
import java.math.BigDecimal;

public record IntParam(String name, Integer defaultValue, int min, int max) implements ParamSchema {
    public IntParam {
        validateDefinition(name, min, max, defaultValue);
    }

    @Override
    public String typeName() {
        return "int";
    }

    @Override
    public Object validate(Object raw) {
        if (raw == null) {
            throw new IllegalArgumentException(name + ": value is required");
        }
        if (raw instanceof Number number) {
            return checked(number.longValue(), number);
        }
        if (raw instanceof String string) {
            try {
                return checked(Integer.parseInt(string.trim()), null);
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(name + ": not an integer: " + raw, exception);
            }
        }
        throw new IllegalArgumentException(
                name + ": expected int, got " + raw.getClass().getSimpleName());
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        json.addProperty("min", min);
        json.addProperty("max", max);
        return json;
    }

    private int checked(long value, Number source) {
        if (source instanceof Float || source instanceof Double) {
            double floating = source.doubleValue();
            if (!Double.isFinite(floating) || floating != Math.rint(floating)) {
                throw new IllegalArgumentException(name + ": not an integer: " + source);
            }
        } else if (source instanceof BigDecimal decimal
                && decimal.stripTrailingZeros().scale() > 0) {
            throw new IllegalArgumentException(name + ": not an integer: " + source);
        }
        if (value < min || value > max || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE) {
            throw new IllegalArgumentException(
                    name + ": out of range [" + min + ", " + max + "]: " + value);
        }
        return (int) value;
    }

    private static void validateDefinition(String name, int min, int max, int defaultValue) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        if (min > max) {
            throw new IllegalArgumentException(name + ": min must not exceed max");
        }
        if (defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException(
                    name + ": default is outside [" + min + ", " + max + "]: " + defaultValue);
        }
    }
}
