package com.mayalou.metro;


/** Turns the size of the acceleration, gravity included, into steps. The same rule as assets/www/steps.js. */
final class Steps {
    interface On { void step(double at); }

    private final On on;
    private double g = Double.NaN, f, v = .6, lastT, lastStep = -9, peak;
    private boolean up;
    private int inRow;

    Steps(On on) { this.on = on; }

    void add(double m, double t) {
        if (Double.isNaN(g)) { g = m; lastT = t; return; }
        double dt = Math.min(.1, Math.max(.001, t - lastT));
        lastT = t;
        g += (m - g) * (1 - Math.exp(-dt / .6));
        f += ((m - g) - f) * (1 - Math.exp(-dt / .045));
        v += (Math.abs(f) - v) * (1 - Math.exp(-dt / 1.5));
        double thr = Math.max(.45, v * .75);
        if (!up && f > thr) { up = true; peak = t; return; }
        if (!up || f >= 0) return;
        up = false;
        double gap = peak - lastStep;
        if (gap < .27) return;
        lastStep = peak;
        if (gap > 1.6) inRow = 0;
        // the first three in a row are held back, so picking the phone up is not a walk
        if (++inRow == 4) for (int i = 0; i < 4; i++) on.step(t);
        else if (inRow > 4) on.step(t);
    }
}
