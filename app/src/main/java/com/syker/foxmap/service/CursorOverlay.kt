package com.syker.foxmap.service

import android.accessibilityservice.AccessibilityService
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.syker.foxmap.input.InputInjector

/** Desenha a setinha do FoxMap por cima do jogo enquanto o mouse está preso. */
class CursorOverlay(
    private val service: AccessibilityService,
    private val isOnBubble: (Int, Int) -> Boolean
) {

    private val windows = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val size = (24 * service.resources.displayMetrics.density).toInt()

    private val view = object : View(service) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val arrow = Path().apply {
            moveTo(1f, 1f)
            lineTo(1f, size * 0.75f)
            lineTo(size * 0.25f, size * 0.55f)
            lineTo(size * 0.55f, size * 0.55f)
            close()
        }

        override fun onDraw(canvas: Canvas) {
            if (sword) {
                drawSword(canvas)
                return
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            canvas.drawPath(arrow, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.BLACK
            canvas.drawPath(arrow, paint)
        }
    }

    private var sword = false

    // Espada em pixel art (desenho próprio); a ponta, no canto superior esquerdo, é o clique
    private val pixels = listOf(
        "OO..........",
        "OWBO........",
        ".OWBO.......",
        "..OWBO......",
        "...OWBO.....",
        "....OWBO.O..",
        ".....OWBOYO.",
        "......OWYO..",
        ".....OYYPO..",
        "....OYO.ONO.",
        ".....O...ONO",
        "..........OY"
    )
    private val pixelPaint = Paint()

    private fun drawSword(canvas: Canvas) {
        val pixel = size / pixels.size.toFloat()
        pixels.forEachIndexed { row, line ->
            line.forEachIndexed { column, code ->
                pixelPaint.color = when (code) {
                    'O' -> Color.rgb(20, 24, 60)
                    'W' -> Color.rgb(225, 245, 255)
                    'B' -> Color.rgb(70, 140, 255)
                    'Y' -> Color.rgb(245, 190, 50)
                    'P' -> Color.rgb(170, 80, 230)
                    'N' -> Color.rgb(120, 75, 40)
                    else -> return@forEachIndexed
                }
                canvas.drawRect(column * pixel, row * pixel, (column + 1) * pixel, (row + 1) * pixel, pixelPaint)
            }
        }
    }

    private val params = WindowManager.LayoutParams(
        size, size,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
    }

    private var shown = false

    private val tick = object : Runnable {
        override fun run() {
            val metrics = android.util.DisplayMetrics()
            @Suppress("DEPRECATION")
            windows.defaultDisplay.getRealMetrics(metrics)
            val position = InputInjector.cursor(metrics.widthPixels, metrics.heightPixels)
            if (position != null && position.size == 2) {
                params.x = position[0]
                params.y = position[1]
                val over = isOnBubble(position[0], position[1])
                if (over != sword) {
                    sword = over
                    view.invalidate()
                }
                if (shown) windows.updateViewLayout(view, params) else windows.addView(view, params)
                shown = true
            } else {
                hide()
            }
            handler.postDelayed(this, if (shown) 16L else 250L)
        }
    }

    private fun hide() {
        if (shown) windows.removeView(view)
        shown = false
    }

    fun start() {
        handler.post(tick)
    }

    fun stop() {
        handler.removeCallbacks(tick)
        hide()
    }
}
