package com.syker.foxmap.ui

import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.ArrayAdapter
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.syker.foxmap.databinding.ActivityMainBinding
import com.syker.foxmap.mapping.GameProfile
import com.syker.foxmap.mapping.GameProfileStore
import com.syker.foxmap.shizuku.ShizukuPermissionManager
import rikka.shizuku.Shizuku

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var games: MutableList<GameProfile>
    private lateinit var listAdapter: ArrayAdapter<String>

    private val permissionResultListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, _ ->
            if (requestCode == ShizukuPermissionManager.REQUEST_CODE) {
                runOnUiThread { refreshStatus() }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        games = GameProfileStore.loadAll(applicationContext)
        listAdapter = ArrayAdapter(this, android.R.layout.simple_list_item_1, mutableListOf())
        binding.gameList.adapter = listAdapter
        refreshGameList()

        binding.gameList.setOnItemClickListener { _, _, position, _ ->
            val game = games[position]
            val launchIntent = packageManager.getLaunchIntentForPackage(game.packageName)
            if (launchIntent != null) {
                startActivity(launchIntent)
            } else {
                Toast.makeText(this, "Não foi possível abrir ${game.appName}", Toast.LENGTH_SHORT).show()
            }
        }

        binding.gameList.setOnItemLongClickListener { _, _, position, _ ->
            val game = games[position]
            AlertDialog.Builder(this)
                .setTitle("Remover ${game.appName}?")
                .setMessage("Os mapeamentos desse jogo serão apagados.")
                .setPositiveButton("Remover") { _, _ ->
                    GameProfileStore.remove(applicationContext, game.packageName)
                    games.removeAt(position)
                    refreshGameList()
                }
                .setNegativeButton("Cancelar", null)
                .show()
            true
        }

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

        binding.btnOverlayPermission.setOnClickListener {
            if (Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Permissão já concedida", Toast.LENGTH_SHORT).show()
            } else {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
            }
        }

        binding.btnAddGame.setOnClickListener { showAddGameDialog() }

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
        binding.statusText.text = buildString {
            append(
                when {
                    !ShizukuPermissionManager.isShizukuAvailable() -> "Shizuku não está rodando."
                    !ShizukuPermissionManager.hasPermission() -> "Shizuku disponível, falta conceder permissão."
                    else -> "Shizuku pronto."
                }
            )
            append(if (Settings.canDrawOverlays(this@MainActivity)) " Sobreposição OK." else " Falta permitir sobreposição.")
        }
    }

    private fun refreshGameList() {
        listAdapter.clear()
        listAdapter.addAll(games.map { "${it.appName}  (${it.mappings.size} teclas mapeadas)" })
    }

    private fun showAddGameDialog() {
        val launchables = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER),
            0
        ).sortedBy { it.loadLabel(packageManager).toString() }

        val alreadyAdded = games.map { it.packageName }.toSet()
        val candidates = launchables.filter { it.activityInfo.packageName !in alreadyAdded }
        val labels = candidates.map { it.loadLabel(packageManager).toString() }.toTypedArray()

        if (candidates.isEmpty()) {
            Toast.makeText(this, "Nenhum app novo encontrado", Toast.LENGTH_SHORT).show()
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Escolha o jogo/app")
            .setItems(labels) { _, which ->
                val info = candidates[which]
                val pkg = info.activityInfo.packageName
                val name = info.loadLabel(packageManager).toString()
                val profile = GameProfile(packageName = pkg, appName = name)
                GameProfileStore.upsert(applicationContext, profile)
                games.add(profile)
                refreshGameList()
                Toast.makeText(
                    this,
                    "Adicionado! Abra $name e toque no botão flutuante pra mapear.",
                    Toast.LENGTH_LONG
                ).show()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }
}
