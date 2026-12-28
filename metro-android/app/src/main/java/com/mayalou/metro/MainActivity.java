package com.mayalou.metro;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The page in assets/www, and the phone behind it. */
public final class MainActivity extends Activity implements Sense.On {
    private WebView web;
    private Store store;
    private Places places;
    private Radio radio;
    private Sense sense;
    private boolean ready, front;
    private String hereP = "", hereSrc = "", waiting;
    private double hereM = -999, goodAt = -1e9;

    @SuppressLint({"SetJavaScriptEnabled", "JavascriptInterface"})
    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        store = new Store(this);
        places = store.places();
        radio = store.radio();
        sense = new Sense(this, this);
        web = new WebView(this);
        web.setBackgroundColor(getColor(R.color.back));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(Math.min(115, s.getTextZoom()));
        // only the page in this app is ever shown here; every link opens in its own app
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { view(r.getUrl()); return true; }
        });
        web.addJavascriptInterface(new Phone(), "Phone");
        web.loadUrl("file:///android_asset/www/index.html");
        read(getIntent());
        if (!Sense.allowed(this)) askLocation();
    }

    private void view(Uri u) { try { startActivity(new Intent(Intent.ACTION_VIEW, u)); } catch (ActivityNotFoundException e) { /* no app for it */ } }
    private void askLocation() { requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION}, 1); }
    private void tell(String json) { if (web != null && ready) web.evaluateJavascript("window.__phone&&__phone(" + json + ")", null); }

    @Override protected void onNewIntent(Intent i) { super.onNewIntent(i); read(i); }

    @Override protected void onResume() {
        super.onResume();
        front = true;
        TripService.page = this::tell;
        if (!TripService.state.isEmpty()) tell(TripService.state);
        find();
    }

    @Override protected void onPause() { front = false; sense.stop(); super.onPause(); }

    @Override protected void onDestroy() {
        TripService.page = null;
        web.destroy();
        web = null;
        super.onDestroy();
    }

    @SuppressWarnings("deprecation")
    @Override public void onBackPressed() { web.evaluateJavascript("!!(window.__back&&__back())", r -> { if (!"true".equals(r)) moveTaskToBack(true); }); }

    @Override public void onRequestPermissionsResult(int code, String[] p, int[] g) {
        if (code == 3) { setEar(Ear.allowed(this)); return; }
        if (code != 1) return;
        tell("{\"t\":\"perm\"}");
        find();
    }

    private void setEar(boolean on) {
        store.p.edit().putBoolean("ear", on).apply();
        if (TripService.now != null) TripService.now.ear(on);
        tell("{\"t\":\"ear\"}");
    }

    // ---- which station is this

    private void find() {
        if (!front || !ready || TripService.now != null) return;
        hereP = "";
        sense.start(true);
        Location l = sense.last(2700);
        if (l != null) say(l, Sense.age(l) < 90 ? "loc" : "last");
    }

    @Override public void place(Location l) { if (Sense.age(l) < 60 && l.getAccuracy() < 600) { goodAt = l.getAccuracy() < 300 ? now() : goodAt; say(l, "loc"); } }

    /** underground there is no position: a cell learned on an earlier trip tells the station */
    @Override public void radio(Set<String> k) {
        String p = radio.where(k);
        if (p != null && now() - goodAt > 40) here(p, 0, "cell", null);
    }

    private static double now() { return System.nanoTime() / 1e9; }
    private void say(Location l, String src) { Places.Near n = places.near(l.getLatitude(), l.getLongitude()); if (n != null) here(n.p, n.m, src, l); }

    private void here(String p, double m, String src, Location l) {
        if (p.equals(hereP) && src.equals(hereSrc) && Math.abs(m - hereM) < 30) return;
        hereP = p; hereM = m; hereSrc = src;
        try {
            JSONObject o = new JSONObject().put("t", "here").put("p", p).put("m", Math.round(m)).put("src", src);
            if (l != null) o.put("lat", l.getLatitude()).put("lon", l.getLongitude());
            tell(o.toString());
        } catch (JSONException e) { /* cannot happen */ }
    }

    // ---- a place shared from Google Maps

    private void read(Intent i) {
        if (i == null) return;
        String to = i.getStringExtra("to"), text = null;
        if (Intent.ACTION_SEND.equals(i.getAction())) text = i.getStringExtra(Intent.EXTRA_TEXT);
        else if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) text = i.getDataString();
        if (to != null) later("__to(" + JSONObject.quote(to) + ")");
        if (text == null) return;
        String t = text;
        later("__go({wait:1})");
        new Thread(() -> { String s = resolve(t); runOnUiThread(() -> later("__go(" + s + ")")); }).start();
    }

    private void later(String js) { if (ready && web != null) web.evaluateJavascript(js, null); else waiting = js; }

    private String resolve(String text) {
        String u = text.startsWith("geo:") ? text : MapsLink.url(text), title = text.startsWith("geo:") ? "" : MapsLink.title(text);
        MapsLink r = new MapsLink();
        try {
            // a short link is followed to the long one; the page itself is never loaded
            for (int k = 0; u != null && k < 6; k++) {
                r = MapsLink.read(u);
                if (r.found() || !u.startsWith("http") || !(MapsLink.isShort(u) || k > 0)) break;
                HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(8000);
                c.setReadTimeout(8000);
                String n = c.getHeaderField("Location");
                c.disconnect();
                if (n == null) break;
                u = new URL(new URL(u), n).toString();
            }
        } catch (IOException e) { /* no internet: the name may still help */ }
        String name = !title.isEmpty() && title.length() < 80 ? title : r.name;
        if (!r.found() && !name.isEmpty()) locate(r, name);
        if (!r.found() && !r.name.isEmpty() && !r.name.equals(name)) locate(r, r.name);
        try {
            JSONObject o = new JSONObject().put("name", name);
            if (r.found()) o.put("lat", r.lat).put("lon", r.lon);
            return o.toString();
        } catch (JSONException e) { return "{}"; }
    }

    @SuppressWarnings("deprecation")
    private void locate(MapsLink r, String name) {
        try {
            List<Address> a = new Geocoder(this, Locale.getDefault()).getFromLocationName(name, 1, 44.30, 25.90, 44.60, 26.30);
            if (a != null && !a.isEmpty()) { r.lat = a.get(0).getLatitude(); r.lon = a.get(0).getLongitude(); }
        } catch (IOException | IllegalArgumentException e) { /* no answer */ }
    }

    // ---- what the page may ask for; these calls come from the page's own thread

    private final class Phone {
        @JavascriptInterface public void ready() {
            runOnUiThread(() -> {
                ready = true;
                if (waiting != null) { web.evaluateJavascript(waiting, null); waiting = null; }
                find();
            });
        }
        @JavascriptInterface public void geo(String json) { store.p.edit().putString("spots", json).apply(); runOnUiThread(() -> places = store.places()); }
        @JavascriptInterface public String perm() {
            try { return new JSONObject().put("ok", Sense.allowed(MainActivity.this)).put("on", getSystemService(LocationManager.class).isLocationEnabled()).toString(); } catch (JSONException e) { return "{}"; }
        }
        @JavascriptInterface public void ask() {
            runOnUiThread(() -> {
                if (Sense.allowed(MainActivity.this)) startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS));
                else if (store.p.getBoolean("asked", false) && !shouldShowRequestPermissionRationale(Manifest.permission.ACCESS_FINE_LOCATION))
                    startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
                else { store.p.edit().putBoolean("asked", true).apply(); askLocation(); }
            });
        }
        @JavascriptInterface public void start(String json) {
            runOnUiThread(() -> {
                sense.stop();
                if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
                TripService.start(MainActivity.this, json);
            });
        }
        @JavascriptInterface public void stop() { runOnUiThread(() -> { if (TripService.now != null) startService(new Intent(MainActivity.this, TripService.class).setAction(TripService.STOP)); web.postDelayed(() -> { radio = store.radio(); find(); }, 800); }); }
        @JavascriptInterface public void fix(int leg, int idx) { runOnUiThread(() -> { if (TripService.now != null) TripService.now.fix(leg, idx); }); }
        @JavascriptInterface public void leg(int leg) { runOnUiThread(() -> { if (TripService.now != null) TripService.now.board(leg); }); }
        /** listening to the train: is it on, and how many stations are known by ear */
        @JavascriptInterface public String ear() {
            try { return new JSONObject().put("on", store.ear() && Ear.allowed(MainActivity.this)).put("n", store.p.getInt("voices", 0)).toString(); } catch (JSONException e) { return "{}"; }
        }
        @JavascriptInterface public void listen(boolean on) {
            runOnUiThread(() -> {
                if (!on || Ear.allowed(MainActivity.this)) { setEar(on); return; }
                if (store.p.getBoolean("askedEar", false) && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)) { startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null))); return; }
                store.p.edit().putBoolean("askedEar", true).apply();
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 3);
            });
        }
        @JavascriptInterface public String state() { return TripService.state; }
        @JavascriptInterface public void share() {
            runOnUiThread(() -> {
                try { store.bundle(LogProvider.file(MainActivity.this), 5); } catch (IOException e) { return; }
                Intent i = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, LogProvider.URI).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                i.setClipData(android.content.ClipData.newRawUri("", LogProvider.URI));
                startActivity(Intent.createChooser(i, null));
            });
        }
    }
}
