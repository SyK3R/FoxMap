package com.syker.foxmap.mapping

import com.syker.foxmap.input.InputInjector

/**
 * Núcleo da "fatia vertical" do primeiro marco: recebe eventos de
 * tecla já traduzidos (keyCode + down/up) vindos do
 * KeyCaptureAccessibilityService, consulta o perfil ativo e decide se
 * dispara um tap ou um touchDown/touchUp contínuo.
 *
 * Cada keyCode mapeado usa um pointerId fixo (o próprio keyCode) — assim,
 * mesmo com a limitação de single-touch do backend atual (ver
 * FoxMapInputService), a lógica já fica pronta para quando o backend de
 * multi-touch via uinput existir: basta trocar o InputInjector por baixo.
 */
class KeyToTouchEngine(private val profile: MappingProfile) {

    private val pressedKeys = mutableSetOf<Int>()

    /** @return true se a tecla foi consumida (estava mapeada). */
    fun onKeyDown(keyCode: Int): Boolean {
        val mapping = profile.findByKeyCode(keyCode) ?: return false
        if (!pressedKeys.add(keyCode)) return true // repeat do sistema, ignora

        if (mapping.hold) {
            InputInjector.touchDown(mapping.keyCode, mapping.x, mapping.y)
        } else {
            InputInjector.tap(mapping.x, mapping.y)
        }
        return true
    }

    /** @return true se a tecla foi consumida (estava mapeada). */
    fun onKeyUp(keyCode: Int): Boolean {
        val mapping = profile.findByKeyCode(keyCode) ?: return false
        pressedKeys.remove(keyCode)

        if (mapping.hold) {
            InputInjector.touchUp(mapping.keyCode)
        }
        return true
    }

    fun releaseAll() {
        pressedKeys.toList().forEach { onKeyUp(it) }
    }
}
