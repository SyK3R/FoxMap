package com.syker.foxmap.service

import android.accessibilityservice.AccessibilityService
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.syker.foxmap.mapping.KeyToTouchEngine
import com.syker.foxmap.mapping.MappingProfile

/**
 * Único ponto do app com permissão real de "ver" as teclas físicas antes
 * de qualquer outro app. Funciona porque declaramos
 * android:canRequestFilterKeyEvents="true" no XML de config do serviço de
 * acessibilidade (res/xml/accessibility_service_config.xml) e setamos a
 * flag FLAG_REQUEST_FILTER_KEY_EVENTS em onServiceConnected.
 *
 * Retornar `true` em onKeyEvent "consome" a tecla (o app em primeiro
 * plano - o jogo - nunca a recebe); retornar `false` deixa passar normal.
 */
class KeyCaptureAccessibilityService : AccessibilityService() {

    private lateinit var engine: KeyToTouchEngine

    override fun onServiceConnected() {
        super.onServiceConnected()
        val flags = serviceInfo
        flags.flags = flags.flags or
            android.accessibilityservice.AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS
        serviceInfo = flags

        engine = KeyToTouchEngine(MappingProfile.load(applicationContext))
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!::engine.isInitialized) return false
        return when (event.action) {
            KeyEvent.ACTION_DOWN -> engine.onKeyDown(event.keyCode)
            KeyEvent.ACTION_UP -> engine.onKeyUp(event.keyCode)
            else -> false
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Não usamos eventos de acessibilidade de UI, só a interceptação de
        // teclas acima — mantido vazio de propósito.
    }

    override fun onInterrupt() {
        if (::engine.isInitialized) engine.releaseAll()
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        if (::engine.isInitialized) engine.releaseAll()
        return super.onUnbind(intent)
    }
}
