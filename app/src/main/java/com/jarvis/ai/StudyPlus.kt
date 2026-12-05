package com.jarvis.ai

import android.app.Activity
import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.WeakHashMap

private fun plPrefs(c: Context) = c.getSharedPreferences("jarvis_plus", Context.MODE_PRIVATE)

private fun plPI(c: Context, code: Int, title: String, body: String): PendingIntent {
    val i = Intent(c, StudyPlusReceiver::class.java)
    i.putExtra("t", title)
    i.putExtra("b", body)
    i.putExtra("c", code)
    return PendingIntent.getBroadcast(c, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
}

private fun plBody(title: String, off: Int): String {
    if (off <= 0) return title
    val w = if (off < 60) {
        off.toString() + " मिनिटं"
    } else if (off < 1440) {
        (off / 60).toString() + " तास"
    } else {
        (off / 1440).toString() + " दिवस"
    }
    return title + " — " + w + " बाकी"
}

internal fun plNotify(c: Context, title: String, body: String, code: Int) {
    try {
        val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = "jarvis_plus"
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel(ch, "JARVIS reminders", NotificationManager.IMPORTANCE_HIGH))
        }
        val launch = c.packageManager.getLaunchIntentForPackage(c.packageName) ?: Intent()
        val pi = PendingIntent.getActivity(c, code, launch, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(c, ch) else Notification.Builder(c)
        b.setContentTitle(title)
        b.setContentText(body)
        b.setStyle(Notification.BigTextStyle().bigText(body))
        b.setSmallIcon(android.R.drawable.ic_popup_reminder)
        b.setContentIntent(pi)
        b.setAutoCancel(true)
        nm.notify(code, b.build())
    } catch (e: Exception) {
    }
}

internal fun plReschedule(c: Context): Int {
    var n = 0
    try {
        val sp = plPrefs(c)
        val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val old = sp.getString("codes", "") ?: ""
        for (s in old.split(",")) {
            val code = s.toIntOrNull() ?: continue
            am.cancel(plPI(c, code, "", ""))
        }
        val codes = ArrayList<String>()
        val arr = JSONArray(sp.getString("reminders", "[]") ?: "[]")
        val now = System.currentTimeMillis()
        for (i in 0 until arr.length()) {
            val r = arr.getJSONObject(i)
            if (r.optBoolean("done", false)) continue
            val ts = r.optLong("ts", 0L)
            val title = r.optString("title", "")
            val pre = r.optJSONArray("pre") ?: JSONArray().put(0)
            for (k in 0 until pre.length()) {
                val off = pre.optInt(k, 0)
                val at = ts - off * 60000L
                if (at <= now) continue
                val code = (r.optString("id", "") + "_" + off).hashCode() and 0x7fffffff
                try {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, plPI(c, code, "⏰ JARVIS", plBody(title, off)))
                    codes.add(code.toString())
                    n++
                } catch (e: Exception) {
                }
            }
        }
        sp.edit().putString("codes", codes.joinToString(",")).apply()
    } catch (e: Exception) {
    }
    return n
}

class StudyPlusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        plNotify(
            context,
            intent.getStringExtra("t") ?: "JARVIS",
            intent.getStringExtra("b") ?: "",
            intent.getIntExtra("c", 1)
        )
    }
}

class StudyPlusBoot : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        plReschedule(context)
    }
}

private fun plGemini(key: String, system: String, prompt: String): Pair<String, String> {
    var err = "Gemini कडून उत्तर आलं नाही."
    for (m in listOf("gemini-flash-latest", "gemini-flash-lite-latest")) {
        try {
            val body = JSONObject()
            body.put(
                "contents",
                JSONArray().put(
                    JSONObject().put("role", "user")
                        .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                )
            )
            body.put(
                "systemInstruction",
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system)))
            )
            body.put("generationConfig", JSONObject().put("maxOutputTokens", 8192))
            val url = URL("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent")
            val conn = url.openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("x-goog-api-key", key)
            conn.connectTimeout = 15000
            conn.readTimeout = 120000
            conn.doOutput = true
            conn.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) {
                err = "Gemini error " + code
                continue
            }
            val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                .optJSONObject("content")?.optJSONArray("parts")
            val sb = StringBuilder()
            if (parts != null) {
                for (k in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(k).optString("text", ""))
                }
            }
            if (sb.isNotEmpty()) return Pair(sb.toString(), "")
        } catch (e: Exception) {
            err = e.message ?: err
        }
    }
    return Pair("", err)
}

