package com.pycraft.client.script;

import com.pycraft.bridge.BridgeConfig;

record UiSettings(
        int panelMaxWidth,
        int panelMaxHeight,
        int sidebarWidth,
        int sidebarWidthCompact,
        int cardHeight,
        float fontScale,
        float uiScale) {
    static UiSettings load() {
        try {
            return new UiSettings(
                    BridgeConfig.UI_PANEL_MAX_WIDTH.get(),
                    BridgeConfig.UI_PANEL_MAX_HEIGHT.get(),
                    BridgeConfig.UI_SIDEBAR_WIDTH.get(),
                    BridgeConfig.UI_SIDEBAR_WIDTH_COMPACT.get(),
                    BridgeConfig.UI_CARD_HEIGHT.get(),
                    BridgeConfig.UI_FONT_SCALE.get().floatValue(),
                    BridgeConfig.UI_SCALE.get().floatValue());
        } catch (RuntimeException exception) {
            return defaults();
        }
    }

    private static UiSettings defaults() {
        return new UiSettings(1_320, 960, 176, 150, 48, 1.0F, 1.20F);
    }
}
