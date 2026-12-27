package com.pycraft.client.render;

public final class ColorParser {
    private ColorParser() {
    }

    /**
     * Parses #RRGGBB or #RRGGBBAA and returns GuiGraphics ARGB.
     */
    public static int parse(String hex) {
        if (hex == null) {
            throw new IllegalArgumentException("color is missing");
        }
        String value = hex.startsWith("#") ? hex.substring(1) : hex;
        if (value.length() != 6 && value.length() != 8) {
            throw new IllegalArgumentException("Invalid color: " + hex);
        }

        final int rgba;
        try {
            rgba = Integer.parseUnsignedInt(value, 16);
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("Invalid color: " + hex, exception);
        }

        if (value.length() == 6) {
            return 0xFF000000 | rgba;
        }

        int red = (rgba >>> 24) & 0xFF;
        int green = (rgba >>> 16) & 0xFF;
        int blue = (rgba >>> 8) & 0xFF;
        int alpha = rgba & 0xFF;
        return (alpha << 24) | (red << 16) | (green << 8) | blue;
    }
}
