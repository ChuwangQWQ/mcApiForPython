package com.pycraft.client.script.param;

import com.google.gson.JsonObject;

public record FloatParam(
        String name,
        Float defaultValue,
        float min,
        float max,
        float precision)
        implements ParamSchema {

    public FloatParam {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        if (!Float.isFinite(min) || !Float.isFinite(max) || !Float.isFinite(defaultValue)) {
            throw new IllegalArgumentException(name + ": min, max and default must be finite");
        }
        if (!Float.isFinite(precision) || precision <= 0.0F) {
            throw new IllegalArgumentException(name + ": precision must be greater than zero");
        }
        if (min > max) {
            throw new IllegalArgumentException(name + ": min must not exceed max");
        }
        validatePrecision(name, defaultValue, precision);
        if (defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException(
                    name + ": default is outside [" + min + ", " + max + "]: " + defaultValue);
        }
    }

    @Override
    public String typeName() {
        return "float";
    }

    @Override
    public Object validate(Object raw) {
        float value = parse(raw);
        if (value < min || value > max) {
            throw new IllegalArgumentException(
                    name + ": out of range [" + min + ", " + max + "]: " + value);
        }

        float rounded = validatePrecision(name, value, precision);
        if (rounded < min || rounded > max) {
            throw new IllegalArgumentException(
                    name + ": out of range [" + min + ", " + max + "]: " + rounded);
        }
        return rounded == 0.0F ? 0.0F : rounded;
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        json.addProperty("min", min);
        json.addProperty("max", max);
        json.addProperty("precision", precision);
        return json;
    }

    private float parse(Object raw) {
        if (raw == null) {
            throw new IllegalArgumentException(name + ": value is required");
        }
        float value;
        if (raw instanceof Number number) {
            value = number.floatValue();
        } else if (raw instanceof String string) {
            try {
                value = Float.parseFloat(string.trim());
            } catch (NumberFormatException exception) {
                throw new IllegalArgumentException(name + ": not a float: " + raw, exception);
            }
        } else {
            throw new IllegalArgumentException(
                    name + ": expected float, got " + raw.getClass().getSimpleName());
        }
        if (!Float.isFinite(value)) {
            throw new IllegalArgumentException(name + ": not finite");
        }
        return value;
    }

    private static float validatePrecision(String name, float value, float precision) {
        float ratio = value / precision;
        if (!Float.isFinite(ratio)) {
            throw new IllegalArgumentException(name + ": value or precision is too large");
        }
        float rounded = Math.round(ratio) * precision;
        float tolerance = Math.max(1.0E-6F * precision, 1.0E-6F);
        if (Math.abs(value - rounded) > tolerance) {
            throw new IllegalArgumentException(
                    name + ": not aligned to precision " + precision + ": " + value);
        }
        return rounded;
    }
}
