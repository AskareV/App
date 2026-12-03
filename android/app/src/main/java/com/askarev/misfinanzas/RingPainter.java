package com.askarev.misfinanzas;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;

/** Dibuja el anillo del widget cuadrado, con el texto en el centro, en una imagen de size × size. */
final class RingPainter {

    // Los colores del icono de la app y de la tarjeta «Para gastar»
    static final int YELLOW = 0xFFE9B949;
    static final int GREEN_RING = 0xFF5CC98A;
    static final int GREEN_TEXT = 0xFF6FCF8A;
    static final int RED = 0xFFF07070;
    static final int TRACK = 0xFF2E2E2E;
    static final int TEXT = 0xFFF0EDE8;
    static final int TEXT2 = 0xFF8A8682;

    private RingPainter() {}

    static Bitmap paint(RingFace face, int size) {
        Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
        draw(new Canvas(bitmap), face, size);
        return bitmap;
    }

    static void draw(Canvas canvas, RingFace face, float size) {
        float stroke = size * 0.085f;
        float radius = size / 2f - stroke / 2f - size * 0.01f;
        float c = size / 2f;
        RectF oval = new RectF(c - radius, c - radius, c + radius, c + radius);

        Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        ring.setStyle(Paint.Style.STROKE);
        ring.setStrokeWidth(stroke);
        ring.setStrokeCap(Paint.Cap.ROUND);

        if (face.state == RingFace.OK) {
            // Separación entre tramos, contando lo que asoman los bordes redondeados (como el icono)
            float cap = (float) Math.toDegrees(stroke / 2f / radius);
            float gap = 2 * cap + 5;
            float spent = face.spent * 360, fixed = face.fixed * 360, left = 360 - spent - fixed;
            float[] sweeps = { spent, fixed, left };
            // Lo gastado; más tenue, lo separado para gastos fijos que faltan; lo que queda
            int[] colors = { YELLOW, (YELLOW & 0x00FFFFFF) | 0x70000000, GREEN_RING };
            int shown = 0;
            for (float sweep : sweeps) if (sweep > 0.5f) shown++;
            float start = -90;
            for (int i = 0; i < sweeps.length; i++) {
                float sweep = sweeps[i];
                if (sweep <= 0.5f) continue;
                ring.setColor(colors[i]);
                if (shown == 1) {
                    canvas.drawArc(oval, 0, 360, false, ring);
                } else {
                    // Un tramo muy corto se ve como un punto
                    canvas.drawArc(oval, start + gap / 2, Math.max(0.1f, sweep - gap), false, ring);
                }
                start += sweep;
            }
        } else {
            ring.setColor(face.state == RingFace.OVER ? RED : TRACK);
            canvas.drawArc(oval, 0, 360, false, ring);
        }

        // Texto del centro, que entre dentro del anillo
        float inner = (radius - stroke / 2f) * 2 * 0.82f;
        Paint small = text(size * 0.095f, false, TEXT2);
        if (face.state == RingFace.INFO) {
            Paint msg = text(size * 0.1f, true, TEXT2);
            String[] lines = face.amount.split("\n");
            for (String line : lines) fit(msg, line, inner);
            float lineH = msg.getTextSize() * 1.2f;
            float y = c - lineH * (lines.length - 1) / 2f;
            for (String line : lines) {
                canvas.drawText(line, c, y - (msg.ascent() + msg.descent()) / 2f, msg);
                y += lineH;
            }
            return;
        }
        Paint big = text(size * 0.17f, true, face.state == RingFace.OVER ? RED : GREEN_TEXT);
        fit(big, face.amount, inner);
        fit(small, face.label, inner * 0.9f);
        fit(small, face.sub, inner * 0.9f);
        float gapY = size * 0.035f;
        float smallH = small.descent() - small.ascent();
        float bigH = big.descent() - big.ascent() * 0.85f;
        float total = smallH + gapY + bigH + gapY + smallH;
        float top = c - total / 2f;
        canvas.drawText(face.label, c, top - small.ascent(), small);
        top += smallH + gapY;
        canvas.drawText(face.amount, c, top - big.ascent() * 0.85f, big);
        top += bigH + gapY;
        canvas.drawText(face.sub, c, top - small.ascent(), small);
    }

    private static Paint text(float px, boolean bold, int color) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTextAlign(Paint.Align.CENTER);
        p.setTextSize(px);
        p.setColor(color);
        p.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", bold ? Typeface.BOLD : Typeface.NORMAL));
        return p;
    }

    /** Achica la letra hasta que el texto entre en width. */
    private static void fit(Paint p, String text, float width) {
        float w = p.measureText(text);
        if (w > width && w > 0) p.setTextSize(p.getTextSize() * width / w);
    }
}
