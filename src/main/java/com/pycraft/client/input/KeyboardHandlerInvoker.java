package com.pycraft.client.input;

import net.minecraft.client.input.KeyEvent;

public interface KeyboardHandlerInvoker {
    void pycraft$invokeKeyPress(long window, int action, KeyEvent event);
}
