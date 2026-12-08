package com.iconforge;

import android.graphics.*;
import java.util.List;

/** Стиль набора: форма и фон. По нему рисуются недостающие иконки. */
class Style {
    static final int SIZE = 192;

    int background = 0xFF444A66;
    float corner = 0.25f;   // 0 = квадрат, 0.5 = круг
    float glyph = 0.62f;    // размер значка внутри плитки
    float glass = 0f;       // сила эффекта liquid glass

    static Style analyze(List<Bitmap> samples) {
        Style s = new Style();
        if (samples.isEmpty()) return s;
        long r = 0, g = 0, b = 0, n = 0;
        float corners = 0;
        for (Bitmap icon : samples) {
            for (int y = 0; y < SIZE; y += 6) {
                for (int x = 0; x < SIZE; x += 6) {
                    int c = icon.getPixel(x, y);
                    if (Color.alpha(c) < 200) continue;
                    r += Color.red(c);
                    g += Color.green(c);
                    b += Color.blue(c);
                    n++;
                }
            }
            corners += cornerOf(icon);
        }
        if (n > 0) s.background = Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
        s.corner = corners / samples.size();
        return s;
    }

    /** Оценивает скругление по пустому месту на диагонали от угла видимой области. */
    private static float cornerOf(Bitmap b) {
        int left = SIZE, top = SIZE, right = 0;
        for (int y = 0; y < SIZE; y += 2) {
            for (int x = 0; x < SIZE; x += 2) {
                if (Color.alpha(b.getPixel(x, y)) < 128) continue;
                left = Math.min(left, x);
                top = Math.min(top, y);
                right = Math.max(right, x);
            }
        }
        int width = right - left;
        if (width <= 0) return 0.25f;
        int d = 0;
        while (left + d < SIZE - 1 && top + d < SIZE - 1
                && Color.alpha(b.getPixel(left + d, top + d)) < 128) d++;
        // для скругления радиуса R отступ по диагонали равен R * (1 - 1/√2)
        return Math.min(0.5f, d / 0.2929f / width);
    }

    /** Плитка в стиле набора со значком исходного приложения. */
    Bitmap generate(Bitmap original) {
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setColor(background);
        c.drawRoundRect(tile(), radius(), radius(), p);
        float pad = SIZE * (1 - glyph) / 2;
        c.drawBitmap(original, null, new RectF(pad, pad, SIZE - pad, SIZE - pad), p);
        return out;
    }

    /** Накладывает «жидкое стекло»: прозрачность, блик и светлую кромку. */
    Bitmap finish(Bitmap icon) {
        if (glass <= 0) return icon;
        Bitmap out = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(out);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        p.setAlpha((int) (255 - 90 * glass));
        c.drawBitmap(icon, 0, 0, p);

        p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_ATOP));
        p.setShader(new LinearGradient(0, 0, SIZE * 0.4f, SIZE * 0.7f,
                Color.argb((int) (170 * glass), 255, 255, 255), 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRect(0, 0, SIZE, SIZE, p);

        p = new Paint(Paint.ANTI_ALIAS_FLAG);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(SIZE * 0.025f);
        p.setShader(new LinearGradient(0, 0, SIZE, SIZE,
                new int[]{Color.argb((int) (230 * glass), 255, 255, 255), 0x00FFFFFF,
                        Color.argb((int) (150 * glass), 255, 255, 255)},
                null, Shader.TileMode.CLAMP));
        c.drawRoundRect(tile(), radius(), radius(), p);
        return out;
    }

    private RectF tile() {
        return new RectF(SIZE * 0.04f, SIZE * 0.04f, SIZE * 0.96f, SIZE * 0.96f);
    }

    private float radius() {
        return SIZE * 0.92f * corner;
    }
}
