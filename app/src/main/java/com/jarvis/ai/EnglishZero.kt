package com.jarvis.ai

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.database.Cursor
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.min

// ---------- Gemini ला सूचना (सगळं JSON मध्ये) ----------

private const val EZ_J_LESSON =
    """{"title":"","goal_mr":"","explain_mr":["",""],"items":[{"en":"","mr":"","pron":"","ex_en":"","ex_mr":"","ex_pron":""}],"dialogue":[{"who":"A","en":"","mr":"","pron":""}],"quiz":[{"q":"","options":["","","",""],"answer":0,"explanation":""}]}"""
private const val EZ_J_SAY =
    """{"english":"","pron":"","note_mr":"","alts":[{"en":"","pron":"","note_mr":""}],"words":[{"en":"","mr":"","pron":""}]}"""
private const val EZ_J_CHECK =
    """{"corrected":"","pron":"","ok":true,"mistakes_mr":[""],"tip_mr":"","practice":["",""]}"""

private fun ezPrompt(kind: String, p: JSONObject): Pair<String, String>? {
    return when (kind) {
        "lesson" -> {
            val rule = when (p.optInt("level", 0)) {
                0 -> "Level 0: only single words and phrases of 2 to 4 words."
                1 -> "Level 1: simple sentences of up to 7 words."
                2 -> "Level 2: simple hospital sentences of up to 9 words."
                else -> "Level 3: short texts made of simple sentences."
            }
            Pair(
                "You teach English from zero to a Marathi-speaking adult who cannot read English well and wants to work as a nurse. " +
                    rule + " Output JSON only in exactly this form: " + EZ_J_LESSON + " " +
                    "Rules: every English word or sentence must have pron (how to read it using Devanagari letters, for example हॉस्पिटल) " +
                    "and mr (its Marathi meaning). goal_mr is one short Marathi sentence. " +
                    "explain_mr has 3 to 5 very short steps in simple Marathi explaining the idea or rule. " +
                    "items has 8 to 10 entries; ex_en, ex_mr and ex_pron give one tiny example sentence for the item (empty if not needed). " +
                    "dialogue has 4 to 6 short lines between A and B using the lesson words. " +
                    "quiz has exactly 5 multiple-choice questions written in Marathi or very simple English with 4 options each; " +
                    "answer is the 0-based index of the correct option; explanation is in simple Marathi. " +
                    "Keep the English correct, very simple and useful in daily life and in hospitals.",
                "Lesson title: " + p.optString("title") + ". Topic: " + p.optString("topic") + "."
            )
        }
        "say" -> Pair(
            "You help a Marathi-speaking beginner say things in English. Output JSON only in exactly this form: " + EZ_J_SAY + " " +
                "english is the best simple, correct, natural English for the student's meaning (suitable for daily life or a hospital). " +
                "pron is how to read it in Devanagari letters. note_mr is one short Marathi tip. " +
                "alts has up to 2 other ways (a more polite one and a simpler one). words has 3 to 6 key words with Marathi meaning and Devanagari pron.",
            "Student says (Marathi or Hinglish): " + p.optString("text")
        )
        "check" -> Pair(
            "You check English written by a Marathi-speaking beginner. Output JSON only in exactly this form: " + EZ_J_CHECK + " " +
                "corrected is the sentence with all mistakes fixed (keep it simple). pron is how to read corrected in Devanagari letters. " +
                "ok is true only if there were no mistakes. mistakes_mr lists each mistake in one short simple Marathi sentence showing wrong and right. " +
                "tip_mr is one short Marathi tip. practice has 2 new simple sentences using the same rule.",
            "Student wrote: " + p.optString("text")
        )
        else -> null
    }
}

private fun ezJson(s: String): String {
    val a = s.indexOf('{')
    val b = s.lastIndexOf('}')
    return if (a >= 0 && b > a) s.substring(a, b + 1) else s
}

private fun ezCall(key: String, system: String, prompt: String): String? {
    val models = listOf("gemini-flash-latest", "gemini-flash-lite-latest")
    for (pass in 0 until 2) {
        for (m in models) {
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
                body.put(
                    "generationConfig",
                    JSONObject().put("maxOutputTokens", 8192).put("responseMimeType", "application/json")
                )
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("x-goog-api-key", key)
                conn.connectTimeout = 15000
                conn.readTimeout = 90000
                conn.doOutput = true
                conn.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) continue
                val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                val sb = StringBuilder()
                for (k in 0 until parts.length()) {
                    sb.append(parts.getJSONObject(k).optString("text", ""))
                }
                if (sb.isNotEmpty()) return sb.toString()
            } catch (e: Exception) {
            }
        }
        try {
            Thread.sleep(1500)
        } catch (e: Exception) {
        }
    }
    return null
}

// ---------- HTML स्क्रीनशी जोड ----------

