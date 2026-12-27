package com.pycraft.client.script;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.Protocol;
import com.pycraft.client.input.RotationController;
import com.pycraft.client.input.VirtualInput;
import com.pycraft.client.render.RenderController;
import com.pycraft.client.script.param.ParamSchema;
import com.pycraft.client.script.param.ParamSchemaParser;
import com.pycraft.client.script.param.ParamValues;
import com.pycraft.client.script.param.SchemaDiff;
import com.pycraft.config.PyScriptConfigStore;
import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

public final class ScriptManager {
    public static final ScriptManager INSTANCE = new ScriptManager();
    private static final Gson GSON = new Gson();

    private final Map<String, ScriptEntry> scripts = new ConcurrentHashMap<>();
    private final PyScriptConfigStore configStore = new PyScriptConfigStore();
    private final ScriptDirectoryWatcher watcher = new ScriptDirectoryWatcher();
    private final AtomicLong revision = new AtomicLong();
    private volatile Path scriptDirectory;
    private volatile List<String> directoryCategories = List.of();

    private ScriptManager() {
    }

    public void scanDirectory(Path gameDirectory) {
        Path directory = BridgeCore.INSTANCE.scriptDirectory();
        if (directory == null) {
            directory = gameDirectory.toAbsolutePath().normalize().resolve("pyscript");
        }
        scriptDirectory = directory.toAbsolutePath().normalize();

        try {
            configStore.load(gameDirectory.toAbsolutePath().normalize().resolve("config"));
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.error("Failed to initialize script parameter config", exception);
        }

        try {
            Files.createDirectories(scriptDirectory);
        } catch (IOException exception) {
            PyCraft.LOGGER.error("Failed to create pyscript directory {}", scriptDirectory, exception);
            return;
        }

        refreshDirectoryCategories();
        Map<String, ScriptEntry> scanned = new ConcurrentHashMap<>();
        try (var files = Files.walk(scriptDirectory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".py"))
                    .filter(path -> !isInfrastructureFile(scriptDirectory, path))
                    .sorted(Comparator.comparing(
                            path -> scriptDirectory.relativize(path).toString(),
                            String.CASE_INSENSITIVE_ORDER))
                    .forEach(path -> {
                        ScriptIdentity identity = scriptIdentity(path);
                        if (identity != null) {
                            scanned.put(
                                    identity.scriptName(),
                                    new ScriptEntry(
                                            identity.scriptName(),
                                            identity.displayName(),
                                            identity.category(),
                                            path));
                        }
                    });
        } catch (IOException exception) {
            PyCraft.LOGGER.error("Failed to scan pyscript directory {}", scriptDirectory, exception);
            return;
        }

        scripts.clear();
        scripts.putAll(scanned);
        for (ScriptEntry entry : scripts.values()) {
            loadInitialSchemaAndValues(entry);
        }

