// Made from src/Scene.cs by mobile/android/tests/port.py. A port, see NOTICE.md for the original.
package org.breezyweather.ui.common.widgets.pixelweather;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// The landscape: a lake, a mountain, a cottage and the sky, printed in four inks through an ordered
// 8 by 8 screen. This is a C# port, see NOTICE.md for the original.
// Everything is a pure function of the forecast, the hour and a stepped clock.

enum Sky { Clear, PartlyCloudy, Cloudy, Rain, Storm, Snow, Wind, Fog }

final class HourEntry
{
    public double Temp;
    public Sky Condition;
    public double Intensity; // negative: not given
    public HourEntry(double temp, Sky c, double i) { Temp = temp; Condition = c; Intensity = i; }
}

final class Levels { public double Storm, Rain, Bolt, Snow, Fog, Wind; }

final class M
{
    public static double Clamp(double v, double a, double b) { return Math.min(b, Math.max(a, v)); }
    public static int Clamp(int v, int a, int b) { return v < a ? a : v > b ? b : v; }
    public static double Clamp01(double v) { return v < 0 ? 0 : v > 1 ? 1 : v; }
    public static double Lerp(double a, double b, double t) { return a + (b - a) * t; }
    public static double Smooth(double a, double b, double v)
    {
        double t = Clamp((v - a) / (b - a), 0, 1);
        return t * t * (3 - 2 * t);
    }
    /// <summary>Rounds halves up, as JavaScript does.</summary>
    public static int Round(double v) { return (int)Math.floor(v + 0.5); }
    public static int Floor(double v) { return (int)Math.floor(v); }
    public static double Hypot(double x, double y) { return Math.sqrt(x * x + y * y); }

    public static final float[] Bayer = MakeBayer();
    static float[] MakeBayer()
    {
        float[] b = new float[64];
        for (int i = 0; i < 64; i++)
        {
            int x = i & 7, y = i >> 3, v = 0;
            for (int bit = 0; bit < 3; bit++)
            {
                int bx = (x >> bit) & 1, by = (y >> bit) & 1;
                v = v * 4 + (by != 0 ? (bx != 0 ? 1 : 3) : bx != 0 ? 2 : 0);
            }
            b[i] = (v + 0.5f) / 64f;
        }
        return b;
    }
    public static double Screen(int x, int y) { return Bayer[(y & 7) * 8 + (x & 7)]; }

    public static double Hash(long x, long y)
    {

        {
            int h = (int)(x * 374761393L + y * 668265263L);
            h = (h ^ (h >>> 13)) * 1274126177;
            return ((h ^ (h >>> 16)) & 0xffffffffL) / 4294967296.0;
        }
    }
    public static double Noise(double x, double y)
    {
        double fx = Math.floor(x), fy = Math.floor(y);
        long xi = (long)fx, yi = (long)fy;
        double u = x - fx, v = y - fy;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return Lerp(Lerp(Hash(xi, yi), Hash(xi + 1, yi), u),
                    Lerp(Hash(xi, yi + 1), Hash(xi + 1, yi + 1), u), v);
    }
    public static double Fbm(double x, double y)
    {
        return Noise(x, y) * 0.55 + Noise(x * 2.1, y * 2.1) * 0.3 + Noise(x * 4.3, y * 4.3) * 0.15;
    }
    /// <summary>A smooth line through points given as a flat list: x, y, x, y.</summary>
    public static double Ridge(double[] p, double x)
    {
        int i = 0;
        while (i < p.length - 4 && x > p[i + 2]) i += 2;
        double x0 = p[i], x1 = p[i + 2];
        double k = Smooth(x0, x1, x) * 0.35 + Clamp((x - x0) / (x1 - x0), 0, 1) * 0.65;
        return Lerp(p[i + 1], p[i + 3], k);
    }
    public static double Keyed(double[] p, double x)
    {
        for (int i = 0; i < p.length - 2; i += 2)
            if (x <= p[i + 2]) return Lerp(p[i + 1], p[i + 3], Smooth(p[i], p[i + 2], x));
        return p[p.length - 1];
    }
}

final class Rng
{
    int a;
    public Rng(int seed) { a = seed; }
    public double Next()
    {

        {
            a = a + 0x6d2b79f5;
            int t = (a ^ (a >>> 15)) * (1 | a);
            t = (t + (t ^ (t >>> 7)) * (61 | t)) ^ t;
            return ((t ^ (t >>> 14)) & 0xffffffffL) / 4294967296.0;
        }
    }
}

/// <summary>Four inks from dark to light, the ground, and the shadow on it, with how they are used.</summary>
final class Inks
{
    public double[][] Lab;
    public int[][] Rgb;
    /// <summary>top, horizon, curve, gain, lift, haze, glow, halo, cloud, mist, glitter</summary>
    public double[] Tone;

    public Inks(String hexes, double... tone)
    {
        String[] parts = hexes.split(" ");
        Lab = new double[parts.length][];
        for (int i = 0; i < parts.length; i++) Lab[i] = HexToLab(parts[i]);
        Tone = tone;
        Fill();
    }
    /// <summary>The same light in other colours.</summary>
    public Inks(double[][] lab, double[] tone) { Lab = lab; Tone = tone; Fill(); }
    void Fill()
    {
        boolean light = Lab[4][0] > 0.5;
        double[] shadow = Mix(Lab[4], Lab[light ? 1 : 0], light ? 0.26 : 0.6);
        Rgb = new int[Lab.length + 1][];
        for (int i = 0; i < Lab.length; i++) Rgb[i] = ToRgb(Lab[i]);
        Rgb[Lab.length] = ToRgb(shadow);
    }
    static double ToLinear(double c) { return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4); }
    static double ToGamma(double c) { return c <= 0.0031308 ? c * 12.92 : 1.055 * Math.pow(c, 1 / 2.4) - 0.055; }
    static double[] HexToLab(String x)
    {
        return LabOf(Integer.parseInt(x.substring(0, 2), 16), Integer.parseInt(x.substring(2, 4), 16), Integer.parseInt(x.substring(4, 6), 16));
    }
    public static double[] LabOf(int red, int green, int blue)
    {
        double r = ToLinear(red / 255.0), g = ToLinear(green / 255.0), b = ToLinear(blue / 255.0);
        double l = Math.pow(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b, 1 / 3.0);
        double m = Math.pow(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b, 1 / 3.0);
        double s = Math.pow(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b, 1 / 3.0);
        return new double[] {
            0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s };
    }
    static int Channel(double c)
    {
        return M.Round(255 * M.Clamp(ToGamma(M.Clamp(c, 0, 1)), 0, 1));
    }
    public static int[] ToRgb(double[] q)
    {
        double l = q[0] + 0.3963377774 * q[1] + 0.2158037573 * q[2];
        double m = q[0] - 0.1055613458 * q[1] - 0.0638541728 * q[2];
        double s = q[0] - 0.0894841775 * q[1] - 1.291485548 * q[2];
        l = l * l * l; m = m * m * m; s = s * s * s;
        return new int[] {
            Channel(4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s),
            Channel(-1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s),
            Channel(-0.0041960863 * l - 0.7034186147 * m + 1.707614701 * s) };
    }
    /// <summary>A colour as vivid as asked for, or as a screen can show at that lightness.</summary>
    public static double[] Within(double l, double c, double h)
    {
        double[] q = null;
        for (int n = 0; n < 40; n++)
        {
            q = new double[] { l, c * Math.cos(h), c * Math.sin(h) };
            double x = q[0] + 0.3963377774 * q[1] + 0.2158037573 * q[2], y = q[0] - 0.1055613458 * q[1] - 0.0638541728 * q[2], z = q[0] - 0.0894841775 * q[1] - 1.291485548 * q[2];
            x = x * x * x; y = y * y * y; z = z * z * z;
            double r = 4.0767416621 * x - 3.3077115913 * y + 0.2309699292 * z, g = -1.2684380046 * x + 2.6097574011 * y - 0.3413193965 * z, b = -0.0041960863 * x - 0.7034186147 * y + 1.707614701 * z;
            if (Math.min(r, Math.min(g, b)) > -0.002 && Math.max(r, Math.max(g, b)) < 1.002) break;
            c *= 0.93;
        }
        return q;
    }
    public static double[] Mix(double[] a, double[] b, double t)
    {
        double[] o = new double[a.length];
        for (int i = 0; i < o.length; i++) o[i] = M.Lerp(a[i], b[i], t);
        return o;
    }
}

final class Stop
{
    public double H;
    public Inks Set;
    public Stop(double h, Inks set) { H = h; Set = set; }
}

/// <summary>
/// The colours of a wallpaper, and how the day's inks lean towards them. How light an ink is barely changes, as the
/// picture and the words rest on that; its hue turns to one of two of the wallpaper's own, and it is as vivid as the wallpaper is.
/// </summary>
final class Tint
{
    static final double COOL = 235, WARM = 45, APART = 50, ACROSS = 110;
    final double cool, warm, vivid, bright;

    /// <summary>The way from one hue to another, -180 to 180.</summary>
    static double Turn(double from, double to)
    {
        double d = (to - from) % 360;
        return d > 180 ? d - 360 : d < -180 ? d + 360 : d;
    }
    static double Hue(double[] q) { return Math.atan2(q[2], q[1]) * 180 / Math.PI; }

    /// <summary>From colours of the wallpaper and how much of it each one takes.</summary>
    public Tint(double[][] lab, double[] weight)
    {
        double[] bins = new double[36];
        double all = 0, sum = 0, l = 0;
        for (int i = 0; i < lab.length; i++)
        {
            double c = M.Hypot(lab[i][1], lab[i][2]), h = Hue(lab[i]);
            all += weight[i]; sum += weight[i] * c; l += weight[i] * lab[i][0];
            // Almost grey has no hue to speak of.
            double w = weight[i] * Math.max(0, c - 0.008);
            for (int b = 0; b < 36; b++) bins[b] += w * Math.max(0, 1 - Math.abs(Turn(h, b * 10)) / 25);
        }
        l /= all;
        int first = 0;
        for (int b = 1; b < 36; b++) if (bins[b] > bins[first]) first = b;
        int second = -1;
        for (int b = 0; b < 36; b++)
            if (Math.abs(Turn(first * 10, b * 10)) >= APART && bins[b] > bins[first] * 0.12 && (second < 0 || bins[b] > bins[second])) second = b;
        double one = first * 10, two = second * 10;
        if (bins[first] <= 0) { cool = COOL; warm = WARM; }
        else if (second >= 0)
        {
            // The way round that keeps sunsets the warmer.
            boolean swap = Math.abs(Turn(COOL, one)) + Math.abs(Turn(WARM, two)) > Math.abs(Turn(COOL, two)) + Math.abs(Turn(WARM, one));
            cool = swap ? two : one;
            warm = swap ? one : two;
        }
        else if (Math.abs(Turn(COOL, one)) < Math.abs(Turn(WARM, one)))
        {
            cool = one;
            warm = one + M.Clamp(Turn(one, WARM), -ACROSS, ACROSS);
        }
        else
        {
            warm = one;
            cool = one + M.Clamp(Turn(one, COOL), -ACROSS, ACROSS);
        }
        vivid = M.Clamp01(sum / all / 0.1);
        bright = l > 0.4 ? Math.min(1, (l - 0.4) / 0.35) : (l - 0.4) / 0.4;
    }

