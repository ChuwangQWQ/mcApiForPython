package com.pycraft.client.input;

import net.minecraft.client.input.MouseButtonInfo;

public interface MouseHandlerInvoker {
    void pycraft$invokeOnButton(long window, MouseButtonInfo buttonInfo, int action);
}
