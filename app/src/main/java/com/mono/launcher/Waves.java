package com.mono.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** Black and white backgrounds that drift as you scroll. */
class Waves extends View {
    static final String[] STYLES = {"Waves", "Plain black", "Dots", "Rings"};
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float dp;
    private int style;
    private float scrolled;
    private float intro = 1;
    private ValueAnimator animator;

    Waves(Context c) {
        super(c);
        dp = c.getResources().getDisplayMetrics().density;
    }

    void setStyle(int s) {
        style = s;
        play();
    }

    void setShift(float y) {
        scrolled = y;
        invalidate();
    }

    /** Short settle-in movement each time you come home. */
    void play() {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(0, 1);
        animator.setDuration(900);
        animator.setInterpolator(new DecelerateInterpolator(2));
        animator.addUpdateListener(a -> {
            intro = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    @Override protected void onDraw(Canvas canvas) {
        float w = getWidth(), h = getHeight();
        canvas.drawColor(0xFF000000);
        paint.setStyle(Paint.Style.FILL);
        float shift = (float) Math.sin(scrolled / 600f) + (1 - intro);
        if (style == 0) {
            waves(canvas, w, h, shift);
        } else if (style == 2) {
            float gap = 28 * dp;
            float move = (scrolled * .25f + (1 - intro) * 80 * dp) % gap;
            for (float y = -move; y < h + gap; y += gap) {
                for (float x = gap / 2; x < w; x += gap) {
                    float wave = (float) Math.sin((x + y + scrolled) / (90 * dp));
                    paint.setColor(0xFFFFFFFF);
                    paint.setAlpha((int) (intro * (26 + 30 * Math.max(0, wave))));
                    canvas.drawCircle(x, y, (1.1f + .7f * Math.max(0, wave)) * dp, paint);
                }
            }
        } else if (style == 3) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(dp);
            paint.setColor(0xFFFFFFFF);
            float gap = 56 * dp;
            float move = (scrolled * .3f) % gap;
            for (int i = 0; i < 14; i++) {
                float r = (i * gap + move) * (.6f + .4f * intro);
                paint.setAlpha((int) (intro * Math.max(0, 48 - i * 3)));
                canvas.drawCircle(w, h * .22f, r, paint);
            }
        }
    }

    private void waves(Canvas canvas, float w, float h, float shift) {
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
