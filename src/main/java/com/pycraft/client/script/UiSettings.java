package com.pycraft.client.script;

import com.pycraft.bridge.BridgeConfig;

record UiSettings(
        int panelMaxWidth,
        int panelMaxHeight,
        int sidebarWidth,
        int sidebarWidthCompact,
        int cardHeight,
        float fontScale) {
    static UiSettings load() {
        try {
            return new UiSettings(
                    BridgeConfig.UI_PANEL_MAX_WIDTH.get(),
                    BridgeConfig.UI_PANEL_MAX_HEIGHT.get(),
                    BridgeConfig.UI_SIDEBAR_WIDTH.get(),
                    BridgeConfig.UI_SIDEBAR_WIDTH_COMPACT.get(),
                    BridgeConfig.UI_CARD_HEIGHT.get(),
                    BridgeConfig.UI_FONT_SCALE.get().floatValue());
        } catch (RuntimeException exception) {
            return defaults();
        }
    }

    private static UiSettings defaults() {
        return new UiSettings(940, 660, 188, 150, 52, 0.90F);
    }
}
