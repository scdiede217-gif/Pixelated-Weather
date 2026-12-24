package org.breezyweather.ui.common.widgets.pixelweather;

import android.content.Context;
import android.graphics.*;
import android.text.TextPaint;
import android.text.TextUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/** The scene as a rectangle: the time, the weather and the city, without the strip of hours. */
final class Card {
    private static final int CW = Scene.CW, K = Scene.K, SHORT = 130;
    /** The rows that the hours take, and how tall a card has to be to have them. */
    private static final int HOURS = Scene.CH - Scene.SH, LARGE = 240;
    /** Where the smoke's part begins, and how far down the words on the left and on the right reach. */
    private static final int SMOKE = 78, LEFT = 72, RIGHT = 94;
    private static Scene scene;
    private static Typeface face;

    /** A part that moves: its frames, where they lie, and how long each one stays. A mask has a colour of its own. */
    static final class Part {
        final List<Bitmap> frames = new ArrayList<>();
        int x, y, millis, tint;
        boolean mask;
    }

    private final Context c;
    private final Day day;
    private final double hour;
    private final int bigHour, bigMinute, w, h, rows, land, up;
    /** Has the bars of the hours below the picture. */
    final boolean large;
    /** Says that a newer picture is asked for, so this one need not be finished. */
    BooleanSupplier stale = () -> false;
    private final boolean clock24;
    private final boolean textless;
    private final String temp, line, city, locationLabel, high, low, date, fact;
    private final float radius;
    private final Palette p;
    private final int[] cells;
    /** Rain and snow move over the whole card, all else in a few places. */
    final boolean wet;
    Bitmap still;
    final List<Part> parts = new ArrayList<>();

    /** A card of `w` pixels across; its height follows `h`, within what the picture allows. A radius of 0 leaves the corners to the layout. */
    Card(Context c, Day day, double hour, int bigHour, int bigMinute, boolean clock24, String temp, String line, String city, String locationLabel, String high, String low, String date, String fact, double moon, boolean south, int w, int h, float radius, boolean textless) {
        this.c = c; this.day = day; this.hour = hour; this.bigHour = bigHour; this.bigMinute = bigMinute; this.clock24 = clock24; this.textless = textless;
        this.temp = temp; this.line = line; this.city = city; this.locationLabel = locationLabel; this.w = w; this.radius = radius;
        this.high = high; this.low = low; this.date = date; this.fact = fact;
        if (scene == null) scene = new Scene();
        if (face == null) face = Typeface.createFromFile(PixelWeatherRenderer.ensureFont(c));
        scene.Moon = moon;
        scene.South = south;
        scene.MoonX = (Clock.left(12, clock24) - 24) / 2.0;
        int tall = M.Clamp(M.Round(h * (double) CW / w), SHORT, Scene.CH);
        large = tall >= LARGE;
        rows = large ? tall : Math.min(tall, Scene.SH);
        land = large ? rows - HOURS : rows;
        this.h = M.Round(w * (double) rows / CW);
        up = Scene.SH - land;
        cells = new int[CW * rows];
        p = day.PaletteAt(hour);
        Levels l = day.LevelsAt(hour);
        wet = l.Rain > 0.02 || l.Snow > 0.02;
    }

    void drawStill() {
        ink(0, true);
        still = piece(0, 0, w, h, true);
    }

