package com.pvpcombatai.client;

import com.pvpcombatai.core.*;
import net.minecraft.block.Block;
import net.minecraft.block.material.Material;
import net.minecraft.block.state.IBlockState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.client.network.NetworkPlayerInfo;
import net.minecraft.entity.player.EntityPlayer;
import net.minecraft.init.Blocks;
import net.minecraft.init.Items;
import net.minecraft.item.*;
import net.minecraft.util.*;
import net.minecraft.world.World;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

/** Roda na thread do cliente; só a gravação em disco é assíncrona. */
public final class Engine {
    /** Superfície abaixo de um ponto. */
    static final class Ground {
        double y; Block block; boolean found, loaded = true;
    }

    public static final class Target {
        public final Track track;
        public EntityPlayer entity;
        public double distance, threat, closing;
        long lastSeen;
        Ground ground;
        String fallText, lastHabit = "";
        boolean wasFalling;
        Target(UUID id) { track = new Track(id); }
        public String name() { return entity.getName(); }
    }

    public static final class Aim {
        public double yaw, pitch;
        public boolean valid;
    }

    private final Minecraft mc = Minecraft.getMinecraft();
    private final Config config;
    private final File modelFile;
    private final PatternModel model = new PatternModel();
    private final ExecutorService io = Executors.newSingleThreadExecutor(new ThreadFactory() {
        @Override public Thread newThread(Runnable r) {
            Thread t = new Thread(r, "PvPCombatAI-IO");
            t.setDaemon(true);
            return t;
        }
    });
    private final Map<UUID, Target> targets = new HashMap<UUID, Target>();
    public final List<Target> visible = new ArrayList<Target>();
    public final LinkedList<String> history = new LinkedList<String>();
    public final EnumMap<Module, List<String>> lines = new EnumMap<Module, List<String>>(Module.class);
    public final Aim aim = new Aim();
    public Target priority;
    private UUID manual;
    private World world;
    private long tick, combatUntil;

    public Engine(Config config, File modelFile) {
        this.config = config;
        this.modelFile = modelFile;
        for (Module m : Module.values()) lines.put(m, new ArrayList<String>());
        if (modelFile.isFile()) {
            try {
                model.load(Files.readAllBytes(modelFile.toPath()));
            } catch (IOException e) {
                System.err.println("[PvPCombatAI] Aprendizado não carregado: " + e);
            }
        }
    }

    public void markCombat() { combatUntil = tick + 200; }
    public boolean inCombat() { return tick < combatUntil; }
    public int learnedPlayers() { return model.size(); }
    public boolean isManual() { return manual != null; }

    public void clearRuntime() {
        targets.clear();
        visible.clear();
        priority = null;
        manual = null;
        aim.valid = false;
        for (List<String> l : lines.values()) l.clear();
    }

    public void clearLearning() {
        model.clear();
        save();
        log("Aprendizado apagado");
    }

