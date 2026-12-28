package com.mayalou.metro;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.location.Location;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/** Follows the trip while the screen is off: counts the stations and says when to get off. */
public final class TripService extends Service implements SensorEventListener, Sense.On {
    static final String START = "start", STOP = "stop";
    static final int TRIP = 1, ALERT = 2;
    /** the running trip and the page that wants to hear about it, all on the main thread */
    static TripService now;
    static Consumer<String> page;
    static volatile String state = "";

    private final Handler h = new Handler(Looper.getMainLooper());
    private final Runnable second = this::second;
    private Trip trip;
    private String id = "", from = "", to = "", shown = "", exit = "";
    private Words w = new Words("en");
    private Store store;
    private Places places;
    private Radio radio;
    private Sense sense;
    private SensorManager sm;
    private PowerManager.WakeLock wake;
    private NotificationManager nm;
    private File file;
    private final StringBuilder log = new StringBuilder();
    private final float[] g = new float[3];
    private boolean gReady, ownGravity;
    private double t0, all = 9.8, wifiFor = -1;
    private Set<String> keys = new HashSet<>();
    private final Map<String, Set<String>> visits = new HashMap<>();
    // half-second averages for the notes: shaking, magnetic field, air pressure
    private double sm1, mag, hpa;
    private int n1, nm1, ticks;
    // the microphone, when the traveller wants it
    private Ear ear;
    private Voices voices;
    private boolean up, learning;
    /** next station, and what was heard when the train left for it: since the last proof, and proved */
    private final Map<String, byte[][]> clips = new java.util.LinkedHashMap<>(), good = new java.util.LinkedHashMap<>();
    private String heardP = "";
    private double heardAt;

