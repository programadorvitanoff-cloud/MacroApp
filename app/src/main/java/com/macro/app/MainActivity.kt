package com.macro.app

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 120, 48, 48)
        }
        col.addView(TextView(this).apply { text = "Macro"; textSize = 28f })
        status = TextView(this).apply { textSize = 16f; setPadding(0, 24, 0, 24) }
        col.addView(status)
        col.addView(Button(this).apply {
            text = "1. Activar servicio de accesibilidad"
            setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        })
        col.addView(Button(this).apply {
            text = "2. Mostrar panel flotante"
            setOnClickListener {
                val s = MacroService.instance
                if (s == null) Toast.makeText(this@MainActivity, "Activa primero el servicio", Toast.LENGTH_SHORT).show()
                else s.showPanel()
            }
        })
        col.addView(TextView(this).apply {
            textSize = 14f
            setPadding(0, 32, 0, 0)
            text = "Panel: ＋ círculo manual · 📍 círculo en tu último click detectado · " +
                "⏺ grabar (tus toques se vuelven círculos) · ▶ reproducir · 🔁 bucle · ⏱ intervalo · 🗑 borrar · ✕ cerrar.\n\n" +
                "Arrastra los círculos para moverlos. Mantén presionado un círculo para borrarlo."
        })
        setContentView(col)
    }

    override fun onResume() {
        super.onResume()
        status.text = if (MacroService.instance != null) "Servicio: ACTIVO ✔" else "Servicio: inactivo"
    }
}