    /** Draws what moves into at most `room` bytes, which is all a home screen takes. */
    void drawParts(int room) {
        int deep = radius > 0 ? 4 : 2;
        if (wet) {
            // Nothing falls through the line of type at the top.
            int top = 25 * K;
            part(new byte[14][], 1.2, 0, top, CW, foot(), deep, room);
            return;
        }
        double loop = radius > 0 ? 1.2 : 2.4;
        int digits = Clock.left(bigHour, clock24) - 4;
        // The sky: one colour laid over the still picture, where a star dims or a bird passes.
        ink(0, true);
        byte[] calm = scene.Idx.clone();
        int n = 24, hit = 0;
        byte[][] sky = new byte[n][];
        int[] inks = new int[4];
        int x0 = CW, y0 = rows, x1 = 0, y1 = 0;
        for (int q = 0; q < n; q++) {
            if (stale.getAsBoolean()) return;
            scene.Loop = loop;
            render(q * loop / n, false);
            sky[q] = scene.Idx.clone();
            for (int y = 0; y < Math.min(rows, Scene.WATER - 40); y++)
                for (int x = 0, i = y * CW; x < CW; x++, i++)
                    if (sky[q][i] != calm[i] && !written(x, y, digits) && !smoky(x, y)) {
                        inks[sky[q][i]]++; hit++;
                        x0 = Math.min(x0, x); x1 = Math.max(x1, x + 1); y0 = Math.min(y0, y); y1 = Math.max(y1, y + 1);
                    }
        }
        if (hit > 0) {
            int most = 0;
            for (int k = 1; k < 4; k++) if (inks[k] > inks[most]) most = k;
            // Twinkling is slow; wings are not.
            int step = most == 0 ? 2 : 4;
            Part a = new Part();
            a.mask = true; a.millis = (int) Math.round(loop * 1000 * step / n); a.tint = pack(p.Wave > 0.5 ? p.B : p.A)[most];
            int l = edge(x0), t = edge(y0), r = Math.min(w, edge(x1) + 1), b = Math.min(h, edge(y1) + 1);
            a.x = l; a.y = t;
            for (int q = 0; q < n; q += step) {
                for (int y = 0, i = 0; y < rows; y++) for (int x = 0; x < CW; x++, i++)
                    cells[i] = y < y1 && y < Scene.WATER - 40 && sky[q][i] == most && calm[i] != most && !written(x, y, digits) && !smoky(x, y) ? 0xffffffff : 0xff000000;
                int[] all = enlarge(cells, rows, w, h, l, t, r, b);
                byte[] m = new byte[all.length];
                for (int i = 0; i < m.length; i++) m[i] = (byte) all[i];
                Bitmap o = Bitmap.createBitmap(r - l, b - t, Bitmap.Config.ALPHA_8);
                // Rows of a one-byte bitmap may be padded.
                java.nio.ByteBuffer to = java.nio.ByteBuffer.allocate(o.getByteCount());
                for (int y = 0; y < b - t; y++) { to.position(y * o.getRowBytes()); to.put(m, y * (r - l), r - l); }
                to.rewind();
                o.copyPixelsFromBuffer(to);
                a.frames.add(o);
                room -= o.getByteCount();
            }
            parts.add(a);
        }
        room -= part(pick(sky, 12), loop, 198, SMOKE, 270, 116, deep);
        part(sky, loop, 0, Scene.WATER, CW, foot(), deep, room);
    }
    private static boolean smoky(int x, int y) { return x >= 198 && x < 270 && y >= SMOKE && y < 116; }
    private static boolean written(int x, int y, int digits) { return y < LEFT && x < 104 || y < RIGHT && x >= digits; }
    /** The first row from which on there is only bank. */
    private int foot() {
        for (int y = land - 1; y > Scene.WATER; y--) for (int x = 0; x < CW; x++) if (!banked(x, y)) return y + 1;
        return land;
    }
    private static byte[][] pick(byte[][] all, int n) {
        byte[][] o = new byte[n][];
        for (int q = 0; q < n; q++) o[q] = all[q * all.length / n];
        return o;
    }
    private int part(byte[][] at, double loop, int x0, int y0, int x1, int y1, int deep) { return part(at, loop, x0, y0, x1, y1, deep, Integer.MAX_VALUE); }
    /** One moving part: what changes between those cells. Frames that are not drawn yet are drawn here. Gives the bytes it took. */
    private int part(byte[][] at, double loop, int x0, int y0, int x1, int y1, int deep, int room) {
        y1 = Math.min(y1, rows);
        boolean draw = at[0] == null;
        int l = CW, t = rows, r = 0, b = 0;
        if (draw) { l = x0; t = y0; r = x1; b = y1; }
        else for (int y = y0; y < y1; y++) for (int x = x0; x < x1; x++) {
            int i = y * CW + x;
            if (banked(x, y)) continue;
            for (int q = 1; q < at.length; q++) if (at[q][i] != at[0][i]) { l = Math.min(l, x); r = Math.max(r, x + 1); t = Math.min(t, y); b = Math.max(b, y + 1); break; }
        }
        if (r <= l) return 0;
        int px0 = edge(l), py0 = edge(t), px1 = Math.min(w, edge(r) + 1), py1 = Math.min(h, edge(b) + 1), size = (px1 - px0) * (py1 - py0) * deep;
        int n = Math.min(at.length, room / size);
        if (n < 4) return 0;
        Part a = new Part();
        a.x = px0; a.y = py0; a.millis = (int) Math.round(loop * 1000 / n);
        for (int q = 0; q < n; q++) {
            if (stale.getAsBoolean()) return 0;
            scene.Loop = loop;
            render(q * loop / n, false);
            colour();
            a.frames.add(piece(px0, py0, px1, py1, px1 - px0 == w && py1 - py0 == h));
        }
        parts.add(a);
        return size * n;
    }
    private int edge(int cell) { return (int) Math.floor(cell * (double) w / CW); }
    private boolean banked(int x, int y) { int from = y + up; return from >= Scene.SH || (from > 150 && scene.bank[from * CW + x] != 0); }

