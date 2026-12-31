package com.pycraft.bridge;

import java.nio.file.Path;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class BridgeConfig {
    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<String> PYTHON_EXECUTABLE;
    public static final ModConfigSpec.ConfigValue<String> SCRIPT_DIR;
    public static final ModConfigSpec.IntValue BRIDGE_PORT;
    public static final ModConfigSpec.IntValue CONNECT_TIMEOUT_MS;
    public static final ModConfigSpec.BooleanValue DEBUG_PROTOCOL;
    public static final ModConfigSpec.ConfigValue<String> AUTO_START_SCRIPT;
    public static final ModConfigSpec.IntValue UI_PANEL_MAX_WIDTH;
    public static final ModConfigSpec.IntValue UI_PANEL_MAX_HEIGHT;
    public static final ModConfigSpec.IntValue UI_SIDEBAR_WIDTH;
    public static final ModConfigSpec.IntValue UI_SIDEBAR_WIDTH_COMPACT;
    public static final ModConfigSpec.IntValue UI_CARD_HEIGHT;
    public static final ModConfigSpec.DoubleValue UI_FONT_SCALE;
    public static final ModConfigSpec.DoubleValue UI_SCALE;
    public static final ModConfigSpec SPEC;

    static {
        BUILDER.push("python");
        PYTHON_EXECUTABLE = BUILDER
                .comment("Python interpreter path. Leave empty to auto-detect.")
                .define("executable", "");
        SCRIPT_DIR = BUILDER
                .comment("Script directory, relative to the game directory.")
                .define("script_dir", "pyscript");
        BRIDGE_PORT = BUILDER
                .comment("Preferred localhost Bridge port. If occupied, an available port is chosen automatically.")
                .defineInRange("bridge_port", 21217, 0, 65_535);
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

        BUILDER.push("ui");
        UI_PANEL_MAX_WIDTH = BUILDER
                .comment("Maximum script menu panel width in physical design pixels.")
                .defineInRange("panel_max_width", 1_320, 480, 1_600);
        UI_PANEL_MAX_HEIGHT = BUILDER
                .comment("Maximum script menu panel height in physical design pixels.")
                .defineInRange("panel_max_height", 960, 320, 1_200);
        UI_SIDEBAR_WIDTH = BUILDER
                .comment("Sidebar width used by the wide script menu.")
                .defineInRange("sidebar_width", 176, 140, 260);
        UI_SIDEBAR_WIDTH_COMPACT = BUILDER
                .comment("Sidebar width used by the compact script menu.")
                .defineInRange("sidebar_width_compact", 150, 120, 220);
        UI_CARD_HEIGHT = BUILDER
                .comment("Height of a collapsed script card in physical design pixels.")
                .defineInRange("card_height", 48, 44, 96);
        UI_FONT_SCALE = BUILDER
                .comment("Text size multiplier for the script menu.")
                .defineInRange("font_scale", 1.0, 0.75, 1.20);
        UI_SCALE = BUILDER
                .comment("Uniform script menu scale. This is independent of Minecraft's GUI Scale.")
                .defineInRange("ui_scale", 1.20, 0.60, 2.00);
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
                BRIDGE_PORT.get(),
                CONNECT_TIMEOUT_MS.get(),
                DEBUG_PROTOCOL.get(),
                AUTO_START_SCRIPT.get().trim());
    }
}
