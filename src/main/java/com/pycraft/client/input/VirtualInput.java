package com.pycraft.client.input;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import org.lwjgl.glfw.GLFW;

public final class VirtualInput {
    private static final Set<Integer> PRESSED_KEYS = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> RELEASED_KEYS = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> PRESSED_MOUSE_BUTTONS = ConcurrentHashMap.newKeySet();
    private static final Set<Integer> RELEASED_MOUSE_BUTTONS = ConcurrentHashMap.newKeySet();

    public static void setKeyPressed(int keyCode, boolean pressed) {
        if (pressed) {
            RELEASED_KEYS.remove(keyCode);
            PRESSED_KEYS.add(keyCode);
        } else {
            PRESSED_KEYS.remove(keyCode);
            RELEASED_KEYS.add(keyCode);
        }
    }

    public static boolean isKeyPressed(int keyCode) {
        return PRESSED_KEYS.contains(keyCode);
    }

    public static void setMousePressed(int button, boolean pressed) {
        if (pressed) {
            RELEASED_MOUSE_BUTTONS.remove(button);
            PRESSED_MOUSE_BUTTONS.add(button);
        } else {
            PRESSED_MOUSE_BUTTONS.remove(button);
            RELEASED_MOUSE_BUTTONS.add(button);
        }
    }

    public static boolean isMousePressed(int button) {
        return PRESSED_MOUSE_BUTTONS.contains(button);
    }

    public static void clearAll() {
        RELEASED_KEYS.addAll(PRESSED_KEYS);
        PRESSED_KEYS.clear();
        RELEASED_MOUSE_BUTTONS.addAll(PRESSED_MOUSE_BUTTONS);
        PRESSED_MOUSE_BUTTONS.clear();
    }

    public static void enforceKeyboardKey(Minecraft minecraft, int keyCode) {
        if (minecraft.options == null || minecraft.getWindow() == null) {
            return;
        }
        boolean physicalDown = InputConstants.isKeyDown(minecraft.getWindow(), keyCode);
        if (isKeyPressed(keyCode) || physicalDown) {
            setMappingsDown(minecraft, InputConstants.Type.KEYSYM, keyCode, true);
        }
    }

    public static void enforceMouseButton(Minecraft minecraft, int button) {
        if (minecraft.options == null || minecraft.getWindow() == null) {
            return;
        }
        boolean physicalDown = GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), button) == GLFW.GLFW_PRESS;
        if (isMousePressed(button) || physicalDown) {
            setMappingsDown(minecraft, InputConstants.Type.MOUSE, button, true);
        }
    }

    public static void applyClientTick(Minecraft minecraft) {
        if (minecraft.options == null || minecraft.getWindow() == null) {
            return;
        }

        for (Integer keyCode : Set.copyOf(RELEASED_KEYS)) {
            boolean physicalDown = InputConstants.isKeyDown(minecraft.getWindow(), keyCode);
            setMappingsDown(minecraft, InputConstants.Type.KEYSYM, keyCode, physicalDown);
            RELEASED_KEYS.remove(keyCode);
        }
        for (Integer keyCode : PRESSED_KEYS) {
            setMappingsDown(minecraft, InputConstants.Type.KEYSYM, keyCode, true);
        }

        for (Integer button : Set.copyOf(RELEASED_MOUSE_BUTTONS)) {
            boolean physicalDown = GLFW.glfwGetMouseButton(minecraft.getWindow().handle(), button) == GLFW.GLFW_PRESS;
            setMappingsDown(minecraft, InputConstants.Type.MOUSE, button, physicalDown);
            RELEASED_MOUSE_BUTTONS.remove(button);
        }
        for (Integer button : PRESSED_MOUSE_BUTTONS) {
            setMappingsDown(minecraft, InputConstants.Type.MOUSE, button, true);
        }
    }

    private static void setMappingsDown(
            Minecraft minecraft,
            InputConstants.Type type,
            int code,
            boolean down) {
        for (KeyMapping mapping : minecraft.options.keyMappings) {
            if (mapping.getKey().getType() == type && mapping.getKey().getValue() == code) {
                mapping.setDown(down);
            }
        }
    }

    private VirtualInput() {
    }
}
