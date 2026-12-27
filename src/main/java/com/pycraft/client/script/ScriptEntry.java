package com.pycraft.client.script;

import com.pycraft.client.script.param.ParamSchema;
import com.pycraft.client.script.param.ParamValues;
import java.nio.file.Path;
import java.util.List;

public final class ScriptEntry {
    public final String scriptName;
    public final String displayName;
    public final String category;
    public final Path scriptFile;
    public volatile boolean enabled;
    public volatile List<ParamSchema> schema = List.of();
    public volatile ParamValues params = new ParamValues();
    public volatile String schemaError;
    public volatile boolean paramsDirty;
    private volatile boolean running;

    ScriptEntry(String scriptName, String displayName, String category, Path scriptFile) {
        this.scriptName = scriptName;
        this.displayName = displayName;
        this.category = category;
        this.scriptFile = scriptFile;
    }

    ScriptEntry(String scriptName, Path scriptFile) {
        this(scriptName, scriptName, "", scriptFile);
    }

    public boolean isRunning() {
        return running;
    }

    void setRunning(boolean running) {
        this.running = running;
    }
}
