package com.pycraft.mixin;

import com.pycraft.bridge.BridgeCore;
import com.pycraft.bridge.Protocol;
import com.pycraft.client.input.InputInjector;
import com.pycraft.client.input.MouseHandlerInvoker;
import com.pycraft.client.input.RotationController;
import com.pycraft.client.input.VirtualInput;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
public abstract class MouseHandlerMixin implements MouseHandlerInvoker {
    @Shadow
    private void onButton(long window, MouseButtonInfo buttonInfo, int action) {
        throw new AssertionError();
    }

    @Override
    public void pycraft$invokeOnButton(long window, MouseButtonInfo buttonInfo, int action) {
        this.onButton(window, buttonInfo, action);
    }

    @Inject(method = "onButton", at = @At("HEAD"))
    private void pycraft$pushMouseEvent(
            long window,
            MouseButtonInfo buttonInfo,
            int action,
            CallbackInfo callbackInfo) {
        if (InputInjector.isInjecting()
                || (action != GLFW.GLFW_PRESS && action != GLFW.GLFW_RELEASE)) {
            return;
        }
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null || window != minecraft.getWindow().handle()) {
            return;
        }
        if (!BridgeCore.INSTANCE.hasConnections()) {
            return;
        }

        JsonObject data = new JsonObject();
        data.addProperty("button", buttonInfo.button());
        data.addProperty("state", action);
        data.addProperty("timestamp", System.currentTimeMillis());
        BridgeCore.INSTANCE.broadcast(Protocol.event("mouse_input", data));
    }

    @WrapOperation(
            method = "turnPlayer",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void pycraft$gateTurn(
            LocalPlayer player,
            double deltaX,
            double deltaY,
            Operation<Void> original) {
        if (!RotationController.INSTANCE.isActive()) {
            original.call(player, deltaX, deltaY);
        }
    }

    @Inject(method = "onButton", at = @At("RETURN"))
    private void pycraft$enforceVirtualMouseState(
            long window,
            MouseButtonInfo buttonInfo,
            int action,
            CallbackInfo callbackInfo) {
        VirtualInput.enforceMouseButton(Minecraft.getInstance(), buttonInfo.button());
    }
}
