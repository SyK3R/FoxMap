package com.syker.foxmap.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import com.syker.foxmap.input.InputInjector
import com.syker.foxmap.mapping.GameProfileStore
import com.syker.foxmap.mapping.KeyToTouchEngine

class KeyCaptureAccessibilityService : AccessibilityService() {

    private val engine by lazy {
        InputInjector.onStatus = { Toast.makeText(this, it, Toast.LENGTH_SHORT).show() }
        KeyToTouchEngine(applicationInfo.nativeLibraryDir + "/libmousegrab.so") {
            resources.displayMetrics.let { it.widthPixels to it.heightPixels }
        }
    }
    private var overlay: MapperOverlay? = null
    private var cursor: CursorOverlay? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        overlay = MapperOverlay(this) { profile -> engine.setProfile(profile) }
        InputInjector.connect()
        cursor = CursorOverlay(this) { x, y -> overlay?.isOnBubble(x, y) == true }.also { it.start() }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val ui = overlay ?: return false
        if (ui.isEditing) return ui.onKey(event)
        if (isTyping()) {
            engine.onTyping()
            return false
        }
        return engine.onKey(event)
    }

    private fun isTyping() = findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.isEditable == true

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        if (pkg == applicationContext.packageName) return

        // Só troca de perfil quando abre uma tela de verdade (ignora popups, teclado, volume...)
        try {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
        } catch (_: Exception) {
            return
        }

        val ui = overlay ?: return
        if (ui.profile?.packageName == pkg) return
        val profile = GameProfileStore.findByPackage(applicationContext, pkg)
        engine.setProfile(profile)
        ui.show(profile)
    }

    override fun onInterrupt() {
        engine.releaseAll()
    }

    override fun onUnbind(intent: Intent?): Boolean {
        engine.releaseAll()
        overlay?.show(null)
        overlay = null
        cursor?.stop()
        cursor = null
        InputInjector.disconnect()
        return super.onUnbind(intent)
    }
}
