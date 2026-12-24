package org.breezyweather.ui.common.widgets.pixelweather;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.Base64;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Entry point for the Chatcn-derived pixel scene renderer. */
public final class PixelWeatherRenderer {
    private PixelWeatherRenderer() {}

    public static synchronized Bitmap render(Context context, double[] temperatures, String[] conditions,
            double hour, int clockHour, int clockMinute, boolean clock24, boolean fahrenheit,
            String temperatureText, String conditionText, String city, String locationLabel, String high, String low,
            String date, int width, int height) {
        HourEntry[] entries = new HourEntry[25];
        for (int i = 0; i < entries.length; i++) {
            int source = Math.min(i, temperatures.length - 1);
            double temperature = temperatures.length == 0 ? 0 : temperatures[source];
            String code = conditions.length == 0 ? "fog" : conditions[Math.min(source, conditions.length - 1)];
            Sky sky;
            switch (code == null ? "" : code.toLowerCase()) {
                case "clear": sky = Sky.Clear; break;
                case "partly_cloudy": case "partly-cloudy": sky = Sky.PartlyCloudy; break;
                case "cloudy": sky = Sky.Cloudy; break;
                case "rain": case "sleet": case "hail": sky = Sky.Rain; break;
                case "snow": sky = Sky.Snow; break;
                case "wind": sky = Sky.Wind; break;
                case "thunder": case "thunderstorm": sky = Sky.Storm; break;
                case "fog": case "haze": default: sky = Sky.Fog; break;
            }
            entries[i] = new HourEntry(temperature, sky, -1);
        }
        Day day = new Day(entries, Double.NaN, Double.NaN, fahrenheit);
        double selected = Math.max(0, Math.min(23.99, hour));
        Card card = new Card(context, day, selected, clockHour, clockMinute, clock24,
                temperatureText, conditionText, city, locationLabel, high, low, date, "", 0.5, false,
                Math.max(1, width), Math.max(1, height), Math.min(width, height) * 0.075f, true);
        card.drawStill();
        return card.still;
    }

    /**
     * Builds a short, composited animation loop from the original scene's independently
     * rendered moving parts. The caller owns and must recycle the returned bitmaps.
     */
    public static synchronized Bitmap[] renderAnimationFrames(Context context, double[] temperatures, String[] conditions,
            double hour, int clockHour, int clockMinute, boolean clock24, boolean fahrenheit,
            String temperatureText, String conditionText, String city, String locationLabel, String high, String low,
            String date, int width, int height) {
        HourEntry[] entries = new HourEntry[25];
        for (int i = 0; i < entries.length; i++) {
            int source = Math.min(i, temperatures.length - 1);
            double temperature = temperatures.length == 0 ? 0 : temperatures[source];
            String code = conditions.length == 0 ? "fog" : conditions[Math.min(source, conditions.length - 1)];
            Sky sky;
            switch (code == null ? "" : code.toLowerCase()) {
                case "clear": sky = Sky.Clear; break;
                case "partly_cloudy": case "partly-cloudy": sky = Sky.PartlyCloudy; break;
                case "cloudy": sky = Sky.Cloudy; break;
                case "rain": case "sleet": case "hail": sky = Sky.Rain; break;
                case "snow": sky = Sky.Snow; break;
                case "wind": sky = Sky.Wind; break;
                case "thunder": case "thunderstorm": sky = Sky.Storm; break;
                case "fog": case "haze": default: sky = Sky.Fog; break;
            }
            entries[i] = new HourEntry(temperature, sky, -1);
        }
        Day day = new Day(entries, Double.NaN, Double.NaN, fahrenheit);
        double selected = Math.max(0, Math.min(23.99, hour));
        Card card = new Card(context, day, selected, clockHour, clockMinute, clock24,
                temperatureText, conditionText, city, locationLabel, high, low, date, "", 0.5, false,
                Math.max(1, width), Math.max(1, height), Math.min(width, height) * 0.075f, true);
        card.drawStill();
        card.drawParts(4 * 1024 * 1024);
        final int frameCount = 12;
        Bitmap[] frames = new Bitmap[frameCount];
        for (int frame = 0; frame < frameCount; frame++) {
            Bitmap composed = card.still.copy(Bitmap.Config.ARGB_8888, true);
            Canvas canvas = new Canvas(composed);
            long elapsed = frame * 100L;
            for (Card.Part part : card.parts) {
                if (part.frames.isEmpty()) continue;
                int duration = Math.max(1, part.millis);
                int index = (int) ((elapsed / duration) % part.frames.size());
                Paint paint = null;
                if (part.mask) {
                    paint = new Paint(Paint.FILTER_BITMAP_FLAG);
                    paint.setColor(part.tint);
                }
                canvas.drawBitmap(part.frames.get(index), part.x, part.y, paint);
            }
            frames[frame] = composed;
        }
        if (card.still != null && !card.still.isRecycled()) card.still.recycle();
        for (Card.Part part : card.parts) {
            for (Bitmap partFrame : part.frames) {
                if (partFrame != null && !partFrame.isRecycled()) partFrame.recycle();
            }
        }
        return frames;
    }

    static File ensureFont(Context context) {
        File file = new File(context.getCacheDir(), "pixel-weather-font.ttf");
        if (file.isFile() && file.length() > 0) return file;
        try (InputStream input = context.getAssets().open("font.ttf.b64");
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            byte[] font = Base64.decode(output.toString(StandardCharsets.UTF_8.name()).trim(), Base64.DEFAULT);
            try (FileOutputStream stream = new FileOutputStream(file)) { stream.write(font); }
            return file;
        } catch (Exception error) {
            throw new IllegalStateException("Pixel Weather font could not be loaded", error);
        }
    }
}
