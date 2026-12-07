package com.sam.ruleroverlay;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class TouchAimAccessibilityService extends AccessibilityService {

    private static TouchAimAccessibilityService instance;
    private float lastX = -1f;
    private float lastY = -1f;

    public static TouchAimAccessibilityService getInstance() {
        return instance;
    }

    @Override
    public void onServiceConnected() {
        super.onServiceConnected();
        instance = this;
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || FloatingRulerService.getInstance() == null) return;

        int type = event.getEventType();
        if (type == AccessibilityEvent.TYPE_TOUCH_INTERACTION_START) {
            lastX = -1f;
            lastY = -1f;
        } else if (type == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
            float dx = event.getScrollDeltaX();
            float dy = event.getScrollDeltaY();
            if (Math.hypot(dx, dy) > 2f) {
                // عكس اتجاه السحب ليكون التصويب للأمام
                FloatingRulerService.getInstance().updateAimFromDrag(-dx, -dy);
            }
        }
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        instance = null;
    }
}
