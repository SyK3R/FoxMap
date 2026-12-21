package com.syker.foxmap.service

import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.LinearLayout
import com.syker.foxmap.R
import com.syker.foxmap.mapping.ActiveGameState
import com.syker.foxmap.mapping.GameProfile
import com.syker.foxmap.mapping.GameProfileStore
import com.syker.foxmap.mapping.KeyMapping
import kotlin.math.abs

class OverlayButtonService : Service() {

    companion object {
        private const val CHANNEL_ID = "foxmap_overlay"
        private const val NOTIFICATION_ID = 2
    }

    private lateinit var windowManager: WindowManager
    private var floatingButton: View? = null
    private var editOverlay: MappingOverlayView? = null
    private var currentProfile: GameProfile? = null

    private val stateListener: (GameProfile?) -> Unit = { profile ->
        currentProfile = profile
        if (profile == null) {
            removeEditOverlay()
            removeFloatingButton()
        } else {
            addFloatingButtonIfNeeded()
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(android.content.Context.WINDOW_SERVICE) as WindowManager
        createChannelIfNeeded()
        startForeground(NOTIFICATION_ID, buildNotification())
        ActiveGameState.addListener(stateListener)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onDestroy() {
        ActiveGameState.removeListener(stateListener)
        removeEditOverlay()
        removeFloatingButton()
        super.onDestroy()
    }

    private fun canDrawOverlays() = Settings.canDrawOverlays(this)

    private fun overlayType() =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        else
            @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_SYSTEM_ALERT

    private fun addFloatingButtonIfNeeded() {
        if (!canDrawOverlays() || floatingButton != null) return

        val button = View(this).apply {
            background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Color.rgb(255, 87, 34)) }
        }
        val params = WindowManager.LayoutParams(
            140, 140,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            android.graphics.PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 0
            y = 200
        }

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false

        button.setOnTouchListener { v, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX = params.x
                    startY = params.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = startX + dx
                    params.y = startY + dy
                    windowManager.updateViewLayout(v, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) toggleEditMode()
                    true
                }
                else -> false
            }
        }

        windowManager.addView(button, params)
        floatingButton = button
    }

    private fun removeFloatingButton() {
        floatingButton?.let { runCatching { windowManager.removeView(it) } }
        floatingButton = null
    }

    private fun toggleEditMode() {
        if (editOverlay != null) removeEditOverlay() else addEditOverlay()
    }

    private fun addEditOverlay() {
        if (!canDrawOverlays()) return
        val profile = currentProfile ?: return

        val overlay = MappingOverlayView(
            this,
            profile,
            onTapEmptySpace = { x, y -> showAddMappingDialog(profile, x, y) },
            onTapMarker = { mapping -> showEditMappingDialog(profile, mapping) },
            onRequestClose = { removeEditOverlay() }
        )
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            android.graphics.PixelFormat.TRANSLUCENT
        )
        windowManager.addView(overlay, params)
        editOverlay = overlay
    }

    private fun removeEditOverlay() {
        editOverlay?.let { runCatching { windowManager.removeView(it) } }
        editOverlay = null
    }

    private fun showAddMappingDialog(profile: GameProfile, x: Int, y: Int) {
        val keyInput = EditText(this).apply {
            hint = "Nome da tecla (ex: KEYCODE_W)"
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
            addView(keyInput)
        }

        showOverlayDialog(
            title = "Novo mapeamento em ($x, $y)",
            view = container,
            onConfirm = {
                val keyCode = KeyEvent.keyCodeFromString(keyInput.text.toString().trim())
                if (keyCode != KeyEvent.KEYCODE_UNKNOWN) {
                    profile.mappings.add(KeyMapping(keyCode, x, y, hold = true))
                    GameProfileStore.upsert(applicationContext, profile)
                    editOverlay?.invalidate()
                }
            }
        )
    }

    private fun showEditMappingDialog(profile: GameProfile, mapping: KeyMapping) {
        showOverlayDialog(
            title = "Remover mapeamento de ${KeyEvent.keyCodeToString(mapping.keyCode)}?",
            view = null,
            confirmLabel = "Remover",
            onConfirm = {
                profile.mappings.remove(mapping)
                GameProfileStore.upsert(applicationContext, profile)
                editOverlay?.invalidate()
            }
        )
    }

    private fun showOverlayDialog(
        title: String,
        view: View?,
        confirmLabel: String = "Salvar",
        onConfirm: () -> Unit
    ) {
        val builder = AlertDialog.Builder(this)
            .setTitle(title)
            .setPositiveButton(confirmLabel) { _, _ -> onConfirm() }
            .setNegativeButton("Cancelar", null)
        view?.let { builder.setView(it) }
        val dialog = builder.create()
        dialog.window?.setType(overlayType())
        dialog.show()
    }

    private fun buildNotification(): Notification {
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.app_name))
            .setContentText("Monitorando jogos configurados")
            .setSmallIcon(android.R.drawable.ic_menu_mapmode)
            .setOngoing(true)
            .build()
    }

    private fun createChannelIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Overlay do mapeador", NotificationManager.IMPORTANCE_MIN)
            )
        }
    }
}

private class MappingOverlayView(
    context: android.content.Context,
    private val profile: GameProfile,
    private val onTapEmptySpace: (Int, Int) -> Unit,
    private val onTapMarker: (KeyMapping) -> Unit,
    private val onRequestClose: () -> Unit
) : View(context) {

    private val markerPaint = Paint().apply {
        color = Color.argb(220, 255, 87, 34)
        style = Paint.Style.FILL
    }
    private val textPaint = Paint().apply {
        color = Color.WHITE
        textSize = 28f
        isAntiAlias = true
    }
    private val closeButtonSize = 90f

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        canvas.drawColor(Color.argb(40, 0, 0, 0))

        profile.mappings.forEach { m ->
            canvas.drawCircle(m.x.toFloat(), m.y.toFloat(), 36f, markerPaint)
            val label = android.view.KeyEvent.keyCodeToString(m.keyCode).removePrefix("KEYCODE_")
            canvas.drawText(label, m.x + 42f, m.y + 10f, textPaint)
        }

        canvas.drawCircle(width - closeButtonSize, closeButtonSize, closeButtonSize / 2, markerPaint)
        canvas.drawText("X", width - closeButtonSize - 10f, closeButtonSize + 10f, textPaint)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action != MotionEvent.ACTION_DOWN) return true
        val x = event.x
        val y = event.y

        if (x > width - closeButtonSize * 2 && y < closeButtonSize * 2) {
            onRequestClose()
            return true
        }

        val tapped = profile.mappings.firstOrNull { m ->
            val dx = m.x - x
            val dy = m.y - y
            (dx * dx + dy * dy) < (60f * 60f)
        }

        if (tapped != null) {
            onTapMarker(tapped)
        } else {
            onTapEmptySpace(x.toInt(), y.toInt())
        }
        return true
    }
}
