package com.syker.foxmap.mapping

object ActiveGameState {

    var current: GameProfile? = null
        private set

    private val listeners = mutableListOf<(GameProfile?) -> Unit>()

    fun addListener(listener: (GameProfile?) -> Unit) {
        listeners.add(listener)
        listener(current)
    }

    fun removeListener(listener: (GameProfile?) -> Unit) {
        listeners.remove(listener)
    }

    fun set(profile: GameProfile?) {
        current = profile
        listeners.forEach { it(profile) }
    }
}
