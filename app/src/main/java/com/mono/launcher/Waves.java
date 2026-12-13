package com.mono.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Black background with soft grey waves. */
class Waves extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private float shift;

    Waves(Context c) { super(c); }

    void setShift(float scrolled) {
        shift = (float) Math.sin(scrolled / 600f);
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        canvas.drawColor(0xFF000000);
        canvas.save();
        canvas.translate(0, shift * h * .05f);
        canvas.scale(1.2f, 1.2f, w / 2, h / 2);
        Path a = new Path();
        a.moveTo(0, 0);
        a.lineTo(w, 0);
        a.lineTo(w, h * .12f);
        a.cubicTo(w * .80f, h * .30f, w * .95f, h * .42f, w * .55f, h * .43f);
        a.cubicTo(w * .15f, h * .44f, w * .25f, h * .62f, 0, h * .66f);
        a.close();
        paint.setColor(0xFF121212);
        canvas.drawPath(a, paint);
        canvas.restore();
        canvas.save();
        canvas.translate(shift * w * .10f, -shift * h * .09f);
        canvas.scale(1.25f, 1.25f, w / 2, h / 2);
        Path b = new Path();
        b.moveTo(w, h * .40f);
        b.cubicTo(w * .92f, h * .62f, w * .68f, h * .52f, w * .64f, h * .72f);
        b.cubicTo(w * .60f, h * .98f, w * .28f, h * .70f, 0, h * .80f);
        b.lineTo(0, h);
        b.lineTo(w, h);
        b.close();
        paint.setColor(0xFF1C1C1C);
        canvas.drawPath(b, paint);
        canvas.restore();
    }
}
