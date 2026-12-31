package com.pycraft.client.script;

import com.pycraft.PyCraft;
import com.mojang.blaze3d.platform.NativeImage;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

final class ModernTextRenderer {
    private static final int MAX_CACHED_TEXTURES = 320;
    private static final AtomicLong TEXTURE_SEQUENCE = new AtomicLong();
    private static float fontScale = 1.0F;
    private static float uiScale = 1.0F;
    private static final Font BASE_FONT = loadFont();
    private static final BufferedImage MEASURE_IMAGE =
            new BufferedImage(1, 1, BufferedImage.TYPE_INT_ARGB);
    private static final Graphics2D MEASURE_GRAPHICS = createGraphics(MEASURE_IMAGE);
    private static final Map<MeasureKey, Integer> WIDTH_CACHE =
            new LinkedHashMap<>(256, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<MeasureKey, Integer> eldest) {
                    return size() > 1024;
                }
            };
    private static final Map<TextKey, CachedText> TEXTURE_CACHE =
            new LinkedHashMap<>(128, 0.75F, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<TextKey, CachedText> eldest) {
                    return false;
                }
            };

    private ModernTextRenderer() {
    }

    static void setFontScale(float scale) {
        fontScale = Math.max(0.75F, Math.min(1.20F, scale));
    }

    static void setUiScale(float scale) {
        uiScale = Math.max(0.60F, Math.min(2.00F, scale));
    }

    static int textWidth(String value, ModernUi.TextSize size, boolean bold) {
        if (value == null || value.isEmpty()) {
            return 0;
        }
        MeasureKey key = new MeasureKey(value, size, bold, fontScalePercent());
        Integer cached = WIDTH_CACHE.get(key);
        if (cached != null) {
            return cached;
        }
        int width = measure(value, size, bold);
        WIDTH_CACHE.put(key, width);
        return width;
    }

    static int drawText(
            GuiGraphics graphics,
            String value,
            int x,
            int y,
            int argb,
            ModernUi.TextSize size,
            boolean bold) {
        if (value == null || value.isEmpty()) {
            return 0;
        }

        int pixelDensity = Math.max(
                1,
                (int) Math.ceil(
                        Minecraft.getInstance().getWindow().getGuiScale() * uiScale));
        TextKey key = new TextKey(
                value,
                size,
                bold,
                argb,
                pixelDensity,
                fontScalePercent());
        CachedText cached = TEXTURE_CACHE.get(key);
        if (cached == null) {
            cached = createTexture(key);
            if (cached == null) {
                return textWidth(value, size, bold);
            }
            TEXTURE_CACHE.put(key, cached);
            trimTextureCache();
        }

        graphics.blit(
                RenderPipelines.GUI_TEXTURED,
                cached.textureId(),
                x,
                y,
                0.0F,
                0.0F,
                cached.logicalTextureWidth(),
                cached.logicalHeight(),
                cached.pixelWidth(),
                cached.pixelHeight(),
                cached.pixelWidth(),
                cached.pixelHeight());
        return cached.advanceWidth();
    }

    private static CachedText createTexture(TextKey key) {
        float textScale = key.fontScalePercent() / 100.0F;
        Rectangle2D bounds = fontFor(key.size(), key.bold(), textScale)
                .getStringBounds(key.text(), MEASURE_GRAPHICS.getFontRenderContext());
        int advanceWidth = Math.max(1, (int) Math.ceil(bounds.getWidth()));
        int logicalTextureWidth = advanceWidth + 2;
        int logicalHeight = Math.max(1, (int) Math.ceil(key.size().lineHeight * textScale));
        int pixelWidth = logicalTextureWidth * key.pixelDensity();
        int pixelHeight = logicalHeight * key.pixelDensity();

        BufferedImage image = new BufferedImage(pixelWidth, pixelHeight, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = createGraphics(image);
        try {
            graphics.scale(key.pixelDensity(), key.pixelDensity());
            Font font = fontFor(key.size(), key.bold(), textScale);
            graphics.setFont(font);
            FontMetrics metrics = graphics.getFontMetrics();
            float baseline = (logicalHeight - metrics.getAscent() - metrics.getDescent()) / 2.0F
                    + metrics.getAscent();
            graphics.setColor(new Color(key.argb(), true));
            graphics.drawString(key.text(), 1.0F - (float) bounds.getX(), baseline);
        } finally {
            graphics.dispose();
        }

        NativeImage nativeImage = new NativeImage(
                NativeImage.Format.RGBA,
                pixelWidth,
                pixelHeight,
                true);
        int[] pixels = image.getRGB(0, 0, pixelWidth, pixelHeight, null, 0, pixelWidth);
        for (int pixelY = 0; pixelY < pixelHeight; pixelY++) {
            for (int pixelX = 0; pixelX < pixelWidth; pixelX++) {
                nativeImage.setPixel(
                        pixelX,
                        pixelY,
                        pixels[pixelX + pixelY * pixelWidth]);
            }
        }

        long sequence = TEXTURE_SEQUENCE.incrementAndGet();
        Identifier textureId = Identifier.fromNamespaceAndPath(
                PyCraft.MOD_ID,
                "generated_text/" + sequence);
        try {
            DynamicTexture texture = new DynamicTexture(
                    () -> "pycraft text " + sequence,
                    nativeImage);
            Minecraft.getInstance().getTextureManager().register(textureId, texture);
        } catch (RuntimeException exception) {
            nativeImage.close();
            PyCraft.LOGGER.error("Failed to render text texture for '{}'", key.text(), exception);
            return null;
        }
        return new CachedText(
                textureId,
                pixelWidth,
                pixelHeight,
                logicalTextureWidth,
                logicalHeight,
                advanceWidth);
    }

    private static int measure(String value, ModernUi.TextSize size, boolean bold) {
        Font font = fontFor(size, bold, fontScalePercent() / 100.0F);
        return Math.max(
                1,
                (int) Math.ceil(font.getStringBounds(value, MEASURE_GRAPHICS.getFontRenderContext()).getWidth()));
    }

    private static Font fontFor(
            ModernUi.TextSize size,
            boolean bold,
            float textScale) {
        return BASE_FONT.deriveFont(
                bold ? Font.BOLD : Font.PLAIN,
                size.pixelSize * textScale);
    }

    private static int fontScalePercent() {
        return Math.round(fontScale * 100.0F);
    }

    private static Graphics2D createGraphics(BufferedImage image) {
        Graphics2D graphics = image.createGraphics();
        graphics.setRenderingHint(
                RenderingHints.KEY_ANTIALIASING,
                RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.setRenderingHint(
                RenderingHints.KEY_TEXT_ANTIALIASING,
                RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        graphics.setRenderingHint(
                RenderingHints.KEY_FRACTIONALMETRICS,
                RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        graphics.setRenderingHint(
                RenderingHints.KEY_RENDERING,
                RenderingHints.VALUE_RENDER_QUALITY);
        graphics.setRenderingHint(
                RenderingHints.KEY_STROKE_CONTROL,
                RenderingHints.VALUE_STROKE_PURE);
        return graphics;
    }

    private static Font loadFont() {
        try (InputStream stream = ModernTextRenderer.class.getResourceAsStream(
                "/assets/pycraft/font/noto_sans_sc.ttf")) {
            if (stream == null) {
                throw new IOException("bundled Noto Sans SC font was not found");
            }
            return Font.createFont(Font.TRUETYPE_FONT, stream);
        } catch (Exception exception) {
            PyCraft.LOGGER.warn(
                    "Failed to load bundled Noto Sans SC for Java2D text; using Microsoft YaHei fallback",
                    exception);
            String family = GraphicsEnvironment.isHeadless() ? Font.SANS_SERIF : "Microsoft YaHei UI";
            return new Font(family, Font.PLAIN, 12);
        }
    }

    private static void trimTextureCache() {
        while (TEXTURE_CACHE.size() > MAX_CACHED_TEXTURES) {
            Iterator<Map.Entry<TextKey, CachedText>> iterator = TEXTURE_CACHE.entrySet().iterator();
            Map.Entry<TextKey, CachedText> eldest = iterator.next();
            iterator.remove();
            Minecraft.getInstance().getTextureManager().release(eldest.getValue().textureId());
        }
    }

    private record MeasureKey(
            String text,
            ModernUi.TextSize size,
            boolean bold,
            int fontScalePercent) {
    }

    private record TextKey(
            String text,
            ModernUi.TextSize size,
            boolean bold,
            int argb,
            int pixelDensity,
            int fontScalePercent) {
    }

    private record CachedText(
            Identifier textureId,
            int pixelWidth,
            int pixelHeight,
            int logicalTextureWidth,
            int logicalHeight,
            int advanceWidth) {
    }
}
