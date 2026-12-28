package com.pvpcombatai.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.ScaledResolution;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraftforge.client.event.RenderGameOverlayEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;

import java.util.ArrayList;
import java.util.List;

public final class Hud {
    private final Minecraft mc = Minecraft.getMinecraft();
    private final Config config;
    private final Engine engine;

    public Hud(Config config, Engine engine) {
        this.config = config;
        this.engine = engine;
    }

    @SubscribeEvent
    public void onRender(RenderGameOverlayEvent.Post event) {
        if (event.type != RenderGameOverlayEvent.ElementType.ALL) return;
        if (!config.enabled || !config.hudVisible || mc.thePlayer == null || mc.gameSettings.showDebugInfo) return;
        if (mc.currentScreen instanceof GuiHudEditor) return;
        if (config.hideOutOfCombat && !engine.inCombat()) return;
        ScaledResolution res = new ScaledResolution(mc);
        for (Module m : Module.values()) {
            List<String> lines = engine.lines.get(m);
            if (config.panels.get(m).on && !lines.isEmpty()) draw(m, lines, res);
        }
        if (config.marker && config.panels.get(Module.AIM).on && engine.aim.valid) marker(res);
    }

    /** Desenha um módulo e retorna {x, y, largura, altura} na tela. */
    int[] draw(Module m, List<String> lines, ScaledResolution res) {
        Config.Panel p = config.panels.get(m);
        List<String> all = new ArrayList<String>(lines.size() + 1);
        all.add(m.title);
        all.addAll(lines);
        int width = 0;
        for (String s : all) width = Math.max(width, HudFont.width(p.font, s));
        width += 8;
        int height = all.size() * 10 + 6;
        int w = (int) (width * p.scale), h = (int) (height * p.scale);
        int x = Math.max(0, Math.min((int) (p.x * res.getScaledWidth()), res.getScaledWidth() - w));
        int y = Math.max(0, Math.min((int) (p.y * res.getScaledHeight()), res.getScaledHeight() - h));
        GlStateManager.pushMatrix();
        GlStateManager.translate(x, y, 0);
        GlStateManager.scale(p.scale, p.scale, 1);
        Gui.drawRect(0, 0, width, height, p.bgAlpha << 24);
        int color = p.textAlpha << 24 | Config.COLORS[p.color];
        for (int i = 0; i < all.size(); i++)
            HudFont.draw(p.font, all.get(i), 4, 4 + i * 10, i == 0 ? p.textAlpha << 24 | 0xAAAAAA : color);
        GlStateManager.popMatrix();
        return new int[]{x, y, w, h};
    }

    /** Sugestão visual de onde mirar; não move a câmera. Posição aproximada pelo FOV configurado. */
    private void marker(ScaledResolution res) {
        double yaw = engine.aim.yaw, pitch = engine.aim.pitch;
        if (Math.abs(yaw) > 60 || Math.abs(pitch) > 45) return;
        double focal = res.getScaledHeight() / 2.0 / Math.tan(Math.toRadians(mc.gameSettings.fovSetting) / 2);
        int x = (int) (res.getScaledWidth() / 2.0 + Math.tan(Math.toRadians(yaw)) * focal);
        int y = (int) (res.getScaledHeight() / 2.0 + Math.tan(Math.toRadians(pitch)) * focal
                / Math.cos(Math.toRadians(yaw)));
        int c = 0xCC000000 | Config.COLORS[config.panels.get(Module.AIM).color];
        Gui.drawRect(x - 4, y - 4, x + 5, y - 3, c);
        Gui.drawRect(x - 4, y + 4, x + 5, y + 5, c);
        Gui.drawRect(x - 4, y - 3, x - 3, y + 4, c);
        Gui.drawRect(x + 4, y - 3, x + 5, y + 4, c);
    }
}
