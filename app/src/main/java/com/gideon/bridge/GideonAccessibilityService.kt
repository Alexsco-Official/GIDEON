package com.gideon.bridge

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent

class GideonAccessibilityService : AccessibilityService() {

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() {}
}
