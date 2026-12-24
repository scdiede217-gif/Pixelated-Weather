// Made from src/Overlay.cs by mobile/android/tests/port.py. A port, see NOTICE.md for the original.
package org.breezyweather.ui.common.widgets.pixelweather;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// The big rolling numerals and the strip of hours, drawn on the scene's own cells.
// Ported, see NOTICE.md for the original. The clock numerals are an addition.

final class Overlay
{
    static final int K = Scene.K, CW = Scene.CW, SH = Scene.SH, CH = Scene.CH;
    static final int TICK0 = 10 * K, PITCH = 5 * K, BAR = 3 * K, TICK_BASE = 132 * K + 1, THUMB_Y = 124 * K;
    static final int NUM_X = 79 * K, NUM_Y = 8 * K, NUM_STEP = 20 * K, NUM_ROLL = 37 * K, DROP = K, FEATHER = 5 * K;
    static final int DIGIT_W = 16 * K, DIGIT_H = 31 * K, DEGREE_W = 11 * K;
    /// <summary>Where the big numbers start: nothing falls over them.</summary>
    public static final int TempLeft = 74 * K;

    public static double HourToCell(double h) { return TICK0 + BAR / 2.0 + h * PITCH; }
    public static double CellToHour(double cell) { return (cell - TICK0 - BAR / 2.0) / PITCH; }

    // ---- the numerals: a 5 by 10 skeleton set on the print's own cells ----
    static final String O = "#...#";
    /// <summary>What the numerals are drawn from.</summary>
    public static final List<List<Double>> Bones = new ArrayList<List<Double>>();
    static final byte[][] Digits = MakeDigits();
    static final byte[] Degree = MakeDegree();

