package de.daubli.feedwatch.view.overlays.falsecolor;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import androidx.annotation.Nullable;

/**
 * The legend of the false color mode: a bar of the bands with their lower levels in IRE, red on top.
 */
public class FalseColorScaleView extends View {

    private final Paint barPaint = new Paint();

    private final Paint linePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final float density;

    private final int touchSlop;

    // where the finger went down, in window coordinates, and the translation at that moment
    private float downX;

    private float downY;

    private float startX;

    private float startY;

    private boolean dragging;

    private boolean keyTonesOnly;

    public FalseColorScaleView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        density = getResources().getDisplayMetrics().density;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        linePaint.setColor(Color.WHITE);
        linePaint.setStrokeWidth(density);
        textPaint.setColor(Color.WHITE);
        textPaint.setTextSize(10f * density);
        textPaint.setFakeBoldText(true);
        textPaint.setTextAlign(Paint.Align.RIGHT);
        textPaint.setShadowLayer(3f * density, 0f, 0f, Color.BLACK);
    }

    /** shows the neutral grays dimmed, as the picture stays as it is there */
    public void setKeyTonesOnly(boolean keyTonesOnly) {
        if (this.keyTonesOnly != keyTonesOnly) {
            this.keyTonesOnly = keyTonesOnly;
            invalidate();
        }
    }

    /** dragging moves the scale within its parent, a tap is a click */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                startX = getTranslationX();
                startY = getTranslationY();
                dragging = false;
                return true;
            case MotionEvent.ACTION_MOVE:
                float dx = event.getRawX() - downX;
                float dy = event.getRawY() - downY;
                dragging |= Math.hypot(dx, dy) > touchSlop;
                if (dragging) {
                    View parent = (View) getParent();
                    setTranslationX(clamp(startX + dx, -getLeft(), parent.getWidth() - getRight()));
                    setTranslationY(clamp(startY + dy, -getTop(), parent.getHeight() - getBottom()));
                }
                return true;
            case MotionEvent.ACTION_UP:
                if (!dragging) {
                    performClick();
                }
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    protected void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        // after a rotation the dragged place could lie outside the screen
        setTranslationX(0f);
        setTranslationY(0f);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float barLeft = getWidth() - 14f * density;
        float barRight = getWidth();
        // room for half a label above and below the bar
        float barTop = 6f * density;
        float barBottom = getHeight() - 6f * density;
        // red gets a slice of its own above 100
        float range = FalseColorTable.MAX_IRE + 8f;

        FalseColorTable.Band[] bands = FalseColorTable.bands();
        for (int i = 0; i < bands.length; i++) {
            float next = i + 1 < bands.length ? bands[i + 1].ire : range;
            float bottom = barBottom - (barBottom - barTop) * bands[i].ire / range;
            float top = barBottom - (barBottom - barTop) * next / range;
            barPaint.setColor(bands[i].color);
            canvas.drawRect(barLeft, top, barRight, bottom, barPaint);
            if (keyTonesOnly && bands[i].neutral) {
                // hatched: nothing is colored here
                barPaint.setColor(0xCC000000);
                canvas.drawRect(barLeft, top, barRight, bottom, barPaint);
                for (float y = bottom; y > top; y -= 5f * density) {
                    canvas.drawLine(barLeft, y, barRight, Math.max(top, y - 5f * density), linePaint);
                }
            }

            canvas.drawLine(barLeft - 4f * density, bottom, barLeft, bottom, linePaint);
            canvas.drawText(Integer.toString(bands[i].ire), barLeft - 6f * density, bottom + 3.5f * density,
                    textPaint);
        }
    }
}
