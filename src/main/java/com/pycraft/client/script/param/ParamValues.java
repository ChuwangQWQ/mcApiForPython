package com.pycraft.client.script.param;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ParamValues {
    private final Map<String, Object> values = new LinkedHashMap<>();

    public ParamValues() {
    }

    public ParamValues(Map<String, Object> initial) {
        if (initial != null) {
            values.putAll(initial);
        }
    }

    public synchronized Object get(String name) {
        return values.get(name);
    }

    public synchronized boolean has(String name) {
        return values.containsKey(name);
    }

    public synchronized Map<String, Object> asMap() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(values));
    }

    public synchronized void set(String name, Object value) {
        values.put(name, value);
    }

    public synchronized void remove(String name) {
        values.remove(name);
    }

    public synchronized ParamValues reconcile(List<ParamSchema> schemas) {
        Map<String, Object> reconciled = new LinkedHashMap<>();
        for (ParamSchema schema : schemas) {
            Object current = values.get(schema.name());
            try {
                reconciled.put(
                        schema.name(),
                        current != null ? schema.validate(current) : schema.defaultValue());
            } catch (IllegalArgumentException exception) {
                reconciled.put(schema.name(), schema.defaultValue());
            }
        }
        return new ParamValues(reconciled);
    }

    public synchronized ParamValues copy() {
        return new ParamValues(values);
    }
}