    public Inks Dye(Inks set)
    {
        double[][] o = new double[set.Lab.length][];
        for (int i = 0; i < o.length; i++)
        {
            double[] q = set.Lab[i];
            double l = q[0], c = M.Hypot(q[1], q[2]) * M.Lerp(0.4, 1.2, vivid), h = Hue(q);
            double to = Math.abs(Turn(WARM, h)) < 75 ? warm : cool;
            // A quarter of the way it came from stays, so that no two hours look the same.
            h = (to + M.Clamp(Turn(to, h) * 0.25, -25, 25)) * Math.PI / 180;
            // By a bright wallpaper the dark is less deep, by a dark one the light a little less glaring.
            l += bright > 0 ? bright * 0.2 * (1 - l) * (1 - l) : bright * 0.05 * l;
            o[i] = Inks.Within(l, c, h);
        }
        return new Inks(o, set.Tone);
    }
}

final class Palette
{
    public int[][] A, B, Mix;
    /// <summary>How far the second set has come in, 0 to 1.</summary>
    public double Wave;
    public double[] Tone;
}

/// <summary>A forecast for one day, turned into curves.</summary>
final class Day
{
    public final HourEntry[] Hours;
    public final int Last, Bars;
    public final double Sunrise, Sunset;
    final Levels[] levels;
    double low, range;
    final Stop[] stops;
    final double[] marksReal, marksSolar;

    static final double SUNRISE = 6, SUNSET = 20 + 2 / 60.0;
    static final double[] Solid = { 0, SUNRISE, SUNSET, 24 };

    public Day(HourEntry[] hourly, double sunriseAt, double sunsetAt, boolean fahrenheit)
    {
        Hours = hourly;
        Last = hourly.length - 1;
        Bars = Math.min(24, hourly.length);
        Sunrise = M.Clamp(Double.isNaN(sunriseAt) ? SUNRISE : sunriseAt, 0.5, 21);
        double set = Double.isNaN(sunsetAt) ? SUNSET : sunsetAt;
        // In a northern June the sun sets after midnight.
        Sunset = M.Clamp(set < Sunrise ? set + 24 : set, Sunrise + 2, 23.5);
        levels = new Levels[Hours.length];
        double hi = -Double.MAX_VALUE;
        low = Double.MAX_VALUE;
        for (int i = 0; i < Hours.length; i++)
        {
            levels[i] = LevelsOf(Hours[i]);
            low = Math.min(low, Hours[i].Temp);
            hi = Math.max(hi, Hours[i].Temp);
        }
        range = Math.max(fahrenheit ? 25.2 : 14, hi - low);
        marksReal = new double[] { 0, Sunrise, Sunset, 24 };
        marksSolar = Solid;
        stops = CreateStops();
    }

    static Levels LevelsOf(HourEntry e)
    {
        Levels v = new Levels();
        Sky c = e.Condition;
        double i = M.Clamp(e.Intensity >= 0 ? e.Intensity : (c == Sky.Rain || c == Sky.Snow ? 0.75 : 1), 0, 1);
        switch (c)
        {
            case PartlyCloudy: v.Storm = 0.18 * i; break;
            case Cloudy: v.Storm = 0.82 * i; break;
            case Rain: v.Storm = M.Lerp(0.75, 1, i); v.Rain = i; break;
            case Storm: v.Storm = 1; v.Rain = i; v.Bolt = 1; break;
            case Snow: v.Storm = M.Lerp(0.6, 0.9, i); v.Snow = i; break;
            case Fog: v.Fog = i; break;
            case Wind: v.Storm = 0.12 * i; v.Wind = i; break;
        }
        return v;
    }

    public double Temp(double h)
    {
        int a = M.Clamp(M.Floor(h), 0, Math.max(0, Last - 1)), b = Math.min(Last, a + 1);
        double f = M.Clamp(h - a, 0, 1);
        return M.Lerp(Hours[a].Temp, Hours[b].Temp, f);
    }
    public Levels LevelsAt(double h)
    {
        int a = M.Clamp(M.Floor(h), 0, Math.max(0, Last - 1)), b = Math.min(Last, a + 1);
        double f = M.Clamp(h - a, 0, 1);
        // Weather arrives a little after the hour turns, then quickly.
        double k = M.Smooth(0.25, 1, f);
        Levels p = levels[a], q = levels[b], o = new Levels();
        o.Storm = M.Lerp(p.Storm, q.Storm, k);
        o.Rain = M.Lerp(p.Rain, q.Rain, k);
        o.Bolt = M.Lerp(p.Bolt, q.Bolt, k);
        o.Snow = M.Lerp(p.Snow, q.Snow, k);
        o.Fog = M.Lerp(p.Fog, q.Fog, k);
        o.Wind = M.Lerp(p.Wind, q.Wind, k);
        return o;
    }
    /// <summary>How much snow lies on the land. It stays for the day.</summary>
    public double Settled(double h)
    {
        double sum = 0;
        for (int i = 0; i < levels.length; i++)
            if (levels[i].Snow != 0 && i <= h) sum += levels[i].Snow * (i == 0 ? 1.5 : Math.min(1, h - i));
        return M.Clamp(sum / 1.5, 0, 1);
    }
    static double Warp(double[] from, double[] to, double v)
    {
        int i = 0;
        while (i < 2 && v > from[i + 1]) i++;
        return to[i] + ((v - from[i]) / (from[i + 1] - from[i])) * (to[i + 1] - to[i]);
    }
    /// <summary>The same moment on a day that runs from 6 to 20.</summary>
    public double Solar(double h) { return Warp(marksReal, marksSolar, h); }
    double Clock(double h) { return Warp(marksSolar, marksReal, h); }
    public double Rise(double h) { return ((Temp(h) - low) / range) * 12.04; }

    // ---- inks ----
    static final String NIGHT = "0a1526 17375a 5b8fa8 f7e6b4 14293f";
    static final Stop[] ClearDay = {
        new Stop(0, new Inks(NIGHT, 0.04, 1.95, 1.75, 0.62, 0, 0.06, 0, 10, 1.1, 1.4, 1)),
        new Stop(4.2, new Inks("0c1a30 1b4268 6a9db3 f8e4b9 1b3850", 0.2, 2, 1.6, 0.6, 0.03, 0.1, 0.2, 12, 1.3, 1.7, 1)),
        new Stop(5.6, new Inks("14233c 2f5d7e e79a86 ffe2bb 6f8796", 0.75, 2.15, 1.6, 0.46, 0.05, 0.2, 0.8, 14, 1.7, 2.1, 0.8)),
        new Stop(7, new Inks("26304a c5545a f9a47c ffeac4 f5cba9", 1, 2.3, 1.5, 0.68, 0.1, 0.2, 0.9, 10, 2.5, 2.6, 1.1)),
        new Stop(8.2, new Inks("1c4049 4f9585 f5c389 fff1cb f3dcb0", 1, 2.45, 1.45, 0.78, 0.1, 0.24, 0.9, 11, 2.7, 2.7, 1)),
        new Stop(9.6, new Inks("133e49 168a94 86cfc2 fff2ce f0e4ba", 1, 2.5, 1.5, 0.95, 0.1, 0.22, 0.8, 10, 3, 2.7, 1)),
        new Stop(12, new Inks("10394c 1576a8 78c4cb fff6da ebe2c0", 1, 2.4, 1.6, 1, 0.05, 0.15, 0.75, 9, 3.1, 2.6, 0.9)),
        new Stop(15.2, new Inks("15414c 1c7f93 8accbd fff3cf ede3bb", 1, 2.45, 1.55, 0.95, 0.08, 0.2, 0.8, 10, 3, 2.6, 1)),
        new Stop(17.7, new Inks("1a3138 2c7a74 ecb559 fff1c0 efcf93", 1, 2.4, 1.3, 0.75, 0.05, 0.15, 0.9, 12, 2.5, 2.4, 1.1)),
        new Stop(19, new Inks("2b1a20 a9372b f3923a ffe196 f1b871", 1, 2.3, 1.3, 0.56, 0, 0.12, 1, 12, 2.3, 2.4, 1.2)),
        new Stop(20.3, new Inks("141c2e 30506f e07a66 ffd9a2 c98873", 0.7, 2.35, 1.7, 0.42, 0, 0.08, 0.6, 14, 1.6, 2, 0.9)),
        new Stop(21.5, new Inks("0b1628 193b60 5f94ad f9e6b2 172e47", 0.08, 2, 1.75, 0.62, 0, 0.06, 0, 10, 1.2, 1.5, 1)),
        new Stop(24, new Inks(NIGHT, 0.04, 1.95, 1.75, 0.62, 0, 0.06, 0, 10, 1.1, 1.4, 1)),
    };
    static final Inks OVERCAST = new Inks("17394a 2b7293 86b9bb fbf0d4 d9d5b9", 1, 2.3, 1.5, 0.92, 0.05, 0.2, 0.7, 10, 2.8, 2.5, 0.8);
    static final Inks WET = new Inks("13222b 35575f 82a39b eae7c8 93a79c", 0.8, 1.92, 1, 0.66, 0.05, 0.3, 0.3, 10, 1.9, 2, 0.3);
    static final Inks DRYING = new Inks("14272c 36625e 9bae86 f3eabd aeb78f", 0.85, 2.3, 1, 0.72, 0.05, 0.25, 0.5, 12, 2, 2, 0.5);
    static final Inks SNOWY = new Inks("1a2c40 4b6d8c a9c4d3 fbf8ee cddae2", 0.8, 2.1, 1.1, 0.8, 0.12, 0.3, 0.3, 10, 2.2, 2.4, 0.3);
    static final Inks FOGGY = new Inks("22313a 5a757f b3c1bd f4f0df c8cfc8", 0.9, 2.2, 1.1, 0.7, 0.12, 0.4, 0.3, 12, 2.2, 2.4, 0.3);

