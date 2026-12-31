package com.pycraft.client;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.BundledPythonRuntime;
import com.pycraft.client.script.ScriptManager;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraft.client.Minecraft;

public final class PyCraftReloader {
    private static final AtomicBoolean RELOADING = new AtomicBoolean();

    public static boolean reload(Minecraft minecraft) {
        if (!RELOADING.compareAndSet(false, true)) {
            return false;
        }
        try {
            Path gameDirectory = minecraft.gameDirectory.toPath();
            boolean inWorld = minecraft.player != null && minecraft.level != null;
            PyCraft.LOGGER.info("Reloading PyCraft");

            ScriptManager.INSTANCE.onClientStopping();
            BridgeCore.INSTANCE.stop();
            BundledPythonRuntime.install(gameDirectory);
            BridgeCore.INSTANCE.start();
            ScriptManager.INSTANCE.scanDirectory(gameDirectory);
            if (inWorld && BridgeCore.INSTANCE.isRunning()) {
                ScriptManager.INSTANCE.autoStartEnabled();
            }

            PyCraft.LOGGER.info(
                    "PyCraft reload complete; Bridge listening on 127.0.0.1:{}",
                    BridgeCore.INSTANCE.port());
            return true;
        } catch (RuntimeException exception) {
            PyCraft.LOGGER.error("PyCraft reload failed", exception);
            return false;
        } finally {
            RELOADING.set(false);
        }
    }

    private PyCraftReloader() {
    }
}