private class PlusBridge(
    private val act: Activity,
    private val web: WebView,
    private val onClose: () -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())

    private fun js(code: String) {
        ui.post {
            try {
                web.evaluateJavascript(code, null)
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun syllabus(): String = StudySyllabus.TEXT

    @JavascriptInterface
    fun load(name: String): String {
        if (name != "notes" && name != "weak" && name != "reminders") return "[]"
        return plPrefs(act).getString(name, "[]") ?: "[]"
    }

    @JavascriptInterface
    fun save(name: String, json: String) {
        if (name != "notes" && name != "weak") return
        plPrefs(act).edit().putString(name, json).apply()
    }

    @JavascriptInterface
    fun saveReminders(json: String): String {
        plPrefs(act).edit().putString("reminders", json).apply()
        val n = plReschedule(act)
        var msg = "सेव्ह झालं. " + n + " आठवणी लावल्या."
        if (!notifOk()) {
            msg += " Notification ची परवानगी द्या."
        }
        return msg
    }

    @JavascriptInterface
    fun notifOk(): Boolean {
        if (Build.VERSION.SDK_INT >= 33) {
            return act.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    @JavascriptInterface
    fun askNotif() {
        if (Build.VERSION.SDK_INT >= 33) {
            ui.post {
                try {
                    act.requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 4402)
                } catch (e: Exception) {
                }
            }
        }
    }

    @JavascriptInterface
    fun ask(id: String, system: String, prompt: String) {
        val key = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("key", "") ?: ""
        if (key.isEmpty()) {
            js("window.onAns(" + JSONObject.quote(id) + ",''," + JSONObject.quote("Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.") + ")")
            return
        }
        Thread {
            val r = plGemini(key, system, prompt)
            js("window.onAns(" + JSONObject.quote(id) + "," + JSONObject.quote(r.first) + "," + JSONObject.quote(r.second) + ")")
        }.start()
    }

    @JavascriptInterface
    fun calendar(title: String, ms: Double) {
        ui.post {
            try {
                val start = ms.toLong()
                val i = Intent(Intent.ACTION_INSERT)
                i.data = CalendarContract.Events.CONTENT_URI
                i.putExtra(CalendarContract.Events.TITLE, title)
                i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, start)
                i.putExtra(CalendarContract.EXTRA_EVENT_END_TIME, start + 3600000L)
                act.startActivity(i)
            } catch (e: Exception) {
                Toast.makeText(act, "Calendar app सापडलं नाही", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @JavascriptInterface
    fun copy(text: String) {
        ui.post {
            try {
                val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("JARVIS", text))
                Toast.makeText(act, "Copy केलं", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun close() {
        ui.post { onClose() }
    }
}

private class PlusSheet(private val act: Activity) {
    val root = FrameLayout(act)
    private val web = WebView(act)
    private var closed = false

    init {
        root.setBackgroundColor(Color.parseColor("#0B0F14"))
        root.isClickable = true
        root.isFocusableInTouchMode = true
        val keyL = View.OnKeyListener { _, keyCode, ev ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (ev.action == KeyEvent.ACTION_UP) {
                    close()
                }
                true
            } else {
                false
            }
        }
        root.setOnKeyListener(keyL)
        web.setOnKeyListener(keyL)
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        web.setBackgroundColor(Color.parseColor("#0B0F14"))
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.addJavascriptInterface(PlusBridge(act, web) { close() }, "Android")
        web.webViewClient = WebViewClient()
        val d = act.resources.displayMetrics.density
        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, (26 * d + 0.5f).toInt(), 0, 0)
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        web.loadDataWithBaseURL("https://jarvis.local/", StudyPlusUi.page(), "text/html", "UTF-8", null)
    }

    fun show() {
        val content = act.findViewById<ViewGroup>(android.R.id.content)
        content.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.requestFocus()
    }

    fun close() {
        if (closed) return
        closed = true
        try {
            (root.parent as? ViewGroup)?.removeView(root)
        } catch (e: Exception) {
        }
        try {
            web.stopLoading()
            web.removeJavascriptInterface("Android")
            web.loadUrl("about:blank")
            web.destroy()
        } catch (e: Exception) {
        }
    }
}

private val plBtns = WeakHashMap<Activity, Button>()
private val plSheets = WeakHashMap<Activity, PlusSheet>()

private fun plCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            plCollect(v.getChildAt(i), out)
        }
    }
}

private fun plOpen(act: Activity) {
    try {
        plSheets.remove(act)?.close()
        val s = PlusSheet(act)
        plSheets[act] = s
        s.show()
    } catch (e: Exception) {
        Toast.makeText(act, "स्क्रीन उघडता आली नाही: " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

private fun plPatch(act: Activity) {
    try {
        if (plBtns.containsKey(act)) return
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val all = ArrayList<View>()
        plCollect(content, all)
        var gear: Button? = null
        for (v in all) {
            if (v is Button && (v.text?.toString() ?: "") == "⚙") {
                gear = v
                break
            }
        }
        val g = gear ?: return
        val header = g.parent as? LinearLayout ?: return
        val d = act.resources.displayMetrics.density
        val btn = Button(act)
        btn.setAllCaps(false)
        btn.minWidth = 0
        btn.minHeight = 0
        btn.minimumWidth = 0
        btn.minimumHeight = 0
        btn.stateListAnimator = null
        btn.text = "📒"
        btn.textSize = 20f
        btn.setPadding(0, 0, 0, 0)
        btn.setBackgroundColor(Color.TRANSPARENT)
        btn.contentDescription = "Notes"
        btn.setOnClickListener { plOpen(act) }
        val size = (44f * d + 0.5f).toInt()
        header.addView(btn, header.indexOfChild(g), LinearLayout.LayoutParams(size, size))
        plBtns[act] = btn
    } catch (e: Exception) {
    }
}

private object PlusHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        plPatch(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        plPatch(activity)
        val h = Handler(Looper.getMainLooper())
        h.postDelayed({ plPatch(activity) }, 900L)
        h.postDelayed({ plPatch(activity) }, 2800L)
    }

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        plSheets.remove(activity)?.close()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        plSheets.remove(activity)?.close()
        plBtns.remove(activity)
    }
}

class StudyPlusInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        val app = c?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(PlusHook)
        if (c != null) {
            plReschedule(c)
        }
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<String>?,
        selection: String?,
        selectionArgs: Array<String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<String>?
    ): Int = 0
}
