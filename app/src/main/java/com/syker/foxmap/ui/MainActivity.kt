package com.syker.foxmap.ui

import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.LayoutInflater
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.syker.foxmap.mapping.KeyMapping
import com.syker.foxmap.mapping.MappingProfile
import com.syker.foxmap.databinding.ActivityMainBinding
import com.syker.foxmap.service.MappingForegroundService
import com.syker.foxmap.shizuku.ShizukuPermissionManager
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var profile: MappingProfile
    private lateinit var listAdapter: ArrayAdapter<String>

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == ShizukuPermissionManager.REQUEST_CODE) {
                runOnUiThread { refreshStatus() }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        profile = MappingProfile.load(applicationContext)
        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        binding.mappingList.adapter = listAdapter
        refreshMappingList()

        binding.btnShizukuPermission.setOnClickListener {
            if (ShizukuPermissionManager.hasPermission()) {
                Toast.makeText(this, "Permissão já concedida", Toast.LENGTH_SHORT).show()
            } else {
                ShizukuPermissionManager.requestPermission()
            }
        }

        binding.btnAccessibilitySettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        binding.btnAddMapping.setOnClickListener { showAddMappingDialog() }

        binding.btnStartMapping.setOnClickListener {
            if (!ShizukuPermissionManager.hasPermission()) {
                Toast.makeText(this, "Conceda a permissão do Shizuku primeiro", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            startForegroundService(Intent(this, MappingForegroundService::class.java))
            Toast.makeText(this, "Mapeamento iniciado", Toast.LENGTH_SHORT).show()
        }

        Shizuku.addRequestPermissionResultListener(permissionResultListener)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionResultListener)
        super.onDestroy()
    }

    private fun refreshStatus() {
        binding.statusText.text = when {
            !ShizukuPermissionManager.isShizukuAvailable() ->
                "Shizuku não está rodando. Abra o app Shizuku e ative o serviço (ADB wireless ou root)."
            !ShizukuPermissionManager.hasPermission() ->
                "Shizuku disponível, mas a permissão ainda não foi concedida."
            else -> "Shizuku pronto. Ative a Acessibilidade e inicie o mapeamento."
        }
    }

    private fun refreshMappingList() {
        listAdapter.clear()
        listAdapter.addAll(
            profile.mappings.map { m ->
                val tipo = if (m.hold) "hold" else "tap"
                "${KeyEvent.keyCodeToString(m.keyCode)} -> (${m.x}, ${m.y}) [$tipo] ${m.label}"
            }
        )
    }

    private fun showAddMappingDialog() {
        val view = LayoutInflater.from(this).inflate(android.R.layout.select_dialog_item, null)
        // Dialog simples feito com campos programáticos para manter o
        // primeiro marco enxuto (sem layout XML dedicado).
        val container = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(48, 24, 48, 24)
        }
        val keyCodeInput = EditText(this).apply {
            hint = "Nome da tecla (ex: KEYCODE_W)"
        }
        val xInput = EditText(this).apply {
            hint = "X (pixels)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val yInput = EditText(this).apply {
            hint = "Y (pixels)"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
        }
        val holdCheck = CheckBox(this).apply {
            text = "Manter toque enquanto a tecla estiver pressionada (hold)"
            isChecked = true
        }
        container.addView(keyCodeInput)
        container.addView(xInput)
        container.addView(yInput)
        container.addView(holdCheck)

        AlertDialog.Builder(this)
            .setTitle("Novo mapeamento")
            .setView(container)
            .setPositiveButton("Salvar") { _, _ ->
                val keyCode = KeyEvent.keyCodeFromString(keyCodeInput.text.toString().trim())
                val x = xInput.text.toString().toIntOrNull()
                val y = yInput.text.toString().toIntOrNull()
                if (keyCode == KeyEvent.KEYCODE_UNKNOWN || x == null || y == null) {
                    Toast.makeText(this, "Dados inválidos", Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                profile.mappings.add(KeyMapping(keyCode, x, y, holdCheck.isChecked))
                MappingProfile.save(applicationContext, profile)
                refreshMappingList()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
