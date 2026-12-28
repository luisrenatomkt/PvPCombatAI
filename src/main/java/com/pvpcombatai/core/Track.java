package com.pvpcombatai.core;

import java.util.UUID;

/** Histórico limitado (buffer circular) e previsão híbrida de um jogador. Sem alocação por tick. */
public final class Track {
    public static final int SIZE = 60;
    public static final int HORIZON = 8;
    private static final int STEP = 5;

    public final UUID id;
    private final double[] xs = new double[SIZE], ys = new double[SIZE], zs = new double[SIZE];
    private int head = -1, count;
    private long ticks;

    public double x, y, z, vx, vy, vz, ax, ay, az;
    public Motion motion = Motion.PARADO;
    private Motion prevStep = Motion.PARADO, curStep = Motion.PARADO;
    public PatternModel.Guess guess;

    private double toX, toZ;
    public int directionChanges, jumps, strafeSwitches;
    private int lastStrafeSide, airTicks;
    private long lastSwitchTick;
    public double strafePeriod;
    public boolean falling;
    public double peakY;
    private double lastHx, lastHz;

    private final double[] predLx = new double[HORIZON], predLz = new double[HORIZON];
    private final double[] predPx = new double[HORIZON], predPz = new double[HORIZON];
    private final boolean[] predValid = new boolean[HORIZON];
    public double errLinear = -1, errPattern = -1;
    private int checks;

    public Track(UUID id) { this.id = id; }

    public int samples() { return count; }

    public void reset() {
        head = -1; count = 0; vx = vy = vz = ax = ay = az = 0; falling = false; airTicks = 0;
        for (int i = 0; i < HORIZON; i++) predValid[i] = false;
    }

    /** meX/meZ: posição do jogador local, usada para classificar o movimento. */
    public void add(double nx, double ny, double nz, boolean onGround, double meX, double meZ, PatternModel model) {
        if (count > 0 && sq(nx - x) + sq(ny - y) + sq(nz - z) > 16) reset(); // teleporte
        double pvx = vx, pvy = vy, pvz = vz;
        if (count > 0) {
            // suaviza o ruído da interpolação de rede
            vx = vx * 0.4 + (nx - x) * 0.6;
            vy = ny - y;
            vz = vz * 0.4 + (nz - z) * 0.6;
            ax = ax * 0.7 + (vx - pvx) * 0.3;
            ay = vy - pvy;
            az = az * 0.7 + (vz - pvz) * 0.3;
        }
        x = nx; y = ny; z = nz;
        head = (head + 1) % SIZE;
        xs[head] = nx; ys[head] = ny; zs[head] = nz;
        if (count < SIZE) count++;
        ticks++;
        toX = meX - nx; toZ = meZ - nz;

        int slot = (int) (ticks % HORIZON);
        if (predValid[slot]) {
            double el = Math.sqrt(sq(predLx[slot] - nx) + sq(predLz[slot] - nz));
            double ep = Math.sqrt(sq(predPx[slot] - nx) + sq(predPz[slot] - nz));
            errLinear = errLinear < 0 ? el : errLinear * 0.95 + el * 0.05;
            errPattern = errPattern < 0 ? ep : errPattern * 0.95 + ep * 0.05;
            checks++;
        }

        motion = Motion.classify(vx, vz, toX, toZ);
        updateEvents(onGround, pvy);

        if (ticks % STEP == 0 && count > 2) {
            if (model != null) {
                model.learn(id, prevStep, curStep, motion);
                guess = model.predict(id, curStep, motion);
            } else guess = null;
            prevStep = curStep;
            curStep = motion;
        }

        double[] out = new double[2];
        linear(HORIZON, out);
        predLx[slot] = out[0]; predLz[slot] = out[1];
        pattern(HORIZON, out);
        predPx[slot] = out[0]; predPz[slot] = out[1];
        predValid[slot] = count >= 5;
    }

    private void updateEvents(boolean onGround, double pvy) {
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (speed > 0.08) {
            if (lastHx * lastHx + lastHz * lastHz > 0 && (vx * lastHx + vz * lastHz) / speed < 0.3) directionChanges++;
            lastHx = vx / speed; lastHz = vz / speed;
        }
        int side = motion == Motion.STRAFE_E || motion == Motion.DIAG_AE || motion == Motion.DIAG_RE ? -1
                : motion == Motion.STRAFE_D || motion == Motion.DIAG_AD || motion == Motion.DIAG_RD ? 1 : 0;
        if (side != 0) {
            if (lastStrafeSide != 0 && side != lastStrafeSide) {
                long gap = ticks - lastSwitchTick;
                if (gap < 60) strafePeriod = strafePeriod == 0 ? gap : strafePeriod * 0.7 + gap * 0.3;
                lastSwitchTick = ticks;
                strafeSwitches++;
            }
            lastStrafeSide = side;
        }
        if (!onGround && vy > 0.2 && pvy <= 0.05) jumps++;
        airTicks = onGround ? 0 : airTicks + 1;
        if (onGround) { falling = false; peakY = y; }
        else {
            peakY = airTicks <= 1 ? y : Math.max(peakY, y);
            falling = airTicks >= 2 && vy < -0.08;
        }
    }

    /** Previsão física: velocidade com aceleração amortecida. */
    private void linear(int t, double[] out) {
        double cvx = vx, cvz = vz, px = x, pz = z, dax = ax, daz = az;
        for (int i = 0; i < t; i++) {
            cvx += dax; cvz += daz; dax *= 0.6; daz *= 0.6;
            double s = Math.sqrt(cvx * cvx + cvz * cvz);
            if (s > 0.45) { cvx *= 0.45 / s; cvz *= 0.45 / s; }
            px += cvx; pz += cvz;
        }
        out[0] = px; out[1] = pz;
    }

    /** Previsão por hábito: após STEP ticks, o alvo muda para o próximo estado mais provável. */
    private void pattern(int t, double[] out) {
        if (guess == null) { linear(t, out); return; }
        double[] d = guess.next.direction(toX, toZ);
        double speed = Math.sqrt(vx * vx + vz * vz);
        if (guess.next != Motion.PARADO && speed < 0.15) speed = 0.2;
        int now = Math.min(t, 3);
        out[0] = x + vx * now + d[0] * speed * (t - now);
        out[1] = z + vz * now + d[1] * speed * (t - now);
    }

    public boolean patternIsBetter() {
        return guess != null && checks > 30 && errPattern < errLinear * 0.92;
    }

    /** Posição provável em t ticks: {x, y, z}. */
    public double[] predict(int t, double groundY) {
        double[] h = new double[2];
        if (patternIsBetter()) pattern(t, h); else linear(t, h);
        double py = y, v = vy;
        if (airTicks > 0) {
            for (int i = 0; i < t; i++) {
                v = (v - 0.08) * 0.98;
                py += v;
                if (py <= groundY) { py = groundY; break; }
            }
        }
        return new double[]{h[0], py, h[1]};
    }

    /** 0..1, ou -1 quando os dados são insuficientes. */
    public double confidence(int horizonTicks) {
        if (count < 10 || checks < 5) return -1;
        double data = Math.min(1.0, count / (double) SIZE * 0.5 + checks / 80.0);
        double err = patternIsBetter() ? errPattern : errLinear;
        double accuracy = Math.exp(-err / 1.2);
        double horizon = Math.exp(-Math.max(0, horizonTicks - HORIZON) / 30.0);
        return Math.max(0, Math.min(0.95, data * accuracy * horizon));
    }

    private static double sq(double v) { return v * v; }
}
