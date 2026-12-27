package com.mayalou.metro;

import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Reads where somebody wants to go from what Google Maps shares: a text with a link, a long link, or a geo: address. */
final class MapsLink {
    String name = "";
    double lat = Double.NaN, lon = Double.NaN;
    boolean found() { return !Double.isNaN(lat); }

    static final String N = "(-?\\d{1,3}\\.\\d{3,})";
    private static final Pattern URL = Pattern.compile("(https?://\\S+)");

    static String url(String text) { Matcher m = URL.matcher(text); return m.find() ? m.group(1) : null; }

    /** the lines before the link, which start with the name of the place */
    static String title(String text) {
        String t = URL.matcher(text).replaceAll("").trim();
        int n = t.indexOf('\n');
        return (n > 0 ? t.substring(0, n) : t).trim();
    }

    /** a short link says nothing by itself: it must be followed first */
    static boolean isShort(String u) { return u.contains("goo.gl/"); }

    static MapsLink read(String u) {
        MapsLink r = new MapsLink();
        // Google may answer with its cookie page, with the real address inside
        Matcher c = Pattern.compile("[?&]continue=([^&]+)").matcher(u);
        if (u.contains("consent.google") && c.find()) u = decode(c.group(1));
        Matcher m = Pattern.compile("/maps/dir/([^?]*)").matcher(u);
        if (m.find()) {
            // the last stop of the way; !1d is the longitude and !2d the latitude
            Matcher w = Pattern.compile("!1d" + N + "!2d" + N).matcher(u);
            while (w.find()) { r.lon = Double.parseDouble(w.group(1)); r.lat = Double.parseDouble(w.group(2)); }
            String last = "";
            for (String s : m.group(1).split("/")) if (!s.isEmpty() && !s.startsWith("@") && !s.startsWith("data=") && !s.startsWith("am=")) last = s;
            r.name = decode(last);
            if (!r.found()) pair(r, r.name);
            if (r.found() || !r.name.isEmpty()) return r;
        }
        m = Pattern.compile("/maps/place/([^/@?]*)").matcher(u);
        if (m.find()) r.name = decode(m.group(1));
        Matcher p = Pattern.compile("!3d" + N + "!4d" + N).matcher(u);
        while (p.find()) { r.lat = Double.parseDouble(p.group(1)); r.lon = Double.parseDouble(p.group(2)); }
        if (r.found()) return r;
        for (String k : new String[]{"destination", "daddr", "q", "query", "ll"}) {
            m = Pattern.compile("[?&]" + k + "=([^&]+)").matcher(u);
            if (!m.find()) continue;
            String v = decode(m.group(1));
            if (!pair(r, v) && r.name.isEmpty()) r.name = v;
            if (r.found()) return r;
        }
        m = Pattern.compile("^geo:" + N + "," + N).matcher(u);
        if (m.find() && Double.parseDouble(m.group(1)) != 0) { r.lat = Double.parseDouble(m.group(1)); r.lon = Double.parseDouble(m.group(2)); return r; }
        // the middle of the map is only a guess, so it is not used
        return r;
    }

    private static boolean pair(MapsLink r, String s) {
        Matcher m = Pattern.compile("^\\s*" + N + "\\s*,\\s*" + N).matcher(s);
        if (!m.find()) return false;
        r.lat = Double.parseDouble(m.group(1));
        r.lon = Double.parseDouble(m.group(2));
        if (r.name.equals(s)) r.name = "";
        return true;
    }

    private static String decode(String s) { try { return URLDecoder.decode(s, "UTF-8"); } catch (UnsupportedEncodingException | IllegalArgumentException e) { return s; } }
}
