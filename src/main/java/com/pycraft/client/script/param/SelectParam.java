package com.pycraft.client.script.param;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;

public record SelectParam(String name, String defaultValue, List<String> options)
        implements ParamSchema {

    public SelectParam {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        if (options == null || options.isEmpty()) {
            throw new IllegalArgumentException(name + ": options must not be empty");
        }
        LinkedHashSet<String> unique = new LinkedHashSet<>();
        for (String option : options) {
            if (option == null || option.isBlank()) {
                throw new IllegalArgumentException(name + ": select options must not be blank");
            }
            if (!unique.add(option)) {
                throw new IllegalArgumentException(name + ": duplicate select option: " + option);
            }
        }
        options = Collections.unmodifiableList(new ArrayList<>(unique));
        if (defaultValue == null || !unique.contains(defaultValue)) {
            throw new IllegalArgumentException(
                    name + ": default must be one of the select options: " + defaultValue);
        }
    }

    @Override
    public String typeName() {
        return "select";
    }

    @Override
    public Object validate(Object raw) {
        if (!(raw instanceof String string)) {
            throw new IllegalArgumentException(name + ": expected select option string");
        }
        if (!options.contains(string)) {
            throw new IllegalArgumentException(
                    name + ": value must be one of " + options + ": " + string);
        }
        return string;
    }

    @Override
    public JsonObject toJson() {
        JsonObject json = new JsonObject();
        json.addProperty("name", name);
        json.addProperty("type", typeName());
        json.addProperty("default", defaultValue);
        JsonArray optionArray = new JsonArray();
        options.forEach(optionArray::add);
        json.add("options", optionArray);
        return json;
    }
}
