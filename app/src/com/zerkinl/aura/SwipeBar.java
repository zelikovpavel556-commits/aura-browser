package com.zerkinl.aura;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

/** Панель, которую можно смахнуть вбок: переключение вкладок. */
public class SwipeBar extends LinearLayout {

    public interface Listener {
        boolean canSwipe();

        /** -1 — назад (вправо), +1 — вперёд (влево). */
        void onSwipe(int direction);
    }

    private final Listener listener;
    private final int slop;
    private float downX;
    private float downY;
    private boolean horizontal;
    private boolean locked;

    public SwipeBar(Context c, Listener l) {
        super(c);
        listener = l;
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent e) {
        if (listener == null || !listener.canSwipe()) {
            locked = true;
            horizontal = false;
            return false;
        }
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = e.getX();
                downY = e.getY();
                horizontal = false;
                locked = false;
                break;
            case MotionEvent.ACTION_MOVE: {
                if (locked) break;
                float dx = e.getX() - downX;
                float dy = e.getY() - downY;
                if (Math.abs(dx) > slop * 1.5f && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                    horizontal = true;
                    locked = true;
                    return true;
                }
                if (Math.abs(dy) > slop * 1.5f) locked = true;
                break;
            }
            case MotionEvent.ACTION_POINTER_DOWN:
                locked = true;
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_MOVE:
                return horizontal;
            case MotionEvent.ACTION_UP:
                if (horizontal) {
                    float dx = e.getX() - downX;
                    if (Math.abs(dx) > U.dpf(46)) {
                        listener.onSwipe(dx < 0 ? 1 : -1);
                    }
                }
                horizontal = false;
                return true;
            case MotionEvent.ACTION_CANCEL:
                horizontal = false;
                return true;
            default:
                return true;
        }
    }
}
