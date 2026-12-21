package com.syker.foxmap.input

import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.InputEvent
import android.view.MotionEvent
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
    }

    override fun destroy() {
        exitProcess(0)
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
