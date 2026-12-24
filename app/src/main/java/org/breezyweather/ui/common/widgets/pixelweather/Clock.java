package org.breezyweather.ui.common.widgets.pixelweather;

/** The phone's clock numerals: the same bones as the big ones, two thirds as large. */
final class Clock {
    private static final int CW = Scene.CW, STEP = 4, PEN = 5, W = 4 * STEP + PEN, H = 9 * STEP + PEN, GAP = 4, DROP = 2;
    static final int TOP = 18, FOOT = TOP + H;
    /** In 12 hours the numbers leave room for am or pm. */
    static int right(boolean clock24) { return clock24 ? 256 : 239; }
    private static final boolean[][] digits = new boolean[10][];

    static int left(int hour, boolean clock24) { return right(clock24) - ((!clock24 && Overlay.Hour12(hour) < 10 ? 3 : 4) * (W + GAP) + PEN); }

    private static boolean on(boolean[] b, int x, int y) { return x >= 0 && y >= 0 && x < W && y < H && b[y * W + x]; }
    private static boolean[] digit(int n) {
        if (digits[n] != null) return digits[n];
        boolean[] b = new boolean[W * H], o;
        java.util.List<Double> g = Overlay.Bones.get(n);
        for (int q = 0; q < g.size(); q += 2) {
            int x0 = M.Round(g.get(q) * STEP), y0 = M.Round(g.get(q + 1) * STEP);
            for (int y = y0; y < Math.min(H, y0 + PEN); y++) for (int x = x0; x < Math.min(W, x0 + PEN); x++) b[y * W + x] = true;
        }
        // The outer corners lose one cell.
        o = b.clone();
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++)
            for (int dx = -1; dx <= 1; dx += 2) for (int dy = -1; dy <= 1; dy += 2) {
                boolean cut = on(b, x, y);
                for (int k = 0; k < PEN && cut; k++) cut = on(b, x + dx * k, y) && on(b, x, y + dy * k) && !on(b, x + dx * k, y - dy) && !on(b, x - dx, y + dy * k);
                if (cut) o[y * W + x] = false;
            }
        return digits[n] = o;
    }
    private static void put(byte[] idx, int x0, int y0, int w, int h, boolean[] mask, boolean clearing) {
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < w * h; i++) {
                int shift = pass == 1 ? 0 : DROP;
                if (mask == null || mask[i]) Overlay.Set(idx, (y0 + i / w + shift) * CW + x0 + i % w + shift, pass * 3, clearing);
            }
    }
    static void draw(byte[] idx, int hour, int minute, boolean clock24) {
        int hh = clock24 ? hour : Overlay.Hour12(hour);
        // First the sun, which has the same ink, steps back.
        for (int pass = 0; pass < 2; pass++) {
            boolean clearing = pass == 0;
            int x = left(hour, clock24);
            if (clock24 || hh > 9) { put(idx, x, TOP, W, H, digit(hh / 10), clearing); x += W + GAP; }
            put(idx, x, TOP, W, H, digit(hh % 10), clearing); x += W + GAP;
            put(idx, x, TOP + 11, PEN, PEN, null, clearing);
            put(idx, x, TOP + 26, PEN, PEN, null, clearing); x += PEN + GAP;
            put(idx, x, TOP, W, H, digit(minute / 10), clearing); x += W + GAP;
            put(idx, x, TOP, W, H, digit(minute % 10), clearing);
        }
    }
}
