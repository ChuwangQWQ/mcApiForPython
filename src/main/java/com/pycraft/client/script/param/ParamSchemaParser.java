package com.pycraft.client.script.param;

import com.pycraft.client.input.KeyNames;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ParamSchemaParser {
    private static final String START_MARKER = "# __PARAMS__";
    private static final String END_MARKER = "# __END_PARAMS__";

    public record Result(List<ParamSchema> schemas, String error) {
        public Result {
            schemas = List.copyOf(schemas);
        }

        public boolean isValid() {
            return error == null;
        }
    }

    public static Result parse(Path scriptFile) {
        List<String> lines;
        try {
            lines = Files.readAllLines(scriptFile, StandardCharsets.UTF_8);
        } catch (IOException exception) {
            return new Result(List.of(), "IO error: " + exception.getMessage());
        }

        int start = -1;
        int end = -1;
        for (int index = 0; index < lines.size(); index++) {
            String trimmed = lines.get(index).trim();
            if (trimmed.equals(START_MARKER) && start < 0) {
                start = index;
            } else if (trimmed.equals(END_MARKER) && start >= 0) {
                end = index;
                break;
            }
        }

        if (start < 0) {
            return TypedParamParser.parse(lines);
        }
        if (end < 0) {
            return new Result(List.of(), "unterminated __PARAMS__ block");
        }

        StringBuilder jsonText = new StringBuilder();
        for (int index = start + 1; index < end; index++) {
            String line = lines.get(index);
            String stripped = line.stripLeading();
            if (stripped.startsWith("#")) {
                stripped = stripped.substring(1);
                if (stripped.startsWith(" ")) {
                    stripped = stripped.substring(1);
                }
            }
            jsonText.append(stripped).append('\n');
        }

        final JsonObject root;
        try {
            JsonElement parsed = JsonParser.parseString(jsonText.toString());
            if (!parsed.isJsonObject()) {
                throw new IllegalArgumentException("__PARAMS__ must contain a JSON object");
            }
            root = parsed.getAsJsonObject();
        } catch (RuntimeException exception) {
            return new Result(List.of(), "invalid JSON in __PARAMS__: " + exception.getMessage());
        }

        List<ParamSchema> schemas = new ArrayList<>();
        try {
            for (var entry : root.entrySet()) {
                JsonElement definition = entry.getValue();
                if (!definition.isJsonObject()) {
                    throw new IllegalArgumentException(
                            entry.getKey() + ": parameter definition must be an object");
                }
                schemas.add(parseOne(entry.getKey(), definition.getAsJsonObject()));
            }
        } catch (RuntimeException exception) {
            return new Result(List.of(), "invalid __PARAMS__ schema: " + exception.getMessage());
        }
        return new Result(schemas, null);
    }

    private static ParamSchema parseOne(String name, JsonObject definition) {
        if (name.isBlank()) {
            throw new IllegalArgumentException("parameter name must not be blank");
        }
        String type = requiredElement(definition, name, "type").getAsString();
        JsonElement defaultElement = requiredElement(definition, name, "default");

        return switch (type) {
            case "int" -> new IntParam(
                    name,
                    defaultElement.getAsInt(),
                    optionalInt(definition, name, "min", Integer.MIN_VALUE),
                    optionalInt(definition, name, "max", Integer.MAX_VALUE));
            case "float" -> new FloatParam(
                    name,
                    defaultElement.getAsFloat(),
                    optionalFloat(definition, name, "min", -Float.MAX_VALUE),
                    optionalFloat(definition, name, "max", Float.MAX_VALUE),
                    optionalFloat(definition, name, "precision", 0.01F));
            case "bool" -> new BoolParam(name, defaultElement.getAsBoolean());
            case "string" -> new StringParam(
                    name,
                    defaultElement.getAsString(),
                    optionalInt(definition, name, "max_len", 256));
            case "select" -> new SelectParam(
                    name,
                    defaultElement.getAsString(),
                    requiredStringArray(definition, name, "options"));
            case "key" -> {
                Set<String> allowed = new LinkedHashSet<>();
                JsonElement allowedElement = definition.get("allowed");
                if (allowedElement != null && !allowedElement.isJsonNull()) {
                    if (!allowedElement.isJsonArray()) {
                        throw new IllegalArgumentException(name + ": allowed must be an array");
                    }
                    for (JsonElement element : allowedElement.getAsJsonArray()) {
                        if (!element.isJsonPrimitive()
                                || !element.getAsJsonPrimitive().isString()) {
                            throw new IllegalArgumentException(name + ": allowed keys must be strings");
                        }
                        String normalized = KeyNames.normalize(element.getAsString());
                        if (normalized == null) {
                            throw new IllegalArgumentException(
                                    name + ": unknown allowed key '" + element.getAsString() + "'");
                        }
                        allowed.add(normalized);
                    }
                }
                yield new KeyParam(name, defaultElement.getAsString(), allowed);
            }
            default -> throw new IllegalArgumentException(name + ": unknown param type: " + type);
        };
    }

    private static JsonElement requiredElement(JsonObject object, String name, String field) {
        JsonElement element = object.get(field);
        if (element == null || element.isJsonNull()) {
            throw new IllegalArgumentException(name + ": missing required field '" + field + "'");
        }
        return element;
    }

    private static List<String> requiredStringArray(
            JsonObject object,
            String name,
            String field) {
        JsonElement element = requiredElement(object, name, field);
        if (!element.isJsonArray()) {
            throw new IllegalArgumentException(name + ": " + field + " must be an array");
        }
        List<String> values = new ArrayList<>();
        for (JsonElement item : element.getAsJsonArray()) {
            if (!item.isJsonPrimitive() || !item.getAsJsonPrimitive().isString()) {
                throw new IllegalArgumentException(
                        name + ": " + field + " entries must be strings");
            }
            values.add(item.getAsString());
        }
        return values;
    }

    private static int optionalInt(JsonObject object, String name, String field, int fallback) {
        JsonElement element = object.get(field);
        return element == null || element.isJsonNull() ? fallback : element.getAsInt();
    }

    private static float optionalFloat(
            JsonObject object,
            String name,
            String field,
            float fallback) {
        JsonElement element = object.get(field);
        return element == null || element.isJsonNull() ? fallback : element.getAsFloat();
    }

    private ParamSchemaParser() {
    }
}
