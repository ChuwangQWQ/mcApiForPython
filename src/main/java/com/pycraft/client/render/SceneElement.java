package com.pycraft.client.render;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public sealed interface SceneElement {
    void draw(GuiGraphics graphics);

    record Rect(int x, int y, int width, int height, int color) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            graphics.fill(x, y, x + width, y + height, color);
        }
    }

    record RectOutline(int x, int y, int width, int height, int color) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            graphics.renderOutline(x, y, width, height, color);
        }
    }

    record Text(int x, int y, String text, int color, boolean shadow, String align) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            Minecraft minecraft = Minecraft.getInstance();
            int width = minecraft.font.width(text);
            int drawX = switch (align) {
                case "center" -> x - width / 2;
                case "right" -> x - width;
                default -> x;
            };
            graphics.drawString(minecraft.font, text, drawX, y, color, shadow);
        }
    }

    record Line(int x1, int y1, int x2, int y2, int color) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            if (x1 == x2) {
                graphics.vLine(x1, Math.min(y1, y2), Math.max(y1, y2), color);
            } else if (y1 == y2) {
                graphics.hLine(Math.min(x1, x2), Math.max(x1, x2), y1, color);
            }
        }
    }

    record Item(int x, int y, ItemStack stack) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            if (stack != null && !stack.isEmpty()) {
                graphics.renderItem(stack, x, y);
            }
        }
    }

    record Image(
            int x,
            int y,
            int width,
            int height,
            Identifier texture,
            int textureWidth,
            int textureHeight) implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            float u1 = Math.min(1.0F, (float) width / textureWidth);
            float v1 = Math.min(1.0F, (float) height / textureHeight);
            graphics.blit(
                    texture,
                    x,
                    y,
                    x + width,
                    y + height,
                    0.0F,
                    u1,
                    0.0F,
                    v1);
        }
    }

    record Gradient(int x, int y, int width, int height, int topColor, int bottomColor)
            implements SceneElement {
        @Override
        public void draw(GuiGraphics graphics) {
            graphics.fillGradient(x, y, x + width, y + height, topColor, bottomColor);
        }
    }
}
