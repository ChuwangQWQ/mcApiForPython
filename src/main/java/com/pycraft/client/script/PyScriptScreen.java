package com.pycraft.client.script;

import com.pycraft.bridge.BridgeCore;
import com.pycraft.client.PyCraftReloader;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class PyScriptScreen extends Screen {
    private static final int HEADER_HEIGHT = 66;
    private static final int FOLDER_HEADER_HEIGHT = 70;
    private static final int FOLDER_ITEM_HEIGHT = 40;
    private static final int FOLDER_ITEM_GAP = 5;
    private static final int SCROLL_PADDING_X = 14;
    private static final int SCROLL_PADDING_TOP = 10;
    private static final int SCROLL_PADDING_BOTTOM = 12;
    private static final int TITLE_BUTTON_SIZE = 31;

    private int viewportWidth;
    private int viewportHeight;
    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int sidebarWidth;
    private boolean sidebarVisible;
    private int mainX;
    private int listX;
    private int listTop;
    private int listWidth;
    private int listHeight;
    private String selectedCategory;
    private List<Category> categories = List.of();
    private Map<String, List<ScriptEntry>> scriptsByCategory = Map.of();
    private List<FolderHit> folderHits = List.of();
    private ScriptBrowserWidget browser;
    private UiSettings uiSettings;
    private float uiScale = 1.0F;
    private long loadedRevision = Long.MIN_VALUE;

    public PyScriptScreen() {
        super(Component.literal("PYSCRIPT"));
    }

    @Override
    protected void init() {
        if (browser != null) {
            browser.persistAll();
        }
        uiSettings = UiSettings.load();
        uiScale = uiSettings.uiScale();
        ModernTextRenderer.setFontScale(uiSettings.fontScale());
        ModernTextRenderer.setUiScale(uiScale);

        viewportWidth = Math.max(
                1,
                (int) Math.floor(minecraft.getWindow().getWidth() / uiScale));
        viewportHeight = Math.max(
                1,
                (int) Math.floor(minecraft.getWindow().getHeight() / uiScale));
        panelWidth = Math.min(
                uiSettings.panelMaxWidth(),
                Math.max(340, viewportWidth - 48));
        panelHeight = Math.min(
                uiSettings.panelMaxHeight(),
                Math.max(320, viewportHeight - 76));
        panelX = (viewportWidth - panelWidth) / 2;
        panelY = (viewportHeight - panelHeight) / 2;
        sidebarVisible = panelWidth > 590;
        sidebarWidth = sidebarVisible
                ? (panelWidth <= 760
                        ? uiSettings.sidebarWidthCompact()
                        : uiSettings.sidebarWidth())
                : 0;
        mainX = panelX + sidebarWidth;

        loadCategories();
        loadedRevision = ScriptManager.INSTANCE.revision();

        listX = mainX + SCROLL_PADDING_X;
        listWidth = Math.max(120, panelWidth - sidebarWidth - SCROLL_PADDING_X * 2);
        listTop = panelY + HEADER_HEIGHT
                + FOLDER_HEADER_HEIGHT
                + SCROLL_PADDING_TOP;
        int listBottom = panelY + panelHeight - SCROLL_PADDING_BOTTOM;
        listHeight = Math.max(60, listBottom - listTop);

        browser = new ScriptBrowserWidget(
                listWidth,
                listTop,
                listTop + listHeight,
                uiSettings.cardHeight());
        browser.updateSizeAndPosition(listWidth, listHeight, listX, listTop);
        browser.setScripts(scriptsByCategory.getOrDefault(selectedCategory, List.of()));
        addRenderableWidget(browser);

        folderHits = buildFolderHits();
        addRenderableWidget(new ReloadButton(
                reloadButtonX(),
                titleButtonY(),
                TITLE_BUTTON_SIZE,
                TITLE_BUTTON_SIZE,
                button -> {
                    if (browser != null) {
                        browser.persistAll();
                    }
                    if (PyCraftReloader.reload(minecraft)) {
                        minecraft.setScreen(new PyScriptScreen());
                    }
                }));
        addRenderableWidget(new CloseButton(
                closeButtonX(),
                titleButtonY(),
                TITLE_BUTTON_SIZE,
                TITLE_BUTTON_SIZE,
                button -> onClose()));
    }

    private void loadCategories() {
        Map<String, List<ScriptEntry>> grouped = new LinkedHashMap<>();
        for (ScriptEntry entry : ScriptManager.INSTANCE.allScripts()) {
            grouped.computeIfAbsent(entry.category, ignored -> new ArrayList<>()).add(entry);
        }
        for (String category : ScriptManager.INSTANCE.directoryCategories()) {
            grouped.computeIfAbsent(category, ignored -> new ArrayList<>());
        }

        List<Category> loaded = new ArrayList<>();
        grouped.entrySet().stream()
                .sorted(Comparator.comparing(
                        entry -> entry.getKey().isEmpty() ? "\uFFFF" : entry.getKey(),
                        String.CASE_INSENSITIVE_ORDER))
                .forEach(entry -> loaded.add(new Category(
                        entry.getKey(),
                        entry.getKey().isEmpty() ? "根目录" : entry.getKey(),
                        List.copyOf(entry.getValue()))));
        categories = List.copyOf(loaded);
        scriptsByCategory = grouped;

        if (selectedCategory == null
                || scriptsByCategory.get(selectedCategory) == null) {
            selectedCategory = categories.isEmpty() ? "" : categories.getFirst().key();
        }
    }

    private List<FolderHit> buildFolderHits() {
        if (!sidebarVisible) {
            return List.of();
        }
        List<FolderHit> hits = new ArrayList<>();
        int x = panelX + 11;
        int y = panelY + HEADER_HEIGHT + 16;
        int width = sidebarWidth - 22;
        int bottom = panelY + panelHeight - 10;
        for (Category category : categories) {
            if (y + FOLDER_ITEM_HEIGHT > bottom) {
                break;
            }
            hits.add(new FolderHit(category.key(), x, y, width, FOLDER_ITEM_HEIGHT));
            y += FOLDER_ITEM_HEIGHT + FOLDER_ITEM_GAP;
        }
        return List.copyOf(hits);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fillGradient(0, 0, width, height, 0xB0060810, 0xEA04050A);
        graphics.fillGradient(
                0,
                0,
                width / 2,
                height,
                0x183C5C50,
                0x00171C1C);
        graphics.fillGradient(
                width / 2,
                0,
                width,
                height / 2,
                0x14283E56,
                0x00000000);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int guiScale = currentGuiScale();
        int designMouseX = (int) Math.round(toDesignCoordinate(mouseX));
        int designMouseY = (int) Math.round(toDesignCoordinate(mouseY));
        float designScale = uiScale / guiScale;

        graphics.pose().pushMatrix();
        graphics.pose().scale(designScale, designScale);
        try {
            if (loadedRevision != ScriptManager.INSTANCE.revision()) {
                refreshFromManager();
            }
            ModernUi.drawWindow(graphics, panelX, panelY, panelWidth, panelHeight);
            renderSidebarSurface(graphics);
            super.render(graphics, designMouseX, designMouseY, partialTick);
            renderHeader(graphics);
            renderFolderHeader(graphics);
            if (sidebarVisible) {
                renderSidebar(graphics, designMouseX, designMouseY);
            }
            if (scriptsByCategory.getOrDefault(selectedCategory, List.of()).isEmpty()) {
                renderEmptyState(graphics);
            }
        } finally {
            graphics.pose().popMatrix();
        }
    }

    private void renderSidebarSurface(GuiGraphics graphics) {
        if (!sidebarVisible) {
            return;
        }
        int top = panelY + HEADER_HEIGHT;
        int bottom = panelY + panelHeight - 2;
        graphics.fillGradient(
                panelX + 1,
                top,
                panelX + sidebarWidth,
                bottom,
                0x3909090F,
                0x2F09090F);
        graphics.fill(
                panelX + sidebarWidth,
                top,
                panelX + sidebarWidth + 1,
                bottom,
                ModernUi.LINE);
    }

    private void renderHeader(GuiGraphics graphics) {
        int left = panelX + 20;
        int markY = panelY + 13;
        int markSize = 38;

        ModernUi.drawRoundedBox(
                graphics,
                left,
                markY,
                markSize,
                markSize,
                12,
                0x73CAC1FF,
                0xFF9B89FF,
                0xFF6553C9);
        ModernUi.drawCenteredText(
                graphics,
                "P/",
                left + markSize / 2,
                markY + 11,
                0xFFFFFFFF,
                ModernUi.TextSize.PARAM,
                true);

        ModernUi.drawText(
                graphics,
                "PYSCRIPT",
                left + 50,
                panelY + 11,
                ModernUi.TEXT,
                ModernUi.TextSize.LARGE,
                true);
        ModernUi.drawText(
                graphics,
                "pyscript / " + selectedFolderLabel(),
                left + 50,
                panelY + 34,
                ModernUi.FAINT,
                ModernUi.TextSize.CAPTION,
                false);

        renderConnectionStatus(graphics);
        int lineY = panelY + HEADER_HEIGHT;
        graphics.fill(
                panelX + 1,
                lineY,
                panelX + panelWidth - 1,
                lineY + 1,
                ModernUi.LINE);
    }

    private void renderConnectionStatus(GuiGraphics graphics) {
        int port = BridgeCore.INSTANCE.port();
        String address = port > 0 ? "127.0.0.1:" + port : "未连接";
        boolean showLabel = panelWidth > 760 && port > 0;
        String label = showLabel ? "本地节点" : "";

        int labelWidth = showLabel
                ? ModernUi.textWidth(label, ModernUi.TextSize.CAPTION, false)
                : 0;
        int addressWidth = ModernUi.textWidth(
                address,
                ModernUi.TextSize.SMALL,
                false);
        int pillWidth = 20 + 6 + 7 + addressWidth;
        if (showLabel) {
            pillWidth += labelWidth + 7;
        }
        int pillRight = reloadButtonX() - 8;
        int pillX = pillRight - pillWidth;
        int pillY = panelY + 17;
        int dotColor = port > 0 ? ModernUi.GREEN : ModernUi.AMBER;

        ModernUi.drawRoundedBox(
                graphics,
                pillX,
                pillY,
                pillWidth,
                31,
                9,
                ModernUi.LINE,
                0x0BFFFFFF,
                0x06FFFFFF);
        if (port > 0) {
            ModernUi.drawCircle(
                    graphics,
                    pillX + 13,
                    pillY + 15,
                    5,
                    0x1659E2A2);
        }
        ModernUi.drawCircle(
                graphics,
                pillX + 13,
                pillY + 15,
                3,
                dotColor);
        int textX = pillX + 23;
        if (showLabel) {
            textX += ModernUi.drawText(
                    graphics,
                    label,
                    textX,
                    pillY + 9,
                    0xFFB8B4C8,
                    ModernUi.TextSize.CAPTION,
                    false);
            textX += 7;
        }
        ModernUi.drawText(
                graphics,
                address,
                textX,
                pillY + 10,
                0xFFDEDBEA,
                ModernUi.TextSize.SMALL,
                false);
    }

    private void renderFolderHeader(GuiGraphics graphics) {
        int top = panelY + HEADER_HEIGHT;
        int left = mainX + 22;
        String label = selectedCategory == null || selectedCategory.isEmpty()
                ? "根目录/"
                : selectedCategory + "/";
        ModernUi.drawText(
                graphics,
                label,
                left,
                top + 25,
                ModernUi.TEXT,
                ModernUi.TextSize.LARGE,
                true);
        graphics.fill(
                panelX + sidebarWidth + 1,
                top + FOLDER_HEADER_HEIGHT,
                panelX + panelWidth - 1,
                top + FOLDER_HEADER_HEIGHT + 1,
                ModernUi.LINE);
    }

    private void renderSidebar(GuiGraphics graphics, int mouseX, int mouseY) {
        for (int index = 0; index < categories.size() && index < folderHits.size(); index++) {
            Category category = categories.get(index);
            FolderHit hit = folderHits.get(index);
            boolean active = category.key().equals(selectedCategory);
            boolean hovered = inside(
                    mouseX,
                    mouseY,
                    hit.x(),
                    hit.y(),
                    hit.width(),
                    hit.height());
            if (hovered) {
                graphics.requestCursor(CursorTypes.POINTING_HAND);
            }

            if (active) {
                ModernUi.drawRoundedBox(
                        graphics,
                        hit.x(),
                        hit.y(),
                        hit.width(),
                        hit.height(),
                        9,
                        0x408F7CFF,
                        0x338F7CFF,
                        0x181E1A35);
                ModernUi.drawRoundedRect(
                        graphics,
                        hit.x(),
                        hit.y() + 9,
                        2,
                        hit.height() - 18,
                        1,
                        ModernUi.ACCENT_BRIGHT);
            } else if (hovered) {
                ModernUi.drawRoundedRect(
                        graphics,
                        hit.x(),
                        hit.y(),
                        hit.width(),
                        hit.height(),
                        9,
                        0x09FFFFFF);
            }

            int centerY = hit.y() + hit.height() / 2;
            drawFolderIcon(
                    graphics,
                    hit.x() + 9,
                    centerY - 7,
                    active ? ModernUi.ACCENT_BRIGHT : 0xFF77738A);
            String name = ModernUi.fitText(
                    category.label(),
                    ModernUi.TextSize.NORMAL,
                    active,
                    hit.width() - 62);
            ModernUi.drawText(
                    graphics,
                    name,
                    hit.x() + 32,
                    centerY - 6,
                    active ? 0xFFFFFFFF : 0xFFAAA6BA,
                    ModernUi.TextSize.NORMAL,
                    active);

            String count = Integer.toString(category.scripts().size());
            int countWidth = Math.max(
                    20,
                    ModernUi.textWidth(count, ModernUi.TextSize.MICRO, false) + 10);
            int countX = hit.x() + hit.width() - countWidth - 8;
            ModernUi.drawRoundedRect(
                    graphics,
                    countX,
                    centerY - 8,
                    countWidth,
                    16,
                    5,
                    active ? 0x248F7CFF : 0x09FFFFFF);
            ModernUi.drawCenteredText(
                    graphics,
                    count,
                    countX + countWidth / 2,
                    centerY - 4,
                    active ? 0xFFC9C1FF : 0xFF77738A,
                    ModernUi.TextSize.MICRO,
                    false);
        }
    }

    private void drawFolderIcon(GuiGraphics graphics, int x, int y, int color) {
        ModernUi.drawRoundedRect(graphics, x, y + 2, 6, 2, 1, color);
        ModernUi.drawRoundedRect(graphics, x, y + 4, 14, 9, 2, color);
        ModernUi.drawRoundedRect(graphics, x + 1, y + 5, 12, 7, 1, 0xFF171722);
    }

    private void renderEmptyState(GuiGraphics graphics) {
        int centerX = listX + listWidth / 2;
        int centerY = listTop + listHeight / 2;
        ModernUi.drawCenteredText(
                graphics,
                "未发现脚本",
                centerX,
                centerY - 8,
                ModernUi.MUTED,
                ModernUi.TextSize.NORMAL,
                false);
    }

    private void refreshFromManager() {
        loadCategories();
        browser.setScripts(scriptsByCategory.getOrDefault(selectedCategory, List.of()));
        folderHits = buildFolderHits();
        loadedRevision = ScriptManager.INSTANCE.revision();
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        MouseButtonEvent designEvent = toDesignEvent(event);
        if (browser != null
                && !inside(
                        designEvent.x(),
                        designEvent.y(),
                        listX,
                        listTop,
                        listWidth,
                        listHeight)) {
            browser.dismissDropdown();
        }
        if (browser != null && browser.captureFromMouse(designEvent.button())) {
            return true;
        }
        if (designEvent.button() == 0 && sidebarVisible) {
            for (FolderHit hit : folderHits) {
                if (inside(
                        designEvent.x(),
                        designEvent.y(),
                        hit.x(),
                        hit.y(),
                        hit.width(),
                        hit.height())) {
                    if (!hit.category().equals(selectedCategory)) {
                        browser.persistAll();
                        selectedCategory = hit.category();
                        browser.setScripts(scriptsByCategory.getOrDefault(selectedCategory, List.of()));
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(designEvent, doubleClick);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        return super.mouseReleased(toDesignEvent(event));
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double mouseX, double mouseY) {
        return super.mouseDragged(
                toDesignEvent(event),
                toDesignCoordinate(mouseX),
                toDesignCoordinate(mouseY));
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        return super.mouseScrolled(
                toDesignCoordinate(mouseX),
                toDesignCoordinate(mouseY),
                scrollX,
                scrollY);
    }

    @Override
    public void mouseMoved(double mouseX, double mouseY) {
        super.mouseMoved(
                toDesignCoordinate(mouseX),
                toDesignCoordinate(mouseY));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (browser != null && browser.captureFromKey(event)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public void onClose() {
        if (browser != null) {
            browser.persistAll();
        }
        super.onClose();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private int currentGuiScale() {
        return Math.max(1, minecraft.getWindow().getGuiScale());
    }

    private MouseButtonEvent toDesignEvent(MouseButtonEvent event) {
        return new MouseButtonEvent(
                toDesignCoordinate(event.x()),
                toDesignCoordinate(event.y()),
                event.buttonInfo());
    }

    private double toDesignCoordinate(double screenCoordinate) {
        return screenCoordinate * currentGuiScale() / uiScale;
    }

    private int titleButtonY() {
        return panelY + 17;
    }

    private int closeButtonX() {
        return panelX + panelWidth - 18 - TITLE_BUTTON_SIZE;
    }

    private int reloadButtonX() {
        return closeButtonX() - 8 - TITLE_BUTTON_SIZE;
    }

    private String selectedFolderLabel() {
        if (selectedCategory == null || selectedCategory.isEmpty()) {
            return "根目录";
        }
        return selectedCategory;
    }

    private static boolean inside(
            double mouseX,
            double mouseY,
            int x,
            int y,
            int width,
            int height) {
        return mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + height;
    }

    private record Category(String key, String label, List<ScriptEntry> scripts) {
    }

    private record FolderHit(String category, int x, int y, int width, int height) {
    }

    private static final class ReloadButton extends Button {
        private ReloadButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, Button.DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(
                GuiGraphics graphics,
                int mouseX,
                int mouseY,
                float partialTick) {
            boolean highlighted = isHoveredOrFocused();
            if (highlighted) {
                ModernUi.drawRoundedBox(
                        graphics,
                        getX(),
                        getY(),
                        getWidth(),
                        getHeight(),
                        9,
                        ModernUi.LINE,
                        0x0FFFFFFF,
                        0x08FFFFFF);
            }
            ModernUi.drawCenteredText(
                    graphics,
                    "↻",
                    getX() + getWidth() / 2,
                    getY() + 8,
                    highlighted ? 0xFFFFFFFF : 0xFFA9A5BA,
                    ModernUi.TextSize.LARGE,
                    true);
            handleCursor(graphics);
        }
    }

    private static final class CloseButton extends Button {
        private CloseButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, Button.DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(
                GuiGraphics graphics,
                int mouseX,
                int mouseY,
                float partialTick) {
            boolean highlighted = isHoveredOrFocused();
            if (highlighted) {
                ModernUi.drawRoundedBox(
                        graphics,
                        getX(),
                        getY(),
                        getWidth(),
                        getHeight(),
                        9,
                        ModernUi.LINE,
                        0x0FFFFFFF,
                        0x08FFFFFF);
            }
            int color = highlighted ? 0xFFFFFFFF : 0xFFA9A5BA;
            int x = getX();
            int y = getY();
            ModernUi.drawLine(graphics, x + 10, y + 10, x + 21, y + 21, color);
            ModernUi.drawLine(graphics, x + 21, y + 10, x + 10, y + 21, color);
            handleCursor(graphics);
        }
    }
}
