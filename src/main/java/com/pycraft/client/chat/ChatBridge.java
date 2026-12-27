package com.pycraft.client.chat;

import com.pycraft.PyCraft;
import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.Protocol;
import com.google.gson.JsonObject;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;

@EventBusSubscriber(modid = PyCraft.MOD_ID, value = Dist.CLIENT)
public final class ChatBridge {
    private ChatBridge() {
    }

    @SubscribeEvent
    public static void onChatReceived(ClientChatReceivedEvent event) {
        if (!BridgeCore.INSTANCE.hasConnections()) {
            return;
        }
        if (event instanceof ClientChatReceivedEvent.System system && system.isOverlay()) {
            // ActionBar messages are outside the Step 05 chat scope.
            return;
        }

        Component message = event.getMessage();
        boolean isPlayer = event instanceof ClientChatReceivedEvent.Player;

        JsonObject data = new JsonObject();
        data.addProperty("text", message.getString());
        data.addProperty("is_player", isPlayer);
        data.addProperty("is_system", event.isSystem());
        data.addProperty("timestamp", System.currentTimeMillis());

        if (event instanceof ClientChatReceivedEvent.Player) {
            data.addProperty("sender_uuid", event.getSender().toString());
        }

        BridgeCore.INSTANCE.broadcast(Protocol.event("chat", data));
    }
}
