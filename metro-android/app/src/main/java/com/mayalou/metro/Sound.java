package com.mayalou.metro;

/** Turns what the microphone hears into a rough picture: fifty rows a second, and in each row how the loudness goes from one
 *  band to the next, without the level of the last second around it. Steady noise falls out, and a pocket changes little.
 *  Two pictures of the same recorded announcement look alike even when the noise around them differs.
 *  No Android in here, so it can be tested on a computer. */
final class Sound {
    static final int RATE = 16000, ROWS = 50, WIDE = 31;
    private static final int W = 512, HOP = RATE / ROWS, BANDS = WIDE + 1, KEEP = 100 * ROWS, HALF = ROWS / 2;

    private final float[] in = new float[W], win = new float[W], cos = new float[W / 2], sin = new float[W / 2];
    private final float[] re = new float[W], im = new float[W];
    private final float[][] weight = new float[BANDS][], level = new float[KEEP][BANDS];
    private final int[] first = new int[BANDS];
    private int have;
    /** how many rows were made since the start */
    long rows;

    Sound() {
        for (int i = 0; i < W; i++) win[i] = (float) (.5 - .5 * Math.cos(2 * Math.PI * i / (W - 1)));
        for (int i = 0; i < W / 2; i++) { cos[i] = (float) Math.cos(2 * Math.PI * i / W); sin[i] = (float) -Math.sin(2 * Math.PI * i / W); }
        double[] e = new double[BANDS + 2];
        for (int i = 0; i < e.length; i++) e[i] = 200 * Math.pow(3800 / 200., i / (double) (BANDS + 1));
        for (int b = 0; b < BANDS; b++) {
            int lo = (int) Math.ceil(e[b] * W / RATE), hi = (int) Math.floor(e[b + 2] * W / RATE);
            // the lowest bands are narrower than one step of the analysis: they take the nearest one
            if (hi < lo) lo = hi = (int) Math.round(e[b + 1] * W / RATE);
            first[b] = lo;
            weight[b] = new float[hi - lo + 1];
            for (int k = lo; k <= hi; k++) {
                double f = k * (double) RATE / W;
                weight[b][k - lo] = (float) Math.max(.05, Math.min((f - e[b]) / (e[b + 1] - e[b]), (e[b + 2] - f) / (e[b + 2] - e[b + 1])));
            }
        }
    }

    void add(short[] s, int n) {
        for (int i = 0; i < n; i++) {
            in[have++] = s[i] / 32768f;
            if (have == W) { row(); System.arraycopy(in, HOP, in, 0, W - HOP); have = W - HOP; }
        }
    }

    private void row() {
        for (int i = 0, j = 0; i < W; i++) {
            re[j] = in[i] * win[i]; im[j] = 0;
            int bit = W >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
        }
        for (int len = 2; len <= W; len <<= 1)
            for (int i = 0, h = len / 2, st = W / len; i < W; i += len)
                for (int k = 0; k < h; k++) {
                    int a = i + k, b = a + h;
                    float c = cos[k * st], d = sin[k * st], x = re[b] * c - im[b] * d, y = re[b] * d + im[b] * c;
                    re[b] = re[a] - x; im[b] = im[a] - y; re[a] += x; im[a] += y;
                }
        float[] l = level[(int) (rows % KEEP)];
        for (int b = 0; b < BANDS; b++) {
            double p = 1e-7;
            for (int k = 0; k < weight[b].length; k++) { int q = first[b] + k; p += weight[b][k] * (re[q] * re[q] + im[q] * im[q]); }
            l[b] = (float) Math.log(p);
        }
        rows++;
    }

    /** the picture from row a to row b, as far as it is still kept */
    byte[][] cut(long a, long b) {
        b = Math.min(b, rows);
        a = Math.max(a, Math.max(0, rows - KEEP));
        if (b <= a) return new byte[0][];
        byte[][] out = new byte[(int) (b - a)][WIDE];
        double[] sum = new double[BANDS];
        long lo = Math.max(Math.max(0, rows - KEEP), a - HALF), hi = lo;
        for (long r = a; r < b; r++) {
            for (long want = Math.min(rows, r + HALF + 1); hi < want; hi++) { float[] l = level[(int) (hi % KEEP)]; for (int j = 0; j < BANDS; j++) sum[j] += l[j]; }
            for (; lo < r - HALF; lo++) { float[] l = level[(int) (lo % KEEP)]; for (int j = 0; j < BANDS; j++) sum[j] -= l[j]; }
            float[] l = level[(int) (r % KEEP)];
            double n = hi - lo, last = l[0] - sum[0] / n;
            for (int j = 1; j < BANDS; j++) {
                double v = l[j] - sum[j] / n;
                out[(int) (r - a)][j - 1] = (byte) Math.round(42 * Math.max(-3, Math.min(3, v - last)));
                last = v;
            }
        }
        return out;
    }

    /** where in x the picture t fits best: {how well, from 0 to 1, the row} */
    static double[] fit(byte[][] x, byte[][] t) { return fit(x, t, 0, t.length); }

    static double[] fit(byte[][] x, byte[][] t, int from, int to) {
        int n = to - from;
        double best = 0, at = -1, own = 0;
        if (n < 1 || x.length < n) return new double[]{0, -1};
        for (int i = from; i < to; i++) for (byte v : t[i]) own += v * v;
        long e = 0;
        for (int i = 0; i < n; i++) for (byte v : x[i]) e += v * v;
        for (int p = 0; ; p++) {
            long s = 0;
            for (int i = 0; i < n; i++) { byte[] a = x[p + i], b = t[from + i]; int q = 0; for (int j = 0; j < WIDE; j++) q += a[j] * b[j]; s += q; }
            double v = s / Math.sqrt(own * e + 1);
            if (v > best) { best = v; at = p; }
            if (p + n >= x.length) break;
            for (byte v2 : x[p]) e -= v2 * v2;
            for (byte v2 : x[p + n]) e += v2 * v2;
        }
        return new double[]{best, at};
    }
}
