package com.mayalou.metro;

/** Counts stations on one line from the shaking of the train. The same rule as assets/www/ride.js, where it is explained:
 *  under a limit the train stands, over it the train runs. The limit lies between the quiet and the usual level of the last
 *  four minutes. The running time to the next station is known too, so a wait in the tunnel is not taken for a station. */
final class Ride {
    interface On { void event(String kind); }

    static final double BELOW = 4.5, ABOVE = 9;
    final int n;
    final double[] secs;
    On on = k -> { };
    int idx;
    boolean running, held;
    double run, limit = .2;
    private double t = -1, avg, lo, hi, walk = -9, levelAt;
    private int feet;
    private double[] level = new double[480];
    private int levels;
    /** where the shaking was weakest since the next station was due: how weak, and when */
    private double dip = 99, dipRun;

    Ride(int n, double[] secs) { this.n = n; this.secs = secs; }

    /** the traveller took a step */
    void step(double at) { feet = at - walk < 1.6 ? feet + 1 : 1; walk = at; }
    boolean walking(double at) { return at - walk < 2.5; }
    double due() { return idx < secs.length && secs[idx] > 0 ? secs[idx] : 100; }

    private void level(double at) {
        if (at - levelAt < .5) return;
        levelAt = at;
        if (avg < 1.2) level[levels++ % level.length] = avg;
        int k = Math.min(levels, level.length);
        if (levels % 4 != 0 || k < 40) return;
        double[] s = java.util.Arrays.copyOf(level, k);
        java.util.Arrays.sort(s);
        double low = s[(int) (k * .1)], high = s[(int) (k * .7)];
        limit = high > low * 2.2 ? Math.min(.3, Math.max(.12, Math.sqrt(low * high))) : .2;
    }

    /** m: acceleration without gravity in m/s2, at: seconds */
    void add(double m, double at) {
        if (t < 0) { t = at; avg = m; return; }
        double dt = Math.min(.25, Math.max(0, at - t));
        t = at;
        avg += (m - avg) * (1 - Math.exp(-dt / .8));
        boolean walking = walking(at) || avg > 1.6;
        if (!walking) level(at);
        boolean up = avg > limit;
        if (!running) {
            hi = up && !walking ? hi + dt : Math.max(0, hi - (walking ? 0 : 2 * dt));
            if (hi >= ABOVE) {
                running = true;
                run = (held ? run : 0) + hi;
                held = false;
                lo = hi = 0;
                dip = 99;
                on.event("go");
            }
            return;
        }
        run += dt;
        lo = up ? Math.max(0, lo - .5 * dt) : lo + dt;
        if (lo >= BELOW) {
            run -= lo;
            running = false;
            hi = 0;
            // a short shake before the first departure is an escalator or a pocket, not the train
            if (idx == 0 && run < 30) { run = 0; on.event("false"); }
            // a stop long before the next station is due is a wait in the tunnel
            else if (run >= Math.max(35, due() * .55)) here("station");
            else { held = true; on.event("held"); }
            return;
        }
        // the traveller walks off the train before it has been quiet for long enough
        if (idx == n - 2 && feet >= 8 && walking && run >= due() * .75) { running = false; hi = 0; here("station"); return; }
        // no quiet time was heard although the next station must be behind us: it was where the shaking was weakest
        if (run > due() * .7 && !walking && avg < dip) { dip = avg; dipRun = run; }
        if (run > due() * 1.7 + 30 && idx < n - 2) {
            double since = dip < 99 ? run - dipRun : 30;
            dip = 99;
            here("clock");
            run = Math.max(0, Math.min(since, 60));
            running = true;
        }
    }

    private void here(String kind) {
        held = false;
        feet = 0;
        if (idx < n - 1) idx++;
        on.event(kind);
    }

    /** the position is known from somewhere else */
    void fix(int i, boolean moving) {
        idx = Math.max(0, Math.min(n - 1, i));
        running = moving;
        held = false;
        run = moving ? 20 : 0;
        hi = lo = 0;
        dip = 99;
    }

    /** the shaking learned so far is still true on the next train */
    Ride next(int n, double[] secs) {
        Ride r = new Ride(n, secs);
        r.t = t; r.avg = avg; r.walk = walk; r.limit = limit; r.level = level; r.levels = levels; r.levelAt = levelAt;
        return r;
    }
}
