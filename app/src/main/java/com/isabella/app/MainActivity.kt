package com.isabella.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var prefs: SharedPreferences

    private fun dp(n: Int) = (n * resources.displayMetrics.density).toInt()
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        prefs = getSharedPreferences("isabella", Context.MODE_PRIVATE)

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), dp(56), dp(24), dp(32))
        }
        val root = ScrollView(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.WHITE, 0xFFD5D8DD.toInt())
            )
            isFillViewport = true
            addView(col)
        }

        fun label(t: String, size: Float, bold: Boolean = false) = TextView(this).apply {
            text = t
            textSize = size
            setTextColor(0xFF2E3238.toInt())
            setPadding(0, dp(14), 0, dp(4))
            if (bold) setTypeface(null, Typeface.BOLD)
        }

        fun field(key: String, hint: String, def: String = "", secret: Boolean = false, lines: Int = 1) =
            EditText(this).apply {
                setText(prefs.getString(key, def))
                this.hint = hint
                inputType = InputType.TYPE_CLASS_TEXT or when {
                    secret -> InputType.TYPE_TEXT_VARIATION_PASSWORD
                    lines > 1 -> InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    else -> 0
                }
                if (lines > 1) {
                    minLines = lines
                    gravity = Gravity.TOP
                }
            }

        fun button(t: String, onClick: () -> Unit) = Button(this).apply {
            text = t
            isAllCaps = false
            setOnClickListener { onClick() }
        }

        val key = field("key", "Clave de API de Anthropic", secret = true)
        val model = field("model", "Modelo", "claude-sonnet-5-5")
        val rules = field("rules", "Una regla por línea", lines = 5)

        col.addView(label("Isabella", 40f, true))
        col.addView(label("Di «Isabella» y pídeme lo que quieras.", 16f))

        col.addView(label("1. Permisos", 18f, true))
        col.addView(button("Dar permisos básicos") { askPerms() })
        col.addView(button("Acceso a notificaciones") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        })

        col.addView(label("2. Tu clave y el modelo", 18f, true))
        col.addView(key)
        col.addView(model)

        col.addView(label("3. Reglas que siempre recordaré", 18f, true))
        col.addView(rules)

        col.addView(label("4. Activar", 18f, true))
        col.addView(button("Guardar y activar a Isabella") {
            prefs.edit()
                .putString("key", key.text.toString().trim())
                .putString("model", model.text.toString().trim().ifEmpty { "claude-sonnet-5-5" })
                .putString("rules", rules.text.toString().trim())
                .apply()
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                toast("Primero da los permisos básicos")
            } else {
                startForegroundService(Intent(this, IsabellaService::class.java))
                toast("Isabella está activa. Puedes bloquear el teléfono; el aviso permanente indica que el micrófono está activo.")
            }
        })
        col.addView(button("Detener") {
            stopService(Intent(this, IsabellaService::class.java))
        })

        setContentView(root)
    }

    private fun askPerms() {
        val p = mutableListOf(
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.SEND_SMS
        )
        if (Build.VERSION.SDK_INT >= 33) p.add(Manifest.permission.POST_NOTIFICATIONS)
        requestPermissions(p.toTypedArray(), 1)
    }
}
