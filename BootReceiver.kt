package com.jarvis.assistant

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (c.getSharedPreferences("j", 0).getBoolean("on", false))
            c.startForegroundService(Intent(c, ShakeService::class.java))
    }
}
