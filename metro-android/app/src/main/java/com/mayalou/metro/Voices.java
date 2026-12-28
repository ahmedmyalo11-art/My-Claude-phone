package com.mayalou.metro;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The announcements the phone knows. "Urmează stația X" is a recording, so it sounds the same on every trip. What was heard
 *  when a train left is kept until the same departure is heard again; the part that both have in common, and that is not heard
 *  at other stations, is the announcement of the next one. Only trips that were proved right are believed. */
final class Voices {
    /** what is needed to believe a station was named: alike enough, and clearly more alike than any other station */
    static final double SURE = .24, APART = .07;
    private static final int PIECE = 2 * Sound.ROWS, STEP = Sound.ROWS / 2, MANY = 4, WAITING = 80;

    /** next station, and the announcements of it */
    final Map<String, List<byte[][]>> known = new HashMap<>();
    /** next station, and the departures before it that wait for a second one */
    final LinkedHashMap<String, List<byte[][]>> once = new LinkedHashMap<>();

    /** {station, how alike, how alike the best other station is} */
    static final class Heard {
        String p; double v, other;
        boolean sure() { return p != null && v >= SURE && v - other >= APART; }
    }

    synchronized Heard hear(byte[][] x) {
        Heard h = new Heard();
        known.forEach((p, l) -> {
            double v = 0;
            for (byte[][] t : l) v = Math.max(v, Sound.fit(x, t)[0]);
            if (v > h.v) { h.other = h.v; h.v = v; h.p = p; } else h.other = Math.max(h.other, v);
        });
        return h;
    }

    /** the longest announcement known, in rows */
    synchronized int longest() { int n = 0; for (List<byte[][]> l : known.values()) for (byte[][] t : l) n = Math.max(n, t.length); return n; }

    /** trip: next station, and what was heard when the train left for it */
    synchronized void learn(Map<String, byte[][]> trip) {
        List<Map.Entry<String, byte[][]>> all = new ArrayList<>(trip.entrySet());
        for (Map.Entry<String, List<byte[][]>> e : once.entrySet()) if (!trip.containsKey(e.getKey()) && all.size() < 12) all.add(Map.entry(e.getKey(), e.getValue().get(0)));
        trip.forEach((p, clip) -> {
            for (byte[][] t : known.getOrDefault(p, List.of())) if (Sound.fit(clip, t)[0] >= SURE) return;
            List<byte[][]> before = once.computeIfAbsent(p, k -> new ArrayList<>());
            for (byte[][] old : before) {
                byte[][] t = common(clip, old, p, all);
                if (t == null) continue;
                List<byte[][]> l = known.computeIfAbsent(p, k -> new ArrayList<>());
                l.add(t);
                if (l.size() > MANY) l.remove(0);
                once.remove(p);
                return;
            }
            before.add(clip);
            if (before.size() > 3) before.remove(0);
        });
        while (once.size() > WAITING) once.remove(once.keySet().iterator().next());
    }

    /** the announcement that two departures share, or null */
    private byte[][] common(byte[][] a, byte[][] b, String p, List<Map.Entry<String, byte[][]>> all) {
        int n = (a.length - PIECE) / STEP + 1;
        // without other stations to compare with, the signal of the doors could be taken for a name
        if (n < 3 || all.stream().filter(e -> !e.getKey().equals(p)).count() < 2) return null;
        double[] v = new double[n];
        int[] lag = new int[n];
        for (int i = 0; i < n; i++) { double[] f = Sound.fit(b, a, i * STEP, i * STEP + PIECE); v[i] = f[0]; lag[i] = (int) f[1] - i * STEP; }
        // the pieces that agree on how the two departures lie over each other
        int best = -1;
        double most = 0;
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int j = 0; j < n; j++) if (Math.abs(lag[j] - lag[i]) <= 2 && v[j] > .16) s += v[j];
            if (s > most) { most = s; best = i; }
        }
        if (best < 0) return null;
        // of those, the ones that are not heard before other stations too, such as the signal of the doors
        int from = -1, to = -1, count = 0, gap = 0;
        for (int i = 0; i < n; i++) {
            boolean ok = Math.abs(lag[i] - lag[best]) <= 2 && v[i] > .16 && own(a, i, v[i], p, all);
            if (ok) { if (from < 0) from = i; to = i; count++; gap = 0; }
            else if (from >= 0 && ++gap > 6) { if (count >= 3) break; from = to = -1; count = gap = 0; }
        }
        if (count < 3) return null;
        return Arrays.copyOfRange(a, from * STEP, Math.min(a.length, to * STEP + PIECE));
    }

    private boolean own(byte[][] a, int i, double v, String p, List<Map.Entry<String, byte[][]>> all) {
        for (Map.Entry<String, byte[][]> e : all) if (!e.getKey().equals(p) && Sound.fit(e.getValue(), a, i * STEP, i * STEP + PIECE)[0] > v - .04) return false;
        return true;
    }

    synchronized void save(DataOutputStream o) throws IOException { o.writeInt(1); save(o, known); save(o, once); }

    private static void save(DataOutputStream o, Map<String, List<byte[][]>> m) throws IOException {
        o.writeInt(m.size());
        for (Map.Entry<String, List<byte[][]>> e : m.entrySet()) {
            o.writeUTF(e.getKey());
            o.writeInt(e.getValue().size());
            for (byte[][] t : e.getValue()) { o.writeInt(t.length); for (byte[] r : t) o.write(r); }
        }
    }

    synchronized void load(DataInputStream i) throws IOException { if (i.readInt() == 1) { load(i, known); load(i, once); } }

    private static void load(DataInputStream i, Map<String, List<byte[][]>> m) throws IOException {
        for (int n = i.readInt(); n > 0; n--) {
            List<byte[][]> l = new ArrayList<>();
            String p = i.readUTF();
            for (int k = i.readInt(); k > 0; k--) { byte[][] t = new byte[i.readInt()][Sound.WIDE]; for (byte[] r : t) i.readFully(r); l.add(t); }
            m.put(p, l);
        }
    }
}
