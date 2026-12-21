package com.syker.foxmap.mapping

import com.syker.foxmap.input.InputInjector

class KeyToTouchEngine {

    private var profile: GameProfile? = null
    private val pressedKeys = mutableSetOf<Int>()

    fun setProfile(newProfile: GameProfile?) {
        releaseAll()
        profile = newProfile
    }

    fun onKeyDown(keyCode: Int): Boolean {
        val mapping = profile?.findByKeyCode(keyCode) ?: return false
        if (!pressedKeys.add(keyCode)) return true

        if (mapping.hold) {
            InputInjector.touchDown(mapping.keyCode, mapping.x, mapping.y)
        } else {
            InputInjector.tap(mapping.x, mapping.y)
        }
        return true
    }

    fun onKeyUp(keyCode: Int): Boolean {
        val mapping = profile?.findByKeyCode(keyCode) ?: return false
        pressedKeys.remove(keyCode)

        if (mapping.hold) {
            InputInjector.touchUp(mapping.keyCode)
        }
        return true
    }

    fun releaseAll() {
        pressedKeys.toList().forEach { keyCode ->
            profile?.findByKeyCode(keyCode)?.let { m ->
                if (m.hold) InputInjector.touchUp(m.keyCode)
            }
        }
        pressedKeys.clear()
    }
}
