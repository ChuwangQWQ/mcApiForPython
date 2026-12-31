package com.pycraft.client.script;

import com.mojang.blaze3d.platform.cursor.CursorTypes;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.narration.NarratedElementType;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.network.chat.Component;

final class ModernEditBox extends AbstractWidget {
    private static final int PADDING = 10;

    private final String hint;
    private final int maxLength;
    private String value = "";
    private int cursor;
    private boolean selectAll;
    private boolean invalid;
    private boolean centered;
    private Consumer<String> responder;

    ModernEditBox(String hint, int maxLength) {
        super(0, 0, 180, 28, Component.literal(hint));
        this.hint = hint;
        this.maxLength = maxLength;
    }

    void setResponder(Consumer<String> responder) {
        this.responder = responder;
    }

    void setInvalid(boolean invalid) {
        this.invalid = invalid;
    }

    void setCentered(boolean centered) {
        this.centered = centered;
    }

    String getValue() {
        return value;
    }

    void setValue(String value) {
        String normalized = value == null ? "" : value;
        if (normalized.length() > maxLength) {
            normalized = normalized.substring(0, maxLength);
        }
        this.value = normalized;
        this.cursor = normalized.length();
        this.selectAll = false;
        if (responder != null) {
            responder.accept(normalized);
        }
    }

    int getInnerWidth() {
        return Math.max(1, getWidth() - PADDING * 2);
    }

    @Override
    protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        int border = invalid
                ? 0xA0FF7185
                : (isFocused() ? 0x99B29CFF : ModernUi.LINE_STRONG);
        int top = invalid
                ? 0x21FF7185
                : (isFocused() ? 0x1A8F7CFF : 0x10080810);
        int bottom = invalid
                ? 0x18FF7185
                : (isFocused() ? 0x148F7CFF : 0x0C080810);
        if (isFocused() || invalid) {
            ModernUi.drawRoundedRect(
                    graphics,
                    getX() - 2,
                    getY() - 2,
                    getWidth() + 4,
                    getHeight() + 4,
                    10,
                    invalid ? 0x28FF7185 : 0x188F7CFF);
        }
        ModernUi.drawRoundedBox(
                graphics,
                getX(),
                getY(),
                getWidth(),
                getHeight(),
                8,
                border,
                top,
                bottom);

        int textX = getX() + PADDING;
        int textY = getY() + (getHeight() - ModernUi.TextSize.NORMAL.lineHeight) / 2;
        int innerWidth = getInnerWidth();
        int visibleStart = 0;
        while (visibleStart < cursor
                && ModernUi.textWidth(
                                value.substring(visibleStart, cursor),
                                ModernUi.TextSize.NORMAL,
                                false)
                        > innerWidth) {
            visibleStart++;
        }
        int visibleEnd = value.length();
        while (visibleEnd > visibleStart
                && ModernUi.textWidth(
                                value.substring(visibleStart, visibleEnd),
                                ModernUi.TextSize.NORMAL,
                                false)
                        > innerWidth) {
            visibleEnd--;
        }
        String visible = value.substring(visibleStart, visibleEnd);
        int visibleWidth = ModernUi.textWidth(
                visible,
                ModernUi.TextSize.NORMAL,
                false);
        int drawX = centered
                ? getX() + Math.max(PADDING, (getWidth() - visibleWidth) / 2)
                : textX;

        if (selectAll && !visible.isEmpty()) {
            ModernUi.drawRoundedRect(
                    graphics,
                    drawX - 2,
                    textY - 2,
                    Math.min(innerWidth, visibleWidth) + 4,
                    ModernUi.TextSize.NORMAL.lineHeight + 4,
                    3,
                    0x408F7CFF);
        }

        if (visible.isEmpty() && value.isEmpty()) {
            int hintWidth = ModernUi.textWidth(
                    hint,
                    ModernUi.TextSize.NORMAL,
                    false);
            ModernUi.drawText(
                    graphics,
                    hint,
                    centered
                            ? getX() + Math.max(PADDING, (getWidth() - hintWidth) / 2)
                            : textX,
                    textY,
                    ModernUi.FAINT,
                    ModernUi.TextSize.NORMAL,
                    false);
        } else if (!visible.isEmpty()) {
            ModernUi.drawText(
                    graphics,
                    visible,
                    drawX,
                    textY,
                    ModernUi.TEXT,
                    ModernUi.TextSize.NORMAL,
                    false);
        }

        if (isFocused() && (System.currentTimeMillis() / 530L) % 2L == 0L) {
            int cursorInView = Math.max(visibleStart, Math.min(cursor, visibleEnd));
            int cursorOffset = ModernUi.textWidth(
                    value.substring(visibleStart, cursorInView),
                    ModernUi.TextSize.NORMAL,
                    false);
            int cursorX = Math.min(getX() + getWidth() - PADDING + 1, drawX + cursorOffset);
            graphics.fill(
                    cursorX,
                    textY,
                    cursorX + 1,
                    textY + ModernUi.TextSize.NORMAL.lineHeight,
                    ModernUi.TEXT);
        }

