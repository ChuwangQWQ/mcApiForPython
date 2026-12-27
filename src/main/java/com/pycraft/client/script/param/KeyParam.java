package com.pycraft.client.script.param;

import com.pycraft.client.input.KeyNames;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public record KeyParam(String name, String defaultValue, Set<String> allowed)
        implements ParamSchema {

    public KeyParam {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        defaultValue = KeyNames.normalize(defaultValue);
        if (defaultValue == null) {
            throw new IllegalArgumentException(name + ": invalid default key");
        }

        LinkedHashSet<String> normalizedAllowed = new LinkedHashSet<>();
        if (allowed != null) {
            for (String candidate : allowed) {
                String normalized = KeyNames.normalize(candidate);
                if (normalized == null) {
                    throw new IllegalArgumentException(
                            name + ": invalid allowed key '" + candidate + "'");
                }
                normalizedAllowed.add(normalized);
            }
        }
        allowed = Collections.unmodifiableSet(normalizedAllowed);
        if (!allowed.isEmpty() && !allowed.contains(defaultValue)) {
            throw new IllegalArgumentException(
                    name + ": default key '" + defaultValue + "' is not allowed");
        }
    }

    public KeyParam(String name, String defaultValue) {
        this(name, defaultValue, Set.of());
    }

    @Override
    public String typeName() {
        return "key";
    }

    @Override
    public Object validate(Object raw) {
        if (!(raw instanceof String string)) {
            throw new IllegalArgumentException(name + ": expected key name string");
        }
        String normalized = KeyNames.normalize(string);
        if (normalized == null) {
            throw new IllegalArgumentException(name + ": unknown key name: " + string);
        }
        if (!allowed.isEmpty() && !allowed.contains(normalized)) {
            throw new IllegalArgumentException(
                    name + ": key '" + normalized + "' is not allowed");
        }
        return normalized;
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        if (!allowed.isEmpty()) {
            JsonArray array = new JsonArray();
            allowed.forEach(array::add);
            json.add("allowed", array);
        }
        return json;
    }
}
