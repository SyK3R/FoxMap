package com.syker.foxmap.mapping

data class GameProfile(
    val packageName: String,
    val appName: String,
    val mappings: MutableList<KeyMapping> = mutableListOf()
) {
    fun findByKeyCode(keyCode: Int): KeyMapping? = mappings.firstOrNull { it.keyCode == keyCode }
}
