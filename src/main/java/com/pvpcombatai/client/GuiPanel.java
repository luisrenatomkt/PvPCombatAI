package com.pvpcombatai.client;

import net.minecraft.client.gui.GuiButton;
import net.minecraft.client.gui.GuiScreen;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

public final class GuiPanel extends GuiScreen {
    private static final String[] TABS = {"Visão geral", "Jogadores", "Movimento", "Quedas",
            "Mira", "Posição", "Histórico", "Config"};
    private final Config config;
    private final Engine engine;
    private final Hud hud;
    private int tab;
    private boolean confirmClear;

    public GuiPanel(Config config, Engine engine, Hud hud) {
        this.config = config;
        this.engine = engine;
        this.hud = hud;
    }

    @Override
    public void initGui() {
        buttonList.clear();
        int w = Math.min(70, (width - 8) / 4);
        for (int i = 0; i < TABS.length; i++)
            buttonList.add(new GuiButton(i, width / 2 - w * 2 + i % 4 * w, 20 + i / 4 * 21, w - 2, 20, TABS[i]));
        if (tab != 7) return;
        String[] labels = {
                "IA: " + onOff(config.enabled), "HUD: " + onOff(config.hudVisible),
                "Aprendizado: " + onOff(config.learning), "Ocultar fora de combate: " + onOff(config.hideOutOfCombat),
                "Marcador de mira: " + onOff(config.marker), "Detecção: " + config.range + " m (clique: +8)",
                String.format("Distância ideal: %.1f m", config.idealDistance), "Editor do HUD",
                confirmClear ? "Clique de novo para apagar" : "Apagar aprendizado"};
        for (int i = 0; i < labels.length; i++)
            buttonList.add(new GuiButton(100 + i, width / 2 - 182 + i % 2 * 184, 70 + i / 2 * 22, 180, 20, labels[i]));
    }

    private static String onOff(boolean b) {
        return b ? "ligado" : "desligado";
    }

    @Override
    protected void actionPerformed(GuiButton b) throws IOException {
        if (b.id < 100) tab = b.id;
        else if (b.id == 100) {
            config.enabled = !config.enabled;
            engine.clearRuntime();
        } else if (b.id == 101) config.hudVisible = !config.hudVisible;
        else if (b.id == 102) config.learning = !config.learning;
        else if (b.id == 103) config.hideOutOfCombat = !config.hideOutOfCombat;
        else if (b.id == 104) config.marker = !config.marker;
        else if (b.id == 105) config.range = config.range >= 96 ? 8 : Math.min(96, config.range + 8);
        else if (b.id == 106) config.idealDistance = config.idealDistance >= 6 ? 1.8 : config.idealDistance + 0.5;
        else if (b.id == 107) {
            mc.displayGuiScreen(new GuiHudEditor(config, engine, hud));
            return;
        } else if (b.id == 108) {
            if (confirmClear) engine.clearLearning();
            confirmClear = !confirmClear;
        }
        config.save();
        initGui();
    }

    private List<String> content() {
        List<String> out = new ArrayList<String>();
        if (tab == 0) {
            out.add("Status: " + (config.enabled ? "ativa" : "desativada"));
            out.add("Jogadores visíveis: " + engine.visible.size());
            out.add("Jogadores com hábitos aprendidos: " + engine.learnedPlayers());
            out.add("Alvo: " + (engine.priority == null ? "nenhum" : engine.priority.name()
                    + (engine.isManual() ? " (manual)" : " (automático)")));
            out.addAll(engine.lines.get(Module.TACTICAL));
        } else if (tab == 1) {
            out.add("Clique em um nome para fixar o alvo (L volta ao automático)");
            for (Engine.Target t : engine.visible)
                out.add(String.format("%s  %.1f m  ameaça %.0f  confiança %s", t.name(), t.distance, t.threat,
                        Engine.percent(t.track.confidence(8))));
        } else if (tab == 2) out.addAll(engine.lines.get(Module.MOVEMENT));
        else if (tab == 3) out.addAll(engine.lines.get(Module.FALL));
        else if (tab == 4) out.addAll(engine.lines.get(Module.AIM));
        else if (tab == 5) out.addAll(engine.lines.get(Module.POSITION));
        else if (tab == 6) out.addAll(engine.history);
        return out;
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partial) {
        drawDefaultBackground();
        drawCenteredString(fontRendererObj, "PvP Combat AI", width / 2, 7, 0x55FFFF);
        if (tab != 7) {
            List<String> lines = content();
            if (lines.isEmpty()) lines.add("Sem dados no momento");
            for (int i = 0; i < lines.size() && 70 + i * 11 < height - 10; i++)
                drawString(fontRendererObj, lines.get(i), width / 2 - 170, 70 + i * 11, 0xFFFFFF);
        }
        super.drawScreen(mouseX, mouseY, partial);
    }

    @Override
    protected void mouseClicked(int x, int y, int button) throws IOException {
        super.mouseClicked(x, y, button);
        if (tab == 1 && button == 0 && y >= 81) {
            int row = (y - 81) / 11;
            if (row < engine.visible.size()) engine.select(engine.visible.get(row));
        }
    }

    @Override
    public boolean doesGuiPauseGame() {
        return false;
    }
}
