package com.pycraft.bridge;

import java.nio.file.Path;

record BridgeSettings(
        Path gameDir,
        String configuredPython,
        Path scriptDir,
        int preferredPort,
        int connectTimeoutMs,
        boolean debugProtocol,
        String autoStartScript) {
}
