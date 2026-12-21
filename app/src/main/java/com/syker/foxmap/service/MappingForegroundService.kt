package com.syker.foxmap.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import com.syker.foxmap.R
import com.syker.foxmap.input.InputInjector

/**
 * Serviço em primeiro plano simples: só existe para (a) mostrar uma
 * notificação deixando claro que o mapeamento está ativo (transparência
 * para o usuário, igual Panda Mouse/Octopus fazem) e (b) garantir que a
 * conexão com o Shizuku UserService não seja encerrada pelo sistema
 * enquanto o jogo está em primeiro plano.
 */
class MappingForegroundService : Service() {

    companion object {
        private const val CHANNEL_ID = "foxmap_mapping"
        private const val NOTIFICATION_ID = 1
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannelIfNeeded()
        startForeground(NOTIFICATION_ID, buildNotification())
        InputInjector.connect()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        InputInjector.disconnect()
        super.onDestroy()
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Mapeamento de teclado ativo")
            .setSmallIcon(android.R.drawable.ic_menu_mapmode)
            .setOngoing(true)
            .build()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Mapeamento ativo",
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }
}
