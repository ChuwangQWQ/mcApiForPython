package com.pycraft.client.script;

import com.pycraft.client.script.param.BoolParam;
import com.pycraft.client.script.param.FloatParam;
import com.pycraft.client.script.param.IntParam;
import com.pycraft.client.script.param.KeyParam;
import com.pycraft.client.script.param.ParamSchema;
import com.pycraft.client.script.param.SelectParam;
import com.pycraft.client.script.param.StringParam;
import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class ScriptCardRow extends ObjectSelectionList.Entry<ScriptCardRow> {
    private static final int CARD_INSET = 2;
    private static final int STATUS_WIDTH = 64;
    private static final int TOGGLE_WIDTH = 42;
    private static final int TOGGLE_HEIGHT = 23;
    private static final int PARAM_TOGGLE_WIDTH = 44;
    private static final int PARAM_TOGGLE_HEIGHT = 24;
    private static final int OUTPUT_WIDTH = 38;
    private static final int VALUE_BOX_HEIGHT = 25;
    private static final int KEY_BIND_WIDTH = 54;
    private static final int KEY_BIND_HEIGHT = 28;
    private static final int EDITOR_HEIGHT = 28;
    private static final int SELECT_HEIGHT = 28;

    private final ScriptBrowserWidget owner;
    private final ScriptEntry entry;
    private final boolean expanded;
    private final int headerHeight;
    private final Map<String, ParamControl> controls = new LinkedHashMap<>();
    private final List<ParamControl> controlList;
    private ModernEditBox activeEditor;
    private ParamControl draggingSlider;

    ScriptCardRow(
            ScriptBrowserWidget owner,
            ScriptEntry entry,
            boolean expanded,
            int collapsedHeight) {
        this.owner = owner;
        this.entry = entry;
        this.expanded = expanded;
        this.headerHeight = Math.max(40, collapsedHeight - CARD_INSET * 2);
        if (expanded && entry.schemaError == null) {
            int order = 0;
            for (ParamSchema schema : entry.schema) {
                ParamControl control = new ParamControl(entry, schema, order++);
                controls.put(schema.name(), control);
            }
        }
        this.controlList = List.copyOf(controls.values());
    }

    ScriptEntry scriptEntry() {
        return entry;
    }

    boolean finishBinding(String paramName, String label) {
        ParamControl control = controls.get(paramName);
        if (control != null && control.tryCaptureValue(label)) {
            owner.saveEntry(entry);
            return true;
        }
        return false;
    }

    @Override
    public void renderContent(
            GuiGraphics graphics,
            int mouseX,
            int mouseY,
            boolean hovering,
            float partialTick) {
        int cardX = getX();
        int cardY = getY() + CARD_INSET;
        int cardWidth = getWidth();
        int cardHeight = getHeight() - CARD_INSET * 2;
        int cardRight = cardX + cardWidth;
        int headerCenterY = cardY + headerHeight / 2;

        boolean running = entry.isRunning();
        int border = expanded
                ? 0x558F7CFF
                : (hovering ? 0x25FFFFFF : 0x08FFFFFF);
        int topColor = expanded ? 0xF01B192A : (hovering ? 0xF0202030 : 0xE61B1B27);
        int bottomColor = expanded ? 0xEB171622 : (hovering ? 0xEB1A1A28 : 0xE314141F);
        ModernUi.drawRoundedBox(
                graphics,
                cardX,
                cardY,
                cardWidth,
                cardHeight,
                11,
                border,
                topColor,
                bottomColor);

        int toggleX = cardRight - TOGGLE_WIDTH - 14;
        int toggleY = headerCenterY - TOGGLE_HEIGHT / 2;
        int statusX = toggleX - 10 - STATUS_WIDTH;
        int statusY = headerCenterY - 11;

        if (entry.paramsDirty) {
            ModernUi.drawCircle(graphics, statusX - 9, headerCenterY, 3, ModernUi.AMBER);
        }

        drawScriptName(graphics, cardX + 16, cardY + 4, statusX - cardX - 28);
        if (entry.schemaError == null && !entry.schema.isEmpty()) {
            String countLabel = entry.schema.size() + " 个参数";
            int countWidth = ModernUi.textWidth(countLabel, ModernUi.TextSize.SMALL, false) + 12;
            ModernUi.drawRoundedBox(
                    graphics,
                    cardX + 16,
                    cardY + 19,
                    countWidth,
                    15,
                    5,
                    0x288F7CFF,
                    0x188F7CFF,
                    0x108F7CFF);
            ModernUi.drawText(
                    graphics,
                    countLabel,
                    cardX + 22,
                    cardY + 22,
                    0xFFB8AAFF,
                    ModernUi.TextSize.SMALL,
                    false);
        }

        String statusText = running ? "运行中" : (entry.enabled ? "待机" : "已关闭");
        int statusColor = running
                ? 0xFFA9EFCA
                : (entry.enabled ? 0xFFF3D397 : ModernUi.MUTED);
        int statusBackground = running
                ? 0x2259E2A2
                : (entry.enabled ? 0x24E5B85E : 0x0CFFFFFF);
        int dotColor = running ? ModernUi.GREEN : (entry.enabled ? ModernUi.AMBER : 0xFF656277);
        ModernUi.drawRoundedRect(
                graphics,
                statusX,
                statusY,
                STATUS_WIDTH,
                22,
                11,
                statusBackground);
        ModernUi.drawCircle(graphics, statusX + 11, headerCenterY, 3, dotColor);
        ModernUi.drawText(
                graphics,
                statusText,
                statusX + 18,
                headerCenterY - 5,
                statusColor,
                ModernUi.TextSize.SMALL,
                false);

        boolean switchHovered = inside(
                mouseX,
                mouseY,
                toggleX,
                toggleY,
                TOGGLE_WIDTH,
                TOGGLE_HEIGHT);
        if (switchHovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        ModernUi.drawSwitch(
                graphics,
                toggleX,
                toggleY,
                TOGGLE_WIDTH,
                TOGGLE_HEIGHT,
                entry.enabled,
                running,
                switchHovered);

        if (!expanded || entry.schemaError != null) {
            return;
        }

        int paramsTop = cardY + headerHeight;
        graphics.fill(cardX + 13, paramsTop, cardRight - 13, paramsTop + 1, 0x408F7CFF);
        ModernUi.drawText(
                graphics,
                "参数设置",
                cardX + 16,
                paramsTop + 5,
                0xFFC5BDF2,
                ModernUi.TextSize.SMALL,
                true);

        for (ParamControl control : controlList) {
            renderParam(graphics, control, mouseX, mouseY);
        }
    }

    private void renderParam(
            GuiGraphics graphics,
            ParamControl control,
            int mouseX,
            int mouseY) {
        Rect row = paramRect(control.order);
        int centerY = row.y() + row.height() / 2;
        boolean rowHovered = inside(mouseX, mouseY, row.x(), row.y(), row.width(), row.height());
        ModernUi.drawRoundedBox(
                graphics,
                row.x(),
                row.y(),
                row.width(),
                row.height(),
                9,
                rowHovered ? 0x16FFFFFF : 0x0BFFFFFF,
                0x5E090910,
                0x5206060B);

        int labelWidth = Math.max(105, Math.min(158, (int) (row.width() * 0.34F)));
        int textX = row.x() + 12;
        int controlX = row.x() + labelWidth;
        int controlRight = row.right() - 12;

        String name = ModernUi.fitText(
                control.schema.name(),
                ModernUi.TextSize.NORMAL,
                true,
                labelWidth - 20);
        ModernUi.drawText(
                graphics,
                name,
                textX,
                row.y() + 4,
                ModernUi.TEXT,
                ModernUi.TextSize.NORMAL,
                true);
        String meta = ModernUi.fitText(
                metadata(control.schema),
                ModernUi.TextSize.SMALL,
                false,
                labelWidth - 20);
        ModernUi.drawText(
                graphics,
                meta,
                textX,
                row.y() + 21,
                ModernUi.MUTED,
                ModernUi.TextSize.SMALL,
                false);

        switch (control.schema) {
            case IntParam ignored -> renderSlider(graphics, control, controlX, controlRight, centerY, mouseX, mouseY);
            case FloatParam ignored -> renderSlider(graphics, control, controlX, controlRight, centerY, mouseX, mouseY);
            case BoolParam ignored -> renderBoolean(graphics, control, controlRight, centerY, mouseX, mouseY);
            case StringParam ignored -> renderTextEditor(
                    graphics,
                    control,
                    controlX,
                    controlRight,
                    centerY,
                    mouseX,
                    mouseY);
            case KeyParam ignored -> renderKeyBinding(graphics, control, controlX, centerY, mouseX, mouseY);
            case SelectParam ignored -> renderSelect(
                    graphics,
                    control,
                    controlX,
                    controlRight,
                    centerY,
                    mouseX,
                    mouseY);
        }
    }

    private void renderSlider(
            GuiGraphics graphics,
            ParamControl control,
            int controlX,
            int controlRight,
            int centerY,
            int mouseX,
            int mouseY) {
        SliderLayout layout = sliderLayout(controlX, controlRight);
        ModernUi.drawText(
                graphics,
                formatNumber(control.minimum()),
                controlX,
                centerY - 5,
                ModernUi.FAINT,
                ModernUi.TextSize.SMALL,
                false);

        ModernUi.drawRoundedRect(
                graphics,
                layout.trackX(),
                centerY - 2,
                layout.trackWidth(),
                4,
                2,
                0x25FFFFFF);
        float ratio = control.sliderRatio();
        int progressWidth = Math.round(layout.trackWidth() * ratio);
        if (progressWidth > 0) {
            ModernUi.drawRoundedRect(
                    graphics,
                    layout.trackX(),
                    centerY - 2,
                    progressWidth,
                    4,
                    2,
                    ModernUi.ACCENT_BRIGHT);
        }

        int knobX = layout.trackX() + progressWidth;
        ModernUi.drawCircle(graphics, knobX, centerY, 6, 0xFF8F7CFF);
        ModernUi.drawCircle(graphics, knobX, centerY, 3, 0xFFF7F4FF);

        int boxX = layout.outputX();
        ModernUi.drawRoundedBox(
                graphics,
                boxX,
                centerY - VALUE_BOX_HEIGHT / 2,
                OUTPUT_WIDTH,
                VALUE_BOX_HEIGHT,
                7,
                0x358F7CFF,
                0x218F7CFF,
                0x188076E0);
        String value = formatNumber(control.value());
        ModernUi.drawCenteredText(
                graphics,
                value,
                boxX + OUTPUT_WIDTH / 2,
                centerY - 5,
                0xFFE7E2FF,
                ModernUi.TextSize.SMALL,
                false);

        if (inside(mouseX, mouseY, controlX, centerY - 14, controlRight - controlX, 28)) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
    }

    private void renderBoolean(
            GuiGraphics graphics,
            ParamControl control,
            int controlRight,
            int centerY,
            int mouseX,
            int mouseY) {
        int toggleX = controlRight - PARAM_TOGGLE_WIDTH;
        int toggleY = centerY - PARAM_TOGGLE_HEIGHT / 2;
        boolean hovered = inside(
                mouseX,
                mouseY,
                toggleX,
                toggleY,
                PARAM_TOGGLE_WIDTH,
                PARAM_TOGGLE_HEIGHT);
        if (hovered) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        ModernUi.drawSwitch(
                graphics,
                toggleX,
                toggleY,
                PARAM_TOGGLE_WIDTH,
                PARAM_TOGGLE_HEIGHT,
                control.booleanValue(),
                false,
                hovered);
    }

    private void renderTextEditor(
            GuiGraphics graphics,
            ParamControl control,
            int controlX,
            int controlRight,
            int centerY,
            int mouseX,
            int mouseY) {
        int width = Math.max(60, controlRight - controlX - 18);
        control.editor.setX(controlX);
        control.editor.setY(centerY - EDITOR_HEIGHT / 2);
        control.editor.setWidth(width);
        control.editor.render(graphics, mouseX, mouseY, 0.0F);
        if (!control.valid) {
            ModernUi.drawCircle(graphics, controlRight - 8, centerY, 7, 0x28FF7185);
            ModernUi.drawCenteredText(
                    graphics,
                    "!",
                    controlRight - 8,
                    centerY - 6,
                    0xFFFF7C8B,
                    ModernUi.TextSize.NORMAL,
                    true);
        }
    }

    private void renderKeyBinding(
            GuiGraphics graphics,
            ParamControl control,
            int controlX,
            int centerY,
            int mouseX,
            int mouseY) {
        boolean listening = owner.isCapturing(entry.scriptName, control.schema.name());
        boolean hovered = inside(
                mouseX,
                mouseY,
                controlX,
                centerY - KEY_BIND_HEIGHT / 2,
                KEY_BIND_WIDTH,
                KEY_BIND_HEIGHT);
        if (hovered || listening) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        int border = listening
                ? 0xCCB29CFF
                : (hovered ? 0x998F7CFF : ModernUi.LINE_STRONG);
        int top = listening ? 0x308F7CFF : (hovered ? 0x208F7CFF : 0x0CFFFFFF);
        int bottom = listening ? 0x248F7CFF : (hovered ? 0x188F7CFF : 0x08FFFFFF);
        ModernUi.drawRoundedBox(
                graphics,
                controlX,
                centerY - KEY_BIND_HEIGHT / 2,
                KEY_BIND_WIDTH,
                KEY_BIND_HEIGHT,
                8,
                border,
                top,
                bottom);
        String label = listening ? "..." : stringify(control.value());
        ModernUi.drawCenteredText(
                graphics,
                label,
                controlX + KEY_BIND_WIDTH / 2,
                centerY - 5,
                listening ? 0xFFFFFFFF : 0xFFF1ECFF,
                ModernUi.TextSize.SMALL,
                true);
    }

    private void renderSelect(
            GuiGraphics graphics,
            ParamControl control,
            int controlX,
            int controlRight,
            int centerY,
            int mouseX,
            int mouseY) {
        SelectParam schema = (SelectParam) control.schema;
        boolean open = owner.isDropdownOpen(entry.scriptName, schema.name());
        boolean hovered = inside(
                mouseX,
                mouseY,
                controlX,
                centerY - SELECT_HEIGHT / 2,
                controlRight - controlX,
                SELECT_HEIGHT);
        if (hovered || open) {
            graphics.requestCursor(CursorTypes.POINTING_HAND);
        }
        int border = open
                ? 0xCCB29CFF
                : (hovered ? 0x998F7CFF : ModernUi.LINE_STRONG);
        int top = open ? 0x308F7CFF : (hovered ? 0x208F7CFF : 0x0CFFFFFF);
        int bottom = open ? 0x248F7CFF : (hovered ? 0x188F7CFF : 0x08FFFFFF);
        ModernUi.drawRoundedBox(
                graphics,
                controlX,
                centerY - SELECT_HEIGHT / 2,
                controlRight - controlX,
                SELECT_HEIGHT,
                8,
                border,
                top,
                bottom);
        String value = ModernUi.fitText(
                stringify(control.value()),
                ModernUi.TextSize.SMALL,
                true,
                Math.max(20, controlRight - controlX - 30));
        ModernUi.drawText(
                graphics,
                value,
                controlX + 9,
                centerY - 5,
                open ? 0xFFFFFFFF : 0xFFF1ECFF,
                ModernUi.TextSize.SMALL,
                true);
        int arrowX = controlRight - 15;
        int arrowY = centerY - 1;
        ModernUi.drawLine(
                graphics,
                arrowX,
                arrowY,
                arrowX + 4,
                arrowY + 4,
                open ? 0xFFFFFFFF : 0xFFAAA5BA);
        ModernUi.drawLine(
                graphics,
                arrowX + 4,
                arrowY + 4,
                arrowX + 8,
                arrowY,
                open ? 0xFFFFFFFF : 0xFFAAA5BA);

        if (!open) {
            return;
        }
        Rect row = paramRect(control.order);
        int menuX = controlX;
        int menuWidth = controlRight - controlX;
        int menuY = row.y() + ParamLayout.ROW_HEIGHT + ParamLayout.SELECT_MENU_OFFSET;
        int menuHeight = ParamLayout.selectMenuHeight(schema);
        ModernUi.drawRoundedBox(
                graphics,
                menuX,
                menuY,
                menuWidth,
                menuHeight,
                7,
                0x668F7CFF,
                0xF0181724,
                0xF010101A);
        for (int index = 0; index < schema.options().size(); index++) {
            String option = schema.options().get(index);
            int optionY = menuY + ParamLayout.SELECT_MENU_PADDING
                    + index * ParamLayout.SELECT_OPTION_HEIGHT;
            boolean selected = option.equals(control.value());
            boolean optionHovered = inside(
                    mouseX,
                    mouseY,
                    menuX + 3,
                    optionY,
                    menuWidth - 6,
                    ParamLayout.SELECT_OPTION_HEIGHT);
            if (selected || optionHovered) {
                ModernUi.drawRoundedRect(
                        graphics,
                        menuX + 3,
                        optionY,
                        menuWidth - 6,
                        ParamLayout.SELECT_OPTION_HEIGHT,
                        5,
                        selected ? 0x348F7CFF : 0x12FFFFFF);
            }
            String label = ModernUi.fitText(
                    option,
                    ModernUi.TextSize.SMALL,
                    selected,
                    menuWidth - 26);
            ModernUi.drawText(
                    graphics,
                    label,
                    menuX + 10,
                    optionY + 6,
                    selected ? 0xFFFFFFFF : 0xFFCFC9DF,
                    ModernUi.TextSize.SMALL,
                    selected);
            if (selected) {
                ModernUi.drawCircle(
                        graphics,
                        menuX + menuWidth - 12,
                        optionY + ParamLayout.SELECT_OPTION_HEIGHT / 2,
                        2,
                        ModernUi.ACCENT_BRIGHT);
            }
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == 1) {
            clearActiveEditor();
            draggingSlider = null;
            if (ScriptBrowserWidget.canExpand(entry)) {
                Minecraft.getInstance().execute(() -> owner.toggleExpansion(entry));
            }
            return true;
        }
        if (event.button() != 0) {
            return false;
        }

        if (isScriptSwitchAt(event.x(), event.y())) {
            clearActiveEditor();
            ScriptManager.INSTANCE.setEnabled(entry.scriptName, !entry.enabled);
            return true;
        }

        if (!expanded || entry.schemaError != null) {
            return false;
        }

        for (ParamControl control : controlList) {
            Rect row = paramRect(control.order);
            int centerY = row.y() + row.height() / 2;
            int labelWidth = Math.max(105, Math.min(158, (int) (row.width() * 0.34F)));
            int controlX = row.x() + labelWidth;
            int controlRight = row.right() - 12;

            if (control.schema instanceof SelectParam select) {
                if (inside(
                        event.x(),
                        event.y(),
                        controlX,
                        centerY - SELECT_HEIGHT / 2,
                        controlRight - controlX,
                        SELECT_HEIGHT)) {
                    clearActiveEditor();
                    draggingSlider = null;
                    Minecraft.getInstance().execute(
                            () -> owner.toggleDropdown(entry, select.name()));
                    return true;
                }
                if (owner.isDropdownOpen(entry.scriptName, select.name())) {
                    int menuX = controlX;
                    int menuY = row.y()
                            + ParamLayout.ROW_HEIGHT
                            + ParamLayout.SELECT_MENU_OFFSET;
                    int menuWidth = controlRight - controlX;
                    int optionsY = menuY + ParamLayout.SELECT_MENU_PADDING;
                    int menuHeight = ParamLayout.selectMenuHeight(select);
                    if (inside(
                            event.x(),
                            event.y(),
                            menuX,
                            menuY,
                            menuWidth,
                            menuHeight)) {
                        int index = (int) ((event.y() - optionsY)
                                / ParamLayout.SELECT_OPTION_HEIGHT);
                        if (index >= 0 && index < select.options().size()) {
                            String option = select.options().get(index);
                            clearActiveEditor();
                            draggingSlider = null;
                            Minecraft.getInstance().execute(() -> {
                                control.setValue(option);
                                owner.saveEntry(entry);
                                owner.closeDropdown(entry, select.name());
                            });
                        }
                        return true;
                    }
                }
            }

            if (!inside(event.x(), event.y(), row.x(), row.y(), row.width(), row.height())) {
                continue;
            }

            switch (control.schema) {
                case IntParam ignored -> {
                    prepareSliderClick(control, controlX, controlRight, event.x());
                    return true;
                }
                case FloatParam ignored -> {
                    prepareSliderClick(control, controlX, controlRight, event.x());
                    return true;
                }
                case BoolParam ignored -> {
                    if (inside(
                            event.x(),
                            event.y(),
                            controlRight - PARAM_TOGGLE_WIDTH,
                            centerY - PARAM_TOGGLE_HEIGHT / 2,
                            PARAM_TOGGLE_WIDTH,
                            PARAM_TOGGLE_HEIGHT)) {
                        clearActiveEditor();
                        control.setValue(!control.booleanValue());
                        owner.saveEntry(entry);
                        return true;
                    }
                }
                case StringParam ignored -> {
                    if (inside(
                            event.x(),
                            event.y(),
                            controlX,
                            centerY - EDITOR_HEIGHT / 2,
                            Math.max(60, controlRight - controlX - 18),
                            EDITOR_HEIGHT)) {
                        if (activeEditor != control.editor) {
                            clearActiveEditor();
                            activeEditor = control.editor;
                            activeEditor.setFocused(true);
                        }
                        return activeEditor.mouseClicked(event, doubleClick);
                    }
                }
                case KeyParam ignored -> {
                    if (inside(
                            event.x(),
                            event.y(),
                            controlX,
                            centerY - KEY_BIND_HEIGHT / 2,
                            KEY_BIND_WIDTH,
                            KEY_BIND_HEIGHT)) {
                        clearActiveEditor();
                        owner.startCapture(entry, control.schema.name());
                        return true;
                    }
                }
                case SelectParam ignored -> {
                    return false;
                }
            }
            return false;
        }
        return false;
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (draggingSlider != null) {
            draggingSlider = null;
            owner.saveEntry(entry);
            return true;
        }
        return activeEditor != null && activeEditor.mouseReleased(event);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double mouseX, double mouseY) {
        if (draggingSlider != null) {
            updateSliderFromMouse(draggingSlider, event.x());
            return true;
        }
        return activeEditor != null && activeEditor.mouseDragged(event, mouseX, mouseY);
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (activeEditor != null && event.key() == 257) {
            clearActiveEditor();
            return true;
        }
        return activeEditor != null && activeEditor.keyPressed(event);
    }

    @Override
    public boolean keyReleased(KeyEvent event) {
        return activeEditor != null && activeEditor.keyReleased(event);
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        return activeEditor != null && activeEditor.charTyped(event);
    }

    @Override
    public void setFocused(boolean focused) {
        if (activeEditor != null) {
            activeEditor.setFocused(focused);
            if (!focused) {
                owner.saveEntry(entry);
                activeEditor = null;
            }
        }
    }

    @Override
    public Component getNarration() {
        String state = entry.isRunning() ? "运行中" : (entry.enabled ? "待机" : "已关闭");
        return Component.literal(entry.displayName + "，" + state);
    }

    private void prepareSliderClick(ParamControl control, int controlX, int controlRight, double mouseX) {
        clearActiveEditor();
        draggingSlider = control;
        updateSliderFromMouse(control, mouseX);
    }

    private void updateSliderFromMouse(ParamControl control, double mouseX) {
        Rect row = paramRect(control.order);
        int labelWidth = Math.max(105, Math.min(158, (int) (row.width() * 0.34F)));
        SliderLayout layout = sliderLayout(row.x() + labelWidth, row.right() - 12);
        double ratio = (mouseX - layout.trackX()) / Math.max(1.0, layout.trackWidth());
        ratio = Math.max(0.0, Math.min(1.0, ratio));
        control.setValue(control.valueForRatio(ratio));
    }

    private SliderLayout sliderLayout(int controlX, int controlRight) {
        int trackX = controlX + 28;
        int outputX = controlRight - OUTPUT_WIDTH;
        int trackWidth = Math.max(20, outputX - trackX - 10);
        return new SliderLayout(trackX, trackWidth, outputX);
    }

    private void clearActiveEditor() {
        if (activeEditor != null) {
            activeEditor.setFocused(false);
            owner.saveEntry(entry);
            activeEditor = null;
        }
    }

    private void drawScriptName(GuiGraphics graphics, int x, int y, int maxWidth) {
        String extension = ".py";
        int extensionWidth = ModernUi.textWidth(extension, ModernUi.TextSize.SMALL, false);
        int nameMaxWidth = Math.max(20, maxWidth - extensionWidth - 5);
        String name = ModernUi.fitText(
                entry.displayName,
                ModernUi.TextSize.NORMAL,
                true,
                nameMaxWidth);
        int nameWidth = ModernUi.drawText(
                graphics,
                name,
                x,
                y,
                ModernUi.TEXT,
                ModernUi.TextSize.NORMAL,
                true);
        ModernUi.drawText(
                graphics,
                extension,
                x + nameWidth + 5,
                y + 3,
                ModernUi.FAINT,
                ModernUi.TextSize.SMALL,
                false);
    }

    private boolean isScriptSwitchAt(double mouseX, double mouseY) {
        int toggleX = getX() + getWidth() - TOGGLE_WIDTH - 14;
        int toggleY = getY() + CARD_INSET + headerHeight / 2 - TOGGLE_HEIGHT / 2;
        return inside(mouseX, mouseY, toggleX, toggleY, TOGGLE_WIDTH, TOGGLE_HEIGHT);
    }

    boolean isDropdownInteraction(
            String paramName,
            double mouseX,
            double mouseY) {
        ParamControl control = controls.get(paramName);
        if (!(control.schema instanceof SelectParam select)
                || !owner.isDropdownOpen(entry.scriptName, paramName)) {
            return false;
        }
        Rect row = paramRect(control.order);
        int centerY = row.y() + row.height() / 2;
        int labelWidth = Math.max(105, Math.min(158, (int) (row.width() * 0.34F)));
        int controlX = row.x() + labelWidth;
        int controlRight = row.right() - 12;
        if (inside(
                mouseX,
                mouseY,
                controlX,
                centerY - SELECT_HEIGHT / 2,
                controlRight - controlX,
                SELECT_HEIGHT)) {
            return true;
        }
        int menuY = row.y() + ParamLayout.ROW_HEIGHT + ParamLayout.SELECT_MENU_OFFSET;
        return inside(
                mouseX,
                mouseY,
                controlX,
                menuY,
                controlRight - controlX,
                ParamLayout.selectMenuHeight(select));
    }

    private Rect paramRect(int order) {
        int x = getX() + 13;
        int width = getWidth() - 26;
        int y = getY() + CARD_INSET
                + headerHeight
                + ParamLayout.HEADING_HEIGHT;
        for (int index = 0; index < order; index++) {
            ParamControl control = controlList.get(index);
            y += ParamLayout.ROW_HEIGHT + ParamLayout.ROW_GAP;
            y += ParamLayout.extraHeight(
                    control.schema,
                    owner.isDropdownOpen(entry.scriptName, control.schema.name()));
        }
        return new Rect(x, y, width, ParamLayout.ROW_HEIGHT);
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

    private static String metadata(ParamSchema schema) {
        return switch (schema) {
            case IntParam value -> "int · " + value.min() + " .. " + value.max();
            case FloatParam value -> "float · " + formatNumber(value.min()) + " .. "
                    + formatNumber(value.max()) + " · " + formatNumber(value.precision());
            case BoolParam ignored -> "bool";
            case StringParam value -> "string · " + value.maxLen();
            case SelectParam value -> "select · " + value.options().size() + " 项";
            case KeyParam value -> value.allowed().isEmpty()
                    ? "key · 键盘 / 鼠标"
                    : "key · " + String.join(" / ", value.allowed());
        };
    }

    private static String stringify(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String formatNumber(Object value) {
        if (value instanceof Float floatValue) {
            return Float.toString(floatValue);
        }
        if (value instanceof Number number) {
            return Integer.toString(number.intValue());
        }
        return stringify(value);
    }

    private record Rect(int x, int y, int width, int height) {
        int right() {
            return x + width;
        }
    }

    private record SliderLayout(int trackX, int trackWidth, int outputX) {
    }

    private static final class ParamControl {
        private final int order;
        private final ScriptEntry entry;
        private final ParamSchema schema;
        private final ModernEditBox editor;
        private Object value;
        private boolean valid = true;

        private ParamControl(ScriptEntry entry, ParamSchema schema, int order) {
            this.order = order;
            this.entry = entry;
            this.schema = schema;
            Object current = entry.params.get(schema.name());
            try {
                this.value = schema.validate(current == null ? schema.defaultValue() : current);
            } catch (IllegalArgumentException exception) {
                this.value = schema.defaultValue();
            }

            if (schema instanceof StringParam stringParam) {
                this.editor = new ModernEditBox(stringify(value), stringParam.maxLen());
                this.editor.setValue(stringify(value));
                this.editor.setResponder(this::updateString);
            } else {
                this.editor = null;
            }
        }

        private void updateString(String raw) {
            try {
                value = schema.validate(raw);
                valid = true;
                entry.params.set(schema.name(), value);
            } catch (IllegalArgumentException exception) {
                valid = false;
            }
            if (editor != null) {
                editor.setInvalid(!valid);
            }
        }

        private void setValue(Object next) {
            try {
                value = schema.validate(next);
                valid = true;
                if (editor != null) {
                    editor.setInvalid(false);
                }
                entry.params.set(schema.name(), value);
            } catch (IllegalArgumentException exception) {
                valid = false;
                if (editor != null) {
                    editor.setInvalid(true);
                }
            }
        }

        private boolean tryCaptureValue(Object next) {
            try {
                value = schema.validate(next);
                valid = true;
                entry.params.set(schema.name(), value);
                return true;
            } catch (IllegalArgumentException exception) {
                return false;
            }
        }

        private boolean booleanValue() {
            return Boolean.TRUE.equals(value);
        }

        private Object value() {
            return value;
        }

        private double minimum() {
            return switch (schema) {
                case IntParam value -> value.min();
                case FloatParam value -> value.min();
                default -> 0.0;
            };
        }

        private double maximum() {
            return switch (schema) {
                case IntParam value -> value.max();
                case FloatParam value -> value.max();
                default -> 1.0;
            };
        }

        private float sliderRatio() {
            double min = minimum();
            double max = maximum();
            if (max <= min) {
                return 0.0F;
            }
            double current = value instanceof Number number ? number.doubleValue() : min;
            return (float) Math.max(0.0, Math.min(1.0, (current - min) / (max - min)));
        }

        private Object valueForRatio(double ratio) {
            double min = minimum();
            double max = maximum();
            double raw = min + Math.max(0.0, Math.min(1.0, ratio)) * (max - min);
            if (schema instanceof IntParam intParam) {
                long rounded = Math.round(raw);
                return (int) Math.max(intParam.min(), Math.min(intParam.max(), rounded));
            }
            FloatParam floatParam = (FloatParam) schema;
            return floatParam.quantize(raw);
        }
    }
}
