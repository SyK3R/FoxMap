package com.syker.foxmap.mapping

/** radius < 0: mira (sensibilidade = -radius %); keyCode -1/-2 = botão esquerdo/direito.
 *  radius = 0: botão de uma tecla. radius > 0: analógico WASD centrado em (x, y). */
data class KeyMapping(
    var keyCode: Int,
    var x: Int,
    var y: Int,
    var radius: Int = 0,
    var chat: Boolean = false, // abre o chat e pausa as teclas até Enter/Esc
    var size: Int = 0 // raio do botão no editor, em px; 0 = padrão
)
