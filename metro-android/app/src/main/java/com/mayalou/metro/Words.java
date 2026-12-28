package com.mayalou.metro;

/** The few sentences that notifications need, in English and Romanian. */
final class Words {
    final boolean ro;
    Words(String lang) { ro = "ro".equals(lang); }
    private String w(String en, String r) { return ro ? r : en; }
    String stops(int n) { return ro ? (n == 1 ? "o stație" : n + (n > 19 ? " de" : "") + " stații") : n == 1 ? "1 stop" : n + " stops"; }
    String take(String run) { return w("Take ", "Ia ") + run; }
    String at(String p) { return w("At ", "La ") + p; }
    String next(String p) { return w("Next: ", "Urmează: ") + p; }
    String left(int n, String p) { return stops(n) + w(" to ", " până la ") + p; }
    String soon(String p) { return w("Get off at the next stop: ", "Cobori la următoarea: ") + p; }
    String near(String p) { return w("Get ready: ", "Pregătește-te: ") + p; }
    String now(String p) { return w("Get off here: ", "Coboară aici: ") + p; }
    String change(String run) { return w("Then take ", "Apoi ia ") + run; }
    String done() { return w("You have arrived", "Ai ajuns"); }
    String still() { return w("The train is moving again", "Trenul a pornit din nou"); }
    String stillMore(String p) { return w("If you have not reached " + p + " yet, get off at the next stop", "Dacă nu ai ajuns la " + p + ", coboară la următoarea"); }
    String off(String p) { return w("Wrong way: this is ", "Direcție greșită: aici e ") + p; }
    String wrong(String p) { return w("Wrong train: its next stop is ", "Alt tren: următoarea lui stație e ") + p; }
    String learning() { return w("Learning the announcements you heard", "Învăț anunțurile auzite"); }
    String offMore() { return w("Open the app for a new route from here", "Deschide aplicația pentru un traseu nou de aici"); }
    String held(String p) { return w("Stopped before ", "Oprit înainte de ") + p; }
    String here(String p) { return w("You are at ", "Ești la ") + p; }
    String end() { return w("End trip", "Oprește"); }
    String trip() { return w("Trip in progress", "Călătoria în curs"); }
    String alerts() { return w("Get-off alerts", "Alerte de coborâre"); }
}
