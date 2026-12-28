package com.pvpcombatai.core;

/** Ameaça, queda e posicionamento. Funções puras. */
public final class Tactics {
    /** 0..100. facing: cosseno entre o olhar do alvo e a direção até mim. */
    public static double threat(double distance, double closingSpeed, double facing, boolean armed,
                                boolean ranged, boolean visible, boolean hurtRecently) {
        double s = 45 * Math.max(0, 1 - distance / 24.0);
        s += 20 * clamp(closingSpeed / 0.25);
        s += 15 * clamp((facing - 0.5) * 2) * (ranged ? 1.0 : clamp(1 - distance / 16.0));
        if (armed) s += 10;
        if (ranged && facing > 0.9) s += 10;
        if (hurtRecently) s += 5;
        if (!visible) s *= 0.4;
        return Math.min(100, s);
    }

    /** Dano de queda em pontos de vida, sem encantamentos nem poções. */
    public static int fallDamage(double blocks, double multiplier) {
        return (int) Math.max(0, Math.ceil((blocks - 3.0) * multiplier));
    }

    /** Ticks até descer 'height' blocos partindo de vy. */
    public static int ticksToLand(double height, double vy) {
        double fallen = 0, v = vy;
        for (int t = 1; t <= 400; t++) {
            v = (v - 0.08) * 0.98;
            fallen -= v;
            if (fallen >= height) return t;
        }
        return 400;
    }

    /** Pontua um destino. Quanto maior, melhor. */
    public static double positionScore(boolean blocked, boolean hazard, double distToTarget, double idealDist,
                                       double nearestOther, double lateral, boolean lowHealth) {
        if (hazard) return -1000;
        if (blocked) return -500;
        double s = -Math.abs(distToTarget - idealDist) * (lowHealth ? 1 : 3);
        s -= Math.max(0, 6 - nearestOther) * 2;
        s += lateral * 2;
        if (lowHealth) s += distToTarget * 1.5;
        return s;
    }

    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