    static List<Stop> Cover(List<Stop> stops, double from, double to, List<Stop> add)
    {
        List<Stop> o = new ArrayList<Stop>();
        for (Stop s : stops) if (s.H < from || s.H > to || s.H == 0 || s.H == 24) o.add(s);
        for (Stop s : add) if (s.H > 0.1 && s.H < 23.9) o.add(s);
        return o;
    }
    boolean ByDay(double h) { double s = Solar(h); return s > 6.6 && s < 19.6; }
    static boolean On(boolean[] on, int i) { return i >= 0 && i < on.length && on[i]; }
    /// <summary>Runs of hours. A dry hour between two showers is not a new sky.</summary>
    static List<int[]> Runs(boolean[] on)
    {
        List<int[]> o = new ArrayList<int[]>();
        for (int s = 0; s < on.length; s++)
        {
            if (!on[s]) continue;
            int e = s;
            while (On(on, e + 1) || On(on, e + 2)) e++;
            o.add(new int[] { s, e });
            s = e;
        }
        return o;
    }
    Inks Kind(int h) { return levels[h].Snow > levels[h].Rain ? SNOWY : WET; }

    Stop[] CreateStops()
    {
        List<Stop> all = new ArrayList<Stop>();
        for (Stop c : ClearDay)
        {
            double h = Clock(c.H), H = Solar(h);
            // No pink sky under a storm.
            boolean edge = Math.abs(H - 5.6) < 0.05 || Math.abs(H - 20.3) < 0.05;
            if (!edge || LevelsAt(h).Storm < 0.55) all.add(new Stop(h, c.Set));
        }
        int n = levels.length;
        boolean[] falls = new boolean[n], grey = new boolean[n], fog = new boolean[n];
        for (int h = 0; h < n; h++) falls[h] = ByDay(h) && Math.max(levels[h].Rain, levels[h].Snow) > 0.1;
        for (int h = 0; h < n; h++)
        {
            grey[h] = ByDay(h) && levels[h].Storm > 0.6 && !On(falls, h - 1) && !falls[h] && !On(falls, h + 1);
            fog[h] = ByDay(h) && Solar(h) > 8.6 && levels[h].Fog > 0.5;
        }
        for (int pass = 0; pass < 2; pass++)
            for (int[] run : Runs(pass == 0 ? grey : fog))
            {
                Inks set = pass == 0 ? OVERCAST : FOGGY;
                List<Stop> add = new ArrayList<Stop>();
                add.add(new Stop(run[0], set));
                if (run[1] != run[0]) add.add(new Stop(run[1], set));
                all = Cover(all, run[0] - 0.7, run[1] + 0.7, add);
            }
        for (int[] run : Runs(falls))
        {
            int s = run[0], e = run[1];
            double from = s - 1.4, to = e > s ? e + 0.5 : e + 1.2;
            List<Stop> add = new ArrayList<Stop>();
            if (ByDay(from)) add.add(new Stop(from, OVERCAST));
            int end = Math.max(s, e - 1);
            for (int h = s; h <= end; h++)
                if (h == s || h == end || Kind(h) != Kind(h - 1)) add.add(new Stop(h, Kind(h)));
            if (ByDay(to)) add.add(new Stop(to, Kind(end) == SNOWY ? OVERCAST : DRYING));
            all = Cover(all, from - 0.3, to + 0.3, add);
        }
        // A stable sort.
        for (int i = 1; i < all.size(); i++)
        {
            Stop v = all.get(i);
            int j = i - 1;
            while (j >= 0 && all.get(j).H > v.H) { all.set(j + 1, all.get(j)); j--; }
            all.set(j + 1, v);
        }
        List<Stop> kept = new ArrayList<Stop>();
        for (int i = 0; i < all.size(); i++) if (i == 0 || all.get(i).H - all.get(i - 1).H > 0.05) kept.add(all.get(i));
        return kept.toArray(new Stop[0]);
    }

    /// <summary>Gives the day the colours of a wallpaper.</summary>
    public void Dress(Tint t)
    {
        for (int i = 0; i < stops.length; i++) stops[i] = new Stop(stops[i].H, t.Dye(stops[i].Set));
    }

    public Palette PaletteAt(double h)
    {
        int i = 0;
        while (i < stops.length - 2 && h > stops[i + 1].H) i++;
        Stop a = stops[i], b = stops[i + 1];
        double k = (h - a.H) / (b.H - a.H), t = M.Smooth(0, 1, k);
        Palette p = new Palette();
        p.A = a.Set.Rgb;
        p.B = b.Set.Rgb;
        p.Wave = M.Smooth(0.16, 0.84, k);
        p.Mix = new int[a.Set.Lab.length][];
        for (int n = 0; n < p.Mix.length; n++) p.Mix[n] = Inks.ToRgb(Inks.Mix(a.Set.Lab[n], b.Set.Lab[n], t));
        p.Tone = Inks.Mix(a.Set.Tone, b.Set.Tone, t);
        return p;
    }

    // ---- words ----
    static String Two(int n) { return n < 10 ? "0" + n : "" + n; }
    public static String HourLabel(double h, boolean clock24)
    {
        int n = ((M.Round(h) % 24) + 24) % 24;
        if (clock24) return Two(n) + ":00";
        if (n == 0) return "Midnight";
        if (n == 12) return "Noon";
        return n < 12 ? n + " am" : (n - 12) + " pm";
    }
    public static String TimeLabel(double v, boolean clock24)
    {
        int m = M.Round(v * 60), h = (m / 60) % 24;
        String mm = Two(m % 60);
        if (clock24) return Two(h) + ":" + mm;
        return (h % 12 == 0 ? 12 : h % 12) + ":" + mm + (h < 12 ? " am" : " pm");
    }
    public String ConditionLabel(double hour, boolean clock24)
    {
        int h = M.Clamp(M.Round(hour), 0, Last);
        Sky c = Hours[h].Condition;
        double i = Hours[h].Intensity >= 0 ? Hours[h].Intensity : 0.75;
        switch (c)
        {
            case Storm: return "Thunderstorm";
            case Rain: return i < 0.45 ? "Light rain" : i > 0.85 ? "Heavy rain" : "Rain";
            case Snow: return i < 0.45 ? "Light snow" : i > 0.85 ? "Heavy snow" : "Snow";
            case Fog: return h > 3 && h < 10 ? "Morning mist" : i < 0.5 ? "Mist" : "Fog";
            case Cloudy: return "Cloudy";
            case Wind: return "Windy";
        }
        if (h <= Sunset && h > Sunset - 1.6) return "Sunset " + TimeLabel(Sunset, clock24);
        if (c == Sky.PartlyCloudy) return "Partly cloudy";
        if (Light.NightAt(Solar(h)) > 0.55) return "Clear night";
        return h < Sunrise || h > Sunset ? "Clear" : "Sunny";
    }
    /// <summary>A WMO weather code as a condition and how strong it is.</summary>
    public static HourEntry FromCode(double temp, int code)
    {
        Sky c = Sky.Clear;
        double i = 1;
        if (code >= 95) { c = Sky.Storm; i = code == 95 ? 0.8 : 1; }
        else if (code >= 85) { c = Sky.Snow; i = code == 85 ? 0.5 : 1; }
        else if (code >= 80) { c = Sky.Rain; i = code == 80 ? 0.5 : code == 81 ? 0.75 : 1; }
        else if (code >= 71) { c = Sky.Snow; i = code == 73 ? 0.7 : code == 75 ? 1 : 0.4; }
        else if (code >= 61) { c = Sky.Rain; i = code == 65 || code == 67 ? 1 : code == 63 ? 0.7 : 0.4; }
        else if (code >= 51) { c = Sky.Rain; i = code == 55 || code == 57 ? 0.4 : code == 53 ? 0.3 : 0.2; }
        else if (code >= 45) c = Sky.Fog;
        else if (code == 3) c = Sky.Cloudy;
        else if (code == 2) c = Sky.PartlyCloudy;
        return new HourEntry(temp, c, i);
    }
}

final class Body { public double X, Y; public boolean Up; }

/// <summary>Sun, moon and the light of the day. H is always a solar hour.</summary>
final class Light
{
    static final double[] Fair = { 0, 0, 6, 0.2, 8, 0.4, 10, 0.85, 12, 1, 14, 1, 17, 0.9, 19.5, 0.75, 21, 0.12, 24, 0 };
    public static double FairAt(double H) { return M.Keyed(Fair, H); }
    public static double NightAt(double H) { return 1 - M.Smooth(4.6, 6.4, H) * (1 - M.Smooth(19.4, 21, H)); }
    public static double LampAt(double H, double gloom)
    {
        return M.Clamp(1 - M.Smooth(5.8, 6.6, H) + M.Smooth(0.05, 0.9, gloom) + M.Smooth(18.4, 19.2, H), 0, 1);
    }
    public static Body SunAt(double H)
    {
        double t = (H - 6) / 14;
        Body b = new Body();
        b.X = M.Lerp(8, 90, t) + 10 * Math.sin(Math.PI * M.Clamp(t, 0, 1));
        b.Y = 62 - 43 * Math.sin(Math.PI * M.Clamp(t, -0.2, 1.2));
        b.Up = t > -0.1 && t < 1.1;
        return b;
    }
    public static Body MoonAt(double H)
    {
        double t = ((H < 12 ? H + 24 : H) - 18.6) / 11.4;
        Body b = new Body();
        b.X = M.Lerp(14, 88, t);
        b.Y = 64 - 40 * Math.sin(Math.PI * M.Clamp(t, -0.2, 1.2));
        b.Up = t > -0.05 && t < 1.05;
        return b;
    }
    public static Body LightAt(double H) { return H > 5 && H < 20.6 ? SunAt(H) : MoonAt(H); }
}

final class Scene
{
    /// <summary>Cells per unit.</summary>
    public static final int K = 2;
    static final int UNITS = 138, SHORE = 71;
    /// <summary>Cells across the card, down the landscape, and down the whole card.</summary>
    public static final int CW = UNITS * K, SH = 108 * K, CH = 142 * K;
    static final int WATER = SHORE * K;
    static final int HOUSE_X = 89, HOUSE_Y = SHORE - 15;

    static final byte SKY = 0, FAR = 1, MID = 2, NEAR = 3, TREE = 4, WALL = 6, SIDE = 7, ROOF = 8, GLASS = 9, WOOD = 10, LAKE = 12;

