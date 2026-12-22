package com.syker.foxmap.input

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.system.exitProcess

/** Roda no processo shell do Shizuku e injeta multitoque direto no sistema. */
class FoxMapInputService : IFoxMapInputService.Stub() {

    private val pointers = LinkedHashMap<Int, Pair<Float, Float>>()
    private var downTime = 0L

    private val manager: Any by lazy {
        val clazz = try {
            Class.forName("android.hardware.input.InputManagerGlobal")
        } catch (_: ClassNotFoundException) {
            Class.forName("android.hardware.input.InputManager")
        }
        clazz.getDeclaredMethod("getInstance").invoke(null)!!
    }

    private val inject by lazy {
        manager.javaClass.getMethod("injectInputEvent", InputEvent::class.java, Int::class.javaPrimitiveType)
    }

    @Synchronized
    override fun touchDown(id: Int, x: Int, y: Int) {
        if (pointers.containsKey(id)) return
        pointers[id] = x.toFloat() to y.toFloat()
        tellHelper()
        if (pointers.size == 1) {
            downTime = SystemClock.uptimeMillis()
            send(MotionEvent.ACTION_DOWN, 0)
        } else {
            send(MotionEvent.ACTION_POINTER_DOWN, pointers.keys.indexOf(id))
        }
    }

    @Synchronized
    override fun touchMove(id: Int, x: Int, y: Int) {
        if (!pointers.containsKey(id)) return
        pointers[id] = x.toFloat() to y.toFloat()
        send(MotionEvent.ACTION_MOVE, 0)
    }

    @Synchronized
    override fun touchUp(id: Int) {
        if (!pointers.containsKey(id)) return
        if (pointers.size == 1) send(MotionEvent.ACTION_UP, 0)
        else send(MotionEvent.ACTION_POINTER_UP, pointers.keys.indexOf(id))
        pointers.remove(id)
        tellHelper()
    }

    private var helper: Process? = null

    @Synchronized
    override fun aimStart(helper: String, x: Int, y: Int, percent: Int, tapX: Int, tapY: Int) {
        aimStop()
        val process = try {
            ProcessBuilder(helper).start()
        } catch (t: Throwable) {
            Log.e("FoxMapInput", "Falha ao capturar o mouse", t)
            return
        }
        this.helper = process
        tellHelper()
        thread {
            var fx = x.toFloat()
            var fy = y.toFloat()
            var aiming = false
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    val (type, a, b) = line.split(" ")
                    synchronized(this) {
                        if (this.helper !== process) return@synchronized
                        if (type == "C") {
                            if (a == "1") touchDown(11, tapX, tapY) else touchUp(11)
                        } else if (type == "R") {
                            if (a == "0") {
                                touchUp(10)
                                aiming = false
                            }
                        } else {
                            val mx = a.toInt() * percent / 100f
                            val my = b.toInt() * percent / 100f
                            // Perto do limite: solta o dedo e recomeça no ponto da câmera
                            if (abs(fx + mx - x) > 350 || abs(fy + my - y) > 300) {
                                touchUp(10)
                                aiming = false
                            }
                            if (!aiming) {
                                fx = x.toFloat()
                                fy = y.toFloat()
                                touchDown(10, x, y)
                                aiming = true
                            }
                            fx += mx
                            fy += my
                            touchMove(10, fx.toInt(), fy.toInt())
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w("FoxMapInput", "Leitura do mouse encerrada", t)
            }
        }
    }

    @Synchronized
    override fun aimStop() {
        val process = helper ?: return
        helper = null
        try {
            process.outputStream.close() // o ajudante percebe e solta o mouse
        } catch (_: Exception) {
        }
        process.destroy()
        touchUp(10)
        touchUp(11)
    }

    override fun destroy() {
        aimStop()
        exitProcess(0)
    }

    private fun tellHelper() {
        val out = helper?.outputStream ?: return
        try {
            out.write(if (pointers.keys.any { it < 10 }) '1'.code else '0'.code)
            out.flush()
        } catch (_: Exception) {
        }
    }

    private fun send(action: Int, index: Int) {
        val props = pointers.keys.map { key ->
            MotionEvent.PointerProperties().apply {
                id = key
                toolType = MotionEvent.TOOL_TYPE_FINGER
            }
        }.toTypedArray()
        val coords = pointers.values.map { point ->
            MotionEvent.PointerCoords().apply {
                x = point.first
                y = point.second
                pressure = 1f
                size = 1f
            }
        }.toTypedArray()
        val event = MotionEvent.obtain(
            downTime, SystemClock.uptimeMillis(),
            action or (index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT),
            pointers.size, props, coords,
            0, 0, 1f, 1f, 0, 0, InputDevice.SOURCE_TOUCHSCREEN, 0
        )
        try {
            inject.invoke(manager, event, 0)
        } catch (t: Throwable) {
            Log.e("FoxMapInput", "Falha ao injetar toque", t)
        } finally {
            event.recycle()
        }
    }
}
