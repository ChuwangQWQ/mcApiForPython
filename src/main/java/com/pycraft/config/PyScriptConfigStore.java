package com.pycraft.config;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.file.CommentedFileConfig;
import com.pycraft.PyCraft;
import com.pycraft.client.script.param.ParamSchema;
import com.pycraft.client.script.param.ParamValues;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class PyScriptConfigStore {
    private volatile CommentedFileConfig config;
    private volatile Path configFile;

    public void load(Path configDirectory) {
        configFile = configDirectory.toAbsolutePath().normalize()
                .resolve("pycraft")
                .resolve("pyscript_params.toml");
        try {
            Files.createDirectories(configFile.getParent());
        } catch (IOException exception) {
            throw new RuntimeException("Failed to create config directory " + configFile.getParent(), exception);
        }

        CommentedFileConfig loaded = newConfig();
        try {
            loaded.load();
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.error(
                    "Failed to read {}; parameter values will use defaults until saved",
                    configFile,
                    exception);
            loaded.close();
            loaded = newConfig();
        }
        config = loaded;
    }

    public void save() {
        CommentedFileConfig current = config;
        if (current != null) {
            current.save();
        }
    }

    public boolean getEnabled(String script) {
        CommentedFileConfig current = config;
        return current != null
                && current.getOrElse(List.of("scripts", script, "enabled"), false);
    }

    public ParamValues loadParams(String script, List<ParamSchema> schemas) {
        Map<String, Object> raw = new LinkedHashMap<>();
        CommentedFileConfig current = config;
        if (current != null) {
            for (ParamSchema schema : schemas) {
                Object value = current.get(List.of("scripts", script, "params", schema.name()));
                if (value != null) {
                    raw.put(schema.name(), value);
                }
            }
        }
        return new ParamValues(raw).reconcile(schemas);
    }

    public void saveParams(String script, List<ParamSchema> schemas, ParamValues params) {
        CommentedFileConfig current = requireConfig();
        List<String> paramsPath = List.of("scripts", script, "params");
        Object existing = current.get(paramsPath);
        if (existing instanceof UnmodifiableConfig nested) {
            for (String key : new ArrayList<>(nested.valueMap().keySet())) {
                current.remove(List.of("scripts", script, "params", key));
            }
        } else if (existing instanceof Map<?, ?> map) {
            for (Object key : new ArrayList<>(map.keySet())) {
                current.remove(List.of("scripts", script, "params", key.toString()));
            }
        } else if (existing != null) {
            current.remove(paramsPath);
        }

        for (ParamSchema schema : schemas) {
            Object value = params.get(schema.name());
            if (value == null) {
                value = schema.defaultValue();
            }
            current.set(
                    List.of("scripts", script, "params", schema.name()),
                    schema.validate(value));
        }
    }

    public void saveEnabled(String script, boolean enabled) {
        requireConfig().set(List.of("scripts", script, "enabled"), enabled);
    }

    public Path configFile() {
        return configFile;
    }

    private CommentedFileConfig requireConfig() {
        CommentedFileConfig current = config;
        if (current == null) {
            throw new IllegalStateException("Parameter config has not been loaded");
        }
        return current;
    }

    private CommentedFileConfig newConfig() {
        return CommentedFileConfig.builder(configFile)
                .sync()
                .preserveInsertionOrder()
                .build();
    }
}
