package com.jarvis.assistant

import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import android.provider.AlarmClock
import android.provider.ContactsContract
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Agent {
    @Volatile var running = false

    private const val SYSTEM = """You are Jarvis, a hands-free assistant that controls an Android phone for the user.
Each turn you get the user's command, the actions already done, and the current screen as a list like: [id] Class "text" desc="..." click/input/scroll.
Reply with ONE JSON object only, no prose, choosing one action:
{"action":"open_app","name":"WhatsApp"}
{"action":"tap","id":12}  {"action":"long_press","id":12}
{"action":"type","id":5,"text":"hello"}  (id optional = focused field)  {"action":"enter"}
{"action":"scroll","dir":"up|down|left|right"}
{"action":"back"} {"action":"home"} {"action":"recents"} {"action":"notifications"} {"action":"quick_settings"} {"action":"screenshot"} {"action":"lock"}
{"action":"call","target":"name or number"}
{"action":"alarm","hour":7,"minute":30,"label":"Wake up"} {"action":"timer","seconds":300}
{"action":"url","url":"https://..."} {"action":"search","query":"..."}
{"action":"flashlight","on":true} {"action":"volume","dir":"up|down"}
{"action":"wait"}
{"action":"say","text":"..."} (speak to the user and continue)
{"action":"done","text":"short spoken reply"} (task finished or just answering a question)
Rules: prefer direct actions (call, alarm, timer, url, open_app) over tapping when possible. Do one step at a time and check the next screen. Never pay, buy, transfer money, delete data or change passwords: use done to tell the user to do it themselves. Reply in the user's language. Keep spoken text short."""

    fun run(ctx: Context, cmd: String) {
        if (running) return
        running = true
        Thread {
            try { loop(ctx.applicationContext, cmd) }
            catch (e: Exception) { fail(ctx, e) }
            finally { running = false }
        }.start()
    }

    private fun fail(ctx: Context, e: Exception) {
        val m = e.message ?: e.javaClass.simpleName
        ctx.getSharedPreferences("j", 0).edit().putString("err", m).apply()
        Handler(Looper.getMainLooper()).post { Toast.makeText(ctx, "Jarvis error: $m", Toast.LENGTH_LONG).show() }
        Speaker.say(ctx, "Sorry, something went wrong. $m")
    }

    private fun loop(ctx: Context, cmd: String) {
        val p = ctx.getSharedPreferences("j", 0)
        if ((p.getString("key", "") ?: "").isBlank()) { Speaker.say(ctx, "Please add your Gemini API key in the Jarvis app."); return }
        val log = StringBuilder()
        for (step in 1..20) {
            val screen = JarvisAccess.inst?.dump() ?: "(Accessibility service is off, only direct actions work)"
            val msg = "Command: $cmd\nActions so far:\n${if (log.isEmpty()) "(none)" else log}\nCurrent screen:\n$screen"
            val raw = ask(p, msg)
            val o = try { parse(raw) } catch (e: Exception) { JSONObject().put("action", "done").put("text", raw.take(300)) }
            val act = o.optString("action")
            if (act == "done") { Speaker.say(ctx, o.optString("text", "Done.")); return }
            val res = try { exec(ctx, o) } catch (e: Exception) { "failed: ${e.message}" }
            log.append("$step. ${o}  -> $res\n")
            Thread.sleep(if (act == "wait") 1500 else 1000)
        }
        Speaker.say(ctx, "I stopped after too many steps.")
    }

    private fun parse(t: String): JSONObject {
        val a = t.indexOf('{'); val b = t.lastIndexOf('}')
        return JSONObject(t.substring(a, b + 1))
    }

    private fun ask(p: android.content.SharedPreferences, msg: String): String {
        var first = p.getString("model", "") ?: ""
        if (first.isBlank() || first.startsWith("claude") || first.startsWith("deepseek")) first = "gemini-3.5-flash-lite"
        val models = listOf(first, "gemini-3.8-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash").distinct()
        val body = JSONObject()
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYSTEM))))
            .put("contents", JSONArray().put(JSONObject().put("role", "user")
                .put("parts", JSONArray().put(JSONObject().put("text", msg)))))
            .put("generationConfig", JSONObject().put("maxOutputTokens", 2000).put("responseMimeType", "application/json"))
            .toString().toByteArray()
        var lastErr = "no response"
        for (m in models) {
            val c = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent").openConnection() as HttpURLConnection
            c.requestMethod = "POST"; c.doOutput = true; c.connectTimeout = 15000; c.readTimeout = 60000
            c.setRequestProperty("Content-Type", "application/json")
            c.setRequestProperty("x-goog-api-key", (p.getString("key", "") ?: "").trim())
            c.outputStream.use { it.write(body) }
            val code = c.responseCode
            val s = (if (code in 200..299) c.inputStream else c.errorStream).bufferedReader().readText()
            if (code in 200..299) {
                val parts = JSONObject(s).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (i in 0 until parts.length()) {
                    val part = parts.getJSONObject(i)
                    if (!part.optBoolean("thought", false)) sb.append(part.optString("text"))
                }
                return sb.toString()
            }
            val em = try { JSONObject(s).getJSONObject("error").getString("message") } catch (e: Exception) { s.take(150) }
            lastErr = "API $code: $em"
            if (code != 404 && code != 429 && code != 503 && code != 500) throw Exception(lastErr)
        }
        throw Exception(lastErr)
    }

    private fun start(ctx: Context, i: Intent) { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun exec(ctx: Context, o: JSONObject): String {
        val acc = JarvisAccess.inst
        when (o.optString("action")) {
            "open_app" -> {
                val pm = ctx.packageManager; val name = o.optString("name").lowercase()
                val apps = pm.getInstalledApplications(0).filter { pm.getLaunchIntentForPackage(it.packageName) != null }
                val m = apps.firstOrNull { pm.getApplicationLabel(it).toString().lowercase() == name }
                    ?: apps.firstOrNull { pm.getApplicationLabel(it).toString().lowercase().contains(name) }
                    ?: return "app not found"
                start(ctx, pm.getLaunchIntentForPackage(m.packageName)!!)
            }
            "tap" -> return if (acc?.click(o.optInt("id")) == true) "ok" else "failed"
            "long_press" -> return if (acc?.click(o.optInt("id"), true) == true) "ok" else "failed"
            "type" -> return if (acc?.setText(o.optInt("id", -1), o.optString("text")) == true) "ok" else "failed"
            "enter" -> return if (acc?.enter() == true) "ok" else "failed"
            "scroll" -> acc?.scroll(o.optString("dir", "down"))
            "back", "home", "recents", "notifications", "quick_settings", "screenshot", "lock" ->
                return if (acc?.global(o.optString("action")) == true) "ok" else "failed (accessibility off?)"
            "call" -> {
                var num = o.optString("target")
                if (num.any { it.isLetter() }) num = contactNumber(ctx, num) ?: return "contact not found"
                start(ctx, Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(num))))
            }
            "alarm" -> start(ctx, Intent(AlarmClock.ACTION_SET_ALARM)
                .putExtra(AlarmClock.EXTRA_HOUR, o.optInt("hour")).putExtra(AlarmClock.EXTRA_MINUTES, o.optInt("minute"))
                .putExtra(AlarmClock.EXTRA_MESSAGE, o.optString("label", "Jarvis")).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            "timer" -> start(ctx, Intent(AlarmClock.ACTION_SET_TIMER)
                .putExtra(AlarmClock.EXTRA_LENGTH, o.optInt("seconds")).putExtra(AlarmClock.EXTRA_SKIP_UI, true))
            "url" -> start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(o.optString("url"))))
            "search" -> start(ctx, Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, o.optString("query")))
            "flashlight" -> {
                val cm = ctx.getSystemService(Context.CAMERA_SERVICE) as CameraManager
                cm.setTorchMode(cm.cameraIdList[0], o.optBoolean("on", true))
            }
            "volume" -> (ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager).adjustStreamVolume(
                AudioManager.STREAM_MUSIC,
                if (o.optString("dir") == "down") AudioManager.ADJUST_LOWER else AudioManager.ADJUST_RAISE,
                AudioManager.FLAG_SHOW_UI)
            "say" -> Speaker.say(ctx, o.optString("text"))
            "wait" -> {}
            else -> return "unknown action"
        }
        return "ok"
    }

    private fun contactNumber(ctx: Context, name: String): String? {
        ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} LIKE ?", arrayOf("%$name%"), null)?.use {
            if (it.moveToFirst()) return it.getString(0)
        }
        return null
    }
}
