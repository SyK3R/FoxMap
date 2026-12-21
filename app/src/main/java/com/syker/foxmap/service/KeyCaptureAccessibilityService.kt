package com.syker.foxmap.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.syker.foxmap.input.InputInjector
import com.syker.foxmap.mapping.ActiveGameState
import com.syker.foxmap.mapping.GameProfileStore
import com.syker.foxmap.mapping.KeyToTouchEngine

class KeyCaptureAccessibilityService : AccessibilityService() {

    private val engine = KeyToTouchEngine()
    private var currentPackage: String? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        val info = serviceInfo
        info.flags = info.flags or
            android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = info

        InputInjector.connect()
        startForegroundService(Intent(this, OverlayButtonService::class.java))
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> engine.onKeyDown(event.keyCode)
            KeyEvent.ACTION_UP -> engine.onKeyUp(event.keyCode)
            else -> false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val packageName = event.packageName?.toString() ?: return
        if (packageName == applicationContext.packageName || packageName == "com.android.systemui") return
        if (packageName == currentPackage) return
        currentPackage = packageName

        val profile = GameProfileStore.findByPackage(applicationContext, packageName)
        engine.setProfile(profile)
        ActiveGameState.set(profile)
    }

    override fun onInterrupt() {
        engine.releaseAll()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        engine.releaseAll()
        ActiveGameState.set(null)
        InputInjector.disconnect()
        return super.onUnbind(intent)
    }
}
