package com.jarvis.assistant

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.*
import android.speech.*
import android.view.Gravity
import android.view.ViewGroup
import android.widget.TextView

class VoiceActivity : Activity() {
    private var sr: SpeechRecognizer? = null
    private lateinit var tv: TextView

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        tv = TextView(this).apply {
            text = "Listening…"; setTextColor(Color.WHITE); textSize = 20f
            gravity = Gravity.CENTER; setBackgroundColor(0xE6140028.toInt()); setPadding(40, 60, 40, 60)
        }
        setContentView(tv)
        window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        window.setGravity(Gravity.BOTTOM)
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            !SpeechRecognizer.isRecognitionAvailable(this)) {
            Speaker.say(this, "I need microphone access. Open the Jarvis app."); finish(); return
        }
        Handler(Looper.getMainLooper()).postDelayed({ listen() }, 300)
    }

    private fun listen() {
        val lang = getSharedPreferences("j", 0).getString("lang", "") ?: ""
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        if (lang.isNotBlank()) i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang)
        sr = SpeechRecognizer.createSpeechRecognizer(this).also { r ->
            r.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(p: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(v: Float) {}
                override fun onBufferReceived(b: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onEvent(t: Int, p: Bundle?) {}
                override fun onPartialResults(p: Bundle?) {
                    p?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.let { tv.text = it }
                }
                override fun onError(e: Int) {
                    if (e != SpeechRecognizer.ERROR_NO_MATCH && e != SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
                        Speaker.say(this@VoiceActivity, "Sorry, I couldn't listen.")
                    finish()
                }
                override fun onResults(res: Bundle?) {
                    val t = res?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                    finish()
                    if (!t.isNullOrBlank()) Agent.run(applicationContext, t)
                }
            })
            r.startListening(i)
        }
    }

    override fun onDestroy() { sr?.destroy(); super.onDestroy() }
}