    static void Dots(List<Double> o, int from, String... rows)
    {
        for (int y = 0; y < rows.length; y++)
            for (int x = 0; x < rows[y].length(); x++)
                if (rows[y].charAt(x) == '#') { o.add((double)x); o.add((double)(y + from)); }
    }
    static void Slant(List<Double> o, double x0, int y0, double x1, int y1)
    {
        for (int i = 0; i <= y1 - y0; i++)
        {
            o.add(M.Round(M.Lerp(x0, x1, i / (double)(y1 - y0)) * 100) / 100.0);
            o.add((double)(y0 + i));
        }
    }
    static byte[][] MakeDigits()
    {
        byte[][] all = new byte[10][];
        for (int n = 0; n < 10; n++)
        {
            List<Double> g = new ArrayList<Double>();
            switch (n)
            {
                case 0: Dots(g, 0, ".###.", O, O, O, "#.#.#", "#.#.#", O, O, O, ".###."); break;
                case 1: Dots(g, 0, "..#..", ".##..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "..#..", "#####"); break;
                case 2: Dots(g, 0, ".###.", O, O, "....#"); Slant(g, 3.67, 4, 1, 8); Dots(g, 9, "#####"); break;
                case 3: Dots(g, 0, ".###.", O, "....#", "....#", "..##.", "....#", "....#", "....#", O, ".###."); break;
                case 4:
                    Slant(g, 2.67, 0, 1, 5);
                    g.addAll(Arrays.asList(0.33, 6.0, 0.67, 6.0));
                    Dots(g, 5, "...#.", "...#.", "#####", "...#.", "...#.");
                    break;
                case 5: Dots(g, 0, "#####", "#....", "#....", "#....", "####.", "....#", "....#", "....#", O, ".###."); break;
                case 6: Dots(g, 0, ".###.", O, "#....", "#....", "####.", O, O, O, O, ".###."); break;
                case 7: Dots(g, 0, "#####", O, "....#"); Slant(g, 3.67, 3, 1.67, 9); break;
                case 8: Dots(g, 0, ".###.", O, O, O, ".###.", O, O, O, O, ".###."); break;
                case 9: Dots(g, 0, ".###.", O, O, O, O, ".####", "....#", "....#", O, ".###."); break;
            }
            Bones.add(g);
            all[n] = Stamp(g);
        }
        return all;
    }
    static boolean On(byte[] b, int x, int y) { return x >= 0 && y >= 0 && x < DIGIT_W && y < DIGIT_H && b[y * DIGIT_W + x] == 1; }
    static byte[] Stamp(List<Double> g)
    {
        final int E = 4 * K;
        byte[] b = new byte[DIGIT_W * DIGIT_H];
        for (int q = 0; q < g.size(); q += 2)
        {
            int x0 = M.Round(g.get(q) * 3 * K), y0 = M.Round(g.get(q + 1) * 3 * K);
            for (int y = y0; y < Math.min(DIGIT_H, y0 + E); y++)
                for (int x = x0; x < Math.min(DIGIT_W, x0 + E); x++) b[y * DIGIT_W + x] = 1;
        }
        // Soften the true outer corners only.
        List<Integer> cut = new ArrayList<Integer>();
        for (int y = 0; y < DIGIT_H; y++)
            for (int x = 0; x < DIGIT_W; x++)
                for (int dx = 1; dx >= -1; dx -= 2)
                    for (int dy = 1; dy >= -1; dy -= 2)
                    {
                        boolean ok = On(b, x, y);
                        for (int n = 0; n < 5 && ok; n++)
                            ok = On(b, x + dx * n, y) && On(b, x, y + dy * n) && !On(b, x + dx * n, y - dy) && !On(b, x - dx, y + dy * n);
                        if (ok) { cut.add(y * DIGIT_W + x); cut.add(y * DIGIT_W + x + dx); cut.add((y + dy) * DIGIT_W + x); }
                    }
        for (int i : cut) b[i] = 0;
        return b;
    }
    static byte[] MakeDegree()
    {
        byte[] b = new byte[DEGREE_W * DEGREE_W];
        double c = (DEGREE_W - 1) / 2.0;
        for (int i = 0; i < b.length; i++)
        {
            double d = M.Hypot(i % DEGREE_W - c, i / DEGREE_W - c);
            b[i] = (byte)(d < DEGREE_W / 2.0 && d > DEGREE_W / 2.0 - 6 ? 1 : 0);
        }
        return b;
    }

    /// <summary>Either inks a cell, or makes the sun and the moon step back round it.</summary>
    public static void Set(byte[] idx, int i, int ink, boolean clearing)
    {
        if (!clearing) { idx[i] = (byte)ink; return; }
        if (ink == 0) return;
        for (int y = -4; y <= 4; y++)
            for (int x = -4; x <= 4; x++)
            {
                int j = i + y * CW + x;
                if (x * x + y * y < 18 && j >= 0 && j < idx.length && idx[j] == 3) idx[j] = 1;
            }
    }
    static void Roll(byte[] idx, int x0, double pos, boolean blank, boolean clearing)
    {
        int off = M.Round(pos * NUM_ROLL);
        for (int pass = 0; pass < 2; pass++)
        {
            int shift = pass == 1 ? 0 : DROP;
            for (int y = 1 - FEATHER; y < DIGIT_H + FEATHER; y++)
            {
                int row = y + off - shift, n = M.Floor(row / (double)NUM_ROLL), gy = row - n * NUM_ROLL;
                if (gy >= DIGIT_H || n < 0 || (blank && n == 0)) continue;
                byte[] digit = Digits[n % 10];
                double edge = y < 0 ? (FEATHER + y) / (double)FEATHER : y >= DIGIT_H ? (DIGIT_H + FEATHER - y) / (double)FEATHER : 1;
                for (int x = 0; x < DIGIT_W; x++)
                {
                    if (digit[gy * DIGIT_W + x] == 0) continue;
                    int cx = x0 + x + shift, cy = NUM_Y + y;
                    if (cx < 0 || cx >= CW) continue;
                    if (edge == 1 || M.Screen(cx, cy) <= edge * 0.8) Set(idx, cy * CW + cx, pass * 3, clearing);
                }
            }
        }
    }
    static void Block(byte[] idx, int x0, int y0, int w, int h, byte[] mask, boolean clearing)
    {
        for (int pass = 0; pass < 2; pass++)
            for (int i = 0; i < w * h; i++)
            {
                if (mask != null && mask[i] == 0) continue;
                int shift = pass == 1 ? 0 : DROP;
                Set(idx, (y0 + i / w + shift) * CW + x0 + i % w + shift, pass * 3, clearing);
            }
    }

    /// <summary>The temperature: rolling digits behind a screened slot, each with a hard shadow.</summary>
    public static void Temperature(byte[] idx, double value)
    {
        double v = Math.abs(value), ones = v % 10;
        double tens = Math.floor(v / 10) + M.Clamp01(ones - 9);
        double hundreds = Math.floor(v / 100) + M.Clamp01(v % 100 - 99);
        boolean below = M.Round(value) < 0;
        // Wide numbers reach the sun and the moon, which are the same ink. Those step back round them.
        for (int pass = hundreds > 0 || below ? 0 : 1; pass < 2; pass++)
        {
            boolean clearing = pass == 0;
            if (hundreds > 0) Roll(idx, NUM_X - NUM_STEP, hundreds, true, clearing);
            Roll(idx, NUM_X, tens, true, clearing);
            Roll(idx, NUM_X + NUM_STEP, ones, false, clearing);
            Block(idx, NUM_X + DIGIT_W * 2 + 7 * K, NUM_Y, DEGREE_W, DEGREE_W, Degree, clearing);
            if (below)
            {
                int lead = v >= 99.5 ? -1 : v >= 9.5 ? 0 : 1;
                Block(idx, NUM_X + NUM_STEP * lead - 15 * K, NUM_Y + 14 * K, 11 * K, 4 * K, null, clearing);
            }
        }
    }

    // ---- the clock ----
    static final int TIME_GAP = 3 * K, COLON = 4 * K, TIME_RIGHT = 130 * K;
    public static int TimeLeft(int hour, boolean clock24)
    {
        int n = !clock24 && Hour12(hour) < 10 ? 3 : 4;
        return TIME_RIGHT - (n * DIGIT_W + n * TIME_GAP + COLON);
    }
    public static int Hour12(int hour) { return hour % 12 == 0 ? 12 : hour % 12; }
    public static void Time(byte[] idx, int hour, int minute, boolean clock24)
    {
        int hh = clock24 ? hour : Hour12(hour);
        for (int pass = 0; pass < 2; pass++)
        {
            int x = TimeLeft(hour, clock24);
            boolean clearing = pass == 0;
            if (clock24 || hh > 9) { Roll(idx, x, hh / 10, false, clearing); x += DIGIT_W + TIME_GAP; }
            Roll(idx, x, hh % 10, false, clearing); x += DIGIT_W + TIME_GAP;
            Block(idx, x, NUM_Y + 8 * K, COLON, COLON, null, clearing);
            Block(idx, x, NUM_Y + 19 * K, COLON, COLON, null, clearing);
            x += COLON + TIME_GAP;
            Roll(idx, x, minute / 10, false, clearing); x += DIGIT_W + TIME_GAP;
            Roll(idx, x, minute % 10, false, clearing);
        }
    }

    // ---- the hours ----
    static void Put(byte[] idx, int x, int y, int k)
    {
        if (x >= 0 && x < CW && y >= SH - 4 * K && y < CH) idx[y * CW + x] = (byte)k;
    }
    /// <summary>Half the width of the thumb at a height: a disc, or a drop when it rains.</summary>
    static double Half(double dy, double r, double rain)
    {
        double circle = Math.abs(dy) > r ? -1 : Math.sqrt(r * r - dy * dy);
        if (dy >= 0) return circle;
        double tip = r * 1.56, drop = dy < -tip ? -1 : r * (1 - Math.pow(-dy / tip, 1.45));
        // Even a drizzle reads as a drop.
        return M.Lerp(circle, drop, Math.max(rain, Math.min(0.9, rain * 2.2)));
    }
    /// <summary>Six arms, each with a pair of twigs.</summary>
    static boolean Snowflake(double x, double y, double R)
    {
        if (M.Hypot(x, y) > R * 1.12) return false;
        for (int a = 0; a < 3; a++)
        {
            double an = a * Math.PI / 3 + Math.PI / 2, c = Math.cos(an), s = Math.sin(an);
            double along = Math.abs(x * c + y * s), side = Math.abs(y * c - x * s);
            if (side < 0.45 * K || (along > R * 0.5 && Math.abs(along - R * 0.5 - side) < 0.42 * K && side < R * 0.36)) return true;
        }
        return false;
    }

    /// <summary>The hours as bars, with the sun, the moon, a drop or a flake riding over them.</summary>
    public static void Strip(byte[] idx, Day day, double h, double press, double since, boolean waiting)
    {
        double thumb = HourToCell(h);
        for (int i = 0; i < day.Bars; i++)
        {
            int c = TICK0 + PITCH * i;
            double dist = (c + BAR / 2.0 - thumb) / PITCH, far = Math.abs(dist);
            double swell = waiting ? 0 : Math.exp(-dist * dist * 0.42) * 2.2;
            // Thunder runs out through the bars.
            double rumble = since < 1100 ? Math.sin(since / 46 - far * 1.5) * 2.6 * Math.exp(-since / 260) * Math.exp(-far * 0.13) : 0;
            // Bars sink as the thumb passes over them.
            double duck = waiting ? 1 : M.Clamp01((far - 0.95) / 0.6);
            int tall = M.Round(Math.max(2, 2.6 + day.Rise(i) + swell + rumble) * duck * K);
            Levels now = day.LevelsAt(i);
            boolean falls = !waiting && Math.max(now.Rain, now.Snow) > 0.3;
            for (int j = 0; j < tall; j++)
                for (int k = 0; k < BAR; k++)
                    if (!falls || ((j + k) & 1) == 0 || j == tall - 1) Put(idx, c + k, TICK_BASE - j, !waiting && i < h ? 2 : 1);
        }
        if (waiting) return;
        Levels lv = day.LevelsAt(h);
        double night = Light.NightAt(day.Solar(h));
        double R = (4.6 + press * 0.9 - lv.Rain * 0.1) * K;
        int cx = M.Round(thumb - 0.5);
        for (int y = -11 * K; y <= 8 * K; y++)
        {
            double outer = Half(y, R + 1.4 * K, lv.Rain), inner = Half(y, R, lv.Rain);
            for (int x = -9 * K; x <= 9 * K; x++)
            {
                if (Math.abs(x) > outer) continue;
                int k = Math.abs(x) <= inner ? 3 : 0;
                if (lv.Snow > 0.15) k = Snowflake(x, y, R) ? 3 : 0;
                else if (k != 0 && night > 0.5 && lv.Rain < 0.15 && M.Hypot(x - 2.6 * K, y + 1.8 * K) < R * 0.82) k = 0;
                Put(idx, cx + x, THUMB_Y + y, k);
            }
        }
    }
}
