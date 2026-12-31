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
    private static final int FOLDER_HEADER_HEIGHT = 62;
    private static final int FOLDER_ITEM_HEIGHT = 40;
    private static final int FOLDER_ITEM_GAP = 4;

    private int panelX;
    private int panelY;
    private int panelWidth;
    private int panelHeight;
    private int sidebarWidth;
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
        ModernTextRenderer.setFontScale(uiSettings.fontScale());
        panelWidth = Math.min(uiSettings.panelMaxWidth(), Math.max(430, (int) (width * 0.86F)));
        panelHeight = Math.min(uiSettings.panelMaxHeight(), Math.max(320, (int) (height * 0.90F)));
        panelWidth = Math.min(panelWidth, Math.max(340, width - 20));
        panelHeight = Math.min(panelHeight, Math.max(260, height - 20));
        panelX = (width - panelWidth) / 2;
        panelY = (height - panelHeight) / 2;
        sidebarWidth = panelWidth >= 620
                ? uiSettings.sidebarWidth()
                : uiSettings.sidebarWidthCompact();

        loadCategories();
        loadedRevision = ScriptManager.INSTANCE.revision();

        listX = panelX + sidebarWidth + 12;
        listWidth = Math.max(160, panelWidth - sidebarWidth - 24);
        listTop = panelY + HEADER_HEIGHT + FOLDER_HEADER_HEIGHT;
        int listBottom = panelY + panelHeight - 8;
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
                panelX + panelWidth - 98,
                panelY + 18,
                42,
                30,
                button -> {
                    if (browser != null) {
                        browser.persistAll();
                    }
                    if (PyCraftReloader.reload(minecraft)) {
                        minecraft.setScreen(new PyScriptScreen());
                    }
                }));
        addRenderableWidget(new CloseButton(
                panelX + panelWidth - 48,
                panelY + 18,
                30,
                30,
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
        List<FolderHit> hits = new ArrayList<>();
        int y = panelY + HEADER_HEIGHT + 12;
        int height = FOLDER_ITEM_HEIGHT + FOLDER_ITEM_GAP;
        for (Category category : categories) {
            hits.add(new FolderHit(
                    category.key(),
                    panelX + 11,
                    y,
                    sidebarWidth - 22,
                    FOLDER_ITEM_HEIGHT));
            y += height;
        }
        return List.copyOf(hits);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        graphics.fillGradient(0, 0, width, height, 0x7605060D, 0xC004050A);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        if (loadedRevision != ScriptManager.INSTANCE.revision()) {
            refreshFromManager();
        }
        ModernUi.drawWindow(graphics, panelX, panelY, panelWidth, panelHeight);
        renderSidebarSurface(graphics);
        super.render(graphics, mouseX, mouseY, partialTick);
        renderHeader(graphics);
        renderFolderHeader(graphics);
        renderSidebar(graphics, mouseX, mouseY);

        if (scriptsByCategory.getOrDefault(selectedCategory, List.of()).isEmpty()) {
            renderEmptyState(graphics);
        }
    }

    private void renderSidebarSurface(GuiGraphics graphics) {
        int top = panelY + HEADER_HEIGHT;
        int bottom = panelY + panelHeight - 18;
        graphics.fillGradient(
                panelX + 18,
                top,
                panelX + sidebarWidth + 1,
                bottom,
                0x28080810,
                0x18080810);
        graphics.fill(
                panelX + sidebarWidth,
                top,
                panelX + sidebarWidth + 1,
                panelY + panelHeight - 18,
                ModernUi.LINE);
    }

    private void renderHeader(GuiGraphics graphics) {
        int left = panelX + 20;
        int top = panelY + 15;
        int markSize = 36;

        ModernUi.drawRoundedBox(
                graphics,
                left,
                top,
                markSize,
                markSize,
                11,
                0x70B29CFF,
                0xF09B89FF,
                0xF06553C9);
        ModernUi.drawCenteredText(
                graphics,
                "P/",
                left + markSize / 2,
                top + 8,
                0xFFFFFFFF,
                ModernUi.TextSize.LARGE,
                true);

        ModernUi.drawText(
                graphics,
                "PYSCRIPT",
                left + 47,
                panelY + 14,
                ModernUi.TEXT,
                ModernUi.TextSize.LARGE,
                true);
        ModernUi.drawText(
                graphics,
                "pyscript / " + selectedFolderLabel(),
                left + 48,
                panelY + 36,
                ModernUi.MUTED,
                ModernUi.TextSize.SMALL,
                false);

        renderConnectionStatus(graphics);
        int lineY = panelY + HEADER_HEIGHT;
        graphics.fill(panelX + 1, lineY, panelX + panelWidth - 1, lineY + 1, ModernUi.LINE);
    }

    private void renderConnectionStatus(GuiGraphics graphics) {
        int port = BridgeCore.INSTANCE.port();
        String address = port > 0 ? "127.0.0.1:" + port : "未连接";
        boolean showLabel = panelWidth >= 700 && port > 0;
        String label = showLabel ? "本地节点" : "";
        int labelWidth = showLabel
                ? ModernUi.textWidth(label, ModernUi.TextSize.SMALL, false) + 8
                : 0;
        int addressWidth = ModernUi.textWidth(address, ModernUi.TextSize.SMALL, false);
        int pillWidth = 27 + labelWidth + addressWidth + 9;
        int pillX = panelX + panelWidth - 106 - pillWidth;
        int pillY = panelY + 18;
        int dotColor = port > 0 ? ModernUi.GREEN : ModernUi.AMBER;

        ModernUi.drawRoundedBox(
                graphics,
                pillX,
                pillY,
                pillWidth,
                30,
                9,
                ModernUi.LINE,
                0x0EFFFFFF,
                0x0AFFFFFF);
        ModernUi.drawCircle(graphics, pillX + 13, pillY + 15, 3, dotColor);
        int textX = pillX + 22;
        if (showLabel) {
            textX += ModernUi.drawText(
                    graphics,
                    label,
                    textX,
                    pillY + 10,
                    0xFFB9B5CA,
                    ModernUi.TextSize.SMALL,
                    false);
            textX += 8;
        }
        ModernUi.drawText(
                graphics,
                address,
                textX,
                pillY + 10,
                0xFFE0DCEB,
                ModernUi.TextSize.SMALL,
                false);
    }

    private void renderFolderHeader(GuiGraphics graphics) {
        int left = panelX + sidebarWidth + 22;
        int top = panelY + HEADER_HEIGHT;
        String label = selectedCategory == null || selectedCategory.isEmpty()
                ? "根目录"
                : selectedCategory + "/";
        ModernUi.drawText(
                graphics,
                label,
                left,
                top + 18,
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
                        0x308F7CFF,
                        0x128F7CFF);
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
                        0x0CFFFFFF);
            }

            int centerY = hit.y() + hit.height() / 2;
            drawFolderIcon(
                    graphics,
                    hit.x() + 10,
                    centerY - 6,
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
            int countWidth = Math.max(20, ModernUi.textWidth(count, ModernUi.TextSize.SMALL, false) + 10);
            int countX = hit.x() + hit.width() - countWidth - 8;
            ModernUi.drawRoundedRect(
                    graphics,
                    countX,
                    centerY - 8,
                    countWidth,
                    16,
                    4,
                    active ? 0x268F7CFF : 0x0CFFFFFF);
            ModernUi.drawCenteredText(
                    graphics,
                    count,
                    countX + countWidth / 2,
                    centerY - 5,
                    active ? 0xFFC9C1FF : 0xFF77738A,
                    ModernUi.TextSize.SMALL,
                    false);
        }
    }

    private void drawFolderIcon(GuiGraphics graphics, int x, int y, int color) {
        graphics.fill(x, y + 1, x + 6, y + 3, color);
        ModernUi.drawRoundedRect(graphics, x, y + 3, 14, 10, 2, color);
        ModernUi.drawRoundedRect(graphics, x + 1, y + 4, 12, 8, 1, 0xFF171722);
    }

    private void renderEmptyState(GuiGraphics graphics) {
        int centerX = listX + listWidth / 2;
        int centerY = panelY + HEADER_HEIGHT + FOLDER_HEADER_HEIGHT
                + Math.max(60, panelHeight - HEADER_HEIGHT - FOLDER_HEADER_HEIGHT - 8) / 2;
        ModernUi.drawCenteredText(
                graphics,
                "未发现脚本",
                centerX,
                centerY - 6,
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
        if (browser != null
                && !inside(event.x(), event.y(), listX, listTop, listWidth, listHeight)) {
            browser.dismissDropdown();
        }
        if (browser != null && browser.captureFromMouse(event.button())) {
            return true;
        }
        if (event.button() == 0) {
            for (FolderHit hit : folderHits) {
                if (inside(event.x(), event.y(), hit.x(), hit.y(), hit.width(), hit.height())) {
                    if (!hit.category().equals(selectedCategory)) {
                        browser.persistAll();
                        selectedCategory = hit.category();
                        browser.setScripts(scriptsByCategory.getOrDefault(selectedCategory, List.of()));
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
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
                        0x12FFFFFF,
                        0x0CFFFFFF);
            }
            ModernUi.drawCenteredText(
                    graphics,
                    "重载",
                    getX() + getWidth() / 2,
                    getY() + (getHeight() - ModernUi.TextSize.SMALL.lineHeight) / 2,
                    highlighted ? 0xFFFFFFFF : 0xFFA9A5BA,
                    ModernUi.TextSize.SMALL,
                    true);
            handleCursor(graphics);
        }
    }

    private static final class CloseButton extends Button {
        private CloseButton(int x, int y, int width, int height, OnPress onPress) {
            super(x, y, width, height, Component.empty(), onPress, Button.DEFAULT_NARRATION);
        }

        @Override
        protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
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
                        0x12FFFFFF,
                        0x0CFFFFFF);
            }

            int color = highlighted ? 0xFFFFFFFF : 0xFFA9A5BA;
            int x = getX();
            int y = getY();
            ModernUi.drawLine(graphics, x + 10, y + 10, x + 20, y + 20, color);
            ModernUi.drawLine(graphics, x + 20, y + 10, x + 10, y + 20, color);
            handleCursor(graphics);
        }
    }
}
