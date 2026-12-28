package com.pvpcombatai.core;

/** Estado de movimento de um alvo, relativo à linha que o liga a mim. */
public enum Motion {
    PARADO("parado"), APROXIMA("aproximando"), AFASTA("recuando"),
    STRAFE_E("strafe p/ esquerda dele"), STRAFE_D("strafe p/ direita dele"),
    DIAG_AE("diagonal frente-esquerda"), DIAG_AD("diagonal frente-direita"),
    DIAG_RE("diagonal trás-esquerda"), DIAG_RD("diagonal trás-direita");

    public final String label;
    Motion(String label) { this.label = label; }

    /** (vx,vz) velocidade do alvo; (tx,tz) vetor do alvo até mim. */
    public static Motion classify(double vx, double vz, double tx, double tz) {
        double speed = Math.sqrt(vx * vx + vz * vz);
        double len = Math.sqrt(tx * tx + tz * tz);
        if (speed < 0.04 || len < 1e-6) return PARADO;
        double fx = tx / len, fz = tz / len;
        double forward = vx * fx + vz * fz;
        double right = vx * -fz + vz * fx;
        int sector = (int) Math.round(Math.toDegrees(Math.atan2(right, forward)) / 45.0);
        switch (sector) {
            case 0: return APROXIMA;
            case 1: return DIAG_AD;
            case 2: return STRAFE_D;
            case 3: return DIAG_RD;
            case -1: return DIAG_AE;
            case -2: return STRAFE_E;
            case -3: return DIAG_RE;
            default: return AFASTA;
        }
    }

    /** Direção no mundo {x,z} (unitária) deste estado. */
    public double[] direction(double tx, double tz) {
        double len = Math.sqrt(tx * tx + tz * tz);
        if (this == PARADO || len < 1e-6) return new double[]{0, 0};
        double fx = tx / len, fz = tz / len;
        double deg;
        switch (this) {
            case APROXIMA: deg = 0; break;
            case DIAG_AD: deg = 45; break;
            case STRAFE_D: deg = 90; break;
            case DIAG_RD: deg = 135; break;
            case AFASTA: deg = 180; break;
            case DIAG_RE: deg = -135; break;
            case STRAFE_E: deg = -90; break;
            default: deg = -45;
        }
        double c = Math.cos(Math.toRadians(deg)), s = Math.sin(Math.toRadians(deg));
        return new double[]{fx * c - fz * s, fz * c + fx * s};
    }
}
