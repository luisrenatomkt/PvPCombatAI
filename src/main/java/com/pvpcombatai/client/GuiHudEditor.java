package com.pvpcombatai.client;

import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.gui.ScaledResolution;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;
import java.util.*;

public final class GuiHudEditor extends GuiScreen {
    private final Config config;
    private final Engine engine;
    private final Hud hud;
    private final EnumMap<Module, int[]> boxes = new EnumMap<Module, int[]>(Module.class);
    private Module selected = Module.TRACKER;
    private boolean dragging;
    private int grabX, grabY;

    public GuiHudEditor(Config config, Engine engine, Hud hud) {
        this.config = config;
        this.engine = engine;
        this.hud = hud;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        drawRect(0, 0, width, height, 0x60000000);
        ScaledResolution res = new ScaledResolution(mc);
        for (Module m : Module.values()) {
            List<String> lines = engine.lines.get(m);
            if (lines.isEmpty()) lines = Collections.singletonList("(exemplo) sem dados agora");
            if (!config.panels.get(m).on) lines = Collections.singletonList("DESATIVADO");
            int[] b = hud.draw(m, lines, res);
            boxes.put(m, b);
            if (m == selected) {
                drawHorizontalLine(b[0], b[0] + b[2], b[1], 0xFFFFFF00);
                drawHorizontalLine(b[0], b[0] + b[2], b[1] + b[3], 0xFFFFFF00);
                drawVerticalLine(b[0], b[1], b[1] + b[3], 0xFFFFFF00);
                drawVerticalLine(b[0] + b[2], b[1], b[1] + b[3], 0xFFFFFF00);
            }
        }
        String[] help = {"Arraste para mover | roda do mouse: tamanho | botão direito: ligar/desligar",
                "C cor | F fonte | T transparência do texto | B fundo | R restaurar",
                "Selecionado: " + selected.title};
        for (int i = 0; i < help.length; i++)
            drawCenteredString(fontRendererObj, help[i], width / 2, height / 2 - 15 + i * 11, 0xFFFFFF);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        for (Map.Entry<Module, int[]> e : boxes.entrySet()) {
            int[] b = e.getValue();
            if (x >= b[0] && x <= b[0] + b[2] && y >= b[1] && y <= b[1] + b[3]) {
                selected = e.getKey();
                if (button == 1) {
                    config.panels.get(selected).on = !config.panels.get(selected).on;
                    config.save();
                } else {
                    dragging = true;
                    grabX = x - b[0];
                    grabY = y - b[1];
                }
                return;
            }
        }
    }

    @Override
    protected void mouseClickMove(int x, int y, int button, long time) {
        if (!dragging) return;
        Config.Panel p = config.panels.get(selected);
        p.x = Math.max(0, Math.min(1, (x - grabX) / (double) width));
        p.y = Math.max(0, Math.min(1, (y - grabY) / (double) height));
    }

    @Override
    protected void mouseReleased(int x, int y, int state) {
        if (dragging) config.save();
        dragging = false;
    }

    @Override
    public void handleMouseInput() throws IOException {
        super.handleMouseInput();
        int wheel = Mouse.getEventDWheel();
        if (wheel == 0) return;
        Config.Panel p = config.panels.get(selected);
        p.scale = Math.max(0.5, Math.min(2.5, p.scale + (wheel > 0 ? 0.1 : -0.1)));
        config.save();
    }

    @Override
    protected void keyTyped(char c, int key) throws IOException {
        Config.Panel p = config.panels.get(selected);
        if (key == Keyboard.KEY_C) p.color = (p.color + 1) % Config.COLORS.length;
        else if (key == Keyboard.KEY_F) p.font = (p.font + 1) % Config.FONTS.length;
        else if (key == Keyboard.KEY_T) p.textAlpha = p.textAlpha <= 75 ? 255 : p.textAlpha - 45;
        else if (key == Keyboard.KEY_B) p.bgAlpha = p.bgAlpha >= 220 ? 0 : p.bgAlpha + 55;
        else if (key == Keyboard.KEY_R) {
            p.x = selected.defaultX;
            p.y = selected.defaultY;
            p.scale = 1;
            p.color = p.font = 0;
            p.textAlpha = 255;
            p.bgAlpha = 110;
            p.on = true;
        } else {
            super.keyTyped(c, key);
            return;
        }
        config.save();
    }

    @Override
    public void onGuiClosed() {
        config.save();
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
