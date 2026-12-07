package com.sam.ruleroverlay;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

public class TouchAimAccessibilityService extends AccessibilityService {

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // الخدمة تبقى مفعلة كـ AccessibilityService بدون استدعاء دوال غير موجودة في FloatingRulerService
    }

    @Override
    public void onInterrupt() {
    }
}
