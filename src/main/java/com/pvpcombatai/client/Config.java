package com.pvpcombatai.client;

import java.io.*;
import java.util.EnumMap;
import java.util.Properties;

public final class Config {
    public static final String[] FONTS = {"minecraft", "SansSerif", "Serif", "Monospaced"};
    public static final int[] COLORS = {0xFFFFFF, 0x55FFFF, 0x55FF55, 0xFFFF55, 0xFFAA00, 0xFF5555, 0xFF55FF, 0x5599FF};

    public static final class Panel {
        public double x, y, scale = 1;
        public int color, font, textAlpha = 255, bgAlpha = 110;
        public boolean on = true;
    }

    public final EnumMap<Module, Panel> panels = new EnumMap<Module, Panel>(Module.class);
    public boolean enabled = true, hudVisible = true, hideOutOfCombat, learning = true, marker = true;
    public int range = 48;
    public double idealDistance = 2.8;
    private final File file;

    public Config(File file) {
        this.file = file;
        Properties p = new Properties();
        if (file.isFile()) {
            try (InputStream in = new FileInputStream(file)) {
                p.load(in);
            } catch (IOException e) {
                System.err.println("[PvPCombatAI] Falha ao ler config: " + e);
            }
        }
        enabled = bool(p, "enabled", true);
        hudVisible = bool(p, "hudVisible", true);
        hideOutOfCombat = bool(p, "hideOutOfCombat", false);
        learning = bool(p, "learning", true);
        marker = bool(p, "marker", true);
        range = (int) num(p, "range", 48, 8, 96);
        idealDistance = num(p, "idealDistance", 2.8, 1.5, 20);
        for (Module m : Module.values()) {
            Panel s = new Panel();
            String k = m.name() + ".";
            s.on = bool(p, k + "on", true);
            s.x = num(p, k + "x", m.defaultX, 0, 1);
            s.y = num(p, k + "y", m.defaultY, 0, 1);
            s.scale = num(p, k + "scale", 1, 0.5, 2.5);
            s.color = (int) num(p, k + "color", 0, 0, COLORS.length - 1);
            s.font = (int) num(p, k + "font", 0, 0, FONTS.length - 1);
            s.textAlpha = (int) num(p, k + "textAlpha", 255, 40, 255);
            s.bgAlpha = (int) num(p, k + "bgAlpha", 110, 0, 255);
            panels.put(m, s);
        }
    }

    private static boolean bool(Properties p, String k, boolean d) {
        return Boolean.parseBoolean(p.getProperty(k, String.valueOf(d)));
    }

    private static double num(Properties p, String k, double d, double min, double max) {
        try {
            double v = Double.parseDouble(p.getProperty(k, String.valueOf(d)));
            return Double.isNaN(v) ? d : Math.max(min, Math.min(max, v));
        } catch (NumberFormatException e) {
            return d;
        }
    }

    public void save() {
        Properties p = new Properties();
        p.setProperty("enabled", "" + enabled);
        p.setProperty("hudVisible", "" + hudVisible);
        p.setProperty("hideOutOfCombat", "" + hideOutOfCombat);
        p.setProperty("learning", "" + learning);
        p.setProperty("marker", "" + marker);
        p.setProperty("range", "" + range);
        p.setProperty("idealDistance", "" + idealDistance);
        for (Module m : Module.values()) {
            Panel s = panels.get(m);
            String k = m.name() + ".";
            p.setProperty(k + "on", "" + s.on);
            p.setProperty(k + "x", "" + s.x);
            p.setProperty(k + "y", "" + s.y);
            p.setProperty(k + "scale", "" + s.scale);
            p.setProperty(k + "color", "" + s.color);
            p.setProperty(k + "font", "" + s.font);
            p.setProperty(k + "textAlpha", "" + s.textAlpha);
            p.setProperty(k + "bgAlpha", "" + s.bgAlpha);
        }
        try (OutputStream out = new FileOutputStream(file)) {
            p.store(out, "PvP Combat AI");
        } catch (IOException e) {
            System.err.println("[PvPCombatAI] Falha ao salvar config: " + e);
        }
    }
}
