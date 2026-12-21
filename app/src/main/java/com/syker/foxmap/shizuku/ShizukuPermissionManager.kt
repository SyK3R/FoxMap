package com.syker.foxmap.shizuku

import android.content.pm.PackageManager
import rikka.shizuku.Shizuku

/**
 * Fininha camada em volta da API do Shizuku: checa se o serviço está
 * rodando, se a permissão já foi concedida, e pede a permissão quando
 * necessário. Tudo isso não precisa de root - o usuário só precisa ter o
 * app/serviço Shizuku ativo (via ADB wireless debugging ou root, à escolha
 * dele).
 */
object ShizukuPermissionManager {

    const val REQUEST_CODE = 7001

    fun isShizukuAvailable(): Boolean {
        return try {
            Shizuku.pingBinder()
        } catch (_: Throwable) {
            false
        }
    }

    fun hasPermission(): Boolean {
        if (!isShizukuAvailable()) return false
        return try {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Dispara o diálogo de permissão do Shizuku. O resultado chega no
     * listener registrado via [Shizuku.addRequestPermissionResultListener]
     * (ver MainActivity), não em onRequestPermissionsResult comum.
     */
    fun requestPermission() {
        if (!isShizukuAvailable()) return
        if (Shizuku.isPreV11()) {
            // Versões antigas do Shizuku (pré v11) usam o fluxo de
            // permissão normal do Android.
            return
        }
        Shizuku.requestPermission(REQUEST_CODE)
    }
}