        watcher.start(scriptDirectory);
        revision.incrementAndGet();
        PyCraft.LOGGER.info("Scanned {} scripts in {}", scripts.size(), scriptDirectory);
    }

    private void loadInitialSchemaAndValues(ScriptEntry entry) {
        ParamSchemaParser.Result result = ParamSchemaParser.parse(entry.scriptFile);
        if (result.isValid()) {
            entry.schema = result.schemas();
            entry.schemaError = null;
            entry.params = configStore.loadParams(entry.scriptName, entry.schema);
        } else {
            entry.schema = List.of();
            entry.schemaError = result.error();
            entry.params = new ParamValues();
            PyCraft.LOGGER.warn(
                    "Invalid parameter schema in script '{}': {}",
                    entry.scriptName,
                    result.error());
        }
        entry.enabled = configStore.getEnabled(entry.scriptName);
        entry.paramsDirty = false;
    }

    public void setEnabled(String scriptName, boolean enabled) {
        ScriptEntry entry = scripts.get(scriptName);
        if (entry == null) {
            PyCraft.LOGGER.warn("Cannot update unknown script '{}'", scriptName);
            return;
        }

        entry.enabled = enabled;
        persistEnabled(entry.scriptName, enabled);
        if (enabled) {
            startScript(entry);
        } else {
            stopScript(entry);
        }
    }

    public void saveParams(ScriptEntry entry) {
        if (entry == null || entry.schemaError != null) {
            return;
        }
        entry.params = entry.params.reconcile(entry.schema);
        try {
            configStore.saveParams(entry.scriptName, entry.schema, entry.params);
            configStore.saveEnabled(entry.scriptName, entry.enabled);
            configStore.save();
            if (entry.isRunning()) {
                sendParamsToScript(entry);
            }
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.error("Failed to save parameters for script '{}'", entry.scriptName, exception);
        }
    }

    public void acknowledgeParams(ScriptEntry entry) {
        if (entry != null) {
            entry.paramsDirty = false;
        }
    }

    public void autoStartEnabled() {
        for (ScriptEntry entry : scripts.values()) {
            if (entry.enabled && !entry.isRunning() && entry.schemaError == null) {
                PyCraft.LOGGER.info("Auto-starting enabled script '{}'", entry.scriptName);
                startScript(entry);
            }
        }
    }

    public void onScriptModifiedOrCreated(Path file) {
        ScriptIdentity identity = scriptIdentity(file);
        if (identity == null) {
            return;
        }
        ScriptEntry existing = scripts.get(identity.scriptName());
        if (existing == null) {
            handleNewScript(identity, file);
        } else {
            handleModifiedScript(existing);
        }
    }

    public void onScriptDeleted(Path file) {
        ScriptIdentity identity = scriptIdentity(file);
        if (identity == null) {
            refreshDirectoryCategories();
            return;
        }
        ScriptEntry entry = scripts.remove(identity.scriptName());
        if (entry == null) {
            return;
        }
        if (entry.isRunning()) {
            PyCraft.LOGGER.info("Script '{}' deleted, stopping process", entry.scriptName);
            stopScript(entry);
        }
        refreshDirectoryCategories();
        revision.incrementAndGet();
        PyCraft.LOGGER.info("Script '{}' removed from menu (config preserved)", entry.scriptName);
    }

    public void onDirectoryStructureChanged() {
        refreshDirectoryCategories();

        for (ScriptEntry entry : List.copyOf(scripts.values())) {
            if (!Files.isRegularFile(entry.scriptFile)) {
                onScriptDeleted(entry.scriptFile);
            }
        }

        if (scriptDirectory == null || !Files.isDirectory(scriptDirectory)) {
            revision.incrementAndGet();
            return;
        }
        try (var files = Files.walk(scriptDirectory)) {
            files.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".py"))
                    .filter(path -> !isInfrastructureFile(scriptDirectory, path))
                    .forEach(path -> {
                        ScriptIdentity identity = scriptIdentity(path);
                        if (identity != null && !scripts.containsKey(identity.scriptName())) {
                            handleNewScript(identity, path);
                        }
                    });
        } catch (IOException exception) {
            PyCraft.LOGGER.debug("Directory refresh scan failed for {}: {}", scriptDirectory, exception.getMessage());
        }
        revision.incrementAndGet();
    }

    private void handleNewScript(ScriptIdentity identity, Path file) {
        ScriptEntry entry = new ScriptEntry(
                identity.scriptName(),
                identity.displayName(),
                identity.category(),
                file);
        ParamSchemaParser.Result result = ParamSchemaParser.parse(file);
        if (result.isValid()) {
            entry.schema = result.schemas();
            entry.schemaError = null;
            entry.params = new ParamValues().reconcile(entry.schema);
        } else {
            entry.schema = List.of();
            entry.schemaError = result.error();
            entry.params = new ParamValues();
            PyCraft.LOGGER.warn("Invalid parameter schema in new script '{}': {}", entry.scriptName, result.error());
        }

        // Read historical state for logging/visibility, then force new files off.
        configStore.getEnabled(entry.scriptName);
        entry.enabled = false;
        persistEnabled(entry.scriptName, false);
        scripts.put(entry.scriptName, entry);
        refreshDirectoryCategories();
        revision.incrementAndGet();
        PyCraft.LOGGER.info(
                "New script detected: {} ({} params)",
                entry.scriptName,
                entry.schema.size());
    }

    private void handleModifiedScript(ScriptEntry entry) {
        ParamSchemaParser.Result result = ParamSchemaParser.parse(entry.scriptFile);
        List<ParamSchema> oldSchema = entry.schema;
        ParamValues oldParams = entry.params;
        boolean validSchema = result.isValid();

        if (validSchema) {
            SchemaDiff.Result diff = SchemaDiff.diff(oldSchema, oldParams, result.schemas());
            entry.schema = result.schemas();
            entry.schemaError = null;
            entry.params = diff.newValues();
            entry.paramsDirty = entry.paramsDirty || diff.paramsDirty();
            try {
                configStore.saveParams(entry.scriptName, entry.schema, entry.params);
                configStore.save();
            } catch (RuntimeException exception) {
                PyCraft.LOGGER.error(
                        "Failed to persist reloaded parameters for script '{}'",
                        entry.scriptName,
                        exception);
            }
            if (!diff.reset().isEmpty()) {
                PyCraft.LOGGER.warn(
                        "Script '{}' modified: params reset to default: {}",
                        entry.scriptName,
                        diff.reset());
            }
            if (!diff.removed().isEmpty()) {
                PyCraft.LOGGER.info(
                        "Script '{}' modified: params removed: {}",
                        entry.scriptName,
                        diff.removed());
            }
            if (!diff.added().isEmpty()) {
                PyCraft.LOGGER.info(
                        "Script '{}' modified: params added: {}",
                        entry.scriptName,
                        diff.added());
            }
        } else {
            entry.schemaError = result.error();
            PyCraft.LOGGER.warn(
                    "Script '{}' modified with invalid parameter schema: {}",
                    entry.scriptName,
                    result.error());
        }

        boolean restart = entry.isRunning();
        if (restart) {
            PyCraft.LOGGER.info(
                    "Script '{}' modified while running, restarting with new params",
                    entry.scriptName);
            stopScript(entry);
            if (entry.enabled) {
                startScript(entry);
            }
        }
        revision.incrementAndGet();
    }

    private void startScript(ScriptEntry entry) {
        if (entry.isRunning()) {
            return;
        }
        if (BridgeCore.INSTANCE.startScript(entry.scriptName, entry.params.asMap())) {
            entry.setRunning(true);
            PyCraft.LOGGER.info("Enabled script '{}'", entry.scriptName);
        } else {
            entry.setRunning(false);
            PyCraft.LOGGER.warn("Failed to start script '{}'", entry.scriptName);
        }
    }

    private void stopScript(ScriptEntry entry) {
        entry.setRunning(false);
        cleanupSideEffects(entry.scriptName);
        boolean processStopped = BridgeCore.INSTANCE.stopScript(entry.scriptName);
        PyCraft.LOGGER.info(
                "Disabled script '{}'{}",
                entry.scriptName,
                processStopped ? " and requested immediate process termination" : "");
    }

    public void onConnectionClosed(String scriptName) {
        ScriptEntry entry = scripts.get(scriptName);
        if (entry == null) {
            return;
        }
        entry.setRunning(false);
        cleanupSideEffects(scriptName);
    }

    public void onClientStopping() {
        watcher.stop();
        for (ScriptEntry entry : scripts.values()) {
            entry.setRunning(false);
            cleanupSideEffects(entry.scriptName);
        }
    }

    public void cleanupSideEffects(String scriptName) {
        RenderController.INSTANCE.clearScene(scriptName);
        VirtualInput.clearAll();
        RotationController.INSTANCE.setActive(false);
    }

    private void persistEnabled(String scriptName, boolean enabled) {
        try {
            configStore.saveEnabled(scriptName, enabled);
            configStore.save();
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.error("Failed to save enabled state for script '{}'", scriptName, exception);
        }
    }

    private void refreshDirectoryCategories() {
        Path directory = scriptDirectory;
        if (directory == null || !Files.isDirectory(directory)) {
            directoryCategories = List.of();
            return;
        }
        List<String> categories = new ArrayList<>();
        try (var children = Files.list(directory)) {
            children.filter(Files::isDirectory)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> !name.equals("mineclient"))
                    .filter(name -> !name.equals("__pycache__"))
                    .filter(name -> !name.startsWith("."))
                    .sorted(String.CASE_INSENSITIVE_ORDER)
                    .forEach(categories::add);
        } catch (IOException exception) {
            PyCraft.LOGGER.debug("Failed to refresh script categories in {}: {}", directory, exception.getMessage());
        }
        directoryCategories = List.copyOf(categories);
    }

    private ScriptIdentity scriptIdentity(Path file) {
        Path root = scriptDirectory;
        if (root == null || file == null) {
            return null;
        }
        Path normalized = file.toAbsolutePath().normalize();
        if (!normalized.startsWith(root)
                || (!Files.isRegularFile(normalized) && Files.exists(normalized))
                || !normalized.getFileName().toString().endsWith(".py")
                || isInfrastructureFile(root, normalized)) {
            return null;
        }
        String relativeName = root.relativize(normalized).toString().replace('\\', '/');
        String scriptName = relativeName.substring(0, relativeName.length() - ".py".length());
        int separator = scriptName.indexOf('/');
        String category = separator < 0 ? "" : scriptName.substring(0, separator);
        String displayName = separator < 0 ? scriptName : scriptName.substring(separator + 1);
        return new ScriptIdentity(scriptName, displayName, category);
    }

    private static boolean isInfrastructureFile(Path root, Path path) {
        Path relative = root.relativize(path);
        if (relative.getNameCount() == 1 && relative.getFileName().toString().equals("pycraft_runner.py")) {
            return true;
        }
        for (int index = 0; index < relative.getNameCount() - 1; index++) {
            String segment = relative.getName(index).toString();
            if (segment.equals("mineclient") || segment.equals("__pycache__") || segment.startsWith(".")) {
                return true;
            }
        }
        return false;
    }

    public Collection<ScriptEntry> allScripts() {
        return List.copyOf(scripts.values());
    }

    public ScriptEntry get(String scriptName) {
        return scripts.get(scriptName);
    }

    public Path scriptDirectory() {
        return scriptDirectory;
    }

    public List<String> directoryCategories() {
        return directoryCategories;
    }

    public long revision() {
        return revision.get();
    }

    private void sendParamsToScript(ScriptEntry entry) {
        int sent = 0;
        for (ParamSchema schema : entry.schema) {
            Object value = entry.params.get(schema.name());
            if (value == null) {
                value = schema.defaultValue();
            }
            BridgeCore.INSTANCE.sendTo(
                    entry.scriptName,
                    Protocol.setParam(
                            entry.scriptName,
                            schema.name(),
                            GSON.toJsonTree(value)));
            sent++;
        }
        if (sent > 0) {
            PyCraft.LOGGER.debug(
                    "Sent {} parameter update(s) to running script '{}'",
                    sent,
                    entry.scriptName);
        }
    }

    private record ScriptIdentity(String scriptName, String displayName, String category) {
    }
}
