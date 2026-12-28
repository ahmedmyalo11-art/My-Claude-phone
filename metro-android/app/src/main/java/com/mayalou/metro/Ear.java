package com.mayalou.metro;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Process;

import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Consumer;

/** Listens during a trip, only when the traveller has switched it on. The sound itself is thrown away at once: what stays is
 *  the rough picture that {@link Sound} makes of it. */
final class Ear extends Thread {
    interface On { void heard(Voices.Heard h); }

    private static final int CHECK = 4;
    private final Sound sound = new Sound();
    private final Voices voices;
    private final On on;
    private final ConcurrentLinkedQueue<Runnable> jobs = new ConcurrentLinkedQueue<>();
    private volatile boolean live = true;
    /** why nothing is heard, or empty */
    volatile String trouble = "";
    /** how loud it has been, for the notes: all zeros means that another app or the phone keeps the microphone */
    volatile int peak;

    Ear(Voices v, On on) { super("ear"); voices = v; this.on = on; }

    static boolean allowed(Context c) { return c.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED; }

    /** the picture of the last seconds, handed over on this thread */
    void last(int secs, Consumer<byte[][]> to) { jobs.add(() -> to.accept(sound.cut(sound.rows - (long) secs * Sound.ROWS, sound.rows))); }

    void close() { live = false; }

    @SuppressLint("MissingPermission")
    @Override public void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
        AudioRecord r = null;
        try {
            int min = AudioRecord.getMinBufferSize(Sound.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
            // this source is not made louder or cleaned up by the phone
            r = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, Sound.RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, Sound.RATE * 2 * 5));
            if (r.getState() != AudioRecord.STATE_INITIALIZED) { trouble = "no microphone"; return; }
            r.startRecording();
            short[] s = new short[Sound.RATE / 10];
            for (int i = 1; live; i++) {
                int n = r.read(s, 0, s.length);
                if (n < 0) { trouble = "microphone " + n; return; }
                for (int k = 0; k < n; k += 7) peak = Math.max(peak, Math.abs(s[k]));
                sound.add(s, n);
                for (Runnable j; (j = jobs.poll()) != null; ) j.run();
                if (i % (CHECK * 10) == 0) check();
            }
        } catch (RuntimeException e) {
            trouble = e.toString();
        } finally {
            if (r != null) { try { r.stop(); } catch (IllegalStateException e) { /* it never ran */ } r.release(); }
        }
    }

    /** the last half second is left for the next time: its surroundings are not complete yet */
    private void check() {
        int n = voices.longest();
        if (n == 0) return;
        long b = sound.rows - Sound.ROWS / 2;
        byte[][] x = sound.cut(b - n - (CHECK + 1) * Sound.ROWS, b);
        if (x.length <= n) return;
        Voices.Heard h = voices.hear(x);
        if (h.p != null && h.v > .17) on.heard(h);
    }
}