    @Override public void onCreate() {
        now = this;
        store = new Store(this);
        places = store.places();
        radio = store.radio();
        nm = getSystemService(NotificationManager.class);
        sm = getSystemService(SensorManager.class);
        sense = new Sense(this, this);
        wake = getSystemService(PowerManager.class).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "metro:trip");
    }

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public int onStartCommand(Intent i, int flags, int startId) {
        if (i != null && STOP.equals(i.getAction())) { end(); return START_NOT_STICKY; }
        String json = i != null ? i.getStringExtra("trip") : store.p.getString("trip", null);
        try {
            if (json == null) throw new JSONException("no trip");
            JSONObject o = new JSONObject(json);
            boolean again = i == null;
            begin(o, again ? store.p.getInt("leg", 0) : 0, again ? store.p.getInt("idx", 0) : 0);
            if (!again) store.p.edit().putString("trip", json).putInt("leg", 0).putInt("idx", 0).apply();
        } catch (JSONException e) { foreground(note("", "", 0, 0)); end(); return START_NOT_STICKY; }
        return START_STICKY;
    }

    private void begin(JSONObject o, int leg, int idx) throws JSONException {
        flush();
        id = o.getString("id"); from = o.getString("from"); to = o.getString("to"); exit = o.optString("exit");
        w = new Words(o.optString("lang"));
        JSONArray a = o.getJSONArray("legs");
        Trip.Leg[] legs = new Trip.Leg[a.length()];
        for (int k = 0; k < legs.length; k++) {
            JSONObject j = a.getJSONObject(k);
            Trip.Leg l = legs[k] = new Trip.Leg();
            l.line = j.getString("line"); l.run = j.getString("run"); l.plat = j.optString("plat"); l.door = j.optString("door");
            l.st = strings(j.getJSONArray("st")); l.pl = strings(j.getJSONArray("pl"));
            l.secs = new double[l.st.length];
            for (int q = 0; q < l.secs.length; q++) l.secs[q] = j.getJSONArray("secs").optDouble(q, 100);
        }
        trip = new Trip(legs, leg, idx, this::event);
        visits.clear();
        clips.clear();
        good.clear();
        heardP = "";
        shown = "";
        up = false;
        NotificationChannel q = new NotificationChannel("trip", w.trip(), NotificationManager.IMPORTANCE_LOW), s = new NotificationChannel("alert", w.alerts(), NotificationManager.IMPORTANCE_HIGH);
        s.enableVibration(true);
        s.setVibrationPattern(new long[]{0, 600, 200, 600, 200, 600});
        nm.createNotificationChannel(q);
        nm.createNotificationChannel(s);
        nm.cancel(ALERT);
        show();
        sm.unregisterListener(this);
        t0 = System.nanoTime() / 1e9;
        gReady = false;
        listen(Sensor.TYPE_ACCELEROMETER, 20000);
        ownGravity = !listen(Sensor.TYPE_LINEAR_ACCELERATION, 20000);
        listen(Sensor.TYPE_MAGNETIC_FIELD, 100000);
        listen(Sensor.TYPE_PRESSURE, 500000);
        if (!wake.isHeld()) wake.acquire(3 * 3600 * 1000L);
        sense.start(true);
        file = store.newTrip();
        note("trip " + new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(new java.util.Date()) + " " + Build.MODEL + " android " + Build.VERSION.SDK_INT + " " + from + " > " + to + " known " + radio.places());
        for (Trip.Leg l : legs) note("leg " + l.run + ": " + String.join(", ", l.st));
        ear(store.ear());
        h.removeCallbacks(second);
        second();
    }

    private static String[] strings(JSONArray a) throws JSONException { String[] s = new String[a.length()]; for (int i = 0; i < s.length; i++) s[i] = a.getString(i); return s; }

    private boolean listen(int type, int every) { Sensor s = sm.getDefaultSensor(type); return s != null && sm.registerListener(this, s, every); }

    @Override public void onAccuracyChanged(Sensor s, int a) { }

    @Override public void onSensorChanged(SensorEvent e) {
        float[] v = e.values;
        double t = e.timestamp / 1e9;
        switch (e.sensor.getType()) {
            case Sensor.TYPE_ACCELEROMETER:
                all = size(v[0], v[1], v[2]);
                if (!ownGravity) return;
                if (!gReady) { System.arraycopy(v, 0, g, 0, 3); gReady = true; }
                for (int i = 0; i < 3; i++) g[i] += (v[i] - g[i]) * .02f;
                shake(size(v[0] - g[0], v[1] - g[1], v[2] - g[2]), t);
                return;
            case Sensor.TYPE_LINEAR_ACCELERATION: shake(size(v[0], v[1], v[2]), t); return;
            case Sensor.TYPE_MAGNETIC_FIELD: mag += size(v[0], v[1], v[2]); nm1++; return;
            default: hpa = v[0];
        }
    }

    private static double size(double x, double y, double z) { return Math.sqrt(x * x + y * y + z * z); }
    private void shake(double m, double t) { if (trip == null) return; sm1 += m; n1++; trip.move(all, m, t); }

    /** the microphone on or off; it can only be switched on while the app is on the screen */
    void ear(boolean want) {
        if (ear != null) { ear.close(); ear = null; note("ear off"); }
        if (!want || trip == null || !Ear.allowed(this)) return;
        up = false;
        shown = "";
        show();
        if (voices == null) voices = store.voices();
        ear = new Ear(voices, x -> h.post(() -> heard(x)));
        ear.start();
        note("ear on, knows " + voices.known.size() + ", waiting " + voices.once.size());
    }

    private void heard(Voices.Heard x) {
        if (trip == null) return;
        boolean again = x.p.equals(heardP) && trip.at - heardAt < 90;
        if (again) return;
        note(String.format(Locale.US, "? %s %.2f %.2f%s", x.p, x.v, x.other, x.sure() ? " sure" : ""));
        if (!x.sure()) return;
        heardP = x.p;
        heardAt = trip.at;
        trip.heard(x.p);
    }

    /** the train has left: a few seconds later, keep the picture of what was heard around it */
    private void clip() {
        if (ear == null || trip.ride.idx >= trip.cur().last()) return;
        String p = trip.cur().pl[trip.ride.idx + 1];
        Ear e = ear;
        h.postDelayed(() -> e.last(50, c -> h.post(() -> {
            if (trip == null || c.length < 500) return;
            clips.put(p, c);
            note("# " + p + " " + pack(c));
        })), 8000);
    }

    private static String pack(byte[][] c) {
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream();
        try (java.util.zip.DeflaterOutputStream d = new java.util.zip.DeflaterOutputStream(o)) { for (byte[] r : c) d.write(r); } catch (java.io.IOException e) { return ""; }
        return android.util.Base64.encodeToString(o.toByteArray(), android.util.Base64.NO_WRAP);
    }

    /** something happened on the way */
    private void event(String k, String p) {
        if (k.equals("go")) clip();
        note("= " + k + " " + p + String.format(Locale.US, " limit %.2f", trip.ride.limit));
        Trip.Leg l = trip.cur();
        switch (k) {
            case "soon": alert(w.soon(p), l.door); break;
            case "near": alert(w.near(p), l.door); break;
            case "change": alert(w.now(p), w.change(trip.legs[trip.leg + 1].run) + ". " + trip.legs[trip.leg + 1].plat); break;
            case "arrived": alert(w.now(p), exit.isEmpty() ? w.done() : exit); sense.start(true); break;
            case "still": alert(w.still(), w.stillMore(p)); tell("{\"t\":\"still\"}"); break;
            case "fixed": tell(json("fixed", p)); break;
            case "heard": tell(json("heard", p)); break;
            case "wrong": alert(w.wrong(p), w.offMore()); tell(json("wrong", p)); break;
            case "off": alert(w.off(p), w.offMore()); tell(json("off", p)); break;
            default:
        }
        show();
        send();
    }

    /** once a second: tell the page, watch for the end */
    private void second() {
        if (trip == null) return;
        h.postDelayed(second, 1000);
        double t = trip.at;
        if (n1 > 0) log.append(String.format(Locale.US, "%.0f %.2f %.1f %.2f\n", at(), sm1 / n1, nm1 > 0 ? mag / nm1 : 0, hpa));
        sm1 = mag = 0; n1 = nm1 = 0;
        // underground the satellites only cost battery
        if (++ticks % 30 == 0) { if (ear != null) { note("ear " + ear.peak + " " + ear.trouble); ear.peak = 0; } flush(); }
        if (trip.begun && !trip.done && ticks % 60 == 1) sense.start(false);
        // one look at the Wi-Fi at each station, a few seconds after the train has stopped
        if (!trip.moving() && trip.begun && trip.stopAt > 0 && wifiFor != trip.stopAt && t - trip.stopAt > 1) { wifiFor = trip.stopAt; sense.lookAtWifi(); }
        if (trip.done && t - trip.doneAt > 600 || !trip.begun && at() > 5400) { end(); return; }
        show();
        send();
    }

    private double at() { return System.nanoTime() / 1e9 - t0; }

    @Override public void radio(Set<String> k) {
        if (trip == null) return;
        if (!k.equals(keys)) note("~ " + String.join(" ", k));
        keys = k;
        String p = radio.where(k);
        if (p != null) trip.seen(p);
        // heard while the train stands at a station: remembered, but only believed once the trip is proved right
        double s = trip.at - trip.stopAt;
        if (trip.begun && !trip.moving() && trip.stopAt > 0 && s > 2 && s < 25) visits.computeIfAbsent(trip.cur().pl[trip.ride.idx], x -> new HashSet<>()).addAll(k);
    }

    @Override public void place(Location l) {
        if (trip == null || Sense.age(l) > 15) return;
        Places.Near n = places.near(l.getLatitude(), l.getLongitude());
        note(String.format(Locale.US, "@ %s %.5f %.5f %.0f", l.getProvider(), l.getLatitude(), l.getLongitude(), l.getAccuracy()));
        if (n == null || l.getAccuracy() > 80) return;
        String want = trip.cur().pl[trip.cur().last()];
        // back in the street at the right station: the count was right all the way, so what was heard at each station can be believed.
        // A position from before the trip may still be repeated for a while, so another station proves nothing.
        if (trip.done && n.m < 300 && n.p.equals(want)) {
            note("= proof " + n.p);
            radio.learn(visits);
            store.radio(radio);
            good.putAll(clips);
            end();
        } else if (!trip.done && n.m < 200 && "gps".equals(l.getProvider())) trip.seen(n.p);
    }

    /** the traveller taps a station: it is the truth */
    void fix(int leg, int idx) {
        if (trip == null || leg >= trip.legs.length || idx >= trip.legs[leg].st.length) return;
        boolean right = leg == trip.leg && (idx == trip.ride.idx || trip.moving() && idx == trip.ride.idx + 1);
        note("= tap " + trip.legs[leg].st[idx] + " " + (right ? "right" : "was at " + trip.cur().st[trip.ride.idx]));
        if (right) { radio.learn(visits); store.radio(radio); good.putAll(clips); }
        visits.clear();
        clips.clear();
        trip.set(leg, idx);
        show();
        send();
    }

    void board(int leg) { if (trip != null) { note("= board " + leg); trip.board(leg); show(); send(); } }

    private static String json(String t, String p) { try { return new JSONObject().put("t", t).put("p", p).toString(); } catch (JSONException e) { return "{}"; } }
    private static void tell(String s) { if (page != null) page.accept(s); }

    private void send() {
        if (trip == null) return;
        try {
            Ride r = trip.ride;
            state = new JSONObject().put("t", "tick").put("id", id).put("from", from).put("to", to).put("leg", trip.leg).put("idx", r.idx).put("state", r.running ? "run" : "stop").put("held", r.held).put("run", Math.round(r.run)).put("done", trip.done).toString();
            store.p.edit().putInt("leg", trip.leg).putInt("idx", r.idx).apply();
        } catch (JSONException e) { return; }
        tell(state);
    }

    /** the notification that stays, also on the lock screen */
    private void show() {
        Trip.Leg l = trip.cur();
        Ride r = trip.ride;
        int n = trip.left();
        String a, b, dest = l.st[l.last()], after = trip.lastLeg() ? "" : ". " + w.change(trip.legs[trip.leg + 1].run);
        if (trip.done) { a = w.now(dest); b = exit.isEmpty() ? w.done() : exit; }
        else if (n == 0) { a = w.now(dest); b = w.change(trip.legs[trip.leg + 1].run) + ". " + trip.legs[trip.leg + 1].plat; }
        else if (r.idx == 0 && !trip.moving()) { a = w.take(l.run); b = w.at(l.st[0]) + ". " + l.plat; }
        else if (r.held) { a = w.held(l.st[r.idx + 1]); b = w.left(n, dest) + after; }
        else if (r.running) { a = n == 1 ? w.soon(dest) : w.next(l.st[r.idx + 1]); b = n == 1 ? l.door + after.replaceFirst("^\\. ", " ") : w.left(n, dest) + after; }
        else { a = w.here(l.st[r.idx]); b = w.left(n, dest) + after; }
        int total = 0, gone = r.idx;
        for (int i = 0; i < trip.legs.length; i++) { total += trip.legs[i].last(); if (i < trip.leg) gone += trip.legs[i].last(); }
        String key = a + b + gone;
        if (key.equals(shown)) return;
        shown = key;
        foreground(note(a, b, total, gone));
    }

    private PendingIntent open() { return PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE); }

    private Notification note(String a, String b, int total, int gone) {
        if (nm.getNotificationChannel("trip") == null) nm.createNotificationChannel(new NotificationChannel("trip", w.trip(), NotificationManager.IMPORTANCE_LOW));
        PendingIntent stop = PendingIntent.getService(this, 1, new Intent(this, TripService.class).setAction(STOP), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(this, "trip").setSmallIcon(R.drawable.train).setContentTitle(a).setContentText(b).setStyle(new Notification.BigTextStyle().bigText(b))
            .setContentIntent(open()).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_NAVIGATION)
            .setProgress(total, gone, false).setColor(0xFFFFD21F).addAction(new Notification.Action.Builder(null, w.end(), stop).build()).build();
    }

    private void alert(String a, String b) {
        nm.cancel(ALERT);
        nm.notify(ALERT, new Notification.Builder(this, "alert").setSmallIcon(R.drawable.train).setContentTitle(a).setContentText(b).setStyle(new Notification.BigTextStyle().bigText(b))
            .setContentIntent(open()).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PUBLIC).setCategory(Notification.CATEGORY_ALARM).setTimeoutAfter(90000).setColor(0xFFFF6A00).build());
    }

    private void foreground(Notification n) {
        if (up) { nm.notify(TRIP, n); return; }
        int place = Sense.allowed(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION : 0, mic = Build.VERSION.SDK_INT >= 30 && store.ear() && Ear.allowed(this) ? ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE : 0;
        up = true;
        if (mic != 0) try { startForeground(TRIP, n, place | mic); return; } catch (RuntimeException e) { note("no microphone in the background: " + e); }
        try {
            if (place != 0) startForeground(TRIP, n, place);
            else plain(n);
        } catch (RuntimeException e) { try { plain(n); } catch (RuntimeException x) { stopSelf(); } }
    }

    /** without the location permission the counting still works */
    private void plain(Notification n) {
        if (Build.VERSION.SDK_INT >= 34) startForeground(TRIP, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE); else startForeground(TRIP, n);
    }

    private void note(String s) { log.append(String.format(Locale.US, "%.0f ", at())).append(s).append('\n'); }
    private void flush() { if (file != null && log.length() > 0) { Store.append(file, log.toString()); log.setLength(0); } }

    private void end() {
        if (trip != null) note("= end");
        flush();
        if (ear != null) { ear.close(); ear = null; }
        trip = null;
        state = "";
        store.p.edit().remove("trip").apply();
        sm.unregisterListener(this);
        sense.stop();
        tell("{\"t\":\"end\"}");
        if (learning) return;
        if (good.isEmpty() || voices == null) { quit(); return; }
        // comparing the announcements takes some seconds, away from the main thread
        learning = true;
        if (up) nm.notify(TRIP, note(w.learning(), "", 0, 0));
        Map<String, byte[][]> g = new java.util.LinkedHashMap<>(good);
        good.clear();
        Voices v = voices;
        new Thread(() -> { v.learn(g); store.voices(v); h.post(() -> { learning = false; if (trip == null) quit(); }); }, "learn").start();
    }

    private void quit() { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf(); }

    @Override public void onDestroy() {
        flush();
        if (ear != null) ear.close();
        h.removeCallbacksAndMessages(null);
        sm.unregisterListener(this);
        sense.stop();
        if (wake.isHeld()) wake.release();
        if (now == this) now = null;
        state = "";
    }

    static void start(Context c, String json) { c.startForegroundService(new Intent(c, TripService.class).setAction(START).putExtra("trip", json)); }
}