    static double Unit(int cell) { return (cell + 0.5) / K - 0.5; }

    // ---- the land, which never changes ----
    static final double[] FarLine = { -10, 60, 8, 59, 20, 58, 28, 52.5, 35, 44, 41, 37.5, 47, 31, 54, 37, 61, 46, 70, 53, 82, 59, 94, 59, 106, 52, 119, 45, 130, 50, 150, 57 };
    static final double[] MidLine = { -10, 58, 6, 60.5, 20, 63.5, 36, 65, 52, 67.5, 70, 67.5, 88, 65, 104, 61, 120, 56, 150, 50 };
    static final double[] NearLine = { 40, 90, 72, 72.5, 82, 70.6, 96, 69, 112, 66, 124, 62, 150, 53 };
    // x, foot, height, width.
    static final double[] Pines = {
        113, 68, 17, 4, 119, 67, 21, 5, 126, 67, 18, 4.4, 132, 66, 24, 5.6, 137, 67, 19, 5, 84, 70, 12, 3,
        80, 71, 8, 2.4, 109, 69, 11, 2.8, 122, 69, 12, 3, 129, 70, 11, 3, 116, 70, 9, 2.6, 77.5, 71, 5,
        1.7, 135, 71, 10, 3 };
    static final double[] SmallPines = {
        1, 69, 7, 2, 5, 70, 5, 1.6, 8, 70, 3.5, 1.2, 23.5, 70, 4, 1.3, 26, 70, 6, 1.8, 30, 70, 9, 2.4, 35,
        70, 7, 2, 39, 70, 4, 1.4, 41.5, 70, 3, 1, 58, 70, 4, 1.2, 60.5, 70, 3, 1 };

    final byte[] mat = new byte[CW * SH];
    final float[] bas = new float[CW * SH];  // tone before light
    final float[] turn = new float[CW * SH]; // how much the face turns to the right
    final byte[] bank = new byte[CW * SH];
    final float[] milky = new float[CW * WATER]; // the milky band, before the night

    void Put(int x, int y, byte m, double b, double n)
    {
        if (x < 0 || y < 0 || x >= CW || y >= SH) return;
        int i = y * CW + x;
        mat[i] = m;
        bas[i] = (float)b;
        turn[i] = (float)n;
    }
    /// <summary>The far treeline: a row of tiny spires, each its own height.</summary>
    static double Spires(double x, double pitch, double lo, double hi, int seed)
    {
        double best = 0;
        int n0 = M.Floor(x / pitch);
        for (int n = n0 - 1; n <= n0 + 1; n++)
        {
            double c = (n + 0.5 + (M.Hash(n, seed) - 0.5) * 0.7) * pitch;
            double ht = M.Lerp(lo, hi, Math.pow(M.Hash(n, seed + 7), 1.6));
            best = Math.max(best, ht * (1 - Math.abs(x - c) / (pitch * 0.85)));
        }
        return best;
    }

    void BuildLand()
    {
        for (int x = 0; x < CW; x++)
        {
            double ux = Unit(x);
            double far = M.Ridge(FarLine, ux) + (M.Noise(ux / 3.2, 7) - 0.5) * 3 + (M.Noise(ux / 1.1, 19) - 0.5) * 1.3;
            double mid = M.Ridge(MidLine, ux) - Spires(ux, 1.7, 0.6, 3.4, 91);
            double near = M.Ridge(NearLine, ux) + (M.Noise(ux / 4, 33) - 0.5) * 1.4 - Spires(ux, 1.3, 0.1, 1.3, 41);
            double slope = (M.Ridge(MidLine, ux + 3) - M.Ridge(MidLine, ux - 3)) / 6;
            for (int y = 0; y < SH; y++)
            {
                double uy = Unit(y);
                if (y >= WATER) { Put(x, y, LAKE, 1, 0); continue; }
                if (uy >= far)
                {
                    double d = uy - far;
                    int p = Math.abs(ux - 119) < Math.abs(ux - 47) ? 119 : 47;
                    double zig = (M.Noise(uy / 4.5, p) - 0.5) * 13 + (M.Noise(ux / 7, uy / 9 + p) - 0.5) * 16 + (M.Noise(uy / 1.4, p + 3) - 0.5) * 2.6;
                    double side = M.Clamp((ux - p + zig - d * 0.15) / 1.8, -1, 1);
                    double gully = (M.Fbm(ux / 5 + uy / 7, uy / 11) - 0.5) * 0.8;
                    // Fine rock ribs running down the slope, leaning away from the summit.
                    double lean = ux < p ? 0.55 : -0.55;
                    double rib = (M.Noise((ux + uy * lean) / 1.25, uy / 6 + p) - 0.5) * 0.75;
                    double cap = 7.5 + (M.Noise(ux / 2.1, 51) - 0.5) * 9 + (M.Noise((ux + uy * lean) / 0.9, 12) - 0.5) * 5 + side * 1.5;
                    boolean snow = p == 47 && d < cap;
                    Put(x, y, FAR, snow ? 2.45 + rib * 0.35 : 1.5 + d * 0.014 + gully * 0.4 + rib * 0.45,
                        side * (snow ? 1.15 : 0.75) + gully * 0.9 + rib * 0.6);
                }
                if (uy >= mid)
                {
                    double d = uy - mid;
                    double tex = (M.Noise(ux / 1.1, uy * 1.1) - 0.5) * 0.7 + (M.Noise(ux * 1.7, uy * 1.4) - 0.5) * 0.4 + (d < 1.6 ? -0.25 : 0);
                    double face = slope * 1.6 + (M.Fbm(ux / 5, uy / 3) - 0.5) * 1.7;
                    Put(x, y, MID, 1.1 + M.Clamp(d * 0.03, 0, 0.35) + tex * 0.7, M.Clamp(face, -1, 1));
                }
                if (uy >= near)
                {
                    double d = uy - near;
                    double tex = (M.Noise(ux / 1.6, uy / 0.9) - 0.5) * 0.9 + (M.Noise(ux * 1.6, uy * 1.6) - 0.5) * 0.4;
                    double face = 0.25 + (M.Fbm(ux / 6, uy / 3 + 9) - 0.5) * 1.7;
                    Put(x, y, NEAR, 1.15 - d * 0.035 + tex * 0.6, M.Clamp(face, -1, 1));
                }
                // The shore line: a dark lip.
                if (y >= WATER - 1 && mat[y * CW + x] != SKY) Put(x, y, mat[y * CW + x], 0.15, 0);
            }
        }
        Plant(Pines, 0);
        Plant(SmallPines, 0.1);
        for (int j = 0; j < 28; j++)
            for (int i = 0; i < 43; i++)
            {
                if (Cottage(i, j)) Put(HOUSE_X * K + i, HOUSE_Y * K + j, cotMat, cotTone, 0);
            }
        // The jetty.
        for (int x = 74 * K; x < 90 * K; x++)
        {
            Put(x, WATER, WOOD, x % 4 == 0 ? 0.5 : 1.6, 0);
            Put(x, WATER + 1, WOOD, 0.3, 0);
        }
        for (double u : new double[] { 74.5, 78, 81.5, 85, 88.5 })
            for (int j = 2; j < 6; j++) Put(M.Round(u * K), WATER + j, WOOD, 0, 0);
    }

    void Plant(double[] list, double dark)
    {
        for (int i = 0; i < list.length; i += 4) Pine(list[i], list[i + 1], list[i + 2], list[i + 3], dark);
    }
    /// <summary>Boughs droop in tiers, ragged at the tips, brighter along each tier's upper edge.</summary>
    void Pine(double ux, double foot, double uh, double uw, double dark)
    {
        int px = M.Round(ux * K), by = M.Round(foot * K), h = M.Round(uh * K);
        double w = uw * K;
        Rng r = new Rng(px * 131 + h * 17);
        int T = h > 26 ? 6 : 4;
        for (int j = 0; j < h; j++)
        {
            double t = j / (double)(h - 1), tier = (j % T) / (double)T;
            double reach = Math.max(0, (t * 0.8 + tier * 0.27 - 0.03) * w);
            int l = M.Round(reach * (0.82 + r.Next() * 0.28));
            int q = M.Round(reach * (0.82 + r.Next() * 0.28));
            for (int k = -l; k <= q; k++)
            {
                double e = k < 0 ? k / (double)Math.max(1, l) : k / (double)Math.max(1, q);
                double droop = (tier * T - Math.abs(e) * 1.6 + T) % T;
                double b = 0.2 - dark + (droop < 1.2 ? 0.34 : 0) + (r.Next() - 0.5) * 0.34;
                Put(px + k, by - h + j, TREE, b, e);
            }
        }
        for (int j = 0; j < 3; j++) for (int k = 0; k < 2; k++) Put(px + k, by + j - 1, TREE, 0, 0);
    }

    double cotTone;
    byte cotMat;
    boolean Is(byte mm, double bb) { cotMat = mm; cotTone = bb; return true; }
    /// <summary>One cell of the cottage, on its plot of 43 by 28.</summary>
    boolean Cottage(int i, int j)
    {
        double a = (i + 0.5) / 2, b = (j + 0.5) / 2;
        if (i >= 29 && i < 33 && j >= 19 && j < 26) return Is(WOOD, i == 32 && j == 22 ? 2.4 : 0.5);
        // Windows with glazing bars, and a round one up in the gable.
        if (M.Hypot(i - 9.5, j - 12) < 1.6) return Is(GLASS, 0.4);
        for (int n = 0; n < 3; n++)
        {
            int wx = n == 0 ? 7 : n == 1 ? 22 : 35;
            if (i >= wx && i < wx + 5 && j >= 18 && j < 23)
                return i == wx + 2 || j == 20 ? Is(SIDE, 1.6) : Is(GLASS, 0.4);
        }
        if (b >= 13) return a > 0.4 && a < 20.8 && Is(ROOF, 0.1);
        if (b >= 8)
        {
            if (a > 1 && a < 9) return Is(WALL, j % 3 == 1 ? 2.5 : 2.85);
            if (a >= 9 && a < 20) return Is(SIDE, j == 16 ? 1.3 : j % 3 == 1 ? 1.85 : 2.25);
            return false;
        }
        double gable = (b - 1.6) * 0.8 - Math.abs(a - 5);
        if (gable > 0) return gable < 1 ? Is(ROOF, 0.12) : Is(WALL, 2.75);
        if (b >= 2 && a >= 5 + (b - 1.6) * 0.8 && a < 18.2 + (b - 2) * 0.55)
        {
            if (b > 7.4) return Is(ROOF, 0.1);
            if (b < 2.6) return Is(ROOF, 1.3);
            if (j % 3 == 0) return Is(ROOF, 0.3);
            if ((i + ((j / 3) % 2) * 3) % 6 == 0) return Is(ROOF, 0.35);
            return Is(ROOF, 0.82 + (M.Hash(i >> 1, j) - 0.5) * 0.4);
        }
        if (b < 1 && a > 14.5 && a < 18) return Is(ROOF, 0.35);
        if (b < 4 && a > 15 && a < 17.5) return Is(SIDE, (a < 16.2 ? 2 : 1.2) - (j % 3 == 2 ? 0.35 : 0));
        return false;
    }

