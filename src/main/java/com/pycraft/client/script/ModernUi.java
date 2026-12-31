package com.pycraft.client.script;

import net.minecraft.client.gui.GuiGraphics;

final class ModernUi {
    static final int TEXT = 0xFFF4F3FB;
    static final int MUTED = 0xFF9895AA;
    static final int FAINT = 0xFF696678;
    static final int ACCENT = 0xFF8F7CFF;
    static final int ACCENT_BRIGHT = 0xFFB29CFF;
    static final int ACCENT_CYAN = 0xFF63D9FF;
    static final int GREEN = 0xFF59E2A2;
    static final int AMBER = 0xFFF1BD64;
    static final int DANGER = 0xFFFF7185;
    static final int LINE = 0x16FFFFFF;
    static final int LINE_STRONG = 0x21FFFFFF;
    static final int ROW = 0xE31B1B27;
    static final int ROW_HOVER = 0xF0202030;

    // ---- 窗口布局尺寸 ----
    static final int WINDOW_SHADOW1_OFFSET_X = 6;
    static final int WINDOW_SHADOW1_OFFSET_Y = 14;
    static final int WINDOW_SHADOW1_PADDING_X = 12;
    static final int WINDOW_SHADOW1_PADDING_Y = 28;
    static final int WINDOW_SHADOW1_RADIUS = 31;

    static final int WINDOW_SHADOW2_OFFSET_X = 3;
    static final int WINDOW_SHADOW2_OFFSET_Y = 7;
    static final int WINDOW_SHADOW2_PADDING_X = 6;
    static final int WINDOW_SHADOW2_PADDING_Y = 14;
    static final int WINDOW_SHADOW2_RADIUS = 24;

    static final int WINDOW_RADIUS = 19;
    static final int WINDOW_GLOW_INSET_X = 18;
    static final int WINDOW_GLOW_TOP_OFFSET_Y = 2;
    static final int WINDOW_GLOW_PRIMARY_MAX_HEIGHT = 240;
    static final int WINDOW_GLOW_PRIMARY_HEIGHT_DIVISOR = 3;
    static final int WINDOW_GLOW_SECONDARY_MAX_HEIGHT = 190;
    static final int WINDOW_GLOW_SECONDARY_HEIGHT_DIVISOR = 4;
    static final int WINDOW_TOP_GLOW_OFFSET_Y = 1;
    static final int WINDOW_TOP_GLOW_HEIGHT = 2;

    // ---- 圆角盒边框 ----
    static final int BOX_BORDER_WIDTH = 1;

    // ---- 开关控件 ----
    static final int SWITCH_HOVER_PADDING = 3;
    static final int SWITCH_THUMB_MARGIN = 4;
    static final int SWITCH_THUMB_EDGE_OFFSET = 3;

    private ModernUi() {
    }

    enum TextSize {
        TINY(7.0F, 8),
        MICRO(8.0F, 9),
        SMALL(9.0F, 10),
        CAPTION(10.0F, 12),
        NORMAL(11.0F, 13),
        BODY(12.0F, 14),
        PARAM(14.0F, 16),
        LARGE(15.0F, 17),
        TITLE(16.0F, 18);

        final float pixelSize;
        final int lineHeight;

        TextSize(float pixelSize, int lineHeight) {
            this.pixelSize = pixelSize;
            this.lineHeight = lineHeight;
        }
    }

    static int textWidth(String value, TextSize size, boolean bold) {
        return ModernTextRenderer.textWidth(value, size, bold);
    }

    static int drawText(
            GuiGraphics graphics,
            String value,
            int x,
            int y,
            int color,
            TextSize size,
            boolean bold) {
        return ModernTextRenderer.drawText(graphics, value, x, y, color, size, bold);
    }

    static int drawCenteredText(
            GuiGraphics graphics,
            String value,
            int centerX,
            int y,
            int color,
            TextSize size,
            boolean bold) {
        int width = textWidth(value, size, bold);
        drawText(graphics, value, centerX - width / 2, y, color, size, bold);
        return width;
    }

    static String fitText(String value, TextSize size, boolean bold, int maxWidth) {
        if (maxWidth <= 0) {
            return "";
        }
        if (textWidth(value, size, bold) <= maxWidth) {
            return value;
        }

        String ellipsis = "...";
        if (textWidth(ellipsis, size, bold) > maxWidth) {
            return "";
        }

        StringBuilder prefix = new StringBuilder();
        for (int offset = 0; offset < value.length(); ) {
            int codePoint = value.codePointAt(offset);
            int nextOffset = offset + Character.charCount(codePoint);
            int previousLength = prefix.length();
            prefix.appendCodePoint(codePoint);
            if (textWidth(prefix + ellipsis, size, bold) > maxWidth) {
                prefix.setLength(previousLength);
                break;
            }
            offset = nextOffset;
        }
        return prefix + ellipsis;
    }

