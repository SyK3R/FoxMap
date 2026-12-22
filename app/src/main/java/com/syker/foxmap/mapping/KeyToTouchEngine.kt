package com.syker.foxmap.mapping

import android.view.KeyEvent
import com.syker.foxmap.input.InputInjector

class KeyToTouchEngine(private val helper: String, private val screen: () -> Pair<Int, Int>) {

    private var profile: GameProfile? = null
    private val buttons = mutableMapOf<Int, Int>() // tecla -> id do dedo
    private val directions = mutableSetOf<Int>()
    private var stickDown = false
    private var aiming = false // mouse preso na mira

    fun setProfile(newProfile: GameProfile?) {
        releaseAll()
        profile = newProfile
    }

    fun onKey(event: KeyEvent): Boolean {
        val mappings = profile?.mappings ?: return false
        val key = event.keyCode
        val down = event.action == KeyEvent.ACTION_DOWN

        // segurar Alt esquerdo solta o cursor (menus); ao soltar, volta para a mira
        if (key == KeyEvent.KEYCODE_ALT_LEFT) {
            if (aiming && event.repeatCount == 0) {
                if (down) InputInjector.aimStop() else startAim()
            }
            return true
        }

        val stick = mappings.firstOrNull { it.radius > 0 }
        if (stick != null && key in WASD) {
            // o primeiro passo já prende o mouse na mira
            if (down && !aiming) {
                aiming = true
                startAim()
            }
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
            }
        } else {
            buttons.remove(key)?.let { InputInjector.touchUp(it) }
        }
        return true
    }

    private fun startAim() {
        val camera = profile?.mappings?.firstOrNull { it.radius < 0 }
        val (width, height) = screen()
        // sem câmera salva: arrasta no lado direito da tela
        val x = camera?.x ?: (width * 7 / 10)
        val y = camera?.y ?: (height * 4 / 10)
        val percent = camera?.let { -it.radius } ?: 100
        // o clique esquerdo vira um toque no centro da tela
        InputInjector.aimStart(helper, x, y, percent, width / 2, height / 2)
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

    /** Há um campo de texto aberto: solta tudo, para a tecla só escrever. */
    fun onTyping() {
        if (aiming || stickDown || buttons.isNotEmpty()) releaseAll()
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
