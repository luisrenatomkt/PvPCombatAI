package com.pvpcombatai.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.texture.DynamicTexture;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.util.HashMap;
import java.util.Map;

/** Fonte do Minecraft ou fonte do sistema (Latin-1) em um atlas 16x16. */
final class HudFont {
    private static final int CELL = 32;
    private static final Map<String, HudFont> CACHE = new HashMap<String, HudFont>();
    private final int texture;
    private final int[] widths = new int[256];

    private HudFont(String family) {
        BufferedImage image = new BufferedImage(CELL * 16, CELL * 16, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = image.createGraphics();
        g.setFont(new Font(family, Font.PLAIN, 24));
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(Color.WHITE);
        FontMetrics fm = g.getFontMetrics();
        for (int c = 32; c < 256; c++) {
            widths[c] = Math.min(CELL, fm.charWidth((char) c));
            g.drawString(String.valueOf((char) c), c % 16 * CELL, c / 16 * CELL + 24);
        }
        g.dispose();
        texture = new DynamicTexture(image).getGlTextureId();
    }

    private static HudFont get(String family) {
        HudFont f = CACHE.get(family);
        if (f == null) CACHE.put(family, f = new HudFont(family));
        return f;
    }

    static int width(int font, String s) {
        if (font == 0) return Minecraft.getMinecraft().fontRendererObj.getStringWidth(s);
        HudFont f = get(Config.FONTS[font]);
        int w = 0;
        for (int i = 0; i < s.length(); i++) w += f.widths[s.charAt(i) < 256 ? s.charAt(i) : '?'];
        return (w * 10 + CELL - 1) / CELL;
    }

    static void draw(int font, String s, int x, int y, int argb) {
        if (font == 0) {
            Minecraft.getMinecraft().fontRendererObj.drawStringWithShadow(s, x, y, argb);
            return;
        }
        HudFont f = get(Config.FONTS[font]);
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(10F / CELL, 10F / CELL, 1);
        GlStateManager.enableBlend();
        GlStateManager.tryBlendFuncSeparate(770, 771, 1, 0);
        GlStateManager.bindTexture(f.texture);
        GlStateManager.color((argb >> 16 & 255) / 255F, (argb >> 8 & 255) / 255F,
                (argb & 255) / 255F, (argb >>> 24) / 255F);
        int cx = 0;
        for (int i = 0; i < s.length(); i++) {
            int c = s.charAt(i) < 256 ? s.charAt(i) : '?';
            Gui.drawModalRectWithCustomSizedTexture(cx, 0, c % 16 * CELL, c / 16 * CELL,
                    f.widths[c], CELL, CELL * 16, CELL * 16);
            cx += f.widths[c];
        }
        GlStateManager.color(1, 1, 1, 1);
        GlStateManager.popMatrix();
    }
}
