package com.pycraft.client.script.param;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SchemaDiff {
    public record Result(
            ParamValues newValues,
            boolean paramsDirty,
            List<String> reset,
            List<String> removed,
            List<String> added) {
        public Result {
            reset = List.copyOf(reset);
            removed = List.copyOf(removed);
            added = List.copyOf(added);
        }
    }

    public static Result diff(
            List<ParamSchema> oldSchema,
            ParamValues oldValues,
            List<ParamSchema> newSchema) {
        Map<String, ParamSchema> oldByName = new HashMap<>();
        for (ParamSchema schema : oldSchema) {
            oldByName.put(schema.name(), schema);
        }
        Map<String, ParamSchema> newByName = new HashMap<>();
        for (ParamSchema schema : newSchema) {
            newByName.put(schema.name(), schema);
        }

        ParamValues next = new ParamValues();
        List<String> reset = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        List<String> added = new ArrayList<>();

        for (ParamSchema newSchemaEntry : newSchema) {
            String name = newSchemaEntry.name();
            ParamSchema oldSchemaEntry = oldByName.get(name);
            if (oldSchemaEntry == null) {
                next.set(name, newSchemaEntry.defaultValue());
                added.add(name);
                continue;
            }

            Object oldValue = oldValues.get(name);
            if (oldValue == null) {
                next.set(name, newSchemaEntry.defaultValue());
                reset.add(name);
                continue;
            }

            Object validated;
            if (oldSchemaEntry.typeName().equals(newSchemaEntry.typeName())) {
                validated = validateOrNull(newSchemaEntry, oldValue);
            } else {
                validated = tryConvert(oldValue, newSchemaEntry);
            }

            if (validated == null) {
                validated = newSchemaEntry.defaultValue();
                reset.add(name);
            }
            next.set(name, validated);
        }

        for (String oldName : oldByName.keySet()) {
            if (!newByName.containsKey(oldName)) {
                removed.add(oldName);
            }
        }

        boolean paramsDirty = !reset.isEmpty() || !removed.isEmpty();
        return new Result(next, paramsDirty, reset, removed, added);
    }

    private static Object tryConvert(Object oldValue, ParamSchema newSchema) {
        Object converted = switch (newSchema) {
            case FloatParam ignored when oldValue instanceof Number number -> number.floatValue();
            case IntParam ignored when oldValue instanceof Number number -> number.intValue();
            case StringParam ignored when oldValue instanceof String string -> string;
            case KeyParam ignored when oldValue instanceof String string -> string;
            case SelectParam ignored when oldValue instanceof String string -> string;
            case BoolParam ignored when oldValue instanceof Boolean bool -> bool;
            default -> oldValue;
        };
        return validateOrNull(newSchema, converted);
    }

    private static Object validateOrNull(ParamSchema schema, Object raw) {
        try {
            return schema.validate(raw);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private SchemaDiff() {
    }
}
