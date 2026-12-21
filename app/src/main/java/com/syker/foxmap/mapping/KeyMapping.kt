package com.syker.foxmap.mapping

data class KeyMapping(
    val keyCode: Int,
    val x: Int,
    val y: Int,
    val hold: Boolean = true,
    val label: String = ""
)
