package com.mono.launcher;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/** A–Z strip on the right that bends into a wave around the finger. */
class Alphabet extends View {
    interface Listener { void onLetter(String letter); } // null = home

    private static final String LETTERS = "★#ABCDEFGHIJKLMNOPQRSTUVWXYZ";
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Listener listener;
    private final float dp;
    private ValueAnimator animator;
    private float wave; // 0 = straight, 1 = fully bent
    private float finger;
    private int selected = -1;

    Alphabet(Context c, Listener l) {
        super(c);
        listener = l;
        dp = c.getResources().getDisplayMetrics().density;
        paint.setTextAlign(Paint.Align.CENTER);
    }

    @Override protected void onDraw(Canvas canvas) {
        float step = getHeight() / (float) LETTERS.length();
        float x = getWidth() - 18 * dp;
        for (int i = 0; i < LETTERS.length(); i++) {
            float y = step * i + step / 2;
            float d = (y - finger) / (step * 2.6f);
            float pull = wave * (float) Math.exp(-d * d);
            paint.setTextSize((11 + 9 * pull) * dp);
            paint.setColor(i == selected && wave > 0 ? 0xFFFFFFFF : 0xFFBBBBBB);
            canvas.drawText(LETTERS.substring(i, i + 1), x - 62 * dp * pull, y + 4 * dp, paint);
        }
        if (wave > 0 && selected >= 0) {
            float cx = getWidth() - 122 * dp;
            float cy = Math.max(28 * dp, Math.min(getHeight() - 28 * dp, finger));
            paint.setColor(0xFFFFFFFF);
            canvas.drawCircle(cx, cy, 26 * dp * wave, paint);
            paint.setColor(0xFF000000);
            paint.setTextSize(24 * dp * wave);
            canvas.drawText(LETTERS.substring(selected, selected + 1), cx, cy + 8 * dp * wave, paint);
        }
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            // only the right edge starts the wave, the rest scrolls the list
            if (e.getX() < getWidth() - 40 * dp) return false;
            getParent().requestDisallowInterceptTouchEvent(true);
            selected = -1;
            bend(1);
        }
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            finger = e.getY();
            int i = (int) (finger / getHeight() * LETTERS.length());
            i = Math.max(0, Math.min(LETTERS.length() - 1, i));
            if (i != selected) {
                selected = i;
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
                listener.onLetter(i == 0 ? null : LETTERS.substring(i, i + 1));
            }
            invalidate();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            bend(0);
        }
        return true;
    }

    private void bend(float to) {
        if (animator != null) animator.cancel();
        animator = ValueAnimator.ofFloat(wave, to);
        animator.setDuration(to > 0 ? 160 : 320);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(a -> {
            wave = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }
}
