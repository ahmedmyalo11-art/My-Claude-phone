package com.mayalou.metro;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.Iterator;

/** What stays on the phone between visits. */
final class Store {
    final SharedPreferences p;
    private final File trips, voices;

    Store(Context c) {
        p = c.getSharedPreferences("metro", Context.MODE_PRIVATE);
        trips = new File(c.getFilesDir(), "trips");
        trips.mkdirs();
        voices = new File(c.getFilesDir(), "voices.bin");
    }

    Places places() {
        Places x = new Places();
        try {
            JSONObject o = new JSONObject(p.getString("spots", "{}"));
            for (Iterator<String> i = o.keys(); i.hasNext(); ) { String k = i.next(); org.json.JSONArray a = o.getJSONArray(k); for (int j = 0; j < a.length(); j++) x.add(k, a.getJSONArray(j).getDouble(0), a.getJSONArray(j).getDouble(1)); }
        } catch (JSONException e) { /* the page has not said yet */ }
        return x;
    }

    Radio radio() { Radio r = new Radio(); r.load(p.getString("radio", "")); return r; }
    void radio(Radio r) { p.edit().putString("radio", r.save()).apply(); }

    boolean ear() { return p.getBoolean("ear", false); }

    Voices voices() {
        Voices v = new Voices();
        if (voices.exists()) try (DataInputStream i = new DataInputStream(new BufferedInputStream(new FileInputStream(voices)))) { v.load(i); } catch (IOException e) { return new Voices(); }
        return v;
    }

    void voices(Voices v) {
        File n = new File(voices.getPath() + ".new");
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(n)))) { v.save(o); } catch (IOException e) { return; }
        if (n.renameTo(voices)) p.edit().putInt("voices", v.known.size()).apply();
    }

    /** the notes of one test trip; the twenty newest are kept */
    File newTrip() {
        File[] f = files();
        for (int i = 0; i < f.length - 19; i++) f[i].delete();
        return new File(trips, System.currentTimeMillis() + ".txt");
    }

    File[] files() { File[] f = trips.listFiles(); if (f == null) return new File[0]; Arrays.sort(f); return f; }

    static void append(File f, String s) {
        try (FileOutputStream o = new FileOutputStream(f, true)) { o.write(s.getBytes("UTF-8")); } catch (IOException e) { /* notes are not worth a crash */ }
    }

    /** the newest trips in one file */
    void bundle(File to, int n) throws IOException {
        File[] f = files();
        try (FileOutputStream o = new FileOutputStream(to)) {
            byte[] b = new byte[16384];
            for (int i = Math.max(0, f.length - n); i < f.length; i++) try (FileInputStream in = new FileInputStream(f[i])) { for (int k; (k = in.read(b)) > 0; ) o.write(b, 0, k); }
        }
    }
}
