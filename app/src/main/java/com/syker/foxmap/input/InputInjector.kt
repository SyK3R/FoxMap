package com.syker.foxmap.input

import android.content.ComponentName
import android.content.ServiceConnection
import android.os.Handler
import android.os.Looper
import android.os.IBinder
import android.util.Log
import com.syker.foxmap.BuildConfig
import rikka.shizuku.Shizuku

object InputInjector {

    var onStatus: ((String) -> Unit)? = null // diagnóstico da captura do mouse
    private val handler = Handler(Looper.getMainLooper())
    private var remote: IFoxMapInputService? = null
    private var camera: ((IFoxMapInputService) -> Unit)? = null

    private val args = Shizuku.UserServiceArgs(
        ComponentName(BuildConfig.APPLICATION_ID, FoxMapInputService::class.java.name)
    )
        .daemon(false)
        .processNameSuffix("input_service")
        .debuggable(BuildConfig.DEBUG)
        .version(14)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            remote = IFoxMapInputService.Stub.asInterface(binder)
            camera?.let { call(it) }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            remote = null
        }
    }

    fun connect() {
        if (remote != null) return
        try {
            Shizuku.bindUserService(args, connection)
        } catch (t: Throwable) {
            Log.w("InputInjector", "Shizuku indisponível", t)
        }
    }

    fun disconnect() {
        try {
            Shizuku.unbindUserService(args, connection, true)
        } catch (_: Throwable) {
        }
        remote = null
    }

    fun touchDown(id: Int, x: Int, y: Int) = call { it.touchDown(id, x, y) }

    fun touchMove(id: Int, x: Int, y: Int) = call { it.touchMove(id, x, y) }

    fun touchUp(id: Int) = call { it.touchUp(id) }

    fun aimStart(helper: String, x: Int, y: Int, percent: Int, tapX: Int, tapY: Int) {
        val start = { service: IFoxMapInputService -> service.aimStart(helper, x, y, percent, tapX, tapY) }
        camera = start // guardado caso o Shizuku ainda esteja conectando
        call(start)
        handler.postDelayed({
            onStatus?.invoke(runCatching { remote?.status() }.getOrNull() ?: "Falha: Shizuku não conectado")
        }, 800)
    }

    fun status(): String =
        runCatching { remote?.status() }.getOrNull() ?: "Falha: Shizuku não conectado"

    fun cursor(width: Int, height: Int): IntArray? =
        runCatching { remote?.cursor(width, height) }.getOrNull()

    fun aimStop() {
        camera = null
        call { it.aimStop() }
    }

    private fun call(block: (IFoxMapInputService) -> Unit) {
        val service = remote ?: return connect()
        try {
            block(service)
        } catch (t: Throwable) {
            remote = null
            Log.e("InputInjector", "Erro ao enviar toque", t)
        }
    }
}
