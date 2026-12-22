package com.syker.foxmap.service

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import com.syker.foxmap.input.InputInjector
import com.syker.foxmap.mapping.GameProfile
import com.syker.foxmap.mapping.GameProfileStore
import com.syker.foxmap.mapping.KeyMapping
import kotlin.math.abs
import kotlin.math.hypot

/** Bolinha flutuante e editor visual do mapeamento. */
class MapperOverlay(
    private val service: AccessibilityService,
    private val onProfileChanged: (GameProfile?) -> Unit
) {
    var profile: GameProfile? = null
        private set

    private val windows = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val density = service.resources.displayMetrics.density
    private var bubble: View? = null

    /** A posição (em pixels da tela) está em cima da bolinha vermelha? */
    fun isOnBubble(x: Int, y: Int): Boolean {
        val view = bubble?.takeIf { it.isShown } ?: return false
        val at = IntArray(2)
        view.getLocationOnScreen(at)
        return x >= at[0] && x < at[0] + view.width && y >= at[1] && y < at[1] + view.height
    }
    private var editor: FrameLayout? = null
    private var canvasView: EditorView? = null
    private var draft = mutableListOf<KeyMapping>()
    private var selected: KeyMapping? = null

    val isEditing: Boolean
        get() = editor != null

    fun show(newProfile: GameProfile?) {
        closeEditor()
        profile = newProfile
        if (newProfile == null) removeBubble() else addBubble()
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun params(width: Int, height: Int) = WindowManager.LayoutParams(
        width, height,
        WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
        PixelFormat.TRANSLUCENT
    ).apply {
        gravity = Gravity.TOP or Gravity.START
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }

    private fun addBubble() {
        if (bubble != null) return
        val view = View(service).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.argb(200, 255, 87, 34))
                setStroke(dp(2), Color.WHITE)
            }
        }
        val layout = params(dp(48), dp(48)).apply { y = dp(80) }
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        view.setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX
                    downY = e.rawY
                    startX = layout.x
                    startY = layout.y
                    moved = false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (e.rawX - downX).toInt()
                    val dy = (e.rawY - downY).toInt()
                    if (abs(dx) > dp(6) || abs(dy) > dp(6)) moved = true
                    if (moved) {
                        layout.x = startX + dx
                        layout.y = startY + dy
                        service.resources.displayMetrics.let { layout.x = layout.x.coerceIn(0, it.widthPixels - dp(48)); layout.y = layout.y.coerceIn(0, it.heightPixels - dp(48)) }
                        windows.updateViewLayout(v, layout)
                    }
                }
                MotionEvent.ACTION_UP -> if (!moved) openEditor()
            }
            true
        }
        windows.addView(view, layout)
        bubble = view
    }

    private fun removeBubble() {
        bubble?.let { windows.removeView(it) }
        bubble = null
    }

    private var mouseStatus = ""

    private fun openEditor() {
        val current = profile ?: return
        mouseStatus = InputInjector.status() // lê antes de soltar o mouse
        onProfileChanged(null) // solta os toques enquanto edita
        draft = current.mappings.map { it.copy() }.toMutableList()
        selected = null

        val root = FrameLayout(service)
        val area = EditorView(service)
        root.addView(area)

        val bar = LinearLayout(service).apply { orientation = LinearLayout.HORIZONTAL }
        fun button(label: String, action: () -> Unit) {
            bar.addView(Button(service).apply {
                text = label
                isAllCaps = false
                minWidth = 0
                minimumWidth = 0
                setOnClickListener {
                    action()
                    area.invalidate()
                }
            })
        }
        button("+ Tecla") { add(0) }
        button("+ WASD") {
            selected = draft.firstOrNull { it.radius > 0 }
            if (selected == null) add(dp(70))
        }
        button("−") { resize(-dp(10)) }
        button("+") { resize(dp(10)) }
        button("Excluir") {
            draft.remove(selected)
            selected = null
        }
        button("Salvar") { close(save = true) }
        button("Sair") { close(save = false) }
        button(mouseStatus) {}
        root.addView(
            bar,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            )
        )

        bubble?.visibility = View.GONE
        windows.addView(root, params(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT))
        editor = root
        canvasView = area
    }

    private fun add(radius: Int) {
        val metrics = service.resources.displayMetrics
        val mapping = KeyMapping(KeyEvent.KEYCODE_UNKNOWN, metrics.widthPixels / 2, metrics.heightPixels / 2, radius)
        draft.add(mapping)
        selected = mapping
    }

    private fun buttonRadius(m: KeyMapping) = if (m.size > 0) m.size else dp(24)

    private fun resize(delta: Int) {
        selected?.takeIf { it.radius == 0 }?.let {
            it.size = (buttonRadius(it) + if (delta > 0) dp(4) else -dp(4)).coerceIn(dp(12), dp(48))
        }
        selected?.takeIf { it.radius < 0 }?.let { it.radius = (it.radius - if (delta > 0) 10 else -10).coerceIn(-300, -20) }
        selected?.takeIf { it.radius > 0 }?.let { it.radius = (it.radius + delta).coerceIn(dp(30), dp(200)) }
    }

    private fun close(save: Boolean) {
        val current = profile ?: return
        if (save) {
            current.mappings.clear()
            current.mappings.addAll(draft.filter { it.radius != 0 || it.keyCode > 0 })
            GameProfileStore.upsert(service.applicationContext, current)
        }
        closeEditor()
        onProfileChanged(current)
    }

    private fun closeEditor() {
        editor?.let { windows.removeView(it) }
        editor = null
        canvasView = null
        bubble?.visibility = View.VISIBLE
    }

    /** Durante a edição, a tecla apertada é atribuída ao botão selecionado. */
    fun onKey(event: KeyEvent): Boolean {
        val key = event.keyCode
        if (key == KeyEvent.KEYCODE_BACK || key == KeyEvent.KEYCODE_HOME ||
            key == KeyEvent.KEYCODE_VOLUME_UP || key == KeyEvent.KEYCODE_VOLUME_DOWN
        ) return false
        val target = selected
        if (event.action == KeyEvent.ACTION_DOWN && target != null && target.radius <= 0 && target.keyCode >= 0) {
            draft.removeAll { it !== target && it.radius <= 0 && it.keyCode == key }
            target.keyCode = key
            canvasView?.invalidate()
        }
        return true
    }

    private inner class EditorView(context: Context) : View(context) {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        private val origin = IntArray(2)
        private var dragging: KeyMapping? = null

        override fun onDraw(canvas: Canvas) {
            getLocationOnScreen(origin)
            canvas.drawColor(Color.argb(90, 0, 0, 0))
            draft.sortedByDescending { it.radius }.forEach { m ->
                val x = (m.x - origin[0]).toFloat()
                val y = (m.y - origin[1]).toFloat()
                val radius = if (m.radius > 0) m.radius.toFloat() else buttonRadius(m).toFloat()
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(if (m.radius > 0) 110 else 200, 255, 87, 34)
                canvas.drawCircle(x, y, radius, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = dp(if (m === selected) 4 else 1).toFloat()
                paint.color = if (m === selected) Color.YELLOW else Color.WHITE
                canvas.drawCircle(x, y, radius, paint)

                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.textAlign = Paint.Align.CENTER
                paint.textSize = if (m.radius == 0) minOf(dp(14).toFloat(), radius * 0.7f) else dp(14).toFloat()
                if (m.radius > 0) {
                    val edge = radius - dp(16)
                    canvas.drawText("W", x, y - edge + dp(5), paint)
                    canvas.drawText("S", x, y + edge + dp(5), paint)
                    canvas.drawText("A", x - edge, y + dp(5), paint)
                    canvas.drawText("D", x + edge, y + dp(5), paint)
                } else {
                    val name = when (m.keyCode) {
                        KeyEvent.KEYCODE_UNKNOWN -> "?"
                        -1 -> "M1"
                        -2 -> "M2"
                        else -> KeyEvent.keyCodeToString(m.keyCode).removePrefix("KEYCODE_")
                    }
                    val label = if (m.radius < 0) "Câmera ${-m.radius}%" else if (m.chat) "Chat $name" else name
                    canvas.drawText(label, x, y + dp(5), paint)
                }
            }
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            val x = event.rawX.toInt()
            val y = event.rawY.toInt()
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    // Botões têm prioridade sobre o círculo do WASD; entre eles, vence o mais próximo
                    fun dist(m: KeyMapping) = hypot((m.x - x).toFloat(), (m.y - y).toFloat())
                    dragging = draft.filter { it.radius <= 0 && dist(it) <= maxOf(buttonRadius(it), dp(20)) }.minByOrNull(::dist)
                        ?: draft.lastOrNull { it.radius > 0 && dist(it) <= it.radius }
                    selected = dragging
                }
                MotionEvent.ACTION_MOVE -> dragging?.let {
                    it.x = x
                    it.y = y
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> dragging = null
            }
            invalidate()
            return true
        }
    }
}
