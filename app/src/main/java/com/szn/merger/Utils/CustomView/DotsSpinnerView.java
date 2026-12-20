package com.szn.merger.Utils.CustomView;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;
import android.view.animation.LinearInterpolator;

import com.google.android.material.color.MaterialColors;

public class DotsSpinnerView extends View {

    private static final int DOTS = 8;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ValueAnimator animator;
    private float progress = 0f;

    public DotsSpinnerView(Context context) {
        this(context, null);
    }

    public DotsSpinnerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        paint.setColor(MaterialColors.getColor(context,
                com.google.android.material.R.attr.colorPrimary, Color.GRAY));
    }

    public void setDotColor(int color) {
        paint.setColor(color);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float w = getWidth();
        float h = getHeight();
        float size = Math.min(w, h);
        float cx = w / 2f;
        float cy = h / 2f;

        float dotMax = size * 0.12f;
        float orbit = size / 2f - dotMax - 1f;
        float head = progress * DOTS;
        int baseAlpha = 255;

        for (int i = 0; i < DOTS; i++) {
            float d = head - i;
            d = ((d % DOTS) + DOTS) % DOTS;
            float f = 1f - (d / DOTS);

            double angle = Math.toRadians(i * (360.0 / DOTS) - 90.0);
            float x = cx + (float) Math.cos(angle) * orbit;
            float y = cy + (float) Math.sin(angle) * orbit;

            paint.setAlpha((int) (baseAlpha * (0.2f + 0.8f * f)));
            canvas.drawCircle(x, y, dotMax * (0.4f + 0.6f * f), paint);
        }
    }

    private void start() {
        if (animator != null) return;
        animator = ValueAnimator.ofFloat(0f, 1f);
        animator.setDuration(900);
        animator.setInterpolator(new LinearInterpolator());
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.addUpdateListener(a -> {
            progress = (float) a.getAnimatedValue();
            invalidate();
        });
        animator.start();
    }

    private void stop() {
        if (animator != null) {
            animator.cancel();
            animator = null;
        }
    }

    @Override
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        if (getVisibility() == VISIBLE) start();
    }

    @Override
    protected void onDetachedFromWindow() {
        stop();
        super.onDetachedFromWindow();
    }

    @Override
    protected void onVisibilityChanged(View changedView, int visibility) {
        super.onVisibilityChanged(changedView, visibility);
        if (visibility == VISIBLE && isAttachedToWindow()) start();
        else stop();
    }
}