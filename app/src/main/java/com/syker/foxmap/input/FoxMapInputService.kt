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
    @Volatile private var grabbed = 0
    @Volatile private var error = ""

    override fun status(): String {
        if (grabbed > 0 && helper?.isAlive == true) return "Mouse preso ($grabbed)"
        val process = helper
        if (process != null && !process.isAlive) {
            return when (process.exitValue()) {
                1 -> "Falha: nenhum mouse encontrado"
                2 -> "Falha: não criou o mouse virtual"
                3 -> "Falha: o Android não deixou prender o mouse"
                else -> "Falha: captura encerrou (${process.exitValue()})"
            }
        }
        return "Falha: captura não iniciou $error"
    }

    // setinha própria: o jogo nunca vê o mouse real
    @Volatile private var width = 0
    @Volatile private var height = 0
    @Volatile private var cursorX = 0f
    @Volatile private var cursorY = 0f

    override fun cursor(screenWidth: Int, screenHeight: Int): IntArray {
        if (screenWidth != width || screenHeight != height) {
            width = screenWidth
            height = screenHeight
            cursorX = width / 2f
            cursorY = height / 2f
        }
        if (grabbed == 0 || helper?.isAlive != true) return IntArray(0)
        return intArrayOf(cursorX.toInt(), cursorY.toInt())
    }

    @Synchronized
    override fun aimStart(helper: String, x: Int, y: Int, percent: Int, tapX: Int, tapY: Int) {
        aimStop()
        grabbed = 0
        error = ""
        if (width == 0) {
            width = tapX * 2
            height = tapY * 2
            cursorX = tapX.toFloat()
            cursorY = tapY.toFloat()
        }
        val process = try {
            ProcessBuilder(helper).start()
        } catch (t: Throwable) {
            Log.e("FoxMapInput", "Falha ao capturar o mouse", t)
            error = t.message ?: ""
            return
        }
        this.helper = process
        thread {
            var originX = 0
            var originY = 0
            var fx = 0f
            var fy = 0f
            var looking = false // botão direito segurado
            var dragging = false // dedo da câmera na tela
            var clicking = false
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    val (type, a, b) = line.split(" ")
                    synchronized(this) {
                        if (this.helper !== process) return@synchronized
                        when (type) {
                            "G" -> grabbed = a.toInt()
                            "L" -> {
                                clicking = a == "1"
                                if (clicking) touchDown(11, cursorX.toInt(), cursorY.toInt()) else touchUp(11)
                            }
                            "R" -> {
                                looking = a == "1"
                                if (!looking) {
                                    touchUp(10)
                                    dragging = false
                                }
                            }
                            "M" -> if (looking) {
                                val mx = a.toInt() * percent / 100f
                                val my = b.toInt() * percent / 100f
                                // Perto do limite: solta o dedo e recomeça no ponto da câmera
                                if (dragging && (abs(fx + mx - originX) > width / 5 || abs(fy + my - originY) > height / 4)) {
                                    touchUp(10)
                                    dragging = false
                                }
                                if (!dragging) {
                                    originX = if (x < 0) width * 7 / 10 else x
                                    originY = if (y < 0) height * 4 / 10 else y
                                    fx = originX.toFloat()
                                    fy = originY.toFloat()
                                    touchDown(10, originX, originY)
                                    dragging = true
                                }
                                fx += mx
                                fy += my
                                touchMove(10, fx.toInt(), fy.toInt())
                            } else {
                                cursorX = (cursorX + a.toInt()).coerceIn(0f, width - 1f)
                                cursorY = (cursorY + b.toInt()).coerceIn(0f, height - 1f)
                                if (clicking) touchMove(11, cursorX.toInt(), cursorY.toInt())
                            }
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