        if (isHovered()) {
            graphics.requestCursor(CursorTypes.IBEAM);
        }
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (!isActive() || !isFocused()) {
            return false;
        }
        if (event.isSelectAll()) {
            selectAll = true;
            return true;
        }
        if (event.isCopy()) {
            if (selectAll) {
                Minecraft.getInstance().keyboardHandler.setClipboard(value);
            }
            return true;
        }
        if (event.isCut()) {
            if (selectAll) {
                Minecraft.getInstance().keyboardHandler.setClipboard(value);
                replaceSelection("");
            }
            return true;
        }
        if (event.isPaste()) {
            insertText(Minecraft.getInstance().keyboardHandler.getClipboard());
            return true;
        }

        return switch (event.key()) {
            case 259 -> {
                if (selectAll) {
                    replaceSelection("");
                } else {
                    deleteBeforeCursor();
                }
                yield true;
            }
            case 261 -> {
                if (selectAll) {
                    replaceSelection("");
                } else {
                    deleteAfterCursor();
                }
                yield true;
            }
            case 262 -> {
                selectAll = false;
                moveCursor(1);
                yield true;
            }
            case 263 -> {
                selectAll = false;
                moveCursor(-1);
                yield true;
            }
            case 268 -> {
                selectAll = false;
                cursor = 0;
                yield true;
            }
            case 269 -> {
                selectAll = false;
                cursor = value.length();
                yield true;
            }
            default -> false;
        };
    }

    @Override
    public boolean charTyped(CharacterEvent event) {
        if (!isActive() || !isFocused() || !event.isAllowedChatCharacter()) {
            return false;
        }
        insertText(event.codepointAsString());
        return true;
    }

    @Override
    public void onClick(MouseButtonEvent event, boolean doubleClick) {
        selectAll = false;
        cursor = cursorIndexAt(event.x());
    }

    @Override
    protected void onDrag(MouseButtonEvent event, double mouseX, double mouseY) {
        selectAll = false;
        cursor = cursorIndexAt(event.x());
    }

    @Override
    public void playDownSound(SoundManager soundManager) {
    }

    @Override
    protected void updateWidgetNarration(NarrationElementOutput output) {
        output.add(NarratedElementType.TITLE, Component.literal(hint));
    }

    private void insertText(String text) {
        if (text == null || text.isEmpty()) {
            return;
        }
        String filtered = text.replace("\n", "").replace("\r", "");
        if (!filtered.isEmpty()) {
            replaceSelection(filtered);
        }
    }

    private void replaceSelection(String replacement) {
        String prefix = selectAll ? "" : value.substring(0, cursor);
        String suffix = selectAll ? "" : value.substring(cursor);
        int room = maxLength - prefix.length() - suffix.length();
        if (room <= 0) {
            if (!replacement.isEmpty()) {
                return;
            }
            replacement = "";
        } else if (replacement.length() > room) {
            replacement = replacement.substring(0, room);
        }
        value = prefix + replacement + suffix;
        cursor = prefix.length() + replacement.length();
        selectAll = false;
        notifyResponder();
    }

    private void deleteBeforeCursor() {
        if (cursor <= 0 || value.isEmpty()) {
            return;
        }
        int start = value.offsetByCodePoints(cursor, -1);
        value = value.substring(0, start) + value.substring(cursor);
        cursor = start;
        notifyResponder();
    }

    private void deleteAfterCursor() {
        if (cursor >= value.length() || value.isEmpty()) {
            return;
        }
        int end = value.offsetByCodePoints(cursor, 1);
        value = value.substring(0, cursor) + value.substring(end);
        notifyResponder();
    }

    private void moveCursor(int delta) {
        int target = cursor;
        if (delta < 0 && target > 0) {
            target = value.offsetByCodePoints(target, -1);
        } else if (delta > 0 && target < value.length()) {
            target = value.offsetByCodePoints(target, 1);
        }
        cursor = target;
    }

    private void notifyResponder() {
        if (responder != null) {
            responder.accept(value);
        }
    }

    private int cursorIndexAt(double mouseX) {
        int textStart = getX() + PADDING;
        if (centered) {
            int fullWidth = ModernUi.textWidth(
                    value,
                    ModernUi.TextSize.NORMAL,
                    false);
            if (fullWidth < getInnerWidth()) {
                textStart = getX() + (getWidth() - fullWidth) / 2;
            }
        }
        int targetWidth = (int) Math.max(0.0, mouseX - textStart);
        int bestIndex = 0;
        int bestDistance = Integer.MAX_VALUE;
        for (int index = 0; index <= value.length(); ) {
            int prefixWidth = ModernUi.textWidth(
                    value.substring(0, index),
                    ModernUi.TextSize.NORMAL,
                    false);
            int distance = Math.abs(prefixWidth - targetWidth);
            if (distance < bestDistance) {
                bestDistance = distance;
                bestIndex = index;
            }
            if (index == value.length()) {
                break;
            }
            index += Character.charCount(value.codePointAt(index));
        }
        return bestIndex;
    }
}