    static void drawWindow(GuiGraphics graphics, int x, int y, int width, int height) {
        drawRoundedRect(
                graphics,
                x - WINDOW_SHADOW1_OFFSET_X,
                y + WINDOW_SHADOW1_OFFSET_Y,
                width + WINDOW_SHADOW1_PADDING_X,
                height + WINDOW_SHADOW1_PADDING_Y,
                WINDOW_SHADOW1_RADIUS,
                0x42000000);
        drawRoundedRect(
                graphics,
                x - WINDOW_SHADOW2_OFFSET_X,
                y + WINDOW_SHADOW2_OFFSET_Y,
                width + WINDOW_SHADOW2_PADDING_X,
                height + WINDOW_SHADOW2_PADDING_Y,
                WINDOW_SHADOW2_RADIUS,
                0x32000000);
        drawRoundedBox(
                graphics,
                x,
                y,
                width,
                height,
                WINDOW_RADIUS,
                0x1BFFFFFF,
                0xF511111D,
                0xF5090910);
        graphics.fillGradient(
                x + WINDOW_GLOW_INSET_X,
                y + WINDOW_GLOW_TOP_OFFSET_Y,
                x + width / 2,
                y + Math.min(
                        WINDOW_GLOW_PRIMARY_MAX_HEIGHT,
                        height / WINDOW_GLOW_PRIMARY_HEIGHT_DIVISOR),
                0x269F7CFF,
                0x009F7CFF);
        graphics.fillGradient(
                x + width / 2,
                y + WINDOW_GLOW_TOP_OFFSET_Y,
                x + width - WINDOW_GLOW_INSET_X,
                y + Math.min(
                        WINDOW_GLOW_SECONDARY_MAX_HEIGHT,
                        height / WINDOW_GLOW_SECONDARY_HEIGHT_DIVISOR),
                0x1463D9FF,
                0x0063D9FF);
        graphics.fillGradient(
                x + WINDOW_GLOW_INSET_X,
                y + WINDOW_TOP_GLOW_OFFSET_Y,
                x + width - WINDOW_GLOW_INSET_X,
                y + WINDOW_TOP_GLOW_OFFSET_Y + WINDOW_TOP_GLOW_HEIGHT,
                0x12FFFFFF,
                0x00FFFFFF);
    }

    static void drawRoundedBox(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int borderColor,
            int topColor,
            int bottomColor) {
        drawRoundedRect(graphics, x, y, width, height, radius, borderColor);
        if (width > BOX_BORDER_WIDTH * 2 && height > BOX_BORDER_WIDTH * 2) {
            drawRoundedGradient(
                    graphics,
                    x + BOX_BORDER_WIDTH,
                    y + BOX_BORDER_WIDTH,
                    width - BOX_BORDER_WIDTH * 2,
                    height - BOX_BORDER_WIDTH * 2,
                    Math.max(0, radius - BOX_BORDER_WIDTH),
                    topColor,
                    bottomColor);
        }
    }

    static void drawRoundedRect(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int color) {
        if (width <= 0 || height <= 0 || (color >>> 24) == 0) {
            return;
        }

        int safeRadius = Math.min(radius, Math.min(width, height) / 2);
        if (height <= safeRadius * 2) {
            for (int row = 0; row < height; row++) {
                int inset = cornerInset(row, height, safeRadius);
                graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
            }
            return;
        }

        for (int row = 0; row < safeRadius; row++) {
            int inset = cornerInset(row, height, safeRadius);
            graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
        }
        graphics.fill(x, y + safeRadius, x + width, y + height - safeRadius, color);
        for (int row = height - safeRadius; row < height; row++) {
            int inset = cornerInset(row, height, safeRadius);
            graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
        }
    }