    /// <summary>The bank in front and its reeds, over the water in solid ink.</summary>
    static double BankTop(double u)
    {
        return 105.2 - M.Smooth(40, -8, u) * 9 - M.Smooth(100, 150, u) * 4 + (M.Noise(u / 5, 3) - 0.5) * 2.4 + (M.Noise(u / 1.2, 5) - 0.5) * 0.9;
    }
    void SetBank(int x, int y) { if (x >= 0 && x < CW && y >= 0 && y < SH) bank[y * CW + x] = 1; }
    int tx, ty; // where the last reed ends
    void Reed(double u, double uh, double lean, double thick)
    {
        int y0 = M.Round(BankTop(u) * K), h = M.Round(uh * K);
        for (int j = -1; j < h; j++)
        {
            double f = Math.max(0, j) / (double)h;
            int xx = M.Round((u + lean * (f * f)) * K);
            SetBank(xx, y0 - j);
            if (j < h * thick) SetBank(xx + 1, y0 - j);
        }
        tx = M.Round((u + lean) * K);
        ty = y0 - h;
    }
    void BuildBank()
    {
        for (int x = 0; x < CW; x++)
            for (int y = Math.max(0, M.Round(BankTop(Unit(x)) * K)); y < SH; y++) bank[y * CW + x] = 1;
        Rng r = new Rng(8);
        for (int n = 0; n < 64; n++) { double a = r.Next() * 46, b = 2.5 + r.Next() * 7.5, c = (r.Next() - 0.5) * 6; Reed(a, b, c, 0.45); }
        for (int n = 0; n < 26; n++) { double a = 44 + r.Next() * 54, b = 0.8 + r.Next() * 2, c = (r.Next() - 0.5) * 2; Reed(a, b, c, 0); }
        for (int n = 0; n < 42; n++) { double a = 97 + r.Next() * 41, b = 1.5 + r.Next() * 5.5, c = (r.Next() - 0.5) * 5; Reed(a, b, c, 0.4); }
        // Bulrushes: x, height, lean.
        double[] rushes = { 9, 18, 2, 14, 23, 3, 20, 16, -2, 27, 12, 2, 5, 14, -1.5, 128, 13, -2, 133, 10, 2 };
        for (int i = 0; i < rushes.length; i += 3)
        {
            Reed(rushes[i], rushes[i + 1], rushes[i + 2], 0.6);
            for (int j = 0; j < 10; j++)
                for (int k = -1; k < 2; k++) if (k == 0 || (j > 0 && j < 9)) SetBank(tx + k, ty + j);
            for (int j = 1; j < 4; j++) SetBank(tx, ty - j);
        }
    }

    // ---- the things that move ----
    static final class Cloud { public double X, Y, Drift, S; public int Seed; public double[] Puffs; }
    static Cloud[] MakeClouds()
    {
        double[] c = { 6, 45, 5.5, 1.15, 3, 62, 42, 1.6, 0.8, 5, 100, 51, 3.2, 0.9, 9, 130, 49, 5, 1, 12, -34, 43, 4.6, 1, 21, -74, 47, 4, 0.9, 27 };
        Cloud[] o = new Cloud[c.length / 5];
        for (int k = 0; k < o.length; k++)
        {
            Cloud q = new Cloud();
            q.X = c[k * 5]; q.Y = c[k * 5 + 1]; q.Drift = c[k * 5 + 2]; q.S = c[k * 5 + 3]; q.Seed = (int)c[k * 5 + 4];
            Rng r = new Rng(q.Seed);
            final int n = 7;
            double[] p = new double[(n + 12) * 3];
            double top = 0.3 + r.Next() * 0.4;
            for (int i = 0; i < n; i++)
            {
                double u = i / (double)(n - 1), hump = Math.max(0, 1 - Math.abs(u - top) * 2.1);
                p[i * 3] = (u - 0.5) * 36 * q.S + (r.Next() - 0.5) * 3;
                p[i * 3 + 1] = -(hump * 5.5 + r.Next() * 1.5) * q.S;
                p[i * 3 + 2] = (2.4 + hump * 3.6 + r.Next() * 2) * q.S;
            }
            // Small billows riding on the big ones.
            for (int i = n; i < n + 12; i++)
            {
                int b = M.Floor(r.Next() * n) * 3;
                double an = -Math.PI * (0.1 + r.Next() * 0.8);
                p[i * 3] = p[b] + Math.cos(an) * p[b + 2] * 0.8;
                p[i * 3 + 1] = p[b + 1] + Math.sin(an) * p[b + 2] * 0.8;
                p[i * 3 + 2] = p[b + 2] * (0.28 + r.Next() * 0.2);
            }
            q.Puffs = p;
            o[k] = q;
        }
        return o;
    }
    static final int[] Birds = { 70, 34, 63, 31, 59, 36, 52, 33, 47, 38 };
    static final int[] WingsUp = { -4, -3, -3, -2, -2, -1, -1, -1, 0, 0, 1, -1, 2, -1, 3, -2, 4, -3, 0, 1 };
    static final int[] WingsDown = { -4, 2, -3, 1, -2, 0, -1, 0, 0, 0, 1, 0, 2, 0, 3, 1, 4, 2, 0, 1 };

    // A drawn bolt: cells as x, y, width.
    static int[] MakeBolt()
    {
        List<Integer> o = new ArrayList<Integer>();
        BoltLine(o, new double[] { 67, 12, 60, 21, 58, 25, 65, 25.5, 58, 34, 54, 39, 61, 39.5, 54, 50, 49, 57 }, 7, 1);
        BoltLine(o, new double[] { 57, 40, 66, 51, 64, 51.5, 68, 57 }, 3, 1);
        BoltLine(o, new double[] { 60, 22, 50, 30, 51, 31, 43, 37 }, 2, 1);
        int[] r = new int[o.size()];
        for (int i = 0; i < r.length; i++) r[i] = o.get(i);
        return r;
    }
    static void BoltLine(List<Integer> o, double[] p, double w0, double w1)
    {
        int n = p.length / 2 - 1;
        for (int k = 0; k < n; k++)
        {
            double x0 = p[k * 2] * K, y0 = p[k * 2 + 1] * K, x1 = p[k * 2 + 2] * K, y1 = p[k * 2 + 3] * K;
            int steps = (int)Math.ceil(Math.max(Math.abs(y1 - y0), Math.abs(x1 - x0)));
            for (int j = 0; j <= steps; j++)
            {
                double f = j / (double)steps;
                o.add(M.Round(M.Lerp(x0, x1, f)));
                o.add(M.Round(M.Lerp(y0, y1, f)));
                o.add(Math.max(1, M.Round(M.Lerp(w0, w1, (k + f) / n))));
            }
        }
    }
    static final String[] Boat = {
        "LL......................RR",
        "LLh....ss......ss.....hhRR",
        ".hhhhhhhhhhhhhhhhhhhhhhhh.",
        "..mmmmmmmmmmmmmmmmmmmmmm..",
        "...hhhhhhhhhhhhhhhhhhhh...",
        "....kkkkkkkkkkkkkkkkkk....",
    };
    static final int SMOKE = 12;

    static final class Star { public int X, Y; public double M, Ph; }
    static final class Drop { public double X, Y, V; public boolean Near; }
    static final class Ring { public double X, Y, Ph, Per; }
    static final class Flake { public double X, Y, V, Sway, Size; }

    /// <summary>Degrees the moon is past the sun: 180 is full, as in the original. South of the equator it is lit from the other side.</summary>
    public double Moon = 180;
    public boolean South;
    /// <summary>Where the moon stands by night, in units, or 0 for the original's path.</summary>
    public double MoonX;
    boolean MoonLit(double x, double y)
    {
        if (Moon == 180) return true;
        double edge = Math.cos(Moon * Math.PI / 180) * Math.sqrt(Math.max(0, 1 - y * y));
        if (South) x = -x;
        return Moon < 180 ? x > edge : x < -edge;
    }
    /// <summary>How bright its light is: a thin crescent leaves the lake nearly dark.</summary>
    double MoonShine() { return Moon == 180 ? 1 : 0.25 + 0.75 * (1 - Math.cos(Moon * Math.PI / 180)) / 2; }

    /** Seconds after which all movement starts over without a seam: 2.4, 1.2 (in rain and snow), or 0 for never. */
    public double Loop;
    private double keptLoop;
    private boolean keptQuiet;
    /** Leaves out what comes and goes in the sky: the birds, and the stars' twinkling. */
    public boolean Quiet;
    private Flake[] looped;
    /** Snow in columns of evenly spaced flakes, so that each one ends where the one below it began. */
    private Flake[] Looped()
    {
        if (looped != null) return looped;
        looped = new Flake[flakes.length];
        for (int d = 0, g = 0; d < looped.length; g++)
        {
            int m = 6 + g % 7;
            for (int j = 0; j < m && d < looped.length; j++)
            {
                Flake f = looped[d++] = new Flake();
                f.X = flakes[g].X; f.Y = flakes[g].Y + j * SH / (double)m; f.V = SH / 1.2 / m; f.Sway = flakes[g].Sway; f.Size = flakes[g].Size;
            }
        }
        return looped;
    }

    final Cloud[] clouds = MakeClouds();
    final int[] boltCells = MakeBolt();
    final Star[] stars = new Star[190];
    final Drop[] drops = new Drop[400];
    final Ring[] rings = new Ring[32];
    final Flake[] flakes = new Flake[420];
    // Sines along x that the lake uses in every row.
    final double[] s33 = new double[CW], c33 = new double[CW], s17 = new double[CW], c17 = new double[CW], s05 = new double[CW], c05 = new double[CW];

    final float[] tone = new float[CW * SH], still = new float[CW * SH], moved = new float[CW * SH];
    static final int MIST0 = 52 * K;
    final float[] mistLie = new float[CW * (WATER - MIST0)];
    /// <summary>An ink, 0 darkest to 3 lightest, for every cell of the card.</summary>
    public final byte[] Idx = new byte[CW * CH];

