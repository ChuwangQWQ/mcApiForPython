package com.pycraft.client;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.BundledPythonRuntime;
import com.pycraft.client.script.ScriptManager;
import java.nio.file.Path;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class ClientEvents {
    private ClientEvents() {
    }

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            Path gameDirectory = Minecraft.getInstance().gameDirectory.toPath();
            BundledPythonRuntime.install(gameDirectory);
            BridgeCore.INSTANCE.start();
            ScriptManager.INSTANCE.scanDirectory(gameDirectory);
        });
    }
}
