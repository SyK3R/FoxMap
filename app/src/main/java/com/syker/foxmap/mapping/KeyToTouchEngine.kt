package com.syker.foxmap.mapping

import android.view.KeyEvent
import com.syker.foxmap.input.InputInjector

class KeyToTouchEngine(private val helper: String) {

    private var profile: GameProfile? = null
    private val buttons = mutableMapOf<Int, Int>() // tecla -> id do dedo
    private val directions = mutableSetOf<Int>()
    private var stickDown = false
    var paused = false
        private set
    private var aiming = false // mouse preso na mira

    fun setProfile(newProfile: GameProfile?) {
        releaseAll()
        paused = false
        profile = newProfile
    }

    fun onKey(event: KeyEvent): Boolean {
        val mappings = profile?.mappings ?: return false
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN

        if (paused) {
            // solta o que ainda estava apertado; o resto vai direto para o chat
            if (!down) buttons.remove(key)?.let {
                InputInjector.touchUp(it)
                return true
            }
            if (down && (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER ||
                    key == KeyEvent.KEYCODE_ESCAPE)
            ) {
                paused = false
                if (aiming) startAim()
            }
            return false
        }

        // tecla da câmera (padrão `) alterna entre cursor e mira
        if (mappings.any { it.radius < 0 && it.keyCode == key }) {
            if (down && event.repeatCount == 0) {
                aiming = !aiming
                if (aiming) startAim() else InputInjector.aimStop()
            }
            return true
        }

        val stick = mappings.firstOrNull { it.radius > 0 }
        if (stick != null && key in WASD) {
            val changed = if (down) directions.add(key) else directions.remove(key)
            if (changed) moveStick(stick)
            return true
        }

        val mapping = mappings.firstOrNull { it.radius == 0 && it.keyCode == key } ?: return false
        if (down) {
            if (key !in buttons) {
                val id = (1..9).firstOrNull { it !in buttons.values } ?: return true
                buttons[key] = id
                InputInjector.touchDown(id, mapping.x, mapping.y)
                if (mapping.chat) {
                    // solta o analógico antes de digitar
                    directions.clear()
                    if (stickDown) InputInjector.touchUp(0)
                    stickDown = false
                    paused = true
                    InputInjector.aimStop()
                }
            }
        } else {
            buttons.remove(key)?.let { InputInjector.touchUp(it) }
        }
        return true
    }

    private fun startAim() {
        val camera = profile?.mappings?.firstOrNull { it.radius < 0 } ?: return
        InputInjector.aimStart(helper, camera.x, camera.y, -camera.radius)
    }

    private fun moveStick(stick: KeyMapping) {
        if (directions.isEmpty()) {
            if (stickDown) InputInjector.touchUp(0)
            stickDown = false
            return
        }
        var dx = 0
        var dy = 0
        if (KeyEvent.KEYCODE_A in directions) dx -= 1
        if (KeyEvent.KEYCODE_D in directions) dx += 1
        if (KeyEvent.KEYCODE_W in directions) dy -= 1
        if (KeyEvent.KEYCODE_S in directions) dy += 1
        val length = if (dx != 0 && dy != 0) 0.707f else 1f
        if (!stickDown) InputInjector.touchDown(0, stick.x, stick.y)
        stickDown = true
        InputInjector.touchMove(
            0,
            stick.x + (dx * stick.radius * length).toInt(),
            stick.y + (dy * stick.radius * length).toInt()
        )
    }

    fun releaseAll() {
        aiming = false
        InputInjector.aimStop()
        buttons.values.forEach { InputInjector.touchUp(it) }
        buttons.clear()
        directions.clear()
        if (stickDown) InputInjector.touchUp(0)
        stickDown = false
    }

    private companion object {
        val WASD = setOf(KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_D)
    }
}
