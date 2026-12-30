package com.lumacontrol.cine;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;

/** The cat occupies the transparent space above the sheet. Only its current position is a touch target. */
final class WindowCat extends View {
    private final int edge;
    private final View logo;
    private final CatArt art = new CatArt();
    private long start, lastFrame, petUntil;
    private float cx, unit;
    private boolean hanging;
    private final Paint focus = new Paint(Paint.ANTI_ALIAS_FLAG);

    WindowCat(Context c, int edge, View logo) {
        super(c);
        this.edge = edge;
        this.logo = logo;
        setContentDescription("Una gatica juega en el borde de la ventana");
        setFocusable(true);
        setOnClickListener(v -> {
            petUntil = SystemClock.uptimeMillis() + 1550;
            invalidate();
        });
        focus.setColor(0xffff8494);
        focus.setStyle(Paint.Style.STROKE);
        focus.setStrokeWidth(Ui.dp(c, 2));
    }

    @Override public void onInitializeAccessibilityNodeInfo(AccessibilityNodeInfo info) {
        super.onInitializeAccessibilityNodeInfo(info);
        info.setClassName(Button.class.getName());
        info.addAction(new AccessibilityNodeInfo.AccessibilityAction(AccessibilityNodeInfo.ACTION_CLICK, "Acariciar a la gatica"));
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
            float range = Math.max(Ui.dp(getContext(), 24), 25 * unit);
            if (Math.abs(e.getX() - cx) > range || e.getY() < edge - (hanging ? range : 59 * unit)
                    || e.getY() > edge + (hanging ? range : 0)) return false;
        }
        return super.onTouchEvent(e);
    }

    @Override public void onWindowFocusChanged(boolean focused) {
        super.onWindowFocusChanged(focused);
        lastFrame = 0;
        if (focused) invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        if (getWidth() == 0) return;
        long now = SystemClock.uptimeMillis();
        boolean quiet = !Fx.moves();
        boolean running = !quiet && isShown() && hasWindowFocus();
        if (running && lastFrame != 0) start = (start + now - lastFrame) % CatArt.CYCLE_MS;
        lastFrame = running ? now : 0;
        int frame = quiet ? 0 : (int) (start * CatArt.FRAMES / CatArt.CYCLE_MS);
        int f = CatArt.actionFrame(frame);
        int pixel = Math.max(1, Math.min(Math.round(2.65f * getResources().getDisplayMetrics().density),
                Math.min(edge / 59, getWidth() / 64)));
        int advance = Math.round((getWidth() / (float) pixel - 64) * CatArt.position(f));
        // During the swing, shrink into the actual margin beside the wordmark.
        float hang = CatArt.ease(f, 124, 143) - CatArt.ease(f, 193, 209);
        // The hanging sprite is at most 26 pixels tall below the edge. If the side
        // margin is narrow, use the headroom above the logo instead.
        int beside = (getWidth() - logo.getWidth()) / 84;
        int above = Math.max(0, logo.getTop() - 1) / 27;
        int safe = Math.max(1, Math.min(pixel, Math.max(above, beside)));
        unit = pixel + (safe - pixel) * hang;
        float x = (32 + advance) * pixel;
        cx = Math.round(x + (getWidth() - 16 * unit - x) * hang);
        hanging = f >= 132 && f <= 205;
        canvas.save();
        canvas.translate(cx, edge);
        canvas.scale(unit, unit);
        art.draw(canvas, f, now < petUntil, quiet, advance, (getWidth() - cx) / unit);
        canvas.restore();
        if (isFocused()) {
            float r = Math.max(22 * unit, Ui.dp(getContext(), 14));
            canvas.drawCircle(cx, edge - (hanging ? 0 : 19 * unit), r, focus);
        }
        if (running) {
            long next = ((frame + 1L) * CatArt.CYCLE_MS + CatArt.FRAMES - 1) / CatArt.FRAMES;
            postInvalidateDelayed(Math.max(1, next - start));
        } else if (now < petUntil) postInvalidateDelayed(petUntil - now);
    }
}