    Day keptDay;
    double keptH, keptFlash, keptT;

    public Scene()
    {
        BuildLand();
        BuildBank();
        for (int y = 0; y < WATER; y++)
            for (int x = 0; x < CW; x++)
            {
                if (mat[y * CW + x] != SKY) continue;
                double ux = Unit(x), uy = Unit(y), q = (ux * 0.62 + uy * 1.1 - 78) / 13;
                milky[y * CW + x] = (float)(Math.exp(-(q * q)) * (M.Fbm(ux / 7, uy / 5) - 0.28) * 1.15);
            }
        Rng r = new Rng(77);
        for (int i = 0; i < stars.length; i++)
        {
            stars[i] = new Star();
            stars[i].X = M.Floor(r.Next() * CW);
            stars[i].Y = M.Floor(r.Next() * 52 * K);
            stars[i].M = r.Next();
            stars[i].Ph = r.Next();
        }
        for (int i = 0; i < drops.length; i++)
        {
            drops[i] = new Drop();
            drops[i].X = ((i * 0.61803) % 1) * (CW + 40 * K);
            drops[i].Y = r.Next() * SH;
            drops[i].V = (74 + r.Next() * 24) * K;
            drops[i].Near = r.Next() > 0.55;
        }
        for (int i = 0; i < rings.length; i++)
        {
            rings[i] = new Ring();
            rings[i].X = 4 + ((i * 0.61803) % 1) * (UNITS - 8);
            rings[i].Y = SHORE + 3 + ((i + r.Next()) / 32) * 31;
            rings[i].Ph = r.Next();
            rings[i].Per = 0.6 + r.Next() * 0.3;
        }
        for (int i = 0; i < flakes.length; i++)
        {
            flakes[i] = new Flake();
            flakes[i].X = ((i * 0.61803) % 1) * CW;
            flakes[i].Y = r.Next() * SH;
            flakes[i].V = (7 + r.Next() * 9) * K;
            flakes[i].Sway = r.Next() * 6.28;
            flakes[i].Size = r.Next();
        }
        for (int x = 0; x < CW; x++)
        {
            double ux = Unit(x);
            s33[x] = Math.sin(ux * 0.33); c33[x] = Math.cos(ux * 0.33);
            s17[x] = Math.sin(ux * 0.17); c17[x] = Math.cos(ux * 0.17);
            s05[x] = Math.sin(ux * 0.05); c05[x] = Math.cos(ux * 0.05);
        }
    }

    static Body Snap(Body b)
    {
        b.X = M.Round(b.X * K) / (double)K;
        b.Y = M.Round(b.Y * K) / (double)K;
        return b;
    }

    /// <summary>
    /// Fills Idx for every cell of the landscape and clears the strip under it. `t` and `rainT` are
    /// seconds, stepped 12 and 24 times a second. `numbersLeft` is where the big numbers start.
    /// </summary>
    public void Render(Day day, Palette P, double h, double t, double rainT, double flash, boolean bolt, int numbersLeft)
    {
        double H = day.Solar(h);
        double top = P.Tone[0], horizon = P.Tone[1], mistTone = P.Tone[9], glitter = P.Tone[10];
        Levels lv = day.LevelsAt(h);
        double sto = lv.Storm, rain = lv.Rain, snow = lv.Snow, wind = lv.Wind, fog = lv.Fog;
        Body sun = Snap(Light.SunAt(H)), moon = Light.MoonAt(H);
        if (MoonX > 0)
        {
            // By night it stands clear of the words and the numbers.
            double aside = H < 12 ? 1 : M.Smooth(18.4, 19.4, H);
            moon.X = M.Lerp(moon.X, MoonX, aside);
            moon.Y = M.Lerp(moon.Y, 20, aside);
        }
        moon = Snap(moon);
        double night = Light.NightAt(H);
        // A little mist lies on the lake through every night.
        double mist = Math.max(fog, 0.15 * (H > 8.4 ? M.Smooth(8.4, 24, H) : 1 - M.Smooth(4.6, 6.4, H)));
        // Fog that stays into the day swallows more than the shore.
        double murk = fog * M.Smooth(8.4, 9.6, H) * (1 - M.Smooth(18.4, 20, H));
        double lamp = Light.LampAt(H, Math.max(rain, Math.max(snow, murk)));
        double daylight = 1 - night;
        double lit = daylight * (1 - sto * 0.85) * (1 - murk * 0.7);
        double skyOn = (1 - sto) * (1 - murk * 0.8);
        double settled = day.Settled(h);
        final double moonR = 7.45;

        // Rain falls between two steps of everything else: then only the rain is new.
        boolean same = keptDay == day && keptH == h && keptFlash == flash && keptLoop == Loop && keptQuiet == Quiet;
        if (same && keptT == t) System.arraycopy(moved, 0, tone, 0, tone.length);
        else
        {
            // The sky and the land only change with the hour. While the card rests, they are kept.
            if (same) System.arraycopy(still, 0, tone, 0, tone.length);
            else
            {
                DrawStill(P, h, H, lv, sun, moon, night, mist, murk, lamp, lit, skyOn, settled, flash);
                System.arraycopy(tone, 0, still, 0, tone.length);
            }

            double starry = night * M.Clamp(1 - sto * 1.3, 0, 1) * (1 - fog * 0.6);
            if (starry > 0.02) DrawStars(starry, t, moon, moonR);

            // A few birds, early and late.
            double early = M.Smooth(5.8, 6.8, H) * (1 - M.Smooth(8.4, 9.6, H));
            double late = M.Smooth(17.4, 18.4, H) * (1 - M.Smooth(20, 20.6, H));
            if (!Quiet && Loop != 1.2 && lit * (1 - snow) * (early + late) > 0.4)
                for (int b = 0; b < (Loop > 0 ? 8 : Birds.length / 2); b++)
                {
                    int n = Loop > 0 ? b % 2 : b; // in a loop: pairs, each a loop's flight apart
                    int px = M.Floor((((Birds[n * 2] + (Loop > 0 ? b / 2 * 39 : 0) + t * 16.25) % 156) - 9) * K);
                    int py = M.Round((Birds[n * 2 + 1] + Math.sin(t * 2.618 + n) * 1.2) * K);
                    int[] wings = M.Floor(t * (Loop > 0 ? 16 / 2.4 : 6) + n * 1.7) % 4 < 2 ? WingsUp : WingsDown;
                    for (int q = 0; q < wings.length; q += 2)
                    {
                        int x = px + wings[q], y = py + wings[q + 1];
                        if (x >= 0 && x < CW && mat[y * CW + x] == SKY) tone[y * CW + x] = 0;
                    }
                }

            // Chimney smoke, while the lamps are on. Wind lays it flat.
            double smoke = M.Clamp(lamp * (1 - rain * 0.6) + mist * 0.5, 0, 1);
            if (smoke > 0.05)
                for (int n = 0; n < SMOKE; n++)
                {
                    double a = (n / (double)SMOKE + t / 2.4) % 1;
                    double px = (HOUSE_X + 16.2 + Math.sin(a * 5 + (Loop == 1.2 ? n % 6 : n)) * (0.6 + a * 1.5) + a * (7 + wind * 14)) * K;
                    double py = (HOUSE_Y - 0.6 - a * 17 * (1 - wind * 0.55)) * K;
                    double rad = (0.5 + a * 2.5) * K;
                    int x0 = Math.max(0, M.Floor(px - rad));
                    double x1 = Math.min(CW - 1, px + rad);
                    for (int y = Math.max(0, M.Floor(py - rad)); y <= py + rad; y++)
                        for (int x = x0; x <= x1; x++)
                        {
                            if ((x - px) * (x - px) + (y - py) * (y - py) > rad * rad) continue;
                            int i = y * CW + x;
                            if (mat[i] < WALL) tone[i] = (float)(tone[i] + (1 - a) * 0.6 * smoke);
                        }
                }

            // Mist lies on the far shore.
            if (mist > 0.02)
                for (int i = MIST0 * CW, m = 0; i < WATER * CW; i++, m++)
                    if (mat[i] <= TREE) tone[i] = (float)M.Lerp(tone[i], mistTone, mistLie[m]);

            boolean bySun = sun.Up && daylight > 0.3;
            DrawLake(top, horizon, t, wind, rain, night, flash, bySun ? sun.X : moon.X,
                bySun ? daylight * skyOn * glitter : moon.Up ? night * 0.95 * (1 - sto) * MoonShine() : 0);

            System.arraycopy(tone, 0, moved, 0, tone.length);
            keptDay = day; keptH = h; keptFlash = flash; keptT = t; keptLoop = Loop; keptQuiet = Quiet;
        }

        if (rain > 0.02) DrawRings(rain, rainT);
        DrawBoat(t, night, sto, rain, wind);

        // To ink. The ramp is tightened round each ink, so flats stay flat.
        for (int y = 0; y < SH; y++)
        {
            int by = (y & 7) * 8;
            for (int x = 0, i = y * CW; x < CW; x++, i++)
            {
                float scr = M.Bayer[by + (x & 7)];
                if (bank[i] != 0)
                {
                    // Snow settles on the bank and on the tips of the reeds.
                    boolean open = settled > 0 && y > 0 && bank[i - CW] == 0;
                    Idx[i] = open && settled * 0.9 > scr ? (byte)(night > 0.5 ? 2 : 3) : (byte)0;
                    continue;
                }
                double v = tone[i];
                if (v <= 0) { Idx[i] = 0; continue; }
                if (v >= 3) { Idx[i] = 3; continue; }
                int f = (int)v;
                double fr = (v - f - 0.06) / 0.88;
                Idx[i] = (byte)(fr > scr ? f + 1 : f);
            }
        }

        // Nothing falls over the type: the place name on the left, the big numbers on the right.
        if (rain > 0.02)
        {
            int n = M.Round(drops.length * rain);
            for (int d = 0; d < n && d < drops.length; d++)
            {
                Drop p = drops[d];
                int y = M.Floor((p.Y + rainT * (Loop > 0 ? SH / 1.2 : p.V)) % SH);
                for (int j = 0; j < (p.Near ? 11 : 6); j++)
                {
                    int yy = y - j, xx = M.Round(p.X - 14 * K - yy * 0.34);
                    if (yy < (xx > numbersLeft ? 41 : 25) * K || yy >= SH - 1 || xx < 0 || xx >= CW) continue;
                    int i = yy * CW + xx;
                    if (bank[i] == 0) Idx[i] = (byte)Math.min(3, Idx[i] + (p.Near ? 2 : 1));
                }
            }
        }
        if (snow > 0.02)
        {
            int n = M.Round(flakes.length * snow);
            for (int d = 0; d < n && d < flakes.length; d++)
            {
                Flake p = Loop > 0 ? Looped()[d] : flakes[d];
                int y = M.Floor((p.Y + t * p.V) % SH);
                int x = M.Round((p.X + Math.sin((Loop > 0 ? y * 0.05 : t * 1.3) + p.Sway) * 5 + CW) % CW);
                if (y < (x > numbersLeft ? 41 : 25) * K) continue;
                // The near ones are small crosses, the far ones a single cell.
                int size = p.Size > 0.86 ? 3 : p.Size > 0.5 ? 2 : 1;
                for (int j = 0; j < size; j++)
                    for (int k = 0; k < size; k++)
                    {
                        if (size == 3 && j != 1 && k != 1) continue;
                        if (y + j < SH - 1 && x + k < CW) Idx[(y + j) * CW + x + k] = (byte)(size == 1 ? 2 : 3);
                    }
            }
        }
        if (bolt)
            for (int q = 0; q < boltCells.length; q += 3)
                for (int k = 0; k < boltCells[q + 2]; k++) Idx[boltCells[q + 1] * CW + boltCells[q] + k] = 3;
        Arrays.fill(Idx, SH * CW, Idx.length, (byte)0);
    }

