package com.syker.foxmap.input

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
import kotlin.concurrent.thread
import kotlin.system.exitProcess

/** Roda no processo shell do Shizuku e injeta multitoque direto no sistema. */
class FoxMapInputService : IFoxMapInputService.Stub() {

    private val pointers = LinkedHashMap<Int, Pair<Float, Float>>()
    private var downTime = 0L
    private val SPEED = 2.5f // velocidade do mouse: aumente se ainda estiver lento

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
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    val (type, a, b) = line.split(" ")
                    synchronized(this) {
                        if (this.helper === process) onMouse(type, a.toInt(), b.toInt())
                    }
                }
            } catch (t: Throwable) {
                Log.w("FoxMapInput", "Leitura do mouse encerrada", t)
            }
        }
    }

    // O jogo recebe eventos de MOUSE (não de toque). Com um botão segurado, a posição
    // enviada não tem limite de tela; a setinha desenhada fica parada.
    private var buttonState = 0
    private var mouseDownTime = 0L
    private var virtualX = 0f
    private var virtualY = 0f

    private fun onMouse(type: String, a: Int, b: Int) {
        when (type) {
            "G" -> grabbed = a
            "L" -> button(MotionEvent.BUTTON_PRIMARY, a == 1)
            "R" -> button(MotionEvent.BUTTON_SECONDARY, a == 1)
            "W" -> mouse(MotionEvent.ACTION_SCROLL, scroll = a.toFloat())
            "M" -> {
                val dx = a * SPEED
                val dy = b * SPEED
                if (buttonState and MotionEvent.BUTTON_SECONDARY != 0) {
                    virtualX += dx
                    virtualY += dy
                } else {
                    cursorX = (cursorX + dx).coerceIn(0f, width - 1f)
                    cursorY = (cursorY + dy).coerceIn(0f, height - 1f)
                    virtualX = cursorX
                    virtualY = cursorY
                }
                if (buttonState == 0) hover(true)
                val action = if (buttonState == 0) MotionEvent.ACTION_HOVER_MOVE else MotionEvent.ACTION_MOVE
                mouse(action, dx = dx, dy = dy)
            }
        }
    }

    private fun button(button: Int, pressed: Boolean) {
        if (pressed == (buttonState and button != 0)) return
        if (pressed) {
            if (buttonState == 0) {
                virtualX = cursorX
                virtualY = cursorY
                hover(false) // mouse real sai do "flutuando" antes de apertar
                mouseDownTime = SystemClock.uptimeMillis()
                buttonState = button
                mouse(MotionEvent.ACTION_DOWN)
            } else {
                buttonState = buttonState or button
            }
            mouse(MotionEvent.ACTION_BUTTON_PRESS, button)
        } else {
            buttonState = buttonState and button.inv()
            mouse(MotionEvent.ACTION_BUTTON_RELEASE, button)
            if (buttonState == 0) {
                mouse(MotionEvent.ACTION_UP)
                virtualX = cursorX
                virtualY = cursorY
                hover(true) // devolve ao jogo a posição da setinha
            }
        }
    }

    private var hovering = false

    private fun hover(on: Boolean) {
        if (on == hovering) return
        hovering = on
        mouse(if (on) MotionEvent.ACTION_HOVER_ENTER else MotionEvent.ACTION_HOVER_EXIT)
        if (on) mouse(MotionEvent.ACTION_HOVER_MOVE)
    }

    private fun mouse(action: Int, button: Int = 0, dx: Float = 0f, dy: Float = 0f, scroll: Float = 0f) {
        val props = MotionEvent.PointerProperties().apply {
            id = 0
            toolType = MotionEvent.TOOL_TYPE_MOUSE
        }
        val coords = MotionEvent.PointerCoords().apply {
            x = virtualX
            y = virtualY
            pressure = if (buttonState == 0) 0f else 1f
            setAxisValue(MotionEvent.AXIS_RELATIVE_X, dx)
            setAxisValue(MotionEvent.AXIS_RELATIVE_Y, dy)
            setAxisValue(MotionEvent.AXIS_VSCROLL, scroll)
        }
        val now = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(
            if (buttonState == 0 && action != MotionEvent.ACTION_UP) now else mouseDownTime, now,
            action, 1, arrayOf(props), arrayOf(coords),
            0, buttonState, 1f, 1f, 0, 0, InputDevice.SOURCE_MOUSE, 0
        )
        try {
            if (button != 0) {
                MotionEvent::class.java.getMethod("setActionButton", Int::class.javaPrimitiveType)
                    .invoke(event, button)
            }
            inject.invoke(manager, event, 0)
        } catch (t: Throwable) {
            Log.e("FoxMapInput", "Falha ao injetar mouse", t)
        } finally {
            event.recycle()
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
        button(MotionEvent.BUTTON_PRIMARY, false)
        button(MotionEvent.BUTTON_SECONDARY, false)
        hover(false)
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
