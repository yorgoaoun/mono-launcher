package com.mono.launcher;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;

/** Drawn music button: previous, play, pause or next. */
class Control extends View {
    static final int PREVIOUS = 0, PLAY = 1, PAUSE = 2, NEXT = 3;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private int kind;

    Control(Context c, int k) {
        super(c);
        kind = k;
        paint.setColor(0xFFFFFFFF);
    }

    void set(int k) {
        kind = k;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float u = getResources().getDisplayMetrics().density;
        canvas.translate(getWidth() / 2f, getHeight() / 2f);
        canvas.scale(u, u);
        if (kind == PAUSE) {
            canvas.drawRect(-6, -8, -2, 8, paint);
            canvas.drawRect(2, -8, 6, 8, paint);
            return;
        }
        if (kind == PREVIOUS) canvas.scale(-1, 1);
        Path triangle = new Path();
        triangle.moveTo(-6, -8);
        triangle.lineTo(6, 0);
        triangle.lineTo(-6, 8);
        triangle.close();
        canvas.drawPath(triangle, paint);
        if (kind != PLAY) canvas.drawRect(6, -8, 8.5f, 8, paint);
    }
}
