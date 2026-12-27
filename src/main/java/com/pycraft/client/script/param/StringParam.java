package com.pycraft.client.script.param;

import com.google.gson.JsonObject;

public record StringParam(String name, String defaultValue, int maxLen) implements ParamSchema {
    public StringParam {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        if (defaultValue == null) {
            throw new IllegalArgumentException(name + ": default must not be null");
        }
        if (maxLen < 0) {
            throw new IllegalArgumentException(name + ": max_len must not be negative");
        }
        if (defaultValue.length() > maxLen) {
            throw new IllegalArgumentException(
                    name + ": default length " + defaultValue.length() + " exceeds max " + maxLen);
        }
    }

    @Override
    public String typeName() {
        return "string";
    }

    @Override
    public Object validate(Object raw) {
        if (raw == null) {
            throw new IllegalArgumentException(name + ": value is required");
        }
        if (!(raw instanceof String string)) {
            throw new IllegalArgumentException(
                    name + ": expected string, got " + raw.getClass().getSimpleName());
        }
        if (string.length() > maxLen) {
            throw new IllegalArgumentException(
                    name + ": length " + string.length() + " exceeds max " + maxLen);
        }
        return string;
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        json.addProperty("max_len", maxLen);
        return json;
    }
}
