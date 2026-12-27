package com.mayalou.metro;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** What the phone has learned: which cell and which Wi-Fi is heard at which station. It is written down only after a
 *  trip was proved right, by a satellite fix at the end or by the traveller. */
final class Radio {
    /** key, place, how many times */
    final Map<String, Map<String, Integer>> seen = new HashMap<>();

    void learn(String place, Collection<String> keys) {
        for (String k : keys) seen.computeIfAbsent(k, x -> new HashMap<>()).merge(place, 1, Integer::sum);
    }

    void learn(Map<String, Set<String>> visits) { visits.forEach(this::learn); }

    /** the station, when everything known that is heard now belongs to one station only; else null */
    String where(Collection<String> now) {
        Map<String, Double> votes = new HashMap<>();
        for (String k : now) {
            Map<String, Integer> m = seen.get(k);
            // heard at two stations: it says nothing about which
            if (m == null || m.size() != 1) continue;
            votes.merge(m.keySet().iterator().next(), k.startsWith("W") ? .5 : 1, Double::sum);
        }
        if (votes.size() != 1) return null;
        Map.Entry<String, Double> v = votes.entrySet().iterator().next();
        return v.getValue() >= 1 ? v.getKey() : null;
    }

    int places() { return (int) seen.values().stream().filter(m -> m.size() == 1).flatMap(m -> m.keySet().stream()).distinct().count(); }

    /** one line per key: key|place=count|place=count */
    String save() {
        StringBuilder b = new StringBuilder();
        seen.forEach((k, m) -> { b.append(k); m.forEach((p, n) -> b.append('|').append(p).append('=').append(n)); b.append('\n'); });
        return b.toString();
    }

    void load(String s) {
        seen.clear();
        for (String l : s.split("\n")) {
            String[] a = l.split("\\|");
            for (int i = 1; i < a.length; i++) {
                int e = a[i].lastIndexOf('=');
                if (e > 0) try { seen.computeIfAbsent(a[0], x -> new HashMap<>()).put(a[i].substring(0, e), Integer.parseInt(a[i].substring(e + 1))); } catch (NumberFormatException x) { /* a broken line is skipped */ }
            }
        }
    }
}