    private void render(double t, boolean quiet) {
        scene.Quiet = quiet;
        scene.Render(day, p, hour, t, t, 0, false, Clock.left(bigHour, clock24));
        if (!textless) {
            Clock.draw(scene.Idx, bigHour, bigMinute, clock24);
            if (large) Overlay.Strip(scene.Idx, day, hour, 0, 1e9, temp == null);
        }
    }
    private void ink(double t, boolean quiet) {
        scene.Loop = wet || radius > 0 ? 1.2 : 2.4;
        render(t, quiet);
        colour();
    }
    /** From inks to colours, with the bank moved up to the card's own lower edge. */
    private void colour() {
        byte[] idx = scene.Idx, bank = scene.bank;
        Body light = Light.LightAt(day.Solar(hour));
        double lx = light.X * K, ly = light.Y * K, reach = p.Wave * 1.4;
        int[] a = pack(p.A), b = pack(p.B);
        for (int y = 0, i = 0; y < rows; y++)
            for (int x = 0; x < CW; x++, i++) {
                int from = y + up, ink = idx[i];
                if (from >= Scene.SH) ink = idx[from * CW + x];
                else if (from > 150 && bank[from * CW + x] != 0) ink = idx[from * CW + x];
                boolean arrived = p.Wave >= 1;
                if (!arrived && p.Wave > 0) {
                    double dx = x - lx, dy = (y - ly) * 1.1;
                    arrived = reach - Math.sqrt(dx * dx + dy * dy) / (170 * K) > M.Screen(x >> 1, y >> 1) * 0.4;
                }
                cells[i] = (arrived ? b : a)[ink];
            }
    }