private class EzBridge(
    private val act: Activity,
    private val web: WebView,
    private val onClose: () -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var gen = 0
    @Volatile private var dead = false
    private var rec: SpeechRecognizer? = null
    private var local: TextToSpeech? = null
    private var localReady = false
    private var pending: Pair<String, Boolean>? = null

    private fun prefs() = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    private fun js(code: String) {
        ui.post {
            if (!dead) {
                try {
                    web.evaluateJavascript(code, null)
                } catch (e: Exception) {
                }
            }
        }
    }

    private fun call(fn: String, vararg args: String) {
        val sb = StringBuilder("window.")
        sb.append(fn).append("(")
        for ((i, a) in args.withIndex()) {
            if (i > 0) sb.append(",")
            sb.append(JSONObject.quote(a))
        }
        sb.append(")")
        js(sb.toString())
    }

    private fun field(name: String): Any? {
        return try {
            val f = act.javaClass.getDeclaredField(name)
            f.isAccessible = true
            f.get(act)
        } catch (e: Exception) {
            null
        }
    }

    fun shutdown() {
        dead = true
        gen++
        try {
            rec?.cancel()
            rec?.destroy()
        } catch (e: Exception) {
        }
        try {
            local?.stop()
            local?.shutdown()
        } catch (e: Exception) {
        }
        try {
            (field("tts") as? TextToSpeech)?.stop()
        } catch (e: Exception) {
        }
    }

    // ----- आवाज -----

    private fun doLocal(text: String, slow: Boolean) {
        val t = local ?: return
        t.setSpeechRate(if (slow) 0.55f else 0.95f)
        t.setPitch(1.0f)
        t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ez")
    }

    private fun speakLocal(text: String, slow: Boolean) {
        if (local == null) {
            pending = Pair(text, slow)
            local = TextToSpeech(act.applicationContext) { st ->
                if (st == TextToSpeech.SUCCESS) {
                    val r = local?.setLanguage(Locale("en", "IN"))
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        local?.setLanguage(Locale.US)
                    }
                    localReady = true
                    val pd = pending
                    pending = null
                    if (pd != null) doLocal(pd.first, pd.second)
                }
            }
            return
        }
        if (localReady) {
            doLocal(text, slow)
        } else {
            pending = Pair(text, slow)
        }
    }

    private fun speakCharon(text: String) {
        val t = field("tts") as? TextToSpeech
        if (t != null) {
            t.speak(text, TextToSpeech.QUEUE_FLUSH, null, "ez")
        } else {
            speakLocal(text, false)
        }
    }

    @JavascriptInterface
    fun speak(text: String, slow: Boolean) {
        ui.post {
            try {
                val v = prefs().getString("ez_voice", "charon") ?: "charon"
                if (v == "phone" || slow) speakLocal(text, slow) else speakCharon(text)
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun stopSpeak() {
        ui.post {
            try {
                local?.stop()
            } catch (e: Exception) {
            }
            try {
                (field("tts") as? TextToSpeech)?.stop()
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun setVoice(v: String) {
        prefs().edit().putString("ez_voice", if (v == "phone") "phone" else "charon").apply()
    }

    // ----- ऐकणं (उच्चार तपासणी) -----

    private val listener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {}
        override fun onBeginningOfSpeech() {}
        override fun onRmsChanged(rmsdB: Float) {}
        override fun onBufferReceived(buffer: ByteArray?) {}
        override fun onEndOfSpeech() {}

        override fun onError(error: Int) {
            call("enHeard", "", error.toString())
        }

        override fun onResults(results: Bundle?) {
            val list = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (list != null && list.isNotEmpty()) {
                call("enHeard", list[0], "")
            } else {
                call("enHeard", "", "7")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val list = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            if (list != null && list.isNotEmpty()) {
                call("enPartial", list[0])
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) {}
    }

    @JavascriptInterface
    fun listen() {
        ui.post {
            if (act.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                try {
                    act.requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 4600)
                } catch (e: Exception) {
                }
                call("enHeard", "", "perm")
            } else {
                try {
                    val r: SpeechRecognizer = rec ?: SpeechRecognizer.createSpeechRecognizer(act).also {
                        it.setRecognitionListener(listener)
                        rec = it
                    }
                    val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "en-IN")
                    i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    r.startListening(i)
                } catch (e: Exception) {
                    call("enHeard", "", "5")
                }
            }
        }
    }

    @JavascriptInterface
    fun stopListen() {
        ui.post {
            try {
                rec?.cancel()
            } catch (e: Exception) {
            }
        }
    }

    // ----- साठवण -----

    @JavascriptInterface
    fun hasKey(): Boolean = (prefs().getString("key", "") ?: "").isNotEmpty()

    @JavascriptInterface
    fun voice(): String = prefs().getString("ez_voice", "charon") ?: "charon"

    @JavascriptInterface
    fun progGet(): String = prefs().getString("ez_prog", "{}") ?: "{}"

    @JavascriptInterface
    fun progSave(json: String) {
        prefs().edit().putString("ez_prog", json).apply()
    }

    @JavascriptInterface
    fun lessonGet(id: String): String {
        return try {
            JSONObject(prefs().getString("ez_lessons", "{}") ?: "{}").optString(id, "")
        } catch (e: Exception) {
            ""
        }
    }

    @JavascriptInterface
    fun lessonPut(id: String, json: String) {
        try {
            val o = JSONObject(prefs().getString("ez_lessons", "{}") ?: "{}")
            o.put(id, json)
            prefs().edit().putString("ez_lessons", o.toString()).apply()
        } catch (e: Exception) {
        }
    }

    @JavascriptInterface
    fun close() {
        ui.post { onClose() }
    }

    @JavascriptInterface
    fun run(kindFull: String, payload: String) {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("enRes", kindFull, "", "Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.")
            return
        }
        Thread {
            try {
                val kind = kindFull.substringBefore(':')
                val pr = ezPrompt(kind, JSONObject(payload))
                if (pr == null) {
                    if (my == gen) call("enRes", kindFull, "", "हा प्रकार माहीत नाही.")
                } else {
                    val r = ezCall(key, pr.first, pr.second)
                    if (my == gen) {
                        if (r == null) {
                            call("enRes", kindFull, "", "Gemini कडून उत्तर आलं नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
                        } else {
                            call("enRes", kindFull, ezJson(r), "")
                        }
                    }
                }
            } catch (e: Exception) {
                if (my == gen) call("enRes", kindFull, "", "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }
}

// ---------- खालून येणारी इंग्लिश-स्क्रीन ----------

private class EzSheet(private val act: Activity) {
    private val d = act.resources.displayMetrics.density
    val root = FrameLayout(act)
    private val web = WebView(act)
    private var bridge: EzBridge? = null
    private var closed = false

    private fun dp(v: Int): Int = (v * d + 0.5f).toInt()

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

        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(26), 0, 0)
        val bar = LinearLayout(act)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(dp(16), 0, dp(6), dp(4))
        val title = TextView(act)
        title.text = "इंग्लिश शिका"
        title.textSize = 17f
        title.letterSpacing = 0.05f
        title.setTextColor(Color.CYAN)
        val x = TextView(act)
        x.text = "✕"
        x.textSize = 22f
        x.setTextColor(Color.parseColor("#C9D6E4"))
        x.gravity = Gravity.CENTER
        x.setPadding(dp(14), dp(6), dp(14), dp(6))
        x.setOnClickListener { close() }
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(x, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.setSupportZoom(false)
        web.setBackgroundColor(Color.parseColor("#0B0F14"))
        web.isFocusable = true
        web.isFocusableInTouchMode = true
        web.webViewClient = WebViewClient()

        val br = EzBridge(act, web) { close() }
        bridge = br
        web.addJavascriptInterface(br, "Android")
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        web.loadDataWithBaseURL("https://jarvis.local/", EZ_HTML, "text/html", "UTF-8", null)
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
            bridge?.shutdown()
        } catch (e: Exception) {
        }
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

// ---------- वरच्या पट्टीतलं "A" बटण ----------

private class EzIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val t = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
        canvas.scale(s, s)
        p.color = Color.parseColor("#FFD76A")
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = 1.8f
        canvas.drawRoundRect(RectF(3f, 4f, 21f, 16f), 3f, 3f, p)
        path.reset()
        path.moveTo(8f, 16f)
        path.lineTo(7f, 21f)
        path.lineTo(12.5f, 16f)
        canvas.drawPath(path, p)
        t.color = Color.parseColor("#FFD76A")
        t.style = Paint.Style.FILL
        t.textAlign = Paint.Align.CENTER
        t.textSize = 9f
        t.isFakeBoldText = true
        canvas.drawText("A", 12f, 13.2f, t)
        canvas.restore()
    }

    override fun setAlpha(alpha: Int) {
        p.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        p.colorFilter = colorFilter
    }

    @Suppress("DEPRECATION")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}

private val ezBtns = WeakHashMap<Activity, Button>()
private val ezSheets = WeakHashMap<Activity, EzSheet>()

private fun ezCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            ezCollect(v.getChildAt(i), out)
        }
    }
}

private fun ezOpen(act: Activity) {
    try {
        ezSheets.remove(act)?.close()
        val s = EzSheet(act)
        ezSheets[act] = s
        s.show()
    } catch (e: Exception) {
        Toast.makeText(act, "इंग्लिश-स्क्रीन उघडता आली नाही: " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

private fun ezPatch(act: Activity) {
    try {
        if (ezBtns.containsKey(act)) return
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val all = ArrayList<View>()
        ezCollect(content, all)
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
        btn.text = ""
        btn.setPadding(0, 0, 0, 0)
        val bg = GradientDrawable()
        bg.shape = GradientDrawable.OVAL
        bg.setColor(Color.TRANSPARENT)
        val layers = LayerDrawable(arrayOf<Drawable>(bg, EzIcon()))
        val inset = (11f * d).toInt()
        layers.setLayerInset(1, inset, inset, inset, inset)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.WHITE)
        btn.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), layers, mask)
        btn.contentDescription = "English"
        btn.setOnClickListener { ezOpen(act) }
        val size = (44f * d + 0.5f).toInt()
        header.addView(btn, header.indexOfChild(g), LinearLayout.LayoutParams(size, size))
        ezBtns[act] = btn
    } catch (e: Exception) {
    }
}

private object EzHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        ezPatch(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        ezPatch(activity)
        val h = Handler(Looper.getMainLooper())
        h.postDelayed({ ezPatch(activity) }, 800L)
        h.postDelayed({ ezPatch(activity) }, 2500L)
    }

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        ezSheets.remove(activity)?.close()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        ezSheets.remove(activity)?.close()
        ezBtns.remove(activity)
    }
}

// app सुरू होताना हा आपोआप चालतो
class EnglishZeroInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        val app = c?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(EzHook)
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

// ---------- स्क्रीनचं HTML + JavaScript ----------

private const val EZ_HTML = """<!DOCTYPE html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*{box-sizing:border-box}
body{margin:0;padding:14px;background:#0B0F14;color:#E6E8EB;font-family:sans-serif;font-size:17px;line-height:1.5}
.tabs{display:flex;gap:8px;overflow-x:auto;margin:8px 0 10px}
.tab{flex:0 0 auto;padding:9px 14px;border-radius:20px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:14px}
.tab.on{background:#00E5FF;color:#001018;border-color:#00E5FF;font-weight:bold}
.hide{display:none}
.card{background:#10161F;border:1px solid #1E2A38;border-radius:16px;padding:14px;margin:10px 0}
.big{font-size:26px;font-weight:bold;color:#fff}
.mid{font-size:19px;color:#fff}
.pr{color:#7DF9FF;font-size:15px}
.mr{color:#FFD76A;font-size:16px}
.small{font-size:13px;color:#8A8F98}
.btn{padding:11px 16px;border-radius:22px;border:0;font-size:15px;background:#1B2A3A;color:#00E5FF;margin:6px 6px 0 0}
.btn.p{background:#00E5FF;color:#001018;font-weight:bold}
.sp{padding:6px 11px;border-radius:16px;border:0;background:#16202C;color:#7DF9FF;font-size:15px;margin-left:4px}
.row{display:flex;align-items:center;justify-content:space-between;gap:8px}
.lv{font-size:14px;color:#00E5FF;margin:18px 0 6px;font-weight:bold}
.ls{display:flex;align-items:center;justify-content:space-between;padding:13px 14px;border-radius:14px;background:#10161F;border:1px solid #1E2A38;margin:8px 0;font-size:16px}
.ls.done{border-color:#1FBF7A}
.ok{color:#1FBF7A}
.no{color:#FF8A8A}
textarea{width:100%;min-height:84px;background:#121A24;color:#fff;border:1px solid #223042;border-radius:14px;padding:12px;font-size:16px;font-family:inherit}
.o{display:block;width:100%;text-align:left;margin:8px 0;padding:12px;border-radius:12px;border:1px solid #2A3646;background:#141C26;color:#E6E8EB;font-size:15px}
.o.ok{background:#0E3B2A;border-color:#1FBF7A;color:#fff}
.o.no{background:#3B1420;border-color:#E5484D;color:#fff}
.chip{display:inline-block;padding:6px 12px;border-radius:16px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:13px;margin:0 6px 6px 0}
.chip.on{background:#FFD76A;color:#1A1200;border-color:#FFD76A;font-weight:bold}
</style></head><body>

<div id="main">
  <div class="small" id="vc"></div>
  <div class="tabs" id="tabs"></div>
  <div id="st" class="hide"></div>
  <div id="er" class="hide"></div>
  <div id="body"></div>
</div>
<div id="quiz" class="hide"></div>

<script>
var TABS=[['learn','शिका'],['rev','उजळणी'],['say','कसं म्हणू?'],['chk','तपासा'],['prog','प्रगती']];
var LV=['स्तर 0: अक्षरं, अंक आणि पहिले शब्द','स्तर 1: सोपी वाक्यं','स्तर 2: दवाखान्यातलं इंग्लिश','स्तर 3: वाचन, लेखन आणि बोलणं'];
var AL=[['A','ए','Apple','ॲपल'],['B','बी','Ball','बॉल'],['C','सी','Cat','कॅट'],['D','डी','Dog','डॉग'],['E','ई','Egg','एग'],['F','एफ','Fish','फिश'],['G','जी','Goat','गोट'],['H','एच','Hat','हॅट'],['I','आय','Ink','इंक'],['J','जे','Jug','जग'],['K','के','Kite','काइट'],['L','एल','Lamp','लॅम्प'],['M','एम','Man','मॅन'],['N','एन','Nest','नेस्ट'],['O','ओ','Orange','ऑरेंज'],['P','पी','Pen','पेन'],['Q','क्यू','Queen','क्वीन'],['R','आर','Rat','रॅट'],['S','एस','Sun','सन'],['T','टी','Tea','टी'],['U','यू','Umbrella','अम्ब्रेला'],['V','व्ही','Van','व्हॅन'],['W','डब्ल्यू','Watch','वॉच'],['X','एक्स','X-ray','एक्स-रे'],['Y','वाय','Yes','येस'],['Z','झेड','Zebra','झेब्रा']];
var N20=[['1','one','वन'],['2','two','टू'],['3','three','थ्री'],['4','four','फोर'],['5','five','फाइव्ह'],['6','six','सिक्स'],['7','seven','सेव्हन'],['8','eight','एट'],['9','nine','नाइन'],['10','ten','टेन'],['11','eleven','इलेव्हन'],['12','twelve','ट्वेल्व्ह'],['13','thirteen','थर्टीन'],['14','fourteen','फोर्टीन'],['15','fifteen','फिफ्टीन'],['16','sixteen','सिक्स्टीन'],['17','seventeen','सेव्हन्टीन'],['18','eighteen','एटीन'],['19','nineteen','नाइनटीन'],['20','twenty','ट्वेंटी']];
var N100=[['30','thirty','थर्टी'],['40','forty','फोर्टी'],['50','fifty','फिफ्टी'],['60','sixty','सिक्स्टी'],['70','seventy','सेव्हन्टी'],['80','eighty','एटी'],['90','ninety','नाइनटी'],['100','one hundred','वन हंड्रेड'],['72','seventy two','सेव्हन्टी टू'],['98','ninety eight','नाइनटी एट'],['120','one hundred twenty','वन हंड्रेड ट्वेंटी']];
var CAL=[['Monday','सोमवार','मंडे'],['Tuesday','मंगळवार','ट्यूजडे'],['Wednesday','बुधवार','वेन्सडे'],['Thursday','गुरुवार','थर्सडे'],['Friday','शुक्रवार','फ्रायडे'],['Saturday','शनिवार','सॅटरडे'],['Sunday','रविवार','सन्डे'],['January','जानेवारी','जॅन्युअरी'],['February','फेब्रुवारी','फेब्रुअरी'],['March','मार्च','मार्च'],['April','एप्रिल','एप्रिल'],['May','मे','मे'],['June','जून','जून'],['July','जुलै','जुलै'],['August','ऑगस्ट','ऑगस्ट'],['September','सप्टेंबर','सप्टेंबर'],['October','ऑक्टोबर','ऑक्टोबर'],['November','नोव्हेंबर','नोव्हेंबर'],['December','डिसेंबर','डिसेंबर']];

var CUR=[
{lv:0,id:'a1',t:'अक्षरं A ते G',type:'alpha',from:0,to:6},
{lv:0,id:'a2',t:'अक्षरं H ते N',type:'alpha',from:7,to:13},
{lv:0,id:'a3',t:'अक्षरं O ते U',type:'alpha',from:14,to:20},
{lv:0,id:'a4',t:'अक्षरं V ते Z',type:'alpha',from:21,to:25},
{lv:0,id:'n1',t:'अंक 1 ते 20',type:'num',set:'n20'},
{lv:0,id:'n2',t:'30 ते 100 (नाडी आणि BP साठी)',type:'num',set:'n100'},
{lv:0,id:'d1',t:'वार आणि महिने',type:'num',set:'cal'},
{lv:0,id:'g1',t:'नमस्कार आणि ओळख',type:'ai',topic:'Greetings and introductions: hello, good morning, good evening, my name is, how are you, thank you, please, sorry, goodbye, nice to meet you'},
{lv:0,id:'o1',t:'रोजच्या वस्तू',type:'ai',topic:'Common objects at home and in a hospital: bed, chair, table, door, window, water, food, medicine, bag, phone'},
{lv:0,id:'b1',t:'शरीराचे भाग',type:'ai',topic:'Body parts: head, eye, ear, nose, mouth, hand, leg, chest, stomach, back'},
{lv:0,id:'f1',t:'कुटुंब आणि माणसं',type:'ai',topic:'Family and people: mother, father, brother, sister, son, daughter, husband, wife, friend, teacher, doctor, nurse, patient'},
{lv:0,id:'c1',t:'रंग',type:'ai',topic:'Colours: red, blue, green, yellow, white, black, pink, orange, brown, grey'},
{lv:0,id:'v1',t:'रोजच्या क्रिया',type:'ai',topic:'Common action words: eat, drink, sleep, walk, sit, stand, open, close, take, give, come, go'},
{lv:1,id:'p1',t:'I, you, he, she (am, is, are)',type:'ai',topic:'Pronouns I, you, he, she, it, we, they with am, is, are. Example: I am a nurse. She is a doctor.'},
{lv:1,id:'p2',t:'This, that आणि a / an / the',type:'ai',topic:'This is, that is, these are, those are, and the small words a, an, the. Example: This is a bed.'},
{lv:1,id:'p3',t:'I have, he has',type:'ai',topic:'Have and has. Example: I have a pen. She has fever.'},
{lv:1,id:'p4',t:'रोजच्या सवयी (Present simple)',type:'ai',topic:'Present simple tense for daily habits. Example: I eat rice. He drinks water. She works in a hospital.'},
{lv:1,id:'p5',t:'प्रश्न विचारणं (do / does)',type:'ai',topic:'Asking and refusing with do, does, don\'t, doesn\'t. Example: Do you eat rice? I do not smoke.'},
{lv:1,id:'p6',t:'What, where, when, who, why, how',type:'ai',topic:'Question words what, where, when, who, why, how. Example: What is your name? Where is the pain?'},
{lv:1,id:'p7',t:'आत्ता काय चाललंय (Present continuous)',type:'ai',topic:'Present continuous tense. Example: I am writing. The nurse is checking the pulse.'},
{lv:1,id:'p8',t:'in, on, at, under, near',type:'ai',topic:'Prepositions of place and time: in, on, at, under, near, behind, in front of. Example: The file is on the table.'},
{lv:1,id:'p9',t:'एक आणि अनेक (plural), some / any',type:'ai',topic:'Plural nouns and some, any, much, many. Example: two beds, some water, many patients.'},
{lv:1,id:'p10',t:'can, can\'t, should, must',type:'ai',topic:'Modal verbs can, cannot, should, must. Example: You can sit here. You must take rest.'},
{lv:1,id:'p11',t:'गेलेला काळ (Past simple)',type:'ai',topic:'Past simple: was, were and regular verbs with ed. Example: I was sick. She worked yesterday.'},
{lv:1,id:'p12',t:'अनियमित past (went, took, saw)',type:'ai',topic:'Common irregular past verbs: went, took, saw, ate, gave, came, had, made. Example: He went home.'},
{lv:1,id:'p13',t:'येणारा काळ (will, going to)',type:'ai',topic:'Future with will and going to. Example: I will help you. The doctor is going to come.'},
{lv:1,id:'p14',t:'Adjective आणि तुलना',type:'ai',topic:'Adjectives and comparison: big, small, hot, cold, good, better, best. Example: This room is cleaner.'},
{lv:1,id:'p15',t:'वेळ आणि रोजचा दिनक्रम',type:'ai',topic:'Telling the time and daily routine. Example: I wake up at six. The duty starts at eight o\'clock.'},
{lv:2,id:'h1',t:'दवाखान्यातली ठिकाणं आणि माणसं',type:'ai',topic:'Hospital places and people: ward, OPD, ICU, operation theatre, pharmacy, reception, doctor, nurse, patient, relative'},
{lv:2,id:'h2',t:'लक्षणं सांगणं',type:'ai',topic:'Symptoms: fever, pain, cough, vomiting, headache, dizziness. Example: I have pain in my chest.'},
{lv:2,id:'h3',t:'रुग्णाला प्रश्न विचारणं',type:'ai',topic:'Questions a nurse asks a patient: What is your name? How old are you? Where is the pain? Since when? Are you allergic to any medicine?'},
{lv:2,id:'h4',t:'Vital signs',type:'ai',topic:'Vital signs: temperature, pulse, blood pressure, respiration, oxygen level, with simple sentences like Your temperature is 99 degrees.'},
{lv:2,id:'h5',t:'रुग्णाला सूचना देणं',type:'ai',topic:'Giving simple instructions to a patient: please sit down, open your mouth, breathe in, breathe out, turn to your left, do not eat, drink water'},
{lv:2,id:'h6',t:'औषध आणि वेळ',type:'ai',topic:'Medicine words: tablet, syrup, injection, dose, once a day, twice a day, before food, after food, at night. Example: Take this tablet after food.'},
{lv:2,id:'h7',t:'नातेवाईकांशी नम्रपणे बोलणं',type:'ai',topic:'Polite talk with the relatives of a patient: please wait here, do not worry, the doctor will come soon, visiting time is at five'},
{lv:2,id:'h8',t:'डॉक्टरला छोटा report',type:'ai',topic:'A short simple report to a doctor: name, age, complaint, vital signs, what I did. Example: Madam, the patient has fever and vomiting.'},
{lv:3,id:'r1',t:'छोटं वाचन',type:'ai',topic:'Reading a short simple notice and a short paragraph about hand washing, with easy questions'},
{lv:3,id:'w1',t:'स्वतःबद्दल 5 वाक्यं लिहा',type:'ai',topic:'Writing five simple sentences about myself: name, age, village or city, studies, family'},
{lv:3,id:'w2',t:'सोपं पत्र / अर्ज',type:'ai',topic:'A simple leave application letter: format, greeting, request, closing, with useful phrases'},
{lv:3,id:'s1',t:'स्वतःची ओळख (1 मिनिट बोलणं)',type:'ai',topic:'Introducing myself in one minute: name, family, studies, why I chose nursing, my goal'},
{lv:3,id:'s2',t:'माझा दिवस सांगा',type:'ai',topic:'Talking about my daily routine from morning to night in simple sentences'}
];

var P={done:{},deck:{},days:[],voice:'charon'};
var tab='learn',cur=null,SP=[],tgt='',fbId='';
var Q=[],qi=0,sc=0,wr=[],qC=null;

function el(i){return document.getElementById(i);}
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}
function save(){Android.progSave(JSON.stringify(P));}
function load(){
  try{var d=JSON.parse(Android.progGet());if(d&&typeof d==='object'){for(var k in d){P[k]=d[k];}}}catch(e){}
  if(!P.done)P.done={};
  if(!P.deck)P.deck={};
  if(!P.days)P.days=[];
  P.voice=Android.voice();
}
function day(){return Math.floor(Date.now()/86400000);}
function stars(n){var s='';for(var i=0;i<n;i++)s+='★';return s;}
function byId(id){for(var i=0;i<CUR.length;i++){if(CUR[i].id===id)return CUR[i];}return null;}
function shuffle(a){for(var i=a.length-1;i>0;i--){var j=Math.floor(Math.random()*(i+1)),t=a[i];a[i]=a[j];a[j]=t;}return a;}
function setSt(m){el('st').className='card mid';el('st').textContent=m;}
function clrSt(){el('st').className='hide';}
function showErr(m){clrSt();el('er').className='card no';el('er').textContent=m;}

function sb(t){
  SP.push(t);var n=SP.length-1;
  return '<button class="sp" onclick="event.stopPropagation();spk('+n+',false)">🔊</button><button class="sp" onclick="event.stopPropagation();spk('+n+',true)">🐢</button>';
}
function spk(n,slow){Android.stopListen();Android.speak(SP[n],slow);}

function nz(s){return String(s).toLowerCase().replace(/[^a-z0-9 ]/g,' ').replace(/\s+/g,' ').trim();}
function lev(a,b){
  var m=a.length,n=b.length,d=[],i,j;
  for(i=0;i<=m;i++){d[i]=[i];}
  for(j=1;j<=n;j++){d[0][j]=j;}
  for(i=1;i<=m;i++){for(j=1;j<=n;j++){d[i][j]=Math.min(d[i-1][j]+1,d[i][j-1]+1,d[i-1][j-1]+(a.charAt(i-1)===b.charAt(j-1)?0:1));}}
  return d[m][n];
}
function sim(a,b){a=nz(a);b=nz(b);if(!a||!b)return 0;return 1-lev(a,b)/Math.max(a.length,b.length);}

function tryIt(n,id){
  tgt=SP[n];fbId=id;
  var b=el(id);if(b)b.innerHTML='ऐकतोय… आता बोला';
  Android.stopSpeak();Android.listen();
}
function enPartial(t){var b=el(fbId);if(b&&t)b.textContent='ऐकतोय: '+t;}
function enHeard(t,err){
  var b=el(fbId);if(!b)return;
  if(err==='perm'){b.textContent='माईकची परवानगी द्या आणि पुन्हा दाबा.';return;}
  if(err){b.textContent='ऐकू आलं नाही. पुन्हा बोला.';return;}
  var s=sim(t,tgt),m;
  if(s>=0.85)m='<span class="ok">छान! बरोबर ✓</span>';
  else if(s>=0.6)m='<span class="mr">जवळपास! पुन्हा एकदा बोला.</span>';
  else m='<span class="no">पुन्हा प्रयत्न करा.</span>';
  b.innerHTML=m+'<br>तुम्ही म्हणालात: '+esc(t)+'<br>बरोबर: '+esc(tgt);
}

function rVc(){
  var h='आवाज: ';
  h+='<span class="chip'+(P.voice==='charon'?' on':'')+'" onclick="setVoice(\'charon\')">Charon (पुरुष)</span>';
  h+='<span class="chip'+(P.voice==='phone'?' on':'')+'" onclick="setVoice(\'phone\')">फोनचा आवाज</span>';
  el('vc').innerHTML=h;
}
function setVoice(v){P.voice=v;Android.setVoice(v);save();rVc();}

function setTab(t){tab=t;cur=null;SP=[];draw();}
function draw(){
  var tb=el('tabs');tb.innerHTML='';
  for(var i=0;i<TABS.length;i++){
    (function(v,l){
      var d=document.createElement('div');
      d.className='tab'+(v===tab?' on':'');
      d.textContent=l;
      d.onclick=function(){setTab(v);};
      tb.appendChild(d);
    })(TABS[i][0],TABS[i][1]);
  }
  el('er').className='hide';
  clrSt();
  if(tab==='learn')rLearn();
  else if(tab==='rev')rRev();
  else if(tab==='say')rSayForm();
  else if(tab==='chk')rChkForm();
  else rProg();
  window.scrollTo(0,0);
}

function rLearn(){
  var h='',nx=null,i;
  for(i=0;i<CUR.length;i++){if(!P.done[CUR[i].id]){nx=CUR[i];break;}}
  if(nx){h+='<div class="card"><div class="small">आजचा पुढचा धडा</div><div class="mid">'+esc(nx.t)+'</div><button class="btn p" onclick="openL(\''+nx.id+'\')">सुरू करा ▶</button></div>';}
  else{h+='<div class="card"><div class="mid">सगळे धडे पूर्ण! उजळणी करत राहा.</div></div>';}
  var last=-1;
  for(i=0;i<CUR.length;i++){
    var c=CUR[i];
    if(c.lv!==last){last=c.lv;h+='<div class="lv">'+esc(LV[c.lv])+'</div>';}
    var dn=P.done[c.id];
    h+='<div class="ls'+(dn?' done':'')+'" onclick="openL(\''+c.id+'\')"><span>'+esc(c.t)+'</span><span>'+(dn?stars(dn.s||1):'▶')+'</span></div>';
  }
  el('body').innerHTML=h;
}

function stat(c){
  var it=[],i,x,S;
  if(c.type==='alpha'){
    for(i=c.from;i<=c.to;i++){
      x=AL[i];
      it.push({big:x[0]+' '+x[0].toLowerCase(),pron:x[1],mr:'अक्षराचं नाव: '+x[1],say:x[0]+'. '+x[2],tgt:x[2],ex_en:x[2],ex_pron:x[3],qk:'‘'+x[0]+'’ या अक्षराचं नाव कोणतं?',qv:x[1]});
    }
    return {title:c.t,goal_mr:'या अक्षरांची नावं आणि उच्चार शिका.',explain_mr:['इंग्लिशमध्ये 26 अक्षरं आहेत.','प्रत्येक अक्षरासोबत एक शब्द दिला आहे (उदा. A - Apple).','🔊 दाबून ऐका, 🐢 दाबून सावकाश ऐका, 🎤 दाबून स्वतः बोला.'],items:it,dialogue:[],quiz:[]};
  }
  S=(c.set==='n20')?N20:((c.set==='n100')?N100:CAL);
  for(i=0;i<S.length;i++){
    x=S[i];
    if(c.set==='cal'){it.push({big:x[0],pron:x[2],mr:x[1],say:x[0],tgt:x[0],qk:'‘'+x[0]+'’ चा मराठी अर्थ काय?',qv:x[1]});}
    else{it.push({big:x[0],pron:x[2],mr:x[1],say:x[1],tgt:x[1],qk:'‘'+x[0]+'’ ला इंग्लिशमध्ये काय म्हणतात?',qv:x[1]+' ('+x[2]+')'});}
  }
  return {title:c.t,goal_mr:(c.set==='cal')?'वार आणि महिन्यांची नावं शिका.':'अंक इंग्लिशमध्ये म्हणायला शिका.',explain_mr:(c.set==='cal')?['आठवड्यात 7 वार आणि वर्षात 12 महिने असतात.','प्रत्येकाचा उच्चार ऐका आणि बोला.']:['नाडी, तापमान आणि BP सांगताना अंक वापरतात.','प्रत्येक अंक ऐका आणि स्वतः बोला.'],items:it,dialogue:[],quiz:[]};
}

function openL(id){
  var c=byId(id);if(!c)return;
  if(c.type!=='ai'){renderLesson(stat(c),c);return;}
  var cached=Android.lessonGet(id);
  if(cached){try{renderLesson(JSON.parse(cached),c);return;}catch(e){}}
  if(!Android.hasKey()){showErr('Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.');return;}
  setSt('धडा तयार करतोय… थोडं थांबा');
  Android.run('lesson:'+id,JSON.stringify({level:c.lv,title:c.t,topic:c.topic}));
}

function renderLesson(L,c){
  clrSt();cur={L:L,c:c};SP=[];
  var h='<button class="btn" onclick="setTab(\'learn\')">← धड्यांची यादी</button>';
  h+='<div class="card"><div class="small">'+esc(c.t)+'</div><div class="mid">'+esc(L.goal_mr||'')+'</div></div>';
  var ex=L.explain_mr||[],i;
  if(ex.length){h+='<div class="card"><div class="small">समजून घ्या</div>';for(i=0;i<ex.length;i++)h+='<p>'+(i+1)+'. '+esc(ex[i])+'</p>';h+='</div>';}
  var it=L.items||[];
  h+='<div class="lv">शब्द आणि वाक्ये (ऐका 🔊, बोला 🎤)</div>';
  for(i=0;i<it.length;i++){
    var x=it[i],big=x.big||x.en||'',say=x.say||x.en||big,tg=x.tgt||x.en||say;
    h+='<div class="card"><div class="row"><div><div class="big">'+esc(big)+'</div><div class="pr">'+esc(x.pron||'')+'</div><div class="mr">'+esc(x.mr||'')+'</div></div><div>'+sb(say)+'</div></div>';
    if(x.ex_en){h+='<div class="small" style="margin-top:8px">उदाहरण:</div><div class="row"><div>'+esc(x.ex_en)+'<div class="pr">'+esc(x.ex_pron||'')+'</div><div class="mr">'+esc(x.ex_mr||'')+'</div></div><div>'+sb(x.ex_en)+'</div></div>';}
    var n=SP.push(tg)-1;
    h+='<button class="btn" onclick="tryIt('+n+',\'fb'+i+'\')">🎤 बोलून बघा</button><div id="fb'+i+'" class="small"></div></div>';
  }
  var dl=L.dialogue||[];
  if(dl.length){
    h+='<div class="lv">छोटा संवाद</div><div class="card">';
    for(i=0;i<dl.length;i++){
      var d=dl[i];
      h+='<div class="row" style="margin-bottom:10px"><div><b>'+esc(d.who||'')+':</b> '+esc(d.en||'')+'<div class="pr">'+esc(d.pron||'')+'</div><div class="mr">'+esc(d.mr||'')+'</div></div><div>'+sb(d.en||'')+'</div></div>';
    }
    h+='</div>';
  }
  h+='<button class="btn p" onclick="lessonQuiz()">मिनी टेस्ट घ्या</button>';
  el('body').innerHTML=h;
  window.scrollTo(0,0);
}

function localQuiz(items){
  var pool=[],i,j;
  for(i=0;i<items.length;i++){if(items[i].qk&&items[i].qv)pool.push(items[i]);}
  if(pool.length<4)return [];
  shuffle(pool);
  var n=Math.min(5,pool.length),out=[];
  for(i=0;i<n;i++){
    var it=pool[i],opts=[it.qv],others=pool.slice(0);
    shuffle(others);
    for(j=0;j<others.length&&opts.length<4;j++){
      if(others[j].qv!==it.qv&&opts.indexOf(others[j].qv)<0)opts.push(others[j].qv);
    }
    shuffle(opts);
    out.push({q:it.qk,options:opts,answer:opts.indexOf(it.qv),explanation:'बरोबर उत्तर: '+it.qv});
  }
  return out;
}
function lessonQuiz(){
  if(!cur)return;
  var qs=(cur.L.quiz&&cur.L.quiz.length)?cur.L.quiz:localQuiz(cur.L.items||[]);
  if(qs.length===0){markDone(cur.c.id,1);setTab('learn');return;}
  startQuiz(qs,cur.c);
}
function startQuiz(qs,c){
  Q=qs;qi=0;sc=0;wr=[];qC=c;
  for(var i=0;i<Q.length;i++){Q[i].answer=parseInt(Q[i].answer);}
  el('main').className='hide';el('quiz').className='';qShow();
}
function qExit(){el('quiz').className='hide';el('main').className='';window.scrollTo(0,0);}
function qShow(){
  if(qi>=Q.length){qEnd();return;}
  var q=Q[qi],i;
  var h='<div><button class="btn" onclick="qExit()">← बंद</button><span class="small">'+(qi+1)+' / '+Q.length+'</span></div>';
  h+='<div class="card"><div class="mid">'+esc(q.q)+'</div>';
  for(i=0;i<q.options.length;i++)h+='<button class="o" id="o'+i+'" onclick="pick('+i+')">'+esc(q.options[i])+'</button>';
  h+='<div id="ex" class="small"></div><button class="btn p hide" id="nx" onclick="qi++;qShow()">पुढे</button></div>';
  el('quiz').innerHTML=h;
}
function pick(i){
  var q=Q[qi];
  if(el('nx').className.indexOf('hide')<0)return;
  var ok=(i===q.answer);
  if(ok)sc++;else wr.push(qi);
  for(var k=0;k<q.options.length;k++){
    if(k===q.answer)el('o'+k).className='o ok';
    else if(k===i)el('o'+k).className='o no';
  }
  el('ex').textContent=(ok?'बरोबर! ':'चुकलं. ')+(q.explanation||'');
  el('nx').className='btn p';
}
function qEnd(){
  var r=sc/Q.length,st=(r>=0.8)?3:((r>=0.6)?2:1);
  var h='<div class="card"><div class="big">गुण: '+sc+' / '+Q.length+'</div><p class="mid">'+stars(st)+'</p>';
  if(wr.length>0){
    h+='<p>चुकलेले प्रश्न:</p>';
    for(var i=0;i<wr.length;i++){
      var q=Q[wr[i]];
      h+='<p><b>'+esc(q.q)+'</b><br>बरोबर उत्तर: '+esc(q.options[q.answer])+'<br><span class="small">'+esc(q.explanation||'')+'</span></p>';
    }
  }
  if(qC){h+='<button class="btn p" onclick="finish(\''+qC.id+'\','+st+')">धडा पूर्ण ✓</button>';}
  h+='<button class="btn" onclick="qExit()">← परत</button></div>';
  el('quiz').innerHTML=h;
}
function finish(id,st){markDone(id,st);qExit();setTab('learn');}

function deckAdd(en,mr,pr){
  if(!en||!mr)return;
  if(!P.deck[en])P.deck[en]={m:mr,p:pr||'',b:1,d:day()};
}
function markDone(id,st){
  var old=P.done[id];
  P.done[id]={s:Math.max(st,old?old.s:0),t:day()};
  if(cur&&cur.c&&cur.c.id===id&&cur.L&&cur.L.items){
    for(var i=0;i<cur.L.items.length;i++){
      var x=cur.L.items[i];
      if(x.en){deckAdd(x.en,x.mr,x.pron);}
      else if(cur.c.type==='num'){deckAdd(x.say,x.mr,x.pron);}
    }
  }
  var d=day();
  if(P.days.indexOf(d)<0)P.days.push(d);
  save();
}

function dueList(){
  var out=[],t=day(),k;
  for(k in P.deck){if(P.deck[k].d<=t)out.push(k);}
  return out;
}
var RV=[],ri=0,rshow=false;
function rRev(){
  var due=dueList();
  if(due.length===0){
    var n=0,k;for(k in P.deck)n++;
    el('body').innerHTML='<div class="card"><div class="mid">आज उजळणी काही नाही ✓</div><p class="small">'+(n===0?'आधी काही धडे पूर्ण करा. त्यातले शब्द इथे येतील.':'उजळणीतले शब्द: '+n+'. उद्या पुन्हा या.')+'</p></div>';
    return;
  }
  shuffle(due);RV=due.slice(0,10);ri=0;rshow=false;rCard();
}
function rCard(){
  if(ri>=RV.length){el('body').innerHTML='<div class="card"><div class="big">उजळणी पूर्ण ✓</div><button class="btn p" onclick="rRev()">आणखी</button></div>';return;}
  SP=[];
  var w=RV[ri],c=P.deck[w];
  var h='<div class="small">'+(ri+1)+' / '+RV.length+'</div><div class="card"><div class="row"><div class="big">'+esc(w)+'</div><div>'+sb(w)+'</div></div>';
  if(rshow){h+='<div class="pr">'+esc(c.p||'')+'</div><div class="mr">'+esc(c.m)+'</div>';}
  else{h+='<p class="small">अर्थ आठवा, मग खालचं बटण दाबा.</p><button class="btn" onclick="rshow=true;rCard()">अर्थ दाखवा</button>';}
  h+='</div>';
  if(rshow){h+='<button class="btn p" onclick="rMark(1)">माहीत होतं ✓</button><button class="btn" onclick="rMark(0)">विसरलो ✗</button>';}
  el('body').innerHTML=h;
}
function rMark(k){
  var w=RV[ri],c=P.deck[w],iv=[0,1,2,4,8,16];
  if(k){c.b=Math.min((c.b||1)+1,5);}else{c.b=1;}
  c.d=day()+iv[c.b];
  save();ri++;rshow=false;rCard();
}

function rSayForm(){
  el('body').innerHTML='<div class="card"><div class="small">मराठीत किंवा हिंग्लिशमध्ये लिहा</div><textarea id="tx" placeholder="उदा. मला डोकं दुखतंय"></textarea><button class="btn p" onclick="doSay()">इंग्लिशमध्ये सांगा</button></div><div id="out"></div>';
}
function doSay(){
  var t=el('tx').value.trim();if(!t)return;
  if(!Android.hasKey()){showErr('Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.');return;}
  setSt('तयार करतोय…');Android.run('say',JSON.stringify({text:t}));
}
function rSay(d){
  SP=[];
  var h='<div class="card"><div class="row"><div class="big">'+esc(d.english||'')+'</div><div>'+sb(d.english||'')+'</div></div><div class="pr">'+esc(d.pron||'')+'</div><p class="small">'+esc(d.note_mr||'')+'</p>';
  var n=SP.push(d.english||'')-1;
  h+='<button class="btn" onclick="tryIt('+n+',\'fbm\')">🎤 बोलून बघा</button><div id="fbm" class="small"></div></div>';
  var al=d.alts||[],i;
  for(i=0;i<al.length;i++){h+='<div class="card"><div class="row"><div class="mid">'+esc(al[i].en||'')+'<div class="pr">'+esc(al[i].pron||'')+'</div><div class="small">'+esc(al[i].note_mr||'')+'</div></div><div>'+sb(al[i].en||'')+'</div></div></div>';}
  var w=d.words||[];
  if(w.length){h+='<div class="lv">महत्त्वाचे शब्द</div>';for(i=0;i<w.length;i++){h+='<div class="card"><div class="row"><div><b>'+esc(w[i].en||'')+'</b> <span class="pr">'+esc(w[i].pron||'')+'</span><div class="mr">'+esc(w[i].mr||'')+'</div></div><div>'+sb(w[i].en||'')+'</div></div></div>';deckAdd(w[i].en,w[i].mr,w[i].pron);}save();}
  el('out').innerHTML=h;
}

function rChkForm(){
  el('body').innerHTML='<div class="card"><div class="small">तुमचं इंग्लिश वाक्य लिहा</div><textarea id="tx" placeholder="उदा. I am having pain in stomach"></textarea><button class="btn p" onclick="doChk()">तपासा</button></div><div id="out"></div>';
}
function doChk(){
  var t=el('tx').value.trim();if(!t)return;
  if(!Android.hasKey()){showErr('Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.');return;}
  setSt('तपासतोय…');Android.run('check',JSON.stringify({text:t}));
}
function rCheck(d){
  SP=[];
  var h='<div class="card"><div class="small">'+(d.ok?'बरोबर आहे ✓':'सुधारलेलं वाक्य')+'</div><div class="row"><div class="big ok">'+esc(d.corrected||'')+'</div><div>'+sb(d.corrected||'')+'</div></div><div class="pr">'+esc(d.pron||'')+'</div>';
  var n=SP.push(d.corrected||'')-1;
  h+='<button class="btn" onclick="tryIt('+n+',\'fbc\')">🎤 बोलून बघा</button><div id="fbc" class="small"></div></div>';
  var m=d.mistakes_mr||[],i;
  if(m.length&&m[0]){h+='<div class="card"><div class="small">चुका</div>';for(i=0;i<m.length;i++)h+='<p>• '+esc(m[i])+'</p>';h+='</div>';}
  if(d.tip_mr){h+='<div class="card"><div class="small">टीप</div><p>'+esc(d.tip_mr)+'</p></div>';}
  var pr=d.practice||[];
  if(pr.length){h+='<div class="lv">सराव वाक्यं</div>';for(i=0;i<pr.length;i++){h+='<div class="card"><div class="row"><div>'+esc(pr[i])+'</div><div>'+sb(pr[i])+'</div></div></div>';}}
  el('out').innerHTML=h;
}

function enRes(k,t,err){
  clrSt();
  if(err){showErr(err);return;}
  var kind=k.split(':')[0];
  try{
    var d=JSON.parse(t);
    if(kind==='lesson'){var id=k.split(':')[1];Android.lessonPut(id,t);renderLesson(d,byId(id));}
    else if(kind==='say')rSay(d);
    else if(kind==='check')rCheck(d);
  }catch(e){showErr('उत्तर नीट आलं नाही. पुन्हा प्रयत्न करा.');}
}

function rProg(){
  var n=0,k,dn=0;
  for(k in P.deck)n++;
  for(k in P.done)dn++;
  var st=0,d=day();
  while(P.days.indexOf(d-st)>=0)st++;
  if(st===0){d=d-1;while(P.days.indexOf(d-st+1)>=0&&st<400)st++;}
  var h='<div class="card"><div class="big">'+dn+' / '+CUR.length+'</div><div class="small">पूर्ण झालेले धडे</div></div>';
  h+='<div class="card"><div class="big">'+n+'</div><div class="small">उजळणीतले शब्द ('+dueList().length+' आज)</div></div>';
  h+='<div class="card"><div class="big">'+P.days.length+'</div><div class="small">शिकलेले एकूण दिवस</div></div>';
  h+='<div class="card"><div class="small">रोजचा नियम</div><p>रोज 20 मिनिटं: 1 धडा + उजळणी + 3 वाक्यं "कसं म्हणू?" मध्ये. हळू पण रोज.</p></div>';
  el('body').innerHTML=h;
}

load();
rVc();
draw();
</script></body></html>"""
