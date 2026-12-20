package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.ViewGroup
import android.widget.*

class MainActivity : Activity() {
    private lateinit var status: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("j", 0)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 60, 40, 40); setBackgroundColor(0xFF140028.toInt()) }
        fun label(t: String) = TextView(this).apply { text = t; setTextColor(Color.WHITE); setPadding(0, 24, 0, 4) }
        fun field(k: String, hint: String, def: String = "", secret: Boolean = false) = EditText(this).apply {
            setText(p.getString(k, def)); this.hint = hint; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        fun btn(t: String, f: () -> Unit) = Button(this).apply { text = t; setOnClickListener { f() } }

        col.addView(TextView(this).apply { text = "Jarvis"; textSize = 30f; setTextColor(0xFFFFB300.toInt()) })
        col.addView(label("Gemini API key (free: aistudio.google.com/apikey)"))
        val key = field("key", "AIza...", secret = true); col.addView(key)
        col.addView(label("Model"))
        val model = field("model", "model", "gemini-3.5-flash-lite"); col.addView(model)
        col.addView(label("Voice language (e.g. en-IN, hi-IN, en-US). Blank = phone language"))
        val lang = field("lang", "en-IN"); col.addView(lang)
        col.addView(btn("Save") {
            p.edit().putString("key", key.text.toString().trim()).putString("model", model.text.toString().trim())
                .putString("lang", lang.text.toString().trim()).apply(); toast("Saved")
        })
        col.addView(label("Setup (do all 4)"))
        col.addView(btn("1. Turn on Accessibility (screen control)") { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) })
        col.addView(btn("2. Allow display over other apps") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        })
        col.addView(btn("3. Disable battery optimisation") {
            startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName")))
        })
        col.addView(btn("4. Start Jarvis (shake twice to talk)") {
            p.edit().putBoolean("on", true).apply()
            startForegroundService(Intent(this, ShakeService::class.java)); refresh()
        })
        col.addView(btn("Stop Jarvis") {
            p.edit().putBoolean("on", false).apply(); stopService(Intent(this, ShakeService::class.java)); refresh()
        })
        col.addView(btn("Test: talk now") { startActivity(Intent(this, VoiceActivity::class.java)) })
        status = TextView(this).apply { setTextColor(Color.LTGRAY); setPadding(0, 30, 0, 0) }
        col.addView(status)
        setContentView(ScrollView(this).apply { addView(col, ViewGroup.LayoutParams(-1, -2)) })
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS,
            Manifest.permission.CALL_PHONE, Manifest.permission.READ_CONTACTS, Manifest.permission.CAMERA), 1)
    }

    override fun onResume() { super.onResume(); refresh() }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_SHORT).show()
    private fun refresh() {
        status.text = "Accessibility: ${if (JarvisAccess.inst != null) "ON" else "OFF"}\n" +
            "Overlay permission: ${if (Settings.canDrawOverlays(this)) "ON" else "OFF"}\n" +
            "Shake listener: ${if (getSharedPreferences("j", 0).getBoolean("on", false)) "ON" else "OFF"}\n" +
            "Last error: ${getSharedPreferences("j", 0).getString("err", "none")}"
    }
}
