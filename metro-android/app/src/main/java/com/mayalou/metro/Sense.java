package com.mayalou.metro;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.net.wifi.ScanResult;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.telephony.CellIdentityGsm;
import android.telephony.CellIdentityLte;
import android.telephony.CellIdentityNr;
import android.telephony.CellIdentityWcdma;
import android.telephony.CellInfo;
import android.telephony.CellInfoGsm;
import android.telephony.CellInfoLte;
import android.telephony.CellInfoNr;
import android.telephony.CellInfoWcdma;
import android.telephony.TelephonyManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** What the phone hears around it: its position from satellites or the network, the mobile cells and the Wi-Fi names. Nothing leaves the phone. */
final class Sense implements LocationListener {
    interface On { void place(Location l); void radio(Set<String> keys); }

    private final Context c;
    private final On on;
    private final Handler h = new Handler(Looper.getMainLooper());
    private final LocationManager lm;
    private final TelephonyManager tm;
    private final WifiManager wm;
    private boolean live;
    private Set<String> wifi = new HashSet<>();
    private long wifiAt;
    private final Runnable look = this::look;

    Sense(Context c, On on) {
        this.c = c;
        this.on = on;
        lm = c.getSystemService(LocationManager.class);
        tm = c.getSystemService(TelephonyManager.class);
        wm = c.getApplicationContext().getSystemService(WifiManager.class);
    }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED; }

    @SuppressLint("MissingPermission")
    void start(boolean satellites) {
        stop();
        if (!allowed(c)) return;
        live = true;
        for (String p : new String[]{LocationManager.NETWORK_PROVIDER, satellites ? LocationManager.GPS_PROVIDER : null, satellites && Build.VERSION.SDK_INT >= 31 ? LocationManager.FUSED_PROVIDER : null})
            if (p != null) try { if (lm.getAllProviders().contains(p)) lm.requestLocationUpdates(p, 4000, 0, this, Looper.getMainLooper()); } catch (RuntimeException e) { /* this phone lacks it */ }
        look();
    }

    void stop() {
        live = false;
        h.removeCallbacks(look);
        lm.removeUpdates(this);
    }

    /** the newest position any app has asked for, up to this many seconds old */
    @SuppressLint("MissingPermission")
    Location last(double maxAge) {
        Location best = null;
        if (allowed(c)) for (String p : lm.getAllProviders()) try {
            Location l = lm.getLastKnownLocation(p);
            if (l != null && age(l) < maxAge && (best == null || age(l) < age(best))) best = l;
        } catch (RuntimeException e) { /* next one */ }
        return best;
    }

    static double age(Location l) { return (SystemClock.elapsedRealtimeNanos() - l.getElapsedRealtimeNanos()) / 1e9; }

    /** Android allows four Wi-Fi looks in two minutes: one for each station */
    @SuppressWarnings("deprecation")
    void lookAtWifi() {
        try { wm.startScan(); } catch (RuntimeException e) { /* not allowed now */ }
        h.postDelayed(this::readWifi, 4500);
    }

    @SuppressLint("MissingPermission")
    @SuppressWarnings("deprecation")
    private void readWifi() {
        if (!live) return;
        try {
            Set<String> k = new HashSet<>();
            for (ScanResult r : wm.getScanResults()) {
                if (r.BSSID == null || SystemClock.elapsedRealtime() * 1000 - r.timestamp > 12e6) continue;
                // the hotspot of a phone in the same train moves with it: such addresses are marked as made up
                if ((Integer.parseInt(r.BSSID.substring(0, 2), 16) & 2) == 0) k.add("W" + r.BSSID);
            }
            wifi = k;
            wifiAt = SystemClock.elapsedRealtime();
        } catch (RuntimeException e) { /* no answer */ }
    }

    private void look() {
        if (!live) return;
        h.postDelayed(look, 5000);
        try {
            tm.requestCellInfoUpdate(c.getMainExecutor(), new TelephonyManager.CellInfoCallback() {
                @Override public void onCellInfo(List<CellInfo> l) { if (live) hear(l); }
                @Override public void onError(int code, Throwable e) { if (live) hear(java.util.Collections.emptyList()); }
            });
        } catch (RuntimeException e) { hear(java.util.Collections.emptyList()); }
    }

    private void hear(List<CellInfo> l) {
        Set<String> k = new HashSet<>();
        for (CellInfo i : l) if (i.isRegistered()) { String s = key(i); if (s != null) k.add(s); }
        if (SystemClock.elapsedRealtime() - wifiAt < 9000) k.addAll(wifi);
        on.radio(k);
    }

    private static String key(CellInfo i) {
        if (i instanceof CellInfoLte) { CellIdentityLte d = ((CellInfoLte) i).getCellIdentity(); return d.getCi() == CellInfo.UNAVAILABLE ? null : "L" + d.getMccString() + d.getMncString() + "-" + d.getCi(); }
        if (i instanceof CellInfoNr) { CellIdentityNr d = (CellIdentityNr) ((CellInfoNr) i).getCellIdentity(); return d.getNci() == CellInfo.UNAVAILABLE_LONG ? null : "N" + d.getMccString() + d.getMncString() + "-" + d.getNci(); }
        if (i instanceof CellInfoWcdma) { CellIdentityWcdma d = ((CellInfoWcdma) i).getCellIdentity(); return d.getCid() == CellInfo.UNAVAILABLE ? null : "U" + d.getMccString() + d.getMncString() + "-" + d.getCid(); }
        if (i instanceof CellInfoGsm) { CellIdentityGsm d = ((CellInfoGsm) i).getCellIdentity(); return d.getCid() == CellInfo.UNAVAILABLE ? null : "G" + d.getMccString() + d.getMncString() + "-" + d.getLac() + "-" + d.getCid(); }
        return null;
    }

    @Override public void onLocationChanged(Location l) { if (live) on.place(l); }
    @Override public void onProviderEnabled(String p) { }
    @Override public void onProviderDisabled(String p) { }
    @SuppressWarnings("deprecation") @Override public void onStatusChanged(String p, int s, Bundle b) { }
}