    void DrawStill(Palette P, double h, double H, Levels lv, Body sun, Body moon, double night, double mist,
        double murk, double lamp, double lit, double skyOn, double settled, double flash)
    {
        double top = P.Tone[0], horizon = P.Tone[1], curve = P.Tone[2], gain = P.Tone[3], lift = P.Tone[4], haze = P.Tone[5];
        double glow = P.Tone[6], halo = P.Tone[7], cloud = P.Tone[8], mistTone = P.Tone[9];
        double sto = lv.Storm, rain = lv.Rain;
        final double moonR = 7.45;
        double fair = Light.FairAt(H) * (1 - M.Smooth(0.55, 1, sto)) * (1 - murk);
        double lx = M.Clamp((sun.X - 66) / 40, -1, 1), mlx = M.Clamp((moon.X - 66) / 40, -1, 1);
        double sunR = 8.2 + (1 - M.Clamp((58 - sun.Y) / 34, 0, 1)) * 2.4;
        double low = 1 - night * 0.62;
        double dim = Math.max(night, M.Smooth(18.3, 19, H));
        double white = settled * (1 - night * 0.45);
        double sunFace = M.Smooth(0, 0.6, skyOn), moonFace = M.Smooth(0.15, 0.7, night);

        for (int y = 0; y < WATER; y++)
        {
            double uy = Unit(y), v = M.Clamp((uy - 21) / 45, 0, 1);
            double sky = M.Lerp(top, horizon, Math.pow(v, curve * 0.82));
            double hazeFar = haze * (0.45 + 0.55 * M.Smooth(34, 68, uy));
            double murkY = M.Smooth(18, 46, uy);
            for (int x = 0; x < CW; x++)
            {
                double ux = Unit(x);
                int i = y * CW + x;
                byte m = mat[i];
                double b = bas[i], n = turn[i], o = sky;
                // Light round the sun, in wide soft rings.
                if (m <= FAR && sun.Up && skyOn > 0)
                {
                    double d = M.Hypot(ux - sun.X, uy - sun.Y);
                    if (d < sunR) o = M.Lerp(o, 3.2, sunFace);
                    else
                    {
                        double ring = Math.exp(-(d - sunR) / halo) * glow * skyOn * M.Clamp(2.22 - o, 0, 1);
                        o += ring * M.Smooth(4, 26, uy + (ux < 48 ? 0 : 14));
                    }
                }
                if (m == SKY)
                {
                    if (night > 0.02)
                    {
                        // The milky band, then the moon.
                        o += milky[i] * night * (1 - v * 0.6);
                        if (moon.Up)
                        {
                            double dx = ux - moon.X, dy = uy - moon.Y, d = M.Hypot(dx, dy);
                            boolean dark = d < moonR && !MoonLit(dx / moonR, dy / moonR);
                            if (dark) o = M.Lerp(o, top + 0.28, moonFace); // a little earthlight
                            else if (d < moonR)
                            {
                                boolean sea = M.Hypot(dx + 2.2, dy + 1.8) < 2.3 || M.Hypot(dx + 0.2, dy + 3) < 1.5
                                    || M.Hypot(dx - 2.6, dy - 1.6) < 1.7 || M.Hypot(dx - 1.6, dy + 3.6) < 1
                                    || M.Hypot(dx + 1.6, dy - 3.6) < 0.9 || M.Hypot(dx - 4.6, dy + 1.4) < 0.7;
                                o = M.Lerp(o, sea ? 2.05 + (M.Fbm(dx + 20, dy + 20) - 0.5) * 0.7 : 3.2, moonFace);
                            }
                            else o += Math.exp(-(d - moonR) / 8) * 0.95 * night * MoonShine();
                        }
                    }
                }
                else if (m == FAR)
                {
                    double behind = Math.min(o, 2.4);
                    o = (b + n * lx * 0.62 * lit + n * mlx * 0.35 * night) * gain + lift;
                    if (b > 2.2f) o = M.Lerp(o, 1.5 * gain, sto * 0.8 * (1 - settled));
                    else o = Math.min(o, behind - 0.42 - sto * 0.25);
                    if (white > 0) o += white * (0.75 + n * 0.45);
                    o = M.Lerp(o, M.Lerp(sky, horizon, 0.4), hazeFar);
                }
                else if (m == MID)
                {
                    o = (b + n * lx * 0.5 * lit) * gain * low + lift * 0.7;
                    o = M.Lerp(o, horizon * 0.8, haze * 0.34);
                    if (white > 0) o += white * (0.55 + n * 0.5);
                }
                else if (m == NEAR)
                {
                    o = (b + n * lx * 0.45 * lit + lit * 0.12) * gain * low + lift * 0.35;
                    if (white > 0) o += white * (1.25 + n * 0.35);
                }
                else if (m == TREE)
                {
                    o = b + n * lx * 0.55 * lit + (lit - 0.6) * 0.12;
                    // Snow lies along the upper edge of every bough.
                    if (white > 0) o += white * (b > 0.4 ? 1.9 : b > 0.27 ? 0.5 : 0);
                }
                else if (m == WALL) o = M.Lerp(b - Math.max(0, lx) * 0.6 * lit - sto * 0.35, 1, dim);
                else if (m == SIDE) o = M.Lerp(b + Math.max(0, lx) * 0.5 * lit - sto * 0.35, 0.8, dim);
                else if (m == GLASS) o = M.Lerp(0.3, 3.2, lamp);
                else
                {
                    o = b * M.Lerp(1, 0.6, night);
                    if (white > 0 && m == ROOF && b > 0.25) o = M.Lerp(o, b < 0.36 ? 2.25 : 2.75, white);
                }
                // Fog takes the far things first. The top stays dark enough to read the type on.
                if (murk > 0)
                {
                    double deep = m == SKY ? 0.62 : m == FAR ? 0.86 : m == MID ? 0.66 : 0.3;
                    double drifts = 0.72 + 0.5 * M.Fbm((ux + h * 5) / 16, uy / 5);
                    o = M.Lerp(o, mistTone, M.Clamp(murk * deep * drifts * murkY, 0, 0.92));
                }
                if (flash > 0) o += flash * (m == SKY ? 0.9 : 0.35 + Math.max(0, -n) * 0.9);
                tone[i] = (float)o;
            }
        }

        // Fair weather clouds, sliding with the hour.
        if (fair > 0.01)
            for (Cloud c : clouds)
            {
                double ox = c.X + (h - 13) * c.Drift;
                int x0 = Math.max(0, M.Floor((ox - 25 * c.S) * K));
                int x1 = Math.min(CW - 1, (int)Math.ceil((ox + 25 * c.S) * K));
                int y0 = Math.max(0, M.Floor((c.Y - 18 * c.S) * K));
                int y1 = Math.min(WATER - 1, M.Round(c.Y * K));
                double topLit = M.Lerp(cloud, cloud - 0.9, sto);
                double[] pf = c.Puffs;
                for (int y = y0; y <= y1; y++)
                {
                    double ly = Unit(y) - c.Y;
                    for (int x = x0; x <= x1; x++)
                    {
                        int i = y * CW + x;
                        if (mat[i] != SKY) continue;
                        double px = Unit(x) - ox, best = 0, shade = 0;
                        for (int p = 0; p < pf.length; p += 3)
                        {
                            double dx = (px - pf[p]) / pf[p + 2], dy = (ly - pf[p + 1]) / pf[p + 2];
                            double q = 1 - dx * dx - dy * dy;
                            if (q > best) { best = q; shade = -dy * 0.62 + dx * lx * 0.55; }
                        }
                        if (best <= 0) continue;
                        // A cloud comes and goes through the screen, edge first.
                        if (fair * (0.35 + Math.min(1, best * 2.2)) < M.Screen(x + 5, y + 3)) continue;
                        double under = M.Smooth(-5 * c.S, 0.5, ly) * M.Lerp(0.95, 0.35, sto);
                        double wisp = (M.Fbm(px / 2.6 + c.Seed, ly / 1.5) - 0.5) * 0.7;
                        tone[i] = (float)(M.Clamp(topLit + shade * 0.75 + wisp - under, 0, 3.1) + flash * 0.6);
                    }
                }
            }

        // The storm bank comes down from the top.
        if (sto > 0.01)
        {
            double mix = M.Smooth(0, 0.3, sto);
            for (int k = 0; k < 3; k++)
            {
                double bot0 = M.Lerp(-18 - k * 4, k == 0 ? 45 : k == 1 ? 32 : 18, sto);
                double dark = k == 0 ? 1 : k == 1 ? 0.62 : 0.22, w = k == 0 ? 7.2 : k == 1 ? 10.5 : 14;
                double drift = h * (3 + k * 3);
                for (int x = 0; x < CW; x++)
                {
                    double ux = Unit(x), q = (ux + drift) / w + k * 1.7;
                    double belly = Math.sqrt(Math.abs(Math.sin(q + Math.sin(q * 0.37) * 1.2))) * (3 + k * 1.2);
                    double rag = (M.Noise((ux + drift) / 20, 2 + k) - 0.5) * 12 + (M.Noise((ux + drift) / 1.8, 8 + k) - 0.5) * 1.6;
                    double bottom = bot0 + belly + rag, yEnd = Math.min(WATER, bottom * K);
                    for (int y = 0; y < yEnd; y++)
                    {
                        int i = y * CW + x;
                        if (mat[i] != SKY) continue;
                        double uy = Unit(y), roll = M.Fbm((ux + drift) / 10, uy / 4 + k * 5);
                        double o = dark + (roll - 0.45) * 0.75 + M.Smooth(9, 0, bottom - uy) * 0.62;
                        o += flash * (0.5 + roll * 0.9);
                        tone[i] = (float)M.Lerp(tone[i], o, mix);
                    }
                }
            }
            // Rain shafts lean across the far slopes.
            if (rain > 0.02)
                for (int y = 42 * K; y < WATER; y++)
                    for (int x = 0; x < CW; x++)
                    {
                        int i = y * CW + x;
                        if (mat[i] != SKY) continue;
                        double q = Math.sin((Unit(x) + Unit(y) * 0.5 + h * 9) / 8.5);
                        if (q > 0.1) tone[i] = (float)(tone[i] + Math.min(1.95 - tone[i], (q - 0.1) * 0.6) * rain);
                    }
        }

        // How the mist lies only changes with the hour, so it is worked out here and laid on later.
        if (mist > 0.02)
            for (int y = MIST0; y < WATER; y++)
            {
                double uy = Unit(y), s = (uy - 67) / 3.2, shore = Math.exp(-(s * s)) * 0.85;
                for (int x = 0; x < CW; x++)
                {
                    if (mat[y * CW + x] > TREE) continue;
                    double ux = Unit(x), a = (uy - 60 - Math.sin(ux / 17) * 1.5) / 2;
                    double above = Math.exp(-(a * a)) * 0.5;
                    double n = 0.55 + 0.6 * M.Fbm((ux + h * 5) / 12, uy / 2.5);
                    mistLie[(y - MIST0) * CW + x] = (float)M.Clamp((shore + above * M.Smooth(90, 40, ux)) * n * mist, 0, 0.9);
                }
            }
    }

