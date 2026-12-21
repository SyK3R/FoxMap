package com.syker.foxmap.mapping

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

object GameProfileStore {
    private const val FILE_NAME = "foxmap_games.json"
    private val gson = Gson()

    fun loadAll(context: Context): MutableList<GameProfile> {
        val file = File(context.filesDir, FILE_NAME)
        if (!file.exists()) return mutableListOf()
        return try {
            val type = object : TypeToken<MutableList<GameProfile>>() {}.type
            gson.fromJson(file.readText(), type) ?: mutableListOf()
        } catch (_: Throwable) {
            mutableListOf()
        }
    }

    fun saveAll(context: Context, list: List<GameProfile>) {
        File(context.filesDir, FILE_NAME).writeText(gson.toJson(list))
    }

    fun findByPackage(context: Context, packageName: String): GameProfile? =
        loadAll(context).find { it.packageName == packageName }

    fun upsert(context: Context, profile: GameProfile) {
        val list = loadAll(context)
        val idx = list.indexOfFirst { it.packageName == profile.packageName }
        if (idx >= 0) list[idx] = profile else list.add(profile)
        saveAll(context, list)
    }

    fun remove(context: Context, packageName: String) {
        val list = loadAll(context)
        list.removeAll { it.packageName == packageName }
        saveAll(context, list)
    }
}
