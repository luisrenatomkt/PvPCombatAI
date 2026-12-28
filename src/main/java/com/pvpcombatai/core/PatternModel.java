package com.pvpcombatai.core;

import java.io.*;
import java.util.*;

/** Cadeia de Markov de 2ª ordem sobre estados de movimento, por jogador. */
public final class PatternModel {
    private static final int N = Motion.values().length;
    private static final int MAGIC = 0x50564941;
    public static final int MAX_PLAYERS = 200;
    private static final int MIN_SAMPLES = 6;

    private final LinkedHashMap<UUID, int[]> tables = new LinkedHashMap<UUID, int[]>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<UUID, int[]> e) { return size() > MAX_PLAYERS; }
    };

    public static final class Guess {
        public final Motion next; public final double probability; public final int samples;
        Guess(Motion n, double p, int s) { next = n; probability = p; samples = s; }
    }

    public synchronized void learn(UUID id, Motion prev, Motion cur, Motion next) {
        int[] t = tables.get(id);
        if (t == null) { t = new int[N * N * N]; tables.put(id, t); }
        int base = (prev.ordinal() * N + cur.ordinal()) * N;
        if (++t[base + next.ordinal()] > 1000)
            for (int i = 0; i < N; i++) t[base + i] /= 2; // esquece hábitos antigos
    }

    /** Retorna null quando não há dados suficientes. */
    public synchronized Guess predict(UUID id, Motion prev, Motion cur) {
        int[] t = tables.get(id);
        if (t == null) return null;
        int base = (prev.ordinal() * N + cur.ordinal()) * N;
        int total = 0, best = 0;
        for (int i = 0; i < N; i++) {
            total += t[base + i];
            if (t[base + i] > t[base + best]) best = i;
        }
        if (total < MIN_SAMPLES) return null;
        return new Guess(Motion.values()[best], (t[base + best] + 1.0) / (total + N), total);
    }

    public synchronized void clear() { tables.clear(); }
    public synchronized int size() { return tables.size(); }

    public synchronized byte[] serialize() throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(MAGIC);
        out.writeInt(tables.size());
        for (Map.Entry<UUID, int[]> e : tables.entrySet()) {
            out.writeLong(e.getKey().getMostSignificantBits());
            out.writeLong(e.getKey().getLeastSignificantBits());
            int used = 0;
            for (int v : e.getValue()) if (v != 0) used++;
            out.writeShort(used);
            for (int i = 0; i < e.getValue().length; i++)
                if (e.getValue()[i] != 0) { out.writeShort(i); out.writeShort(e.getValue()[i]); }
        }
        out.flush();
        return bytes.toByteArray();
    }

    public synchronized void load(byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        if (in.readInt() != MAGIC) throw new IOException("formato desconhecido");
        int players = in.readInt();
        if (players < 0 || players > MAX_PLAYERS) throw new IOException("arquivo corrompido");
        Map<UUID, int[]> read = new LinkedHashMap<UUID, int[]>();
        for (int p = 0; p < players; p++) {
            UUID id = new UUID(in.readLong(), in.readLong());
            int used = in.readUnsignedShort();
            int[] t = new int[N * N * N];
            for (int i = 0; i < used; i++) {
                int idx = in.readUnsignedShort(), value = in.readUnsignedShort();
                if (idx >= t.length) throw new IOException("arquivo corrompido");
                t[idx] = value;
            }
            read.put(id, t);
        }
        tables.clear();
        tables.putAll(read);
    }
}