    void DrawStars(double starry, double t, Body moon, double moonR)
    {
        for (int k = 0; k < stars.length; k++)
        {
            Star s = stars[k];
            double ux = Unit(s.X), uy = Unit(s.Y);
            // None under the type, and none in the moon's own light.
            if (uy < 25 && ux < 46) continue;
            int i = s.Y * CW + s.X;
            if (mat[i] != SKY || s.M > starry * 1.15 - 0.1) continue;
            if (M.Hypot(ux - moon.X, uy - moon.Y) < moonR + 3) continue;
            double twinkle = Quiet ? 1 : (s.Ph + t / (Loop > 0 ? Loop : 2.4)) % 1;
            tone[i] = s.M < 0.22 ? 3.2f : twinkle < 0.16 ? 1.4f : s.M < 0.6 ? 2.9f : 2.1f;
            if (s.M >= 0.1) continue;
            int arm = s.M < 0.04 ? 2 : 1;
            for (int a = 1; a <= arm; a++)
                for (int q = 0; q < 4; q++)
                {
                    int x = s.X + (q == 0 ? a : q == 1 ? -a : 0), y = s.Y + (q == 2 ? a : q == 3 ? -a : 0);
                    if (x < 0 || x >= CW || y < 0) continue;
                    int j = y * CW + x;
                    if (mat[j] != SKY) continue;
                    tone[j] = Math.max(tone[j], a < arm ? 3 : 2);
                }
        }
    }

    void DrawLake(double top, double horizon, double t, double wind, double rain, double night, double flash, double lightX, double lightK)
    {
        double woodDim = M.Lerp(1, 0.6, night);
        double t5 = t * 5.235, t2 = t * (Loop == 1.2 ? 5.235 : 2.618);
        for (int y = WATER; y < SH; y++)
        {
            int n = y - WATER; // rows of cells
            double d = n / (double)K, u = n / (double)(SH - WATER);
            double amp = (0.4 + d * 0.085) * (1 + wind * 0.9);
            int row = n + (M.Floor(t * 2.5 + 1e-6) % (Loop > 0 ? M.Round(Loop * 2.5) : 24));
            double wob = Math.sin(d * 1.15 + t5) * 0.6 + Math.sin(d * 0.47 - t2 + 1) * 0.9 + Math.sin(n * 1.9 + t5) * 0.45;
            // The reflection is squeezed, so the whole sky fits.
            int sy = M.Clamp(WATER - 1 - M.Round(n * 1.55), 0, WATER - 1) * CW;
            double a1 = d * 0.9 + t2, sa1 = Math.sin(a1), ca1 = Math.cos(a1);
            double a2 = -d * 0.6 - t5, sa2 = Math.sin(a2), ca2 = Math.cos(a2);
            double a3 = d * 2.1 + t2, sa3 = Math.sin(a3), ca3 = Math.cos(a3);
            double deepTone = M.Lerp(horizon, top, u), deepMix = 0.16 + u * 0.14;
            double gx = 5 + u * 4, gx0 = row * 3.7, gy = n * (0.8 - u * 0.35), gyf = Math.floor(gy), gv = gy - gyf;
            gv = gv * gv * (3 - 2 * gv);
            long yi = (long)gyf, xiKept = Long.MIN_VALUE;
            double h00 = 0, h10 = 0, h01 = 0, h11 = 0;
            for (int x = 0, i = y * CW; x < CW; x++, i++)
            {
                if (mat[i] != LAKE) { tone[i] = (float)(bas[i] * woodDim); continue; }
                double ux = Unit(x);
                double chop = (s33[x] * ca1 + c33[x] * sa1) * 0.5 + (s17[x] * ca2 + c17[x] * sa2) * 0.5;
                int sx = M.Clamp(M.Round(x + (wob + chop * 0.9) * amp * K), 0, CW - 1);
                double o = tone[sy + sx];
                // Calm reflections near the shore, broken towards us.
                o = M.Lerp(o, deepTone, deepMix) - 0.22 - u * 0.2;
                // Glints: hair thin near the shore, longer and thicker towards us.
                double nx = ux / gx + gx0, nxf = Math.floor(nx), nu = nx - nxf;
                long xi = (long)nxf;
                if (xi != xiKept)
                {
                    xiKept = xi;
                    h00 = M.Hash(xi, yi); h10 = M.Hash(xi + 1, yi);
                    h01 = M.Hash(xi, yi + 1); h11 = M.Hash(xi + 1, yi + 1);
                }
                nu = nu * nu * (3 - 2 * nu);
                double glint = M.Lerp(M.Lerp(h00, h10, nu), M.Lerp(h01, h11, nu), gv) + (s05[x] * ca3 + c05[x] * sa3) * 0.12;
                if (glint > 0.76 - wind * 0.1) o += 0.42 * (1 - rain * 0.7);
                else if (glint < 0.2) o -= 0.27 * (1 - rain * 0.7);
                // The light's broken path.
                if (lightK > 0.02)
                {
                    double dx = Math.abs(ux - lightX + wob * 1.2) / (2.2 + d * 0.4);
                    if (dx < 1.5)
                    {
                        double band = Math.sin(n * (1.9 - u * 0.5) - t5 + Math.sin(ux * 0.8 + d) * 1.2);
                        double kk = (1.35 - dx) * lightK;
                        if ((band * 0.5 + 0.5) * kk > 0.36) o = Math.max(o, 2.1 + kk * 1.1);
                    }
                }
                tone[i] = (float)(o + flash * 0.5);
            }
        }
    }

    void DrawRings(double rain, double rainT)
    {
        int n = Math.min(rings.length, M.Round(rings.length * rain));
        for (int r = 0; r < n; r++)
        {
            Ring p = rings[r];
            double cyc = rainT / (Loop > 0 ? 0.6 : p.Per) + p.Ph, a = cyc % 1;
            double cx = (p.X + (Loop > 0 ? Math.floor(cyc) % 2 : Math.floor(cyc)) * 37) % UNITS, near = (p.Y - SHORE) / 34;
            double rx = (0.8 + a * (2.2 + near * 6)) * K, ry = rx * (0.26 + near * 0.1);
            int steps = (int)Math.ceil(rx * 5);
            for (int q = 0; q < steps; q++)
            {
                double an = (q / (double)steps) * Math.PI * 2;
                int x = M.Round(cx * K + Math.cos(an) * rx), y = M.Round(p.Y * K + Math.sin(an) * ry);
                if (x < 0 || x >= CW || y < WATER + 2 || y >= SH) continue;
                int i = y * CW + x;
                if (mat[i] == LAKE) tone[i] = (float)Math.max(tone[i], 3.2 - a * 1.5);
            }
            if (a < 0.2)
            {
                int x = M.Round(M.Clamp(cx * K, 1, CW - 2)), y = M.Round(p.Y * K) - (a < 0.1 ? 4 : 2);
                tone[y * CW + x] = 3;
                tone[(y + 1) * CW + x] = 3;
                tone[(y + 1) * CW + x + (a < 0.1 ? 1 : -1)] = 2.6f;
            }
        }
    }

    /// <summary>The rowing boat, tugging at its mooring.</summary>
    void DrawBoat(double t, double night, double sto, double rain, double wind)
    {
        int by = WATER + 8 * K + (Math.max(rain, wind) > 0.4 && Math.sin(t * 5.235) > 0 ? 1 : 0), bx = 51 * K;
        double wood = M.Lerp(2.9, 1.5, Math.max(night, sto * 0.6)), ends = M.Lerp(2.6, 1.3, night);
        for (int j = 0; j < Boat.length; j++)
            for (int k = 0; k < Boat[j].length(); k++)
            {
                double part;
                switch (Boat[j].charAt(k))
                {
                    case 'h': part = wood; break;
                    case 'm': part = wood * 0.55; break;
                    case 's': part = wood * 0.75; break;
                    case 'k': part = 0.2; break;
                    case 'L': case 'R': part = ends; break;
                    default: continue;
                }
                tone[(by + j) * CW + bx + k] = (float)part;
            }
        for (int j = 0; j < 3; j++)
            for (int k = 4 + j; k < 22 - j; k++)
            {
                int sway = M.Round(Math.sin(t * 5.235 + k * 0.5 + j) * 1.2);
                int i = (by + 6 + j) * CW + bx + k + sway;
                if (j < 2 || k % 3 != 0) tone[i] = (float)Math.min(tone[i], 0.5 + j * 0.3);
            }
    }
}
