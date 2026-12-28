package com.pvpcombatai;

import com.pvpcombatai.core.*;
import java.util.UUID;

/** Testes do núcleo sem dependências do Minecraft. */
public final class CoreTest {
    private static int passed;

    private static void check(boolean ok, String name) {
        if (!ok) throw new AssertionError(name);
        passed++;
    }

    public static void main(String[] args) throws Exception {
        check(Motion.classify(0, 0, 5, 0) == Motion.PARADO, "parado");
        check(Motion.classify(0.2, 0, 5, 0) == Motion.APROXIMA, "aproxima");
        check(Motion.classify(-0.2, 0, 5, 0) == Motion.AFASTA, "afasta");
        check(Motion.classify(0, 0.2, 5, 0) == Motion.STRAFE_D, "strafe");
        for (Motion m : Motion.values()) {
            double[] d = m.direction(3, 4);
            check(Motion.classify(d[0] * 0.2, d[1] * 0.2, 3, 4) == m, "ida e volta " + m);
        }

        Track t = new Track(UUID.randomUUID());
        check(t.confidence(8) < 0, "sem dados");
        PatternModel model = new PatternModel();
        for (int i = 0; i < 60; i++) t.add(i * 0.2, 64, 0, true, 100, 0, model);
        double[] p = t.predict(10, 64);
        check(Math.abs(p[0] - (59 * 0.2 + 2)) < 0.3 && Math.abs(p[2]) < 0.01, "previsão linear");
        check(t.confidence(8) > 0.6, "confiança alta em linha reta");
        check(t.confidence(60) < t.confidence(8), "confiança cai com o horizonte");
        t.add(500, 64, 0, true, 100, 0, model);
        check(t.samples() == 1, "teleporte reinicia");

        UUID id = UUID.randomUUID();
        check(model.predict(id, Motion.PARADO, Motion.PARADO) == null, "sem hábito");
        for (int i = 0; i < 10; i++) model.learn(id, Motion.STRAFE_E, Motion.STRAFE_D, Motion.STRAFE_E);
        check(model.predict(id, Motion.STRAFE_E, Motion.STRAFE_D).next == Motion.STRAFE_E, "aprende");
        PatternModel copy = new PatternModel();
        copy.load(model.serialize());
        check(copy.predict(id, Motion.STRAFE_E, Motion.STRAFE_D).samples == 10, "persistência");
        for (int i = 0; i < 300; i++) copy.learn(UUID.randomUUID(), Motion.PARADO, Motion.PARADO, Motion.PARADO);
        check(copy.size() == PatternModel.MAX_PLAYERS, "limite de jogadores");

        Ballistics.Shot near = Ballistics.solve(10, 0, 3, Ballistics.Kind.FLECHA);
        Ballistics.Shot far = Ballistics.solve(40, 0, 3, Ballistics.Kind.FLECHA);
        check(near != null && far != null, "alcança");
        check(far.pitchDeg < near.pitchDeg && near.pitchDeg < 0, "mira mais alta de longe");
        check(far.ticks > near.ticks, "tempo de voo");
        check(Ballistics.solve(500, 0, 1.5, Ballistics.Kind.ARREMESSAVEL) == null, "fora de alcance");
        check(Ballistics.bowSpeed(0) == 0 && Ballistics.bowSpeed(20) == 3.0, "arco");

        check(Tactics.fallDamage(3, 1) == 0 && Tactics.fallDamage(10, 1) == 7, "dano de queda");
        check(Tactics.ticksToLand(10, 0) > Tactics.ticksToLand(3, 0), "tempo de queda");
        check(Tactics.threat(3, 0.2, 1, true, false, true, false)
                > Tactics.threat(20, 0, 0, false, false, true, false), "ameaça");
        check(Tactics.positionScore(false, true, 3, 3, 10, 0, false)
                < Tactics.positionScore(false, false, 9, 3, 10, 0, false), "evita perigo");
        System.out.println("OK: " + passed + " verificações");
    }
}