    public void save() {
        try {
            final byte[] data = model.serialize();
            io.execute(new Runnable() {
                @Override public void run() {
                    try {
                        Path tmp = new File(modelFile.getPath() + ".tmp").toPath();
                        Files.write(tmp, data);
                        Files.move(tmp, modelFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
                    } catch (IOException e) {
                        System.err.println("[PvPCombatAI] Falha ao salvar aprendizado: " + e);
                    }
                }
            });
        } catch (IOException e) {
            System.err.println("[PvPCombatAI] " + e);
        }
    }

    private void log(String text) {
        history.addFirst(new SimpleDateFormat("HH:mm:ss").format(new Date()) + "  " + text);
        if (history.size() > 60) history.removeLast();
    }

    public void cycleTarget() {
        if (visible.isEmpty()) {
            manual = null;
            return;
        }
        int next = 0;
        for (int i = 0; i < visible.size(); i++)
            if (visible.get(i).track.id.equals(manual)) next = i + 1;
        select(next >= visible.size() ? null : visible.get(next));
    }

    public void select(Target t) {
        manual = t == null ? null : t.track.id;
        if (t != null) priority = t;
        log(t == null ? "Alvo: automático" : "Alvo manual: " + t.name());
    }

    public void tick() {
        EntityPlayerSP me = mc.thePlayer;
        if (mc.theWorld != world) {
            world = mc.theWorld;
            clearRuntime();
        }
        if (me == null || world == null || !config.enabled || mc.isGamePaused()) return;
        tick++;
        if (me.hurtTime > 0) markCombat();
        scan(me);
        choosePriority();
        if (priority != null && priority.threat > 60) markCombat();
        updateAim(me);
        buildLines(me);
        if (tick % 1200 == 0 && config.learning) save();
    }

    private boolean eligible(EntityPlayerSP me, EntityPlayer p) {
        if (p == me || p.isDead || p.getHealth() <= 0 || p.isInvisible() || p.isSpectator()) return false;
        // NPCs de servidores normalmente não aparecem na lista de jogadores
        return mc.isSingleplayer() || mc.getNetHandler().getPlayerInfo(p.getUniqueID()) != null;
    }

    private void scan(EntityPlayerSP me) {
        visible.clear();
        for (EntityPlayer p : world.playerEntities) {
            if (!eligible(me, p)) continue;
            double d = me.getDistanceToEntity(p);
            // sem linha de visão não há rastreamento: o mod não mostra quem está atrás de paredes
            if (d > config.range || !me.canEntityBeSeen(p)) continue;
            Target t = targets.get(p.getUniqueID());
            if (t == null) {
                t = new Target(p.getUniqueID());
                targets.put(p.getUniqueID(), t);
                t.entity = p;
                log("Detectado: " + p.getName());
            } else if (tick - t.lastSeen > 3 || t.entity != p) t.track.reset();
            t.entity = p;
            t.lastSeen = tick;
            double previous = t.distance;
            int before = t.track.samples();
            t.distance = d;
            t.closing = before > 0 ? t.closing * 0.7 + (previous - d) * 0.3 : 0;
            t.track.add(p.posX, p.posY, p.posZ, p.onGround, me.posX, me.posZ, config.learning ? model : null);

            Vec3 look = p.getLook(1.0F);
            Vec3 toMe = new Vec3(me.posX - p.posX, me.posY - p.posY, me.posZ - p.posZ).normalize();
            ItemStack held = p.getHeldItem();
            Item item = held == null ? null : held.getItem();
            boolean ranged = item instanceof ItemBow;
            t.threat = Tactics.threat(d, t.closing, look.dotProduct(toMe),
                    ranged || item instanceof ItemSword || item instanceof ItemAxe, ranged, true, p.hurtTime > 0);
            visible.add(t);
        }
        Collections.sort(visible, new Comparator<Target>() {
            @Override public int compare(Target a, Target b) { return Double.compare(b.threat, a.threat); }
        });
        // análise de terreno escalonada, só para os 8 mais ameaçadores
        for (int i = 0; i < visible.size(); i++) analyse(visible.get(i), i);
        for (Iterator<Target> it = targets.values().iterator(); it.hasNext(); )
            if (tick - it.next().lastSeen > 600) it.remove();
    }

    private void analyse(Target t, int index) {
        Track k = t.track;
        if (t.ground == null || (index < 8 && (tick + index) % 5 == 0))
            t.ground = ground(k.x, k.y, k.z);
        t.fallText = null;
        if (k.falling) {
            t.ground = ground(k.x, k.y, k.z);
            Ground g = t.ground;
            if (!g.found) {
                t.fallText = g.loaded ? "sem superfície até 64 blocos (vazio?)" : "chunk não carregado";
            } else {
                double left = Math.max(0, k.y - g.y), total = Math.max(left, k.peakY - g.y);
                int hp = Tactics.fallDamage(total, multiplier(g.block));
                t.fallText = String.format("%.1fm restantes, %.1f m/s, pousa em %.1fs, %s, dano est. %.1f cor.",
                        left, -k.vy * 20, Tactics.ticksToLand(left, k.vy) / 20.0, surface(g.block), hp / 2.0);
            }
            if (!t.wasFalling) log(t.name() + " está caindo");
        }
        t.wasFalling = k.falling;
        if (k.guess != null && k.guess.probability > 0.6) {
            String habit = k.guess.next.label;
            if (!habit.equals(t.lastHabit)) log(t.name() + ": tende a ficar " + habit);
            t.lastHabit = habit;
        }
    }

    private static double multiplier(Block b) {
        if (b == Blocks.water || b == Blocks.flowing_water || b == Blocks.web
                || b == Blocks.ladder || b == Blocks.vine || b == Blocks.slime_block) return 0;
        return b == Blocks.hay_block ? 0.2 : 1;
    }

    private static String surface(Block b) {
        if (b == Blocks.water || b == Blocks.flowing_water) return "água";
        if (b == Blocks.lava || b == Blocks.flowing_lava) return "LAVA";
        return b.getLocalizedName();
    }

    /** Superfície mais alta sob o centro e os cantos da hitbox. */
    Ground ground(double x, double y, double z) {
        Ground best = new Ground();
        double[][] offsets = {{0, 0}, {0.3, 0.3}, {-0.3, 0.3}, {0.3, -0.3}, {-0.3, -0.3}};
        for (double[] o : offsets) {
            for (int by = MathHelper.floor_double(y); by >= 0 && by > y - 64; by--) {
                BlockPos pos = new BlockPos(x + o[0], by, z + o[1]);
                if (!world.isBlockLoaded(pos)) {
                    best.loaded = false;
                    break;
                }
                IBlockState state = world.getBlockState(pos);
                Block block = state.getBlock();
                double top;
                Material m = block.getMaterial();
                if (m == Material.water || m == Material.lava || m == Material.web
                        || block == Blocks.ladder || block == Blocks.vine) {
                    top = by + 1;
                } else {
                    AxisAlignedBB box = block.getCollisionBoundingBox(world, pos, state);
                    if (box == null || box.maxY > y + 0.05) continue;
                    top = box.maxY;
                }
                if (!best.found || top > best.y) {
                    best.found = true;
                    best.y = top;
                    best.block = block;
                }
                break;
            }
        }
        return best;
    }

    private void choosePriority() {
        Target best = visible.isEmpty() ? null : visible.get(0);
        Target current = null;
        for (Target t : visible) {
            if (t.track.id.equals(manual)) {
                priority = t;
                return;
            }
            if (t == priority) current = t;
        }
        if (best != null && mc.thePlayer.isOnSameTeam(best.entity)) best = null;
        if (best == null) for (Target t : visible)
            if (!mc.thePlayer.isOnSameTeam(t.entity)) { best = t; break; }
        // histerese: só troca se o novo alvo for claramente mais ameaçador
        if (current != null && !mc.thePlayer.isOnSameTeam(current.entity)
                && (best == null || best.threat < current.threat + 8)) return;
        if (best != priority && best != null) log("Alvo prioritário: " + best.name());
        priority = best;
    }

    private int leadTicks() {
        NetworkPlayerInfo info = mc.getNetHandler().getPlayerInfo(mc.thePlayer.getUniqueID());
        int ping = info == null ? 0 : info.getResponseTime();
        return 1 + Math.max(0, Math.min(8, ping / 50));
    }

    private void updateAim(EntityPlayerSP me) {
        List<String> out = lines.get(Module.AIM);
        out.clear();
        aim.valid = false;
        Target t = priority;
        if (t == null) return;
        ItemStack held = me.getHeldItem();
        Item item = held == null ? null : held.getItem();
        Ballistics.Kind kind = null;
        double speed = 0;
        String mode = "Corpo a corpo";
        if (item instanceof ItemBow) {
            kind = Ballistics.Kind.FLECHA;
            speed = me.isUsingItem() ? Ballistics.bowSpeed(me.getItemInUseDuration()) : 3.0;
            mode = me.isUsingItem() ? "Arco (carga " + (int) (speed / 3 * 100) + "%)" : "Arco (supondo carga total)";
        } else if (item == Items.snowball || item == Items.egg || item == Items.ender_pearl) {
            kind = Ballistics.Kind.ARREMESSAVEL;
            speed = kind.speed;
            mode = "Arremessável";
        } else if (item instanceof ItemFishingRod) {
            kind = Ballistics.Kind.VARA;
            speed = kind.speed;
            mode = "Vara (aproximado)";
        }
        out.add(mode + " -> " + t.name());

        double eyeY = me.posY + me.getEyeHeight() - (kind == null ? 0 : 0.1);
        double floor = t.ground != null && t.ground.found ? t.ground.y : -64;
        int lead = leadTicks(), flight = 0;
        double[] p = null;
        Ballistics.Shot shot = null;
        for (int i = 0; i < (kind == null ? 1 : 4); i++) {
            p = t.track.predict(lead + flight, floor);
            double dx = p[0] - me.posX, dz = p[2] - me.posZ;
            if (kind == null) break;
            shot = Ballistics.solve(Math.sqrt(dx * dx + dz * dz), p[1] + 1.2 - eyeY, speed, kind);
            if (shot == null) {
                out.add("Fora de alcance ou arco sem carga");
                return;
            }
            flight = shot.ticks;
        }
        double dx = p[0] - me.posX, dz = p[2] - me.posZ, dy = p[1] + 1.2 - eyeY;
        double flat = Math.sqrt(dx * dx + dz * dz);
        double yaw = Math.toDegrees(Math.atan2(dz, dx)) - 90;
        double pitch = shot != null ? shot.pitchDeg : -Math.toDegrees(Math.atan2(dy, flat));
        aim.yaw = MathHelper.wrapAngleTo180_double(yaw - me.rotationYaw);
        aim.pitch = pitch - me.rotationPitch;
        aim.valid = true;
        out.add(String.format("%.0f° %s, %.0f° %s", Math.abs(aim.yaw), aim.yaw > 0 ? "à direita" : "à esquerda",
                Math.abs(aim.pitch), aim.pitch > 0 ? "abaixo" : "acima"));
        if (kind == null) out.add(Math.sqrt(flat * flat + dy * dy) <= 3.2 ? "No alcance estimado" : "Fora de alcance");
        else out.add(String.format("Voo estimado: %.2fs", flight / 20.0));
        out.add("Confiança: " + percent(t.track.confidence(lead + flight)));
    }

    public static String percent(double c) {
        return c < 0 ? "dados insuficientes" : Math.round(c * 100) + "%";
    }

    private String recommendPosition(EntityPlayerSP me) {
        Target t = priority;
        boolean low = me.getHealth() <= me.getMaxHealth() * 0.35F;
        Item mine = me.getHeldItem() == null ? null : me.getHeldItem().getItem();
        double ideal = mine instanceof ItemBow ? Math.max(15, config.idealDistance) : config.idealDistance;
        double yaw = Math.toRadians(me.rotationYaw);
        double fx = -Math.sin(yaw), fz = Math.cos(yaw), rx = -Math.cos(yaw), rz = -Math.sin(yaw);
        String[] names = {"Avance (W)", "Frente-direita (W+D)", "Direita (D)", "Trás-direita (S+D)",
                "Recue (S)", "Trás-esquerda (S+A)", "Esquerda (A)", "Frente-esquerda (W+A)", "Mantenha posição"};
        double bestScore = -1e9;
        String best = "Sem rota segura identificada";
        double tx = t.entity.posX - me.posX, tz = t.entity.posZ - me.posZ;
        double tl = Math.max(0.001, Math.sqrt(tx * tx + tz * tz));
        int hazards = 0;
        for (int i = 0; i < 9; i++) {
            double a = Math.toRadians(i * 45), step = i == 8 ? 0 : 2.5;
            double dx = (fx * Math.cos(a) + rx * Math.sin(a)) * step, dz = (fz * Math.cos(a) + rz * Math.sin(a)) * step;
            boolean blocked = false, hazard = false;
            for (double part = 0.5; part <= 1.0 && step > 0; part += 0.5) {
                double ox = dx * part, oz = dz * part;
                blocked |= !world.getCollidingBoundingBoxes(me,
                        me.getEntityBoundingBox().offset(ox, 0.6, oz)).isEmpty();
                Ground g = ground(me.posX + ox, me.posY + 0.6, me.posZ + oz);
                hazard |= !g.found || me.posY - g.y > 3.5 || g.block == Blocks.lava || g.block == Blocks.flowing_lava;
            }
            if (hazard) hazards++;
            double nx = me.posX + dx, nz = me.posZ + dz, other = 64;
            for (Target o : visible)
                if (o != t && !me.isOnSameTeam(o.entity))
                    other = Math.min(other, Math.hypot(o.entity.posX - nx, o.entity.posZ - nz));
            double lateral = step == 0 ? 0 : Math.abs(dx * -tz + dz * tx) / (tl * step);
            double score = Tactics.positionScore(blocked, hazard, Math.hypot(t.entity.posX - nx, t.entity.posZ - nz),
                    ideal, other, lateral, low);
            if (score > bestScore && !blocked && !hazard) {
                bestScore = score;
                best = names[i];
            }
        }
        return hazards > 0 ? best + " | atenção: borda/lava por perto" : best;
    }

    private void buildLines(EntityPlayerSP me) {
        for (Module m : Module.values()) if (m != Module.AIM) lines.get(m).clear();
        lines.get(Module.TRACKER).add("Visíveis: " + visible.size());
        int shown = 0;
        for (Target t : visible) {
            if (shown++ == 5) break;
            Track k = t.track;
            String mark = t == priority ? "> " : "  ";
            lines.get(Module.TRACKER).add(String.format("%s%s  %s  %.1f m/s  acel. %.1f", mark, t.name(),
                    cardinal(t.entity.posX - me.posX, t.entity.posZ - me.posZ),
                    Math.hypot(k.vx, k.vz) * 20, Math.hypot(k.ax, k.az) * 400));
            lines.get(Module.DISTANCE).add(String.format("%s%s: %.1f m %s", mark, t.name(), t.distance,
                    t.closing > 0.05 ? "(aproximando)" : t.closing < -0.05 ? "(afastando)" : ""));
            lines.get(Module.THREAT).add(String.format("%s%s: %.0f/100%s", mark, t.name(), t.threat,
                    me.isOnSameTeam(t.entity) ? " (aliado)" : ""));
            if (t.fallText != null) lines.get(Module.FALL).add(t.name() + ": " + t.fallText);
        }
        Target t = priority;
        if (t == null) return;
        Track k = t.track;
        List<String> mv = lines.get(Module.MOVEMENT);
        mv.add(t.name() + ": " + k.motion.label + (k.falling ? " (caindo)" : !t.entity.onGround ? " (no ar)" : ""));
        mv.add("Saltos: " + k.jumps + "  Mudanças de direção: " + k.directionChanges);
        if (k.strafeSwitches >= 4 && k.strafePeriod > 0)
            mv.add(String.format("Alterna o strafe a cada ~%.1fs", k.strafePeriod / 20));
        mv.add(k.guess == null ? "Hábito: dados insuficientes"
                : String.format("Próximo provável: %s (%.0f%%)", k.guess.next.label, k.guess.probability * 100));
        mv.add("Modelo: " + (k.patternIsBetter() ? "hábito aprendido" : "física")
                + "  Confiança: " + percent(k.confidence(Track.HORIZON)));

        if (tick % 4 == 0 || lastPosition == null) lastPosition = recommendPosition(me);
        lines.get(Module.POSITION).add(lastPosition);

        List<String> tac = lines.get(Module.TACTICAL);
        if (me.getHealth() <= me.getMaxHealth() * 0.35F) tac.add("Vida baixa: crie distância");
        int near = 0;
        for (Target o : visible) if (o.distance < 8 && !me.isOnSameTeam(o.entity)) near++;
        if (near > 1) tac.add(near + " adversários próximos: não fique no meio");
        if (t.fallText != null) tac.add("Alvo caindo: posicione-se perto do pouso");
        if (t.entity.getHeldItem() != null && t.entity.getHeldItem().getItem() instanceof ItemBow)
            tac.add("Alvo com arco: varie o strafe");
        Ground behind = ground(t.entity.posX + (t.entity.posX - me.posX) / Math.max(1, t.distance) * 2,
                t.entity.posY + 0.6, t.entity.posZ + (t.entity.posZ - me.posZ) / Math.max(1, t.distance) * 2);
        if (behind.loaded && (!behind.found || t.entity.posY - behind.y > 4)) tac.add("Há uma queda atrás do alvo");
        tac.add("Vida do alvo (informada pelo servidor): " + String.format("%.1f", t.entity.getHealth() / 2));
        tac.add("Armadura visível: " + t.entity.getTotalArmorValue());
    }

    private String lastPosition;

    private static String cardinal(double dx, double dz) {
        String[] names = {"S", "SO", "O", "NO", "N", "NE", "L", "SE"};
        int i = (int) Math.round(Math.toDegrees(Math.atan2(-dx, dz)) / 45.0);
        return names[(i + 8) % 8];
    }
}
