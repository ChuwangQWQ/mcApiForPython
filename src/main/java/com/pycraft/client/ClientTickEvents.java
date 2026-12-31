package com.pycraft.client;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.Protocol;
import com.pycraft.client.PyCraftReloader;
import com.pycraft.client.input.VirtualInput;
import com.pycraft.client.script.OpenMenuKeyMapping;
import com.pycraft.client.script.PyScriptScreen;
import com.google.gson.JsonObject;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class ClientTickEvents {
    private static final AtomicLong TICK_SEQUENCE = new AtomicLong();

    private ClientTickEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        while (OpenMenuKeyMapping.RELOAD_MOD.consumeClick()) {
            boolean reopenMenu = minecraft.screen instanceof PyScriptScreen;
            if (PyCraftReloader.reload(minecraft) && reopenMenu) {
                minecraft.setScreen(new PyScriptScreen());
            }
        }
        while (OpenMenuKeyMapping.OPEN_MENU.consumeClick()) {
            if (minecraft.screen == null) {
                minecraft.setScreen(new PyScriptScreen());
            }
        }
        VirtualInput.applyClientTick(minecraft);
        if (BridgeCore.INSTANCE.hasConnections()) {
            JsonObject data = new JsonObject();
            data.addProperty("tick", TICK_SEQUENCE.incrementAndGet());
            data.addProperty("timestamp", System.currentTimeMillis());
            BridgeCore.INSTANCE.broadcast(Protocol.event("tick", data));
        }
    }
}