    /** The pixels between those edges, with what is written there. */
    private Bitmap piece(int x0, int y0, int x1, int y1, boolean all) {
        int pw = x1 - x0, ph = y1 - y0;
        int[] px = enlarge(cells, rows, w, h, x0, y0, x1, y1);
        Bitmap o = Bitmap.createBitmap(pw, ph, radius > 0 ? Bitmap.Config.ARGB_8888 : Bitmap.Config.RGB_565);
        Canvas g = new Canvas(o);
        if (radius > 0) {
            Bitmap flat = Bitmap.createBitmap(px, pw, ph, Bitmap.Config.ARGB_8888);
            Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
            Shader s = new BitmapShader(flat, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix m = new Matrix();
            m.setTranslate(x0, y0);
            s.setLocalMatrix(m);
            fill.setShader(s);
            g.translate(-x0, -y0);
            g.drawRoundRect(0, 0, w, h, radius, radius, fill);
            flat.recycle();
        } else {
            o.setPixels(px, 0, pw, 0, 0, pw, ph);
            g.translate(-x0, -y0);
        }
        write(g);
        return o;
    }

    /** The weather and its place on the left; the date and what matters now under the clock; the hours under their bars. */
    private void write(Canvas g) {
        float cell = w / (float) CW, left = 20 * cell, right = w - left, y = Clock.TOP * cell, small = 11.5f * cell, wide = Clock.left(bigHour, clock24) * cell - left - 6 * cell;
        int ink = one(p.Mix[3]), sky = one(p.Mix[0]);
        if (textless) {
            // Keep only the current temperature visible; all other text stays hidden.
            if (temp != null && !temp.isEmpty()) words(g, temp, 27 * cell, left, y, w - 2 * left, ink, sky);
            if (locationLabel != null && !locationLabel.isEmpty()) {
                float labelSize = 11.5f * cell;
                float labelWidth = w - 40 * cell;
                float labelX = (w - Math.min(measure(locationLabel, labelSize), labelWidth)) / 2;
                words(g, locationLabel, labelSize, labelX, h - 22 * cell, labelWidth, ink, sky);
            }
            return;
        }
        if (temp != null) {
            float t = left + words(g, temp, 27 * cell, left, y, wide, ink, sky) + 5 * cell;
            arrow(g, t, y + 0.6f * cell, cell, true, ink, sky);
            words(g, high, 10.5f * cell, t + 7.5f * cell, y, 30 * cell, ink, sky);
            arrow(g, t, y + 12.6f * cell, cell, false, ink, sky);
            words(g, low, 10.5f * cell, t + 7.5f * cell, y + 12 * cell, 30 * cell, ink, sky);
            y += 27 * cell;
        }
        if (line != null && !line.isEmpty()) { words(g, line, small, left, y, wide, ink, sky); y += 14 * cell; }
        words(g, city, small, left, y, wide, ink, sky);
        if (!clock24) {
            String half = bigHour < 12 ? "am" : "pm";
            float of = 10.5f * cell;
            words(g, half, of, right - measure(half, of), Clock.FOOT * cell - 0.72f * of, w, ink, sky);
        }
        words(g, date, small, right - measure(date, small), 67 * cell, w, ink, sky);
        words(g, fact, small, right - measure(fact, small), 81 * cell, w, ink, sky);
        if (!large) return;
        int soft = one(p.Mix[2]), dark = one(p.Mix[0]);
        float of = 9.5f * cell, top = (rows - Scene.CH + Overlay.TICK_BASE + 6) * cell;
        for (int i = 0; i < 24; i += 6) {
            String s = i == 0 && !clock24 ? "12 am" : Day.HourLabel(i, clock24);
            words(g, s, of, Math.max(left, (float) Overlay.HourToCell(i) * cell - measure(s, of) / 2), top, w, soft, dark);
        }
    }

    private static int one(int[] c) { return 0xff000000 | c[0] << 16 | c[1] << 8 | c[2]; }
    private static int[] pack(int[][] c) { int[] o = new int[4]; for (int k = 0; k < 4; k++) o[k] = one(c[k]); return o; }

    private static float measure(String s, float size) {
        if (s == null || s.isEmpty()) return 0;
        Paint f = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        f.setTypeface(face);
        f.setTextSize(size);
        return f.measureText(s) + 0.5f;
    }
    /** A small arrow of square cells, like the picture. */
    private static void arrow(Canvas g, float x, float y, float cell, boolean rises, int ink, int under) {
        Paint f = new Paint();
        for (int pass = 0; pass < 2; pass++) {
            f.setColor(pass == 0 ? under : ink);
            float o = pass == 0 ? 0.7f * cell : 0;
            for (int r = 0; r < 6; r++) {
                int q = rises ? r : 5 - r, half = q < 3 ? q : 0;
                g.drawRect(x + (2 - half) * cell - o, y + r * cell - o, x + (3 + half) * cell + o, y + (r + 1) * cell + o, f);
            }
        }
    }
    /** `top` is the top of the capitals. Gives how wide it came out. */
    private static float words(Canvas g, String s, float size, float x, float top, float wide, int ink, int under) {
        if (s == null || s.isEmpty()) return 0;
        TextPaint f = new TextPaint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        f.setTypeface(face);
        f.setTextSize(size);
        // Rather a little smaller than cut short.
        float full = f.measureText(s);
        if (full > wide) f.setTextSize(Math.max(size * 0.78f, size * wide / full));
        s = TextUtils.ellipsize(s, f, wide, TextUtils.TruncateAt.END).toString();
        float base = top + size * 0.72f;
        f.setColor(under);
        // Dark enough round the letters to be read over a white cloud.
        float glow = Math.min(size * 0.28f, size * 0.12f + 6);
        f.setShadowLayer(glow, 0, 0, under);
        for (int i = 0; i < 4; i++) g.drawText(s, x, base, f);
        f.clearShadowLayer();
        f.setColor(ink);
        g.drawText(s, x, base, f);
        return f.measureText(s);
    }

    /** Every cell as large as its neighbours: each pixel takes from the cells it lies on, by how much. Gives the pixels between those edges. */
    private static int[] enlarge(int[] cells, int rows, int w, int h, int x0, int y0, int x1, int y1) {
        int n = x1 - x0;
        int[] cx = new int[n], mx = new int[n], cy = new int[y1 - y0], my = new int[y1 - y0];
        table(cx, mx, x0, w / (double) CW, CW);
        table(cy, my, y0, h / (double) rows, rows);
        int[] o = new int[n * (y1 - y0)], a = new int[n], b = new int[n];
        int isA = -1, isB = -1;
        for (int y = 0; y < y1 - y0; y++) {
            int r = cy[y];
            if (isB == r) { int[] s = a; a = b; b = s; isA = r; isB = -1; }
            if (isA != r) { row(cells, r, a, cx, mx); isA = r; }
            if (my[y] == 0) { System.arraycopy(a, 0, o, y * n, n); continue; }
            if (isB != r + 1) { row(cells, r + 1, b, cx, mx); isB = r + 1; }
            for (int x = 0, i = y * n; x < n; x++, i++) o[i] = a[x] == b[x] ? a[x] : blend(a[x], b[x], my[y]);
        }
        return o;
    }
    private static void row(int[] cells, int r, int[] o, int[] c, int[] m) {
        int at = r * CW;
        for (int x = 0; x < o.length; x++) o[x] = m[x] == 0 ? cells[at + c[x]] : blend(cells[at + c[x]], cells[at + c[x] + 1], m[x]);
    }
    private static void table(int[] cell, int[] mix, int from, double scale, int max) {
        for (int i = 0; i < cell.length; i++) {
            double a = (from + i) / scale, b = (from + i + 1) / scale;
            int c = Math.min(max - 1, (int) Math.floor(a + 1e-9));
            cell[i] = c;
            // Below one pixel a cell this would leave some out; no phone is that coarse.
            mix[i] = c < max - 1 && b > c + 1 + 1e-9 ? Math.min(256, M.Round((b - c - 1) * scale * 256)) : 0;
        }
    }
    private static int blend(int a, int b, int w) {
        int u = 256 - w;
        int rb = (((a & 0xff00ff) * u + (b & 0xff00ff) * w) >>> 8) & 0xff00ff;
        int g = (((a & 0xff00) * u + (b & 0xff00) * w) >>> 8) & 0xff00;
        return 0xff000000 | rb | g;
    }
}
