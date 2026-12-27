package com.mayalou.metro;

import java.util.ArrayList;
import java.util.List;

/** Where the stations are: every platform and every way up to the street. */
final class Places {
    static final class Near { String p; double m; Near(String p, double m) { this.p = p; this.m = m; } }
    private final List<String> names = new ArrayList<>();
    private final List<double[]> pos = new ArrayList<>();

    void add(String p, double lat, double lon) { names.add(p); pos.add(new double[]{lat, lon}); }
    boolean empty() { return names.isEmpty(); }

    static double metres(double a, double b, double c, double d) {
        return Math.hypot((a - c) * 111200, (b - d) * 111200 * Math.cos(Math.toRadians(a)));
    }

    Near near(double lat, double lon) {
        Near best = null;
        for (int i = 0; i < names.size(); i++) {
            double m = metres(lat, lon, pos.get(i)[0], pos.get(i)[1]);
            if (best == null || m < best.m) best = new Near(names.get(i), m);
        }
        return best;
    }
}
