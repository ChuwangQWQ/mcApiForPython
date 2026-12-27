package com.pycraft.client.script;

import net.minecraft.client.gui.GuiGraphics;

final class ModernUi {
    static final int TEXT = 0xFFEDF5FB;
    static final int MUTED = 0xFF8695A7;
    static final int FAINT = 0xFF5F6E7F;
    static final int ACCENT = 0xFF8F7CFF;
    static final int ACCENT_BRIGHT = 0xFFB29CFF;
    static final int GREEN = 0xFF59E2A2;
    static final int AMBER = 0xFFF1BD64;
    static final int LINE = 0x16FFFFFF;
    static final int LINE_STRONG = 0x26FFFFFF;
    static final int ROW = 0xE31B1B27;
    static final int ROW_HOVER = 0xF0202030;

    private ModernUi() {
    }

    enum TextSize {
        SMALL(9.0F, 10),
        NORMAL(11.0F, 13),
        LARGE(15.0F, 18);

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
        drawRoundedRect(graphics, x - 8, y + 10, width + 16, height + 20, 27, 0x3C000000);
        drawRoundedRect(graphics, x - 4, y + 6, width + 8, height + 10, 23, 0x30000000);
        drawRoundedBox(
                graphics,
                x,
                y,
                width,
                height,
                18,
                0x1CFFFFFF,
                0xF011111D,
                0xF00C0C14);
        graphics.fillGradient(x + 18, y + 1, x + width - 18, y + 5, 0x16FFFFFF, 0x00FFFFFF);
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
        if (width > 2 && height > 2) {
            drawRoundedGradient(
                    graphics,
                    x + 1,
                    y + 1,
                    width - 2,
                    height - 2,
                    Math.max(0, radius - 1),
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
            drawRoundedRect(graphics, x - 3, y - 3, width + 6, height + 6, height / 2 + 3, 0x14FFFFFF);
        }
        drawRoundedBox(graphics, x, y, width, height, height / 2, border, top, bottom);

        int thumbRadius = height / 2 - 4;
        int thumbX = enabled ? x + width - thumbRadius - 4 : x + thumbRadius + 4;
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
