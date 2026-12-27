package com.pycraft.client;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.client.script.ScriptManager;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class ClientLifecycleEvents {
    private ClientLifecycleEvents() {
    }

    @SubscribeEvent
    public static void onClientStopping(ClientStoppingEvent event) {
        BridgeCore.INSTANCE.stop();
        ScriptManager.INSTANCE.onClientStopping();
    }

    @SubscribeEvent
    public static void onLoggingIn(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.player != null && minecraft.level != null) {
            ScriptManager.INSTANCE.autoStartEnabled();
        }
    }
}