    static void drawRoundedGradient(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            int radius,
            int topColor,
            int bottomColor) {
        if (width <= 0 || height <= 0) {
            return;
        }

        int safeRadius = Math.min(radius, Math.min(width, height) / 2);
        if (height <= safeRadius * 2) {
            for (int row = 0; row < height; row++) {
                int inset = cornerInset(row, height, safeRadius);
                float progress = height <= 1 ? 0.0F : row / (float) (height - 1);
                graphics.fill(
                        x + inset,
                        y + row,
                        x + width - inset,
                        y + row + 1,
                        lerpColor(topColor, bottomColor, progress));
            }
            return;
        }

        float denominator = height - 1.0F;
        for (int row = 0; row < safeRadius; row++) {
            int inset = cornerInset(row, height, safeRadius);
            graphics.fill(
                    x + inset,
                    y + row,
                    x + width - inset,
                    y + row + 1,
                    lerpColor(topColor, bottomColor, row / denominator));
        }

        float middleTopProgress = safeRadius / denominator;
        float middleBottomProgress = (height - safeRadius - 1) / denominator;
        graphics.fillGradient(
                x,
                y + safeRadius,
                x + width,
                y + height - safeRadius,
                lerpColor(topColor, bottomColor, middleTopProgress),
                lerpColor(topColor, bottomColor, middleBottomProgress));

        for (int row = height - safeRadius; row < height; row++) {
            int inset = cornerInset(row, height, safeRadius);
            graphics.fill(
                    x + inset,
                    y + row,
                    x + width - inset,
                    y + row + 1,
                    lerpColor(topColor, bottomColor, row / denominator));
        }
    }

    static void drawCircle(GuiGraphics graphics, int centerX, int centerY, int radius, int color) {
        drawRoundedRect(
                graphics,
                centerX - radius,
                centerY - radius,
                radius * 2 + 1,
                radius * 2 + 1,
                radius,
                color);
    }

    static void drawLine(GuiGraphics graphics, int x0, int y0, int x1, int y1, int color) {
        int dx = Math.abs(x1 - x0);
        int dy = Math.abs(y1 - y0);
        int stepX = x0 < x1 ? 1 : -1;
        int stepY = y0 < y1 ? 1 : -1;
        int error = dx - dy;

        while (true) {
            graphics.fill(x0, y0, x0 + 1, y0 + 1, color);
            if (x0 == x1 && y0 == y1) {
                break;
            }
            int twiceError = error * 2;
            if (twiceError > -dy) {
                error -= dy;
                x0 += stepX;
            }
            if (twiceError < dx) {
                error += dx;
                y0 += stepY;
            }
        }
    }

    static void drawSwitch(
            GuiGraphics graphics,
            int x,
            int y,
            int width,
            int height,
            boolean enabled,
            boolean running,
            boolean hovered) {
        int border = enabled
                ? 0x70B29CFF
                : (hovered ? 0x42FFFFFF : 0x24FFFFFF);
        int top = enabled ? 0xFF9D89FF : 0xFF292938;
        int bottom = enabled ? 0xFF6B62D5 : 0xFF22222F;

        if (hovered && !enabled) {
            drawRoundedRect(
                    graphics,
                    x - SWITCH_HOVER_PADDING,
                    y - SWITCH_HOVER_PADDING,
                    width + SWITCH_HOVER_PADDING * 2,
                    height + SWITCH_HOVER_PADDING * 2,
                    height / 2 + SWITCH_HOVER_PADDING,
                    0x14FFFFFF);
        }
        drawRoundedBox(graphics, x, y, width, height, height / 2, border, top, bottom);

        int thumbRadius = height / 2 - SWITCH_THUMB_MARGIN;
        int thumbX = enabled
                ? x + width - thumbRadius - SWITCH_THUMB_EDGE_OFFSET
                : x + thumbRadius + SWITCH_THUMB_EDGE_OFFSET;
        int thumbY = y + height / 2;
        drawCircle(graphics, thumbX, thumbY, thumbRadius, enabled ? 0xFFFFFFFF : 0xFFAAA7B9);
    }

    static int lerpColor(int from, int to, float progress) {
        float clamped = Math.max(0.0F, Math.min(1.0F, progress));
        int alpha = lerpChannel(from >>> 24, to >>> 24, clamped);
        int red = lerpChannel(from >>> 16, to >>> 16, clamped);
        int green = lerpChannel(from >>> 8, to >>> 8, clamped);
        int blue = lerpChannel(from, to, clamped);
        return alpha << 24 | red << 16 | green << 8 | blue;
    }

    private static int lerpChannel(int from, int to, float progress) {
        int start = from & 0xFF;
        int end = to & 0xFF;
        return Math.round(start + (end - start) * progress);
    }

    private static int cornerInset(int row, int height, int radius) {
        if (radius <= 0) {
            return 0;
        }

        int edgeDistance = Math.min(row, height - 1 - row);
        if (edgeDistance >= radius) {
            return 0;
        }

        double dy = radius - edgeDistance - 0.5;
        double squared = Math.max(0.0, radius * radius - dy * dy);
        return (int) Math.round(radius - Math.sqrt(squared));
    }
}