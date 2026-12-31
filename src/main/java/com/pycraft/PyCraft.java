package com.pycraft;

import com.pycraft.bridge.BridgeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;

@Mod(PyCraft.MOD_ID)
public class PyCraft {
    public static final String MOD_ID = "pycraft";

    static {
        PyCraftLogging.install();
    }

    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public PyCraft(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, BridgeConfig.SPEC);
    }
}
