package com.pvpcombatai.core;

/** Simulação tick a tick dos projéteis do 1.8.9. */
public final class Ballistics {
    public enum Kind {
        FLECHA(3.0, 0.05, 0.99), ARREMESSAVEL(1.5, 0.03, 0.99), VARA(1.5, 0.04, 0.92);
        public final double speed, gravity, drag;
        Kind(double s, double g, double d) { speed = s; gravity = g; drag = d; }
    }

    public static final class Shot {
        public final double pitchDeg; public final int ticks;
        Shot(double p, int t) { pitchDeg = p; ticks = t; }
    }

    /** Velocidade da flecha a partir dos ticks puxando o arco; 0 se não dispara. */
    public static double bowSpeed(int useTicks) {
        double f = useTicks / 20.0;
        f = (f * f + f * 2) / 3;
        if (f < 0.1) return 0;
        return Math.min(f, 1.0) * 3.0;
    }

    /** {altura, ticks} ao atingir a distância horizontal; null se não alcança. */
    private static double[] heightAt(double distance, double elevationRad, double speed, Kind k) {
        double h = 0, y = 0, vh = Math.cos(elevationRad) * speed, vy = Math.sin(elevationRad) * speed;
        for (int t = 1; t <= 200; t++) {
            double ph = h, py = y;
            h += vh; y += vy;
            vh *= k.drag; vy = vy * k.drag - k.gravity;
            if (h >= distance) {
                double f = (distance - ph) / (h - ph);
                return new double[]{py + (y - py) * f, t};
            }
        }
        return null;
    }

    /** Trajetória baixa. Pitch na convenção do Minecraft (negativo = para cima). null = fora de alcance. */
    public static Shot solve(double distance, double dy, double speed, Kind kind) {
        if (speed <= 0 || distance < 0.5) return null;
        double lo = Math.toRadians(-80), step = Math.toRadians(2);
        for (double a = lo; a <= Math.toRadians(46); a += step) {
            double[] r = heightAt(distance, a, speed, kind);
            if (r != null && r[0] >= dy) {
                double low = a - step, high = a;
                double[] best = r;
                for (int i = 0; i < 20; i++) {
                    double mid = (low + high) / 2;
                    double[] m = heightAt(distance, mid, speed, kind);
                    if (m != null && m[0] >= dy) { high = mid; best = m; } else low = mid;
                }
                return new Shot(-Math.toDegrees(high), (int) best[1]);
            }
        }
        return null;
    }
}
