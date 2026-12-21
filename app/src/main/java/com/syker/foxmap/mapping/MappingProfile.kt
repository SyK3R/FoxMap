package com.syker.foxmap.mapping

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * Um mapeamento: uma tecla física (KeyEvent.KEYCODE_*) vira um toque em
 * (x, y). `hold = true` significa "enquanto a tecla estiver pressionada,
 * mantenha o dedo encostado" (bom para W/A/S/D de movimento); `hold = false`
 * significa "cada keydown gera um tap rápido" (bom para um botão de pulo).
 */
data class KeyMapping(
    val keyCode: Int,
    val x: Int,
    val y: Int,
    val hold: Boolean = true,
    val label: String = ""
)

data class MappingProfile(
    val name: String,
    val mappings: MutableList<KeyMapping> = mutableListOf()
) {
    fun findByKeyCode(keyCode: Int): KeyMapping? = mappings.firstOrNull { it.keyCode == keyCode }

    companion object {
        private const val FILE_NAME = "foxmap_profile.json"
        private val gson = Gson()

        fun load(context: Context): MappingProfile {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return MappingProfile(name = "Padrão")
            return try {
                val type = object : TypeToken<MappingProfile>() {}.type
                gson.fromJson(file.readText(), type) ?: MappingProfile(name = "Padrão")
            } catch (_: Throwable) {
                MappingProfile(name = "Padrão")
            }
        }

        fun save(context: Context, profile: MappingProfile) {
            val file = File(context.filesDir, FILE_NAME)
            file.writeText(gson.toJson(profile))
        }
    }
}
