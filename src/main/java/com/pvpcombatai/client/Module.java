package com.pvpcombatai.client;

public enum Module {
    TRACKER("Player Tracker", 0.01, 0.02),
    DISTANCE("Distância", 0.01, 0.30),
    MOVEMENT("Movimento", 0.01, 0.45),
    FALL("Quedas", 0.01, 0.65),
    AIM("Mira", 0.55, 0.62),
    POSITION("Posicionamento", 0.55, 0.80),
    THREAT("Ameaças", 0.70, 0.02),
    TACTICAL("Tático", 0.70, 0.30);

    public final String title;
    public final double defaultX, defaultY;

    Module(String title, double x, double y) {
        this.title = title;
        defaultX = x;
        defaultY = y;
    }
}
