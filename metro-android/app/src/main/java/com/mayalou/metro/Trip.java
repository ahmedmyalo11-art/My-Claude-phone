package com.mayalou.metro;

/** A whole trip: one or more trains with changes between them. No Android in here, so it can be tested on a computer. */
final class Trip {
    static final class Leg {
        String line, run, plat, door;
        /** names as on the signs, and the same without the 1 or 2 of a double station */
        String[] st, pl;
        double[] secs;
        int last() { return st.length - 1; }
        int find(String p, int near) {
            int best = -1;
            for (int i = 0; i < pl.length; i++)
                if (pl[i].equals(p) && (best < 0 || Math.abs(i - near) < Math.abs(best - near))) best = i;
            return best;
        }
    }

    /** go, station, clock, held, false, soon, near, change, arrived, still, next, fixed, off, heard, wrong */
    interface On { void event(String kind, String place); }

    final Leg[] legs;
    final On on;
    final Steps steps = new Steps(this::step);
    int leg;
    Ride ride;
    boolean begun, done;
    /** at the end of a leg, off the train or about to be */
    boolean arrived;
    /** steps since the train stopped at the end of the leg */
    int walked;
    private boolean soon, near;
    double at, doneAt, stopAt;
    private String odd = "";
    private double oddAt;
    private String offSaid = "";

    Trip(Leg[] legs, int leg, int idx, On on) {
        this.legs = legs;
        this.on = on;
        this.leg = leg;
        ride = new Ride(legs[leg].st.length, legs[leg].secs);
        ride.idx = idx;
        begun = leg > 0 || idx > 0;
        ride.on = this::ride;
    }

    Leg cur() { return legs[leg]; }
    boolean lastLeg() { return leg == legs.length - 1; }
    boolean moving() { return ride.running || ride.held; }
    int left() { return cur().last() - ride.idx; }

    /** all: acceleration with gravity, free: without it */
    void move(double all, double free, double t) {
        at = t;
        steps.add(all, t);
        ride.add(free, t);
        ahead();
    }

    private void step(double t) {
        ride.step(t);
        if (arrived) walked++;
    }

    private void ride(String k) {
        if (k.equals("go")) {
            if (ride.idx < cur().last()) { begun = true; arrived = false; on.event("go", cur().st[ride.idx]); }
            else if (walked < 8) {
                // nobody walked: the traveller is still on the train, so the count was one stop too fast, or the stop was missed
                arrived = done = false;
                ride.fix(cur().last() - 1, true);
                soon = true;
                on.event("still", cur().st[cur().last()]);
            } else if (!lastLeg()) { change(leg + 1, 0, true); on.event("next", cur().st[0]); }
            else ride.fix(cur().last(), false);
        } else if (k.equals("station") || k.equals("clock")) {
            stopAt = at;
            if (left() == 0) end(); else on.event(k, cur().st[ride.idx]);
        } else on.event(k, cur().st[ride.idx]);
    }

    /** one alert when the train has left the stop before, one shortly before the doors open */
    private void ahead() {
        if (!ride.running || left() != 1) return;
        if (!soon && (ride.idx > 0 || ride.run >= 30)) { soon = true; on.event("soon", cur().st[cur().last()]); }
        if (!near && ride.run >= .8 * ride.due()) { near = true; on.event("near", cur().st[cur().last()]); }
    }

    private void end() {
        soon = near = false;
        arrived = true;
        walked = 0;
        if (lastLeg()) { done = true; doneAt = at; on.event("arrived", cur().st[ride.idx]); }
        else on.event("change", cur().st[ride.idx]);
    }

    private void change(int l, int idx, boolean moving) {
        Ride r = ride.next(legs[l].st.length, legs[l].secs);
        leg = l;
        ride = r;
        r.on = this::ride;
        r.fix(idx, moving);
        soon = near = false;
        begun = true;
        arrived = false;
        walked = 0;
    }

    /** the traveller says which station this is */
    void set(int l, int idx) {
        if (l != leg) change(l, idx, false); else { ride.fix(idx, false); begun = true; arrived = done = false; }
        stopAt = at;
        if (left() == 0) end();
    }

    /** the traveller got on the next train */
    void board(int l) { if (l < legs.length) change(l, 0, false); }

    /** a radio cell, a known Wi-Fi or a satellite fix says where we are. One look is not enough: it must last. */
    void seen(String p) {
        if (!begun || done) return;
        int k = cur().find(p, ride.idx), i = ride.idx;
        if (k == i || k == i + 1 && moving()) { odd = ""; return; }
        if (!p.equals(odd)) { odd = p; oddAt = at; return; }
        if (at - oddAt < (k == i + 1 ? 40 : 15)) return;
        odd = "";
        if (k >= 0) {
            boolean m = moving();
            if (k < i) soon = near = false;
            ride.fix(m && k > i ? k - 1 : k, m);
            if (!m) stopAt = at;
            on.event("fixed", cur().st[ride.idx]);
            if (!m && left() == 0) end();
            return;
        }
        for (int l = leg + 1; l < legs.length; l++) {
            int j = legs[l].find(p, 0);
            if (j < 0) continue;
            change(l, j, moving());
            on.event("fixed", cur().st[ride.idx]);
            return;
        }
        if (!p.equals(offSaid)) { offSaid = p; on.event("off", p); }
    }

    /** the train itself said which station is next: it is leaving the one before */
    void heard(String p) {
        if (done) return;
        int k = cur().find(p, ride.idx + 1);
        if (k == 0) return;
        if (k > 0) {
            if (k - 1 == ride.idx) { on.event("heard", cur().st[k]); return; }
            boolean m = moving();
            soon = near = false;
            arrived = false;
            ride.fix(k - 1, m);
            begun = true;
            if (!m) stopAt = at;
            on.event("fixed", cur().st[ride.idx]);
            return;
        }
        for (int l = leg + 1; l < legs.length; l++) {
            int j = legs[l].find(p, 1);
            if (j < 1) continue;
            change(l, j - 1, moving());
            on.event("fixed", cur().st[ride.idx]);
            return;
        }
        if (!p.equals(offSaid)) { offSaid = p; on.event("wrong", p); }
    }
}
