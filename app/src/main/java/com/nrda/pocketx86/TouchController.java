package com.nrda.pocketx86;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * Overlay de controles virtuais (estilo Game Hub / Winlator).
 * Stick analogico esquerdo + 4 botoes A/B/X/Y.
 * A injecao real no Wine depende do runtime estar ativo.
 */
public class TouchController {

    public boolean enabled = false;
    public float opacity = 0.65f;

    public static final int KEY_UP = 0x01;
    public static final int KEY_DOWN = 0x02;
    public static final int KEY_LEFT = 0x04;
    public static final int KEY_RIGHT = 0x08;
    public static final int KEY_A = 0x10;
    public static final int KEY_B = 0x20;
    public static final int KEY_X = 0x40;
    public static final int KEY_Y = 0x80;

    private int pressedMask = 0;
    private OverlayView overlay;

    public interface Listener {
        void onKeysChanged(int mask);
    }

    private Listener listener;

    public void setListener(Listener listener) {
        this.listener = listener;
    }

    public int getPressedMask() {
        return pressedMask;
    }

    public String describe() {
        if (!enabled) return "Controles touch: desativados";
        return "Controles touch: ativos (opacidade " + (int) (opacity * 100) + "%)";
    }

    public void attach(Context context, ViewGroup root) {
        if (overlay != null) return;
        overlay = new OverlayView(context);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        root.addView(overlay, lp);
        enabled = true;
    }

    public void detach(ViewGroup root) {
        if (overlay != null && root != null) {
            root.removeView(overlay);
            overlay = null;
        }
        enabled = false;
        pressedMask = 0;
    }

    private void updateMask(int mask) {
        if (mask != pressedMask) {
            pressedMask = mask;
            if (listener != null) listener.onKeysChanged(mask);
        }
    }

    private class OverlayView extends View {

        private final Paint stickBasePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stickKnobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint buttonPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint buttonActivePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

        private float stickCx, stickCy, stickRadius;
        private float knobX, knobY;
        private int stickPointerId = -1;

        private final RectF[] buttons = new RectF[4];
        private final String[] buttonLabels = {"Y", "B", "A", "X"};
        private final int[] buttonKeys = {KEY_Y, KEY_B, KEY_A, KEY_X};

        public OverlayView(Context context) {
            super(context);
            setWillNotDraw(false);
            int alpha = (int) (opacity * 255);
            stickBasePaint.setColor((alpha << 24) | 0x00445566);
            stickBasePaint.setStyle(Paint.Style.FILL);
            stickKnobPaint.setColor((alpha << 24) | 0x00AABBCC);
            stickKnobPaint.setStyle(Paint.Style.FILL);
            buttonPaint.setColor((alpha << 24) | 0x00334455);
            buttonPaint.setStyle(Paint.Style.FILL);
            buttonActivePaint.setColor((alpha << 24) | 0x0063D5C7);
            buttonActivePaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTextSize(36f);
        }

        @Override
        protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            stickRadius = Math.min(w, h) * 0.12f;
            stickCx = stickRadius + 40;
            stickCy = h - stickRadius - 40;
            knobX = stickCx;
            knobY = stickCy;

            float br = Math.min(w, h) * 0.07f;
            float bx = w - br * 3.2f;
            float by = h - br * 3.2f;
            buttons[0] = new RectF(bx - br, by - br * 2.4f - br, bx + br, by - br * 2.4f + br);
            buttons[1] = new RectF(bx + br * 1.2f - br, by - br, bx + br * 1.2f + br, by + br);
            buttons[2] = new RectF(bx - br, by + br * 1.2f - br, bx + br, by + br * 1.2f + br);
            buttons[3] = new RectF(bx - br * 2.4f - br, by - br, bx - br * 2.4f + br, by + br);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawCircle(stickCx, stickCy, stickRadius, stickBasePaint);
            canvas.drawCircle(knobX, knobY, stickRadius * 0.4f, stickKnobPaint);
            for (int i = 0; i < 4; i++) {
                boolean active = (pressedMask & buttonKeys[i]) != 0;
                canvas.drawOval(buttons[i], active ? buttonActivePaint : buttonPaint);
                float cx = buttons[i].centerX();
                float cy = buttons[i].centerY() - (textPaint.descent() + textPaint.ascent()) / 2;
                canvas.drawText(buttonLabels[i], cx, cy, textPaint);
            }
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            int index = event.getActionIndex();
            int id = event.getPointerId(index);
            float x = event.getX(index);
            float y = event.getY(index);
            int mask = pressedMask;

            switch (action) {
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_POINTER_DOWN:
                    if (dist(x, y, stickCx, stickCy) <= stickRadius * 1.3f && stickPointerId < 0) {
                        stickPointerId = id;
                        updateStick(x, y);
                        mask = applyStickToMask(mask);
                    } else {
                        for (int i = 0; i < 4; i++) {
                            if (buttons[i].contains(x, y)) mask |= buttonKeys[i];
                        }
                    }
                    break;
                case MotionEvent.ACTION_MOVE:
                    for (int p = 0; p < event.getPointerCount(); p++) {
                        if (event.getPointerId(p) == stickPointerId) {
                            updateStick(event.getX(p), event.getY(p));
                            mask = applyStickToMask(mask);
                        }
                    }
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_POINTER_UP:
                case MotionEvent.ACTION_CANCEL:
                    if (id == stickPointerId) {
                        stickPointerId = -1;
                        knobX = stickCx;
                        knobY = stickCy;
                        mask &= ~(KEY_UP | KEY_DOWN | KEY_LEFT | KEY_RIGHT);
                    }
                    for (int i = 0; i < 4; i++) {
                        if (buttons[i].contains(x, y)) mask &= ~buttonKeys[i];
                    }
                    break;
            }
            updateMask(mask);
            invalidate();
            return true;
        }

        private void updateStick(float x, float y) {
            float dx = x - stickCx;
            float dy = y - stickCy;
            float d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > stickRadius) {
                dx = dx / d * stickRadius;
                dy = dy / d * stickRadius;
            }
            knobX = stickCx + dx;
            knobY = stickCy + dy;
        }

        private int applyStickToMask(int mask) {
            mask &= ~(KEY_UP | KEY_DOWN | KEY_LEFT | KEY_RIGHT);
            float dx = knobX - stickCx;
            float dy = knobY - stickCy;
            float dead = stickRadius * 0.25f;
            if (Math.abs(dx) > dead) {
                if (dx < 0) mask |= KEY_LEFT; else mask |= KEY_RIGHT;
            }
            if (Math.abs(dy) > dead) {
                if (dy < 0) mask |= KEY_UP; else mask |= KEY_DOWN;
            }
            return mask;
        }

        private float dist(float x1, float y1, float x2, float y2) {
            float dx = x1 - x2, dy = y1 - y2;
            return (float) Math.sqrt(dx * dx + dy * dy);
        }
    }
}
