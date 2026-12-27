package com.pycraft.client.input;

import com.pycraft.PyCraft;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

public final class InputInjector {
    private static final ThreadLocal<Boolean> INJECTING =
            ThreadLocal.withInitial(() -> false);

    public static boolean isInjecting() {
        return INJECTING.get();
    }

    public static void injectKey(int keyCode, int state) {
        if (keyCode < 0) {
            throw new IllegalArgumentException("key code must be non-negative");
        }
        if (state != GLFW.GLFW_RELEASE && state != GLFW.GLFW_PRESS && state != GLFW.GLFW_REPEAT) {
            throw new IllegalArgumentException("invalid key state: " + state);
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null || minecraft.keyboardHandler == null) {
            PyCraft.LOGGER.warn("Cannot inject key {}: Minecraft keyboard handler is not ready", keyCode);
            return;
        }
        if (!(minecraft.keyboardHandler instanceof KeyboardHandlerInvoker invoker)) {
            PyCraft.LOGGER.error("KeyboardHandler invoker was not mixed in; key injection is unavailable");
            return;
        }

        // Update virtual state first so the KeyboardHandlerMixin sees the correct state on RETURN.
        boolean pressed = state == GLFW.GLFW_PRESS || state == GLFW.GLFW_REPEAT;
        VirtualInput.setKeyPressed(keyCode, pressed);
        boolean previous = INJECTING.get();
        INJECTING.set(true);
        try {
            invoker.pycraft$invokeKeyPress(
                    minecraft.getWindow().handle(),
                    state,
                    new KeyEvent(keyCode, 0, 0));
        } finally {
            INJECTING.set(previous);
        }
    }

    public static void injectMouseButton(int button, int state) {
        if (button < 0) {
            throw new IllegalArgumentException("mouse button must be non-negative");
        }
        if (state != GLFW.GLFW_RELEASE && state != GLFW.GLFW_PRESS) {
            throw new IllegalArgumentException("invalid mouse button state: " + state);
        }

        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft.getWindow() == null || minecraft.mouseHandler == null) {
            PyCraft.LOGGER.warn("Cannot inject mouse button {}: Minecraft mouse handler is not ready", button);
            return;
        }
        if (!(minecraft.mouseHandler instanceof MouseHandlerInvoker invoker)) {
            PyCraft.LOGGER.error("MouseHandler invoker was not mixed in; mouse injection is unavailable");
            return;
        }

        // Update virtual state first so the MouseHandlerMixin sees the correct state on RETURN.
        VirtualInput.setMousePressed(button, state == GLFW.GLFW_PRESS);
        boolean previous = INJECTING.get();
        INJECTING.set(true);
        try {
            invoker.pycraft$invokeOnButton(
                    minecraft.getWindow().handle(),
                    new MouseButtonInfo(button, 0),
                    state);
        } finally {
            INJECTING.set(previous);
        }
    }

    public static void setRotation(float yaw, float pitch) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        RotationController.INSTANCE.setActive(true);
        player.setYRot(yaw);
        player.setXRot(Mth.clamp(pitch, -90.0F, 90.0F));
    }

    public static void turnBy(float deltaYaw, float deltaPitch) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player == null) {
            return;
        }

        RotationController.INSTANCE.setActive(true);
        // Entity.turn multiplies by 0.15 for mouse input; bridge deltas are already degrees.
        player.setYRot(player.getYRot() + deltaYaw);
        player.setXRot(Mth.clamp(player.getXRot() + deltaPitch, -90.0F, 90.0F));
    }

    public static void unlockRotation() {
        RotationController.INSTANCE.setActive(false);
    }

    private InputInjector() {
    }
}
