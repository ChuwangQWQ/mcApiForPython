package com.pycraft.client.script.param;

import com.google.gson.JsonObject;
import java.util.Locale;

public record BoolParam(String name, Boolean defaultValue) implements ParamSchema {
    public BoolParam {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
    }

    @Override
    public String typeName() {
        return "bool";
    }

    @Override
    public Object validate(Object raw) {
        if (raw instanceof Boolean bool) {
            return bool;
        }
        if (raw instanceof String string) {
            String normalized = string.trim().toLowerCase(Locale.ROOT);
            if (normalized.equals("true") || normalized.equals("false")) {
                return Boolean.parseBoolean(normalized);
            }
        }
        throw new IllegalArgumentException(name + ": expected bool, got " + raw);
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        return json;
    }
}
