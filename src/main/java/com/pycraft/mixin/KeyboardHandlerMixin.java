package com.pycraft.mixin;

import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.Protocol;
import com.pycraft.client.input.InputInjector;
import com.pycraft.client.input.KeyNames;
import com.pycraft.client.input.KeyboardHandlerInvoker;
import com.pycraft.client.input.VirtualInput;
import com.google.gson.JsonObject;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
public abstract class KeyboardHandlerMixin implements KeyboardHandlerInvoker {
    @Shadow
    private void keyPress(long window, int action, KeyEvent event) {
        throw new AssertionError();
    }

    @Override
    public void pycraft$invokeKeyPress(long window, int action, KeyEvent event) {
        this.keyPress(window, action, event);
    }

    @Inject(method = "keyPress", at = @At("HEAD"))
    private void pycraft$pushKeyEvent(
            long window,
            int action,
            KeyEvent event,
            CallbackInfo callbackInfo) {
        if (InputInjector.isInjecting()
                || (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_RELEASE)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null || window != minecraft.getWindow().handle()) {
            return;
        }
        String keyName = KeyNames.fromGlfwCode(event.key());
        if (keyName == null || !BridgeCore.INSTANCE.hasConnections()) {
            return;
        }

        JsonObject data = new JsonObject();
        data.addProperty("key", keyName);
        data.addProperty("state", action);
        data.addProperty("timestamp", System.currentTimeMillis());
        BridgeCore.INSTANCE.broadcast(Protocol.event("key_input", data));
    }

    @Inject(method = "keyPress", at = @At("RETURN"))
    private void pycraft$enforceVirtualKeyState(
            long window,
            int action,
            KeyEvent event,
            CallbackInfo callbackInfo) {
        VirtualInput.enforceKeyboardKey(Minecraft.getInstance(), event.key());
    }
}
