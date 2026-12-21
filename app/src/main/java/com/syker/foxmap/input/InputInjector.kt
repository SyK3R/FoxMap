package com.syker.foxmap.input

import android.content.ComponentName
import android.content.ServiceConnection
import android.os.IBinder
import android.util.Log
import com.syker.foxmap.BuildConfig
import rikka.shizuku.Shizuku

/**
 * Lado "cliente" (processo normal do app) da conexão com o
 * FoxMapInputService privilegiado. Faz o bind via Shizuku e expõe métodos
 * simples que o resto do app (engine de mapeamento) chama sem precisar
 * saber que por baixo existe um processo shell separado.
 */
object InputInjector {

    private const val TAG = "InputInjector"

    private var remote: IFoxMapInputService? = null
    private var connecting = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, FoxMapInputService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("input_service")
        .debuggable(BuildConfig.DEBUG)
        .version(1)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            remote = IFoxMapInputService.Stub.asInterface(binder)
            connecting = false
            Log.i(TAG, "Conectado ao FoxMapInputService (versão=${remote?.version})")
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
        }
    }

    val isReady: Boolean
        get() = remote != null

    fun connect() {
        if (isReady || connecting) return
        connecting = true
        Shizuku.bindUserService(userServiceArgs, connection)
    }

    fun disconnect() {
        try {
            remote?.destroy()
        } catch (_: Throwable) {
            // processo remoto já pode ter morrido
        }
        Shizuku.unbindUserService(userServiceArgs, connection, true)
        remote = null
    }

    fun tap(x: Int, y: Int) = safeCall { tap(x, y) }

    fun touchDown(pointerId: Int, x: Int, y: Int) = safeCall { touchDown(pointerId, x, y) }

    fun touchMove(pointerId: Int, x: Int, y: Int) = safeCall { touchMove(pointerId, x, y) }

    fun touchUp(pointerId: Int) = safeCall { touchUp(pointerId) }

    fun swipe(x1: Int, y1: Int, x2: Int, y2: Int, durationMs: Int) =
        safeCall { swipe(x1, y1, x2, y2, durationMs) }

    private inline fun safeCall(block: IFoxMapInputService.() -> Unit) {
        val service = remote
        if (service == null) {
            Log.w(TAG, "InputInjector chamado antes de conectar ao Shizuku UserService")
            return
        }
        try {
            service.block()
        } catch (t: Throwable) {
            Log.e(TAG, "Erro ao enviar comando de input", t)
        }
    }
}
