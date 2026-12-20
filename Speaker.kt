package com.jarvis.assistant

import android.content.Context
import android.speech.tts.TextToSpeech
import java.util.Locale

object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private val pending = ArrayList<String>()

    @Synchronized
    fun say(ctx: Context, text: String) {
        if (tts == null) {
            tts = TextToSpeech(ctx.applicationContext) { s ->
                synchronized(this) {
                    ready = s == TextToSpeech.SUCCESS
                    if (ready) {
                        val lang = ctx.getSharedPreferences("j", 0).getString("lang", "") ?: ""
                        tts!!.language = if (lang.isBlank()) Locale.getDefault() else Locale.forLanguageTag(lang)
                        pending.forEach { tts!!.speak(it, TextToSpeech.QUEUE_ADD, null, null) }
                        pending.clear()
                    }
                }
            }
        }
        if (ready) tts!!.speak(text, TextToSpeech.QUEUE_ADD, null, null) else pending.add(text)
    }
}
