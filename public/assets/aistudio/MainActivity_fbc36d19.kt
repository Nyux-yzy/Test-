package com.nexora.touchengine

import android.app.Activity
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import rikka.shizuku.Shizuku

class MainActivity : Activity() {
    private lateinit var status: TextView
    private val permissionRequestCode = 4102

    private val permissionListener =
        Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
            if (requestCode == permissionRequestCode) {
                updateShizukuStatus()
                Toast.makeText(
                    this,
                    if (grantResult == android.content.pm.PackageManager.PERMISSION_GRANTED)
                        "Permissão Shizuku concedida"
                    else "Permissão Shizuku não concedida",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        buildScreen()
        updateShizukuStatus()
    }

    private fun buildScreen() {
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.TOP
            setPadding(24, 32, 24, 24)
            setBackgroundColor(0xFFF7F5FC.toInt())
        }

        val title = TextView(this).apply {
            text = "Nexora Touch Engine"
            textSize = 25f
            setTextColor(0xFF211B2B.toInt())
        }
        page.addView(title)

        val subtitle = TextView(this).apply {
            text = "Painel experimental de configuração X/Y"
            textSize = 14f
            setTextColor(0xFF625D6B.toInt())
            setPadding(0, 6, 0, 24)
        }
        page.addView(subtitle)

        status = TextView(this).apply {
            textSize = 14f
            setTextColor(0xFF315B40.toInt())
            setPadding(0, 12, 0, 12)
        }
        page.addView(status)

        addScaleControl(page, "Sensibilidade X", 1, 20)
        addScaleControl(page, "Sensibilidade Y", 1, 20)

        val areaTitle = TextView(this).apply {
            text = "Área selecionada"
            textSize = 17f
            setTextColor(0xFF211B2B.toInt())
            setPadding(0, 20, 0, 8)
        }
        page.addView(areaTitle)

        val area = android.widget.Spinner(this)
        val options = listOf("Tela inteira", "Lado esquerdo", "Lado direito")
        area.adapter = android.widget.ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, options
        )
        page.addView(area)

        val shizukuButton = Button(this).apply {
            text = "Conectar / solicitar permissão Shizuku"
            setOnClickListener { requestShizukuPermission() }
        }
        page.addView(shizukuButton)

        val note = TextView(this).apply {
            text = "\nImportante: este módulo é um painel-base. Os valores X/Y são configurações locais e não alteram os toques dos jogos. O Android não oferece a apps comuns uma API para multiplicar globalmente eventos de toque; Shizuku, por si só, não concede esse acesso."
            textSize = 13f
            setTextColor(0xFF625D6B.toInt())
            setPadding(0, 18, 0, 0)
        }
        page.addView(note)

        setContentView(page)
    }

    private fun addScaleControl(parent: LinearLayout, label: String, min: Int, max: Int) {
        val valueLabel = TextView(this).apply {
            text = "$label: 1x"
            textSize = 17f
            setTextColor(0xFF211B2B.toInt())
            setPadding(0, 18, 0, 4)
        }
        parent.addView(valueLabel)

        val seek = SeekBar(this).apply {
            this.max = max - min
            progress = 0
            contentDescription = label
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    valueLabel.text = "$label: ${progress + min}x"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        parent.addView(seek)
    }

    private fun requestShizukuPermission() {
        if (!Shizuku.pingBinder()) {
            Toast.makeText(
                this,
                "Abra o Shizuku e inicie o serviço primeiro",
                Toast.LENGTH_LONG
            ).show()
            updateShizukuStatus()
            return
        }

        when {
            Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED ->
                updateShizukuStatus()
            Shizuku.shouldShowRequestPermissionRationale() ->
                Toast.makeText(this, "Autorize o acesso nas configurações do Shizuku", Toast.LENGTH_LONG).show()
            else -> Shizuku.requestPermission(permissionRequestCode)
        }
    }

    private fun updateShizukuStatus() {
        val running = Shizuku.pingBinder()
        val granted = running &&
            Shizuku.checkSelfPermission() == android.content.pm.PackageManager.PERMISSION_GRANTED
        status.text = when {
            !running -> "Shizuku: serviço não iniciado"
            granted -> "Shizuku: conectado e autorizado"
            else -> "Shizuku: conectado, aguardando autorização"
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }
}
