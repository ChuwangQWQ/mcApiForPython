package com.pycraft.bridge;

import java.nio.file.Path;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class BridgeConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> PYTHON_EXECUTABLE;
    public static final ModConfigSpec.ConfigValue<String> SCRIPT_DIR;
    public static final ModConfigSpec.IntValue CONNECT_TIMEOUT_MS;
    public static final ModConfigSpec.BooleanValue DEBUG_PROTOCOL;
    public static final ModConfigSpec.ConfigValue<String> AUTO_START_SCRIPT;
    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("python");
        PYTHON_EXECUTABLE = BUILDER
                .comment("Python interpreter path. Leave empty to auto-detect.")
                .define("executable", "");
        SCRIPT_DIR = BUILDER
                .comment("Script directory, relative to the game directory.")
                .define("script_dir", "pyscript");
        CONNECT_TIMEOUT_MS = BUILDER
                .comment("Python socket connection timeout in milliseconds.")
                .defineInRange("connect_timeout_ms", 10_000, 100, 120_000);
        BUILDER.pop();

        BUILDER.push("debug");
        DEBUG_PROTOCOL = BUILDER
                .comment("Log all bridge protocol messages with long payloads truncated.")
                .define("protocol", false);
        AUTO_START_SCRIPT = BUILDER
                .comment("Optional script started after BridgeCore starts. Used for Step 02 smoke tests.")
                .define("auto_start_script", "");
        BUILDER.pop();

        SPEC = BUILDER.build();
    }

    private BridgeConfig() {
    }

    static BridgeSettings loadSettings(Path gameDir) {
        Path normalizedGameDir = gameDir.toAbsolutePath().normalize();
        String configuredScriptDir = SCRIPT_DIR.get().trim();
        Path scriptDir = Path.of(configuredScriptDir.isEmpty() ? "pyscript" : configuredScriptDir);
        scriptDir = normalizedGameDir.resolve(scriptDir).normalize();

        return new BridgeSettings(
                normalizedGameDir,
                PYTHON_EXECUTABLE.get().trim(),
                scriptDir,
                CONNECT_TIMEOUT_MS.get(),
                DEBUG_PROTOCOL.get(),
                AUTO_START_SCRIPT.get().trim());
    }
}
