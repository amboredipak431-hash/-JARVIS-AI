package com.jarvis.ai

import android.app.Activity
import android.app.Application
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.database.Cursor
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.WeakHashMap
import kotlin.math.min

// ---------- Gemini ला सूचना ----------

private const val HN_J =
    """{"title":"","subject":"","intro":"","sections":[{"heading":"","points":["",""],"definition":"","important":[""],"mnemonic":"","table":{"headers":["",""],"rows":[["",""]]},"diagram":""}],"keywords":[{"term":"","meaning":""}],"revision":["",""],"exam_questions":["",""]}"""

private fun hnSystem(lang: String, len: String, style: String, gnm: Boolean): String {
    val n = when (len) {
        "short" -> "3 or 4 sections with 3 or 4 points each"
        "long" -> "8 to 10 sections with 4 to 7 points each"
        else -> "5 to 7 sections with 3 to 6 points each"
    }
    val st = when (style) {
        "revise" -> " Make the notes compact for quick revision."
        "simple" -> " Explain very simply with small everyday examples."
        else -> " Make the notes exam-oriented: definitions, differences, causes, signs, management points and likely questions."
    }
    val lg = if (lang == "en") {
        " Write in clear, simple English."
    } else {
        " Write in simple Marathi (Devanagari). Write medical and technical terms in English inside brackets, for example हृदय (Heart)."
    }
    return "You make neat, handmade-style study notes like a top student's notebook. " +
        (if (gnm) "The student is a GNM (General Nursing and Midwifery) student in India; follow the Indian Nursing Council GNM syllabus level when the topic is a nursing topic. " else "") +
        "Output JSON only in exactly this form: " + HN_J + " " +
        "Rules: title is short. intro is 1 or 2 simple lines. Write " + n + ". Each point is short (maximum 15 words) and uses simple words. " +
        "Wrap the 1 to 3 most important words of a point in double asterisks. " +
        "Use definition only where a real definition is needed. Use important for 1 to 3 key facts to remember. Use mnemonic only if a good memory trick exists. " +
        "Use table only where a comparison helps (short headers and short cells). Use diagram when the student should draw something: say what to draw and which parts to label. " +
        "Leave unused fields empty. keywords has 6 to 10 terms with a short meaning. revision has 5 to 8 one-line points for last-minute revision. " +
        "exam_questions has 4 to 8 likely exam questions. Never give drug doses; if medicines or procedures appear, add a revision point: check with your textbook or teacher. " +
        "Be accurate and never invent facts." + st + lg
}

private fun hnJson(s: String): String {
    val a = s.indexOf('{')
    val b = s.lastIndexOf('}')
    return if (a >= 0 && b > a) s.substring(a, b + 1) else s
}

private fun hnCall(key: String, system: String, prompt: String): String? {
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
                conn.readTimeout = 110000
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

// बोलून सांगितलं तर चॅटमध्येही वहीसारख्या नोट्स याव्यात म्हणून एक ओळ
private const val HN_PERSONA =
    "HANDNOTES: When the user asks you to make notes on a topic (for example the words notes banav or नोट्स बनवून दे), " +
        "ignore the brevity rule and write complete handmade-style study notes: a title, then short sections with ✏️ headings, " +
        "bullet points with → markers, a 📌 definition line, ⭐ important points, a 🧠 memory trick if possible, " +
        "comparisons written as bullet lists (no tables), 🔁 5 quick revision points and ❓ 4 likely exam questions. " +
        "Use simple words. For medicines and procedures add: check with textbook or teacher."

private fun hnApplyPersona(ctx: Context) {
    val sp = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    val cur = sp.getString("notes", "") ?: ""
    val sb = StringBuilder()
    for (ln in cur.split("\n")) {
        if (ln.isBlank() || ln.startsWith("HANDNOTES:")) continue
        sb.append(ln).append("\n")
    }
    sb.append(HN_PERSONA).append("\n")
    val want = sb.toString()
    if (want != cur) {
        sp.edit().putString("notes", want).apply()
    }
}

// ---------- HTML स्क्रीनशी जोड ----------

private class HnBridge(
    private val act: Activity,
    private val web: WebView,
    private val topic: String,
    private val length: String,
    private val onClose: () -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var gen = 0
    @Volatile private var dead = false

    private fun prefs() = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun shutdown() {
        dead = true
        gen++
    }

    private fun call(fn: String, vararg args: String) {
        val sb = StringBuilder("window.")
        sb.append(fn).append("(")
        for ((i, a) in args.withIndex()) {
            if (i > 0) sb.append(",")
            sb.append(JSONObject.quote(a))
        }
        sb.append(")")
        val code = sb.toString()
        ui.post {
            if (!dead) {
                try {
                    web.evaluateJavascript(code, null)
                } catch (e: Exception) {
                }
            }
        }
    }

    private fun incognito(): Boolean {
        return (prefs().getString("notes", "") ?: "").contains("INCOGNITO:")
    }

    private fun saveNote(title: String, json: String) {
        if (incognito()) return
        try {
            val sp = prefs()
            val old = JSONArray(sp.getString("hn_notes", "[]") ?: "[]")
            val out = JSONArray()
            val o = JSONObject()
            o.put("id", System.currentTimeMillis().toString())
            o.put("title", title.take(80))
            o.put("json", json.take(60000))
            out.put(o)
            for (i in 0 until min(old.length(), 29)) {
                out.put(old.getJSONObject(i))
            }
            sp.edit().putString("hn_notes", out.toString()).apply()
        } catch (e: Exception) {
        }
    }

    @JavascriptInterface
    fun hasKey(): Boolean = (prefs().getString("key", "") ?: "").isNotEmpty()

    @JavascriptInterface
    fun initTopic(): String = topic

    @JavascriptInterface
    fun initLen(): String = length

    @JavascriptInterface
    fun optsGet(): String = prefs().getString("hn_opts", "{}") ?: "{}"

    @JavascriptInterface
    fun optsPut(json: String) {
        prefs().edit().putString("hn_opts", json).apply()
    }

    @JavascriptInterface
    fun cancel() {
        gen++
    }

    @JavascriptInterface
    fun close() {
        ui.post { onClose() }
    }

    @JavascriptInterface
    fun copy(text: String) {
        ui.post {
            try {
                val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("JARVIS notes", text))
                Toast.makeText(act, "Copy केलं", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun share(text: String) {
        ui.post {
            try {
                val i = Intent(Intent.ACTION_SEND)
                i.type = "text/plain"
                i.putExtra(Intent.EXTRA_TEXT, text)
                act.startActivity(Intent.createChooser(i, "Share"))
            } catch (e: Exception) {
            }
        }
    }

    // PDF साठी: print खिडकीत "Save as PDF" निवडा
    @JavascriptInterface
    fun print() {
        ui.post {
            try {
                val pm = act.getSystemService(Context.PRINT_SERVICE) as PrintManager
                val name = "JARVIS-notes"
                pm.print(name, web.createPrintDocumentAdapter(name), PrintAttributes.Builder().build())
            } catch (e: Exception) {
                Toast.makeText(act, "Print उघडता आलं नाही", Toast.LENGTH_LONG).show()
            }
        }
    }

    @JavascriptInterface
    fun listNotes(): String {
        val out = JSONArray()
        try {
            val arr = JSONArray(prefs().getString("hn_notes", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val r = JSONObject()
                r.put("id", o.optString("id"))
                r.put("title", o.optString("title"))
                out.put(r)
            }
        } catch (e: Exception) {
        }
        return out.toString()
    }

    @JavascriptInterface
    fun getNote(id: String): String {
        try {
            val arr = JSONArray(prefs().getString("hn_notes", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("id") == id) return o.optString("json")
            }
        } catch (e: Exception) {
        }
        return ""
    }

    @JavascriptInterface
    fun delNote(id: String) {
        try {
            val sp = prefs()
            val arr = JSONArray(sp.getString("hn_notes", "[]") ?: "[]")
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("id") != id) out.put(o)
            }
            sp.edit().putString("hn_notes", out.toString()).apply()
        } catch (e: Exception) {
        }
    }

    @JavascriptInterface
    fun run(topicText: String, lang: String, len: String, style: String, gnm: Boolean) {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("hnRes", "", "Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.")
            return
        }
        Thread {
            try {
                val r = hnCall(key, hnSystem(lang, len, style, gnm), "Topic: " + topicText)
                if (my == gen) {
                    if (r == null) {
                        call("hnRes", "", "Gemini कडून उत्तर आलं नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
                    } else {
                        val js = hnJson(r)
                        var ok = false
                        var title = topicText
                        try {
                            val o = JSONObject(js)
                            ok = o.has("sections")
                            title = o.optString("title", topicText)
                        } catch (e: Exception) {
                        }
                        if (!ok) {
                            call("hnRes", "", "उत्तर नीट आलं नाही. पुन्हा प्रयत्न करा.")
                        } else {
                            saveNote(title, js)
                            call("hnRes", js, "")
                        }
                    }
                }
            } catch (e: Exception) {
                if (my == gen) call("hnRes", "", "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }
}

// ---------- वहीची स्क्रीन ----------

private class HnSheet(private val act: Activity, topic: String, length: String) {
    private val d = act.resources.displayMetrics.density
    val root = FrameLayout(act)
    private val web = WebView(act)
    private var bridge: HnBridge? = null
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
        title.text = "माझी वही"
        title.textSize = 17f
        title.letterSpacing = 0.05f
        title.setTextColor(Color.parseColor("#FFD76A"))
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

        val br = HnBridge(act, web, topic, length) { close() }
        bridge = br
        web.addJavascriptInterface(br, "Android")
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        web.loadDataWithBaseURL("https://jarvis.local/", HN_HTML, "text/html", "UTF-8", null)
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

// ---------- "नोट्स बनवून दे" ओळखणं ----------

private class HnCmd(val topic: String, val length: String)

private val HN_STOP = setOf(
    "वर", "बद्दल", "विषयावर", "साठी", "ची", "चे", "चा", "एक", "मला", "प्लीज", "please", "jarvis", "जार्विस", "सर", "sir",
    "make", "create", "write", "generate", "notes", "note", "on", "for", "a", "the", "of", "about", "handmade", "hand", "made",
    "हँडमेड", "हॅन्डमेड", "नोट्स", "नोट", "नोटस", "बनवून", "बनव", "बनवा", "दे", "द्या", "द्यावे", "कर", "करा", "करून",
    "तयार", "लिही", "लिहा", "लिहून", "काढ", "काढून", "पाहिजेत", "पाहिजे", "हवेत", "हवे", "आणि", "जरा", "छान", "सुंदर",
    "सविस्तर", "थोडक्यात", "short", "detailed"
)

private fun hnMatch(raw: String): HnCmd? {
    val t = raw.trim()
    if (t.length < 2) return null
    val l = t.lowercase()
    if (l == "वही" || l == "वही उघड" || l == "वही उघडा" || l == "माझी वही" || l == "my notebook") {
        return HnCmd("", "mid")
    }
    if (l.contains("माझ्या") || l.contains("my notes") || l.contains("लक्षात ठेव") || l.contains("सेव")) return null
    val ask = listOf(
        "नोट्स बनव", "नोट्स तयार", "नोट्स लिह", "नोट्स काढ", "नोट्स दे", "नोट्स द्या", "नोटस बनव", "नोट बनव",
        "notes बनव", "notes दे", "notes तयार", "make notes", "create notes", "write notes", "generate notes",
        "notes on ", "notes for ", "handmade", "हँडमेड", "हॅन्डमेड"
    )
    var hit = false
    for (a in ask) {
        if (l.contains(a)) hit = true
    }
    if (!hit) return null
    var len = "mid"
    if (l.contains("सविस्तर") || l.contains("detailed") || l.contains("मोठ्या")) len = "long"
    if (l.contains("थोडक्यात") || l.contains("short") || l.contains("छोट्या")) len = "short"
    val keep = ArrayList<String>()
    for (tok in t.split(" ", "\n")) {
        val c = tok.trim().trim(',', '.', '?', '!', ':', ';', '।')
        if (c.isEmpty()) continue
        if (HN_STOP.contains(c.lowercase())) continue
        keep.add(c)
    }
    return HnCmd(keep.joinToString(" "), len)
}

// ---------- पट्टीतलं ✏️ बटण आणि SEND ची ओळख ----------

private class HnIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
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
        path.reset()
        path.moveTo(5f, 19f)
        path.lineTo(6f, 14.5f)
        path.lineTo(16f, 4.5f)
        path.lineTo(19.5f, 8f)
        path.lineTo(9.5f, 18f)
        path.close()
        path.moveTo(14f, 6.5f)
        path.lineTo(17.5f, 10f)
        path.moveTo(5f, 21f)
        path.lineTo(11f, 21f)
        canvas.drawPath(path, p)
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

private val hnSheets = WeakHashMap<Activity, HnSheet>()
private val hnFabs = WeakHashMap<Activity, Button>()
private val hnTouched = WeakHashMap<Button, Boolean>()
private val hnConsume = WeakHashMap<Activity, Boolean>()
private val hnLoopId = WeakHashMap<Activity, Int>()
private var hnCounter = 0

private fun hnCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            hnCollect(v.getChildAt(i), out)
        }
    }
}

private fun hnOpen(act: Activity, topic: String, length: String) {
    try {
        try {
            val imm = act.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(act.window.decorView.windowToken, 0)
        } catch (e: Exception) {
        }
        hnSheets.remove(act)?.close()
        val s = HnSheet(act, topic, length)
        hnSheets[act] = s
        s.show()
    } catch (e: Exception) {
        Toast.makeText(act, "वही उघडता आली नाही: " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

private fun hnPatchSend(act: Activity) {
    try {
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val all = ArrayList<View>()
        hnCollect(content, all)
        var input: EditText? = null
        var send: Button? = null
        for (v in all) {
            if (v is EditText && input == null) {
                val h = v.hint?.toString() ?: ""
                if (h.contains("विचारा") || h.contains("Ask JARVIS")) input = v
            }
            if (v is Button && send == null) {
                val desc = v.contentDescription?.toString() ?: ""
                val t = v.text?.toString() ?: ""
                if (desc == "Send" || t == "SEND") send = v
            }
        }
        val inp = input ?: return
        val btn = send ?: return
        if (hnTouched[btn] == true) return
        hnTouched[btn] = true
        btn.setOnTouchListener { _, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    val hit = hnMatch(inp.text?.toString() ?: "") != null
                    hnConsume[act] = hit
                    hit
                }
                MotionEvent.ACTION_UP -> {
                    if (hnConsume[act] == true) {
                        hnConsume[act] = false
                        val cmd = hnMatch(inp.text?.toString() ?: "")
                        if (cmd != null) {
                            inp.setText("")
                            hnOpen(act, cmd.topic, cmd.length)
                        }
                        true
                    } else {
                        false
                    }
                }
                MotionEvent.ACTION_CANCEL -> {
                    val c = hnConsume[act] == true
                    hnConsume[act] = false
                    c
                }
                else -> hnConsume[act] == true
            }
        }
    } catch (e: Exception) {
    }
}

private fun hnPatchFab(act: Activity) {
    try {
        if (hnFabs.containsKey(act)) return
        val content = act.findViewById<ViewGroup>(android.R.id.content) as? FrameLayout ?: return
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
        bg.setColor(Color.parseColor("#CC1B2A3A"))
        bg.setStroke((1.5f * d).toInt(), Color.parseColor("#55FFD76A"))
        val layers = LayerDrawable(arrayOf<Drawable>(bg, HnIcon()))
        val inset = (10f * d).toInt()
        layers.setLayerInset(1, inset, inset, inset, inset)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.WHITE)
        btn.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), layers, mask)
        btn.contentDescription = "Notes"
        btn.setOnClickListener { hnOpen(act, "", "mid") }
        val size = (44f * d + 0.5f).toInt()
        val lp = FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.START)
        lp.leftMargin = (14f * d).toInt()
        lp.bottomMargin = (92f * d).toInt()
        content.addView(btn, lp)
        hnFabs[act] = btn
    } catch (e: Exception) {
    }
}

private object HnHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        try {
            hnApplyPersona(activity)
        } catch (e: Exception) {
        }
        hnPatchSend(activity)
        hnPatchFab(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        hnCounter++
        val id = hnCounter
        hnLoopId[activity] = id
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable {
            override fun run() {
                if (hnLoopId[activity] != id || activity.isFinishing) return
                hnPatchSend(activity)
                hnPatchFab(activity)
                h.postDelayed(this, 1500L)
            }
        }
        h.post(r)
    }

    override fun onActivityPaused(activity: Activity) {
        hnLoopId[activity] = -1
    }

    override fun onActivityStopped(activity: Activity) {
        hnSheets.remove(activity)?.close()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        hnSheets.remove(activity)?.close()
        hnFabs.remove(activity)
    }
}

// app सुरू होताना हा आपोआप चालतो
class HandNotesInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        if (c != null) {
            try {
                hnApplyPersona(c.applicationContext)
            } catch (e: Exception) {
            }
            val app = c.applicationContext as? Application
            app?.registerActivityLifecycleCallbacks(HnHook)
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

// ---------- वहीचं HTML + JavaScript ----------

private const val HN_HTML = """<!DOCTYPE html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*{box-sizing:border-box}
body{margin:0;padding:14px;background:#0B0F14;color:#E6E8EB;font-family:sans-serif;font-size:16px;line-height:1.5}
.hide{display:none}
.small{font-size:13px;color:#8A8F98;margin-top:8px}
.err{color:#FF8A8A}
.chip{display:inline-block;padding:8px 14px;border-radius:18px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:14px;margin:0 8px 8px 0}
.chip.on{background:#FFD76A;color:#1A1200;border-color:#FFD76A;font-weight:bold}
textarea{width:100%;min-height:90px;background:#121A24;color:#fff;border:1px solid #223042;border-radius:14px;padding:12px;font-size:16px;font-family:inherit;margin:8px 0}
.btn{padding:11px 16px;border-radius:22px;border:0;font-size:15px;background:#1B2A3A;color:#FFD76A;margin:6px 6px 0 0}
.btn.p{background:#FFD76A;color:#1A1200;font-weight:bold}
#stbox{padding:16px;border-radius:14px;background:#10161F;color:#FFD76A;margin:12px 0}
.hi{display:flex;align-items:center;justify-content:space-between;gap:8px;background:#10161F;border:1px solid #1E2A38;border-radius:14px;padding:10px 14px;margin:8px 0}
#paper{background-color:#FFFDF2;background-image:linear-gradient(transparent 31px,#BFD7EA 32px);background-size:100% 32px;border-radius:6px;padding:12px 12px 24px 34px;color:#1B3A8A;font-family:"Comic Sans MS","Segoe Print","Bradley Hand",cursive,sans-serif;line-height:32px;position:relative;margin-top:10px;box-shadow:0 2px 10px rgba(0,0,0,.6)}
#paper:before{content:"";position:absolute;left:24px;top:0;bottom:0;width:2px;background:#E57373}
.ptitle{font-size:24px;font-weight:bold;text-align:center;color:#C62828;text-decoration:underline wavy #C62828;line-height:36px;margin:4px 0}
.psub{text-align:center;font-size:14px;color:#6B7280;line-height:24px}
.intro{margin:6px 0;line-height:32px}
.hd{font-size:19px;font-weight:bold;color:#C62828;text-decoration:underline;margin-top:14px;line-height:34px}
#paper ul{list-style:none;padding:0;margin:4px 0}
#paper li{padding-left:22px;position:relative}
#paper li:before{content:"➤";position:absolute;left:0;color:#C62828;font-size:13px}
#paper mark{background:#FFF176;color:#1B3A8A;padding:0 3px;border-radius:3px}
.box{line-height:1.55;padding:8px 12px;margin:10px 0;border-radius:8px 16px 10px 14px}
.box .lb{display:block;font-weight:bold;font-size:14px;margin-bottom:2px}
.def{background:#FFF59D;border:2px solid #F9A825}
.imp{background:#FFEBEE;border:2px dashed #E53935}
.mn{background:#F8BBD0;border:2px solid #EC407A}
.dg{background:#E8F5E9;border:2px dashed #2E7D32;color:#1B5E20}
.tw{overflow-x:auto;margin:10px 0}
#paper table{border-collapse:collapse;min-width:100%;line-height:1.4;font-size:15px;background:#fff}
#paper th,#paper td{border:2px solid #1B3A8A;padding:6px 8px;text-align:left;vertical-align:top}
#paper th{background:#BBDEFB;color:#0D2A6B}
.kw{display:flex;flex-wrap:wrap;gap:8px;line-height:1.4;margin:6px 0}
.kw div{background:#E3F2FD;border:1.5px solid #1B3A8A;border-radius:10px;padding:4px 10px;font-size:14px}
.rv{background:#E8F5E9;border:2px solid #2E7D32;color:#1B5E20}
.ex{background:#FFF3E0;border:2px solid #EF6C00;color:#7A3E00}
.foot{font-size:12px;color:#6B7280;line-height:1.4;margin-top:14px}
@media print{
  body{background:#fff;padding:0}
  #home,#st,#hist,.noprint{display:none!important}
  #paper{box-shadow:none;-webkit-print-color-adjust:exact;print-color-adjust:exact}
}
@page{margin:10mm}
</style></head><body>

<div id="home">
  <div class="small">विषय किंवा टॉपिक लिहा</div>
  <textarea id="topic" placeholder="उदा. डायबेटीस, Anatomy chapter 3, पचनसंस्था"></textarea>
  <div class="small">भाषा</div><div id="c_lang"></div>
  <div class="small">लांबी</div><div id="c_len"></div>
  <div class="small">प्रकार</div><div id="c_style"></div>
  <label class="small"><input type="checkbox" id="gnm"> GNM अभ्यासक्रमाप्रमाणे लिहा</label>
  <div>
    <button class="btn p" onclick="go()">नोट्स बनवा ✏️</button>
    <button class="btn" onclick="showHist()">📚 मागचे</button>
  </div>
  <div id="err" class="small err"></div>
  <div class="small">तुमचा विषय Google च्या Gemini कडे जातो. AI चुकू शकतो. डोस, उपचार आणि पद्धती पुस्तक किंवा शिक्षकांकडून तपासा.</div>
</div>

<div id="st" class="hide"><div id="stbox">वहीत लिहितोय…</div><button class="btn" onclick="Android.cancel();view('home')">रद्द करा</button></div>

<div id="res" class="hide">
  <div class="noprint">
    <button class="btn" onclick="view('home')">← नवी नोट</button>
    <button class="btn p" onclick="Android.print()">📄 PDF / Print</button>
    <button class="btn" onclick="Android.copy(plainTxt)">Copy</button>
    <button class="btn" onclick="Android.share(plainTxt)">Share</button>
    <button class="btn" onclick="longer()">आणखी सविस्तर</button>
  </div>
  <div id="doc"></div>
</div>

<div id="hist" class="hide"></div>

<script>
var O={lang:'mr',len:'mid',style:'exam',gnm:true};
var VIEWS=['home','st','res','hist'];
var plainTxt='',lastTopic='';

function el(i){return document.getElementById(i);}
function esc(s){return String(s==null?'':s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}
function rich(s){return esc(s).replace(/\*\*(.+?)\*\*/g,'<mark>$1</mark>');}
function strip(s){return String(s==null?'':s).replace(/\*\*/g,'');}
function view(n){
  for(var i=0;i<VIEWS.length;i++){el(VIEWS[i]).className=(VIEWS[i]===n)?'':'hide';}
  window.scrollTo(0,0);
}
function chips(id,arr,cur,cb){
  var d=el(id);d.innerHTML='';
  for(var i=0;i<arr.length;i++){
    (function(v,l){
      var b=document.createElement('span');
      b.className='chip'+(v===cur?' on':'');
      b.textContent=l;
      b.onclick=function(){cb(v);};
      d.appendChild(b);
    })(arr[i][0],arr[i][1]);
  }
}
function drawHome(){
  chips('c_lang',[['mr','मराठी'],['en','English']],O.lang,function(v){O.lang=v;drawHome();});
  chips('c_len',[['short','छोटी'],['mid','मध्यम'],['long','सविस्तर']],O.len,function(v){O.len=v;drawHome();});
  chips('c_style',[['exam','परीक्षेसाठी'],['revise','उजळणी'],['simple','सोपं समजण्यासाठी']],O.style,function(v){O.style=v;drawHome();});
  el('gnm').checked=O.gnm;
}
function go(){
  el('err').textContent='';
  var t=el('topic').value.trim();
  if(!t){el('topic').focus();return;}
  if(!Android.hasKey()){el('err').textContent='Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.';return;}
  O.gnm=el('gnm').checked;
  Android.optsPut(JSON.stringify(O));
  lastTopic=t;
  view('st');el('stbox').textContent='वहीत लिहितोय… 15 ते 30 सेकंद लागतील';
  Android.run(t,O.lang,O.len,O.style,O.gnm);
}
function longer(){
  if(!lastTopic)return;
  O.len='long';
  view('st');el('stbox').textContent='आणखी सविस्तर लिहितोय…';
  Android.run(lastTopic,O.lang,O.len,O.style,O.gnm);
}
function hnRes(js,err){
  if(err){view('home');el('err').textContent=err;return;}
  try{renderNotes(JSON.parse(js));view('res');}
  catch(e){view('home');el('err').textContent='उत्तर नीट आलं नाही. पुन्हा प्रयत्न करा.';}
}

function tbl(t){
  var h='<div class="tw"><table><tr>',i,j;
  for(i=0;i<t.headers.length;i++)h+='<th>'+rich(t.headers[i])+'</th>';
  h+='</tr>';
  for(i=0;i<t.rows.length;i++){
    h+='<tr>';
    for(j=0;j<t.rows[i].length;j++)h+='<td>'+rich(t.rows[i][j])+'</td>';
    h+='</tr>';
  }
  return h+'</table></div>';
}
function renderNotes(d){
  var h='<div id="paper">',i,k;
  h+='<div class="ptitle">'+rich(d.title||'')+'</div>';
  if(d.subject)h+='<div class="psub">'+esc(d.subject)+'</div>';
  if(d.intro)h+='<p class="intro">'+rich(d.intro)+'</p>';
  var S=d.sections||[];
  for(i=0;i<S.length;i++){
    var s=S[i];
    h+='<div class="sec"><div class="hd">✏️ '+rich(s.heading||'')+'</div>';
    if(s.definition)h+='<div class="box def"><span class="lb">📌 व्याख्या</span>'+rich(s.definition)+'</div>';
    var p=s.points||[];
    if(p.length){h+='<ul>';for(k=0;k<p.length;k++)h+='<li>'+rich(p[k])+'</li>';h+='</ul>';}
    var im=(s.important||[]).filter(function(x){return x;});
    if(im.length){h+='<div class="box imp"><span class="lb">⭐ लक्षात ठेवा</span>';for(k=0;k<im.length;k++)h+='<div>• '+rich(im[k])+'</div>';h+='</div>';}
    if(s.mnemonic)h+='<div class="box mn"><span class="lb">🧠 सोपी युक्ती</span>'+rich(s.mnemonic)+'</div>';
    if(s.table&&s.table.headers&&s.table.rows&&s.table.headers.length&&s.table.headers[0])h+=tbl(s.table);
    if(s.diagram)h+='<div class="box dg"><span class="lb">🖍️ आकृती काढा</span>'+rich(s.diagram)+'</div>';
    h+='</div>';
  }
  var kw=d.keywords||[];
  if(kw.length){h+='<div class="hd">🔑 महत्त्वाचे शब्द</div><div class="kw">';for(i=0;i<kw.length;i++)h+='<div><b>'+esc(kw[i].term||'')+'</b>: '+esc(kw[i].meaning||'')+'</div>';h+='</div>';}
  var rv=d.revision||[];
  if(rv.length){h+='<div class="box rv"><span class="lb">🔁 झटपट उजळणी</span>';for(i=0;i<rv.length;i++)h+='<div>'+(i+1)+'. '+rich(rv[i])+'</div>';h+='</div>';}
  var ex=d.exam_questions||[];
  if(ex.length){h+='<div class="box ex"><span class="lb">❓ परीक्षेत येणारे प्रश्न</span>';for(i=0;i<ex.length;i++)h+='<div>'+(i+1)+'. '+rich(ex[i])+'</div>';h+='</div>';}
  h+='<div class="foot">AI चुकू शकतो. डोस, उपचार आणि पद्धती पुस्तक किंवा शिक्षकांकडून तपासा.</div></div>';
  el('doc').innerHTML=h;
  plainTxt=plain(d);
}
function plain(d){
  var t=strip(d.title||'')+'\n';
  if(d.intro)t+=strip(d.intro)+'\n';
  var S=d.sections||[],i,k;
  for(i=0;i<S.length;i++){
    var s=S[i];
    t+='\n✏️ '+strip(s.heading||'')+'\n';
    if(s.definition)t+='📌 '+strip(s.definition)+'\n';
    var p=s.points||[];
    for(k=0;k<p.length;k++)t+='→ '+strip(p[k])+'\n';
    var im=s.important||[];
    for(k=0;k<im.length;k++){if(im[k])t+='⭐ '+strip(im[k])+'\n';}
    if(s.mnemonic)t+='🧠 '+strip(s.mnemonic)+'\n';
    if(s.table&&s.table.headers&&s.table.headers[0]){
      t+=s.table.headers.join(' | ')+'\n';
      for(k=0;k<s.table.rows.length;k++)t+=s.table.rows[k].join(' | ')+'\n';
    }
    if(s.diagram)t+='🖍️ '+strip(s.diagram)+'\n';
  }
  var kw=d.keywords||[];
  if(kw.length){t+='\n🔑 महत्त्वाचे शब्द\n';for(i=0;i<kw.length;i++)t+='- '+kw[i].term+': '+kw[i].meaning+'\n';}
  var rv=d.revision||[];
  if(rv.length){t+='\n🔁 झटपट उजळणी\n';for(i=0;i<rv.length;i++)t+=(i+1)+'. '+strip(rv[i])+'\n';}
  var ex=d.exam_questions||[];
  if(ex.length){t+='\n❓ परीक्षेत येणारे प्रश्न\n';for(i=0;i<ex.length;i++)t+=(i+1)+'. '+strip(ex[i])+'\n';}
  return t;
}

function showHist(){
  var a=[];
  try{a=JSON.parse(Android.listNotes());}catch(e){}
  var h='<div class="noprint"><button class="btn" onclick="view(\'home\')">← मागे</button></div>';
  if(a.length===0)h+='<p class="small">अजून काही नाही.</p>';
  for(var i=0;i<a.length;i++){
    h+='<div class="hi"><div onclick="openN(\''+a[i].id+'\')"><b>'+esc(a[i].title)+'</b></div><button class="btn" onclick="delN(\''+a[i].id+'\')">🗑️</button></div>';
  }
  el('hist').innerHTML=h;view('hist');
}
function openN(id){
  try{renderNotes(JSON.parse(Android.getNote(id)));view('res');}
  catch(e){showHist();}
}
function delN(id){Android.delNote(id);showHist();}

try{var o=JSON.parse(Android.optsGet());if(o&&typeof o==='object'){for(var k in o){O[k]=o[k];}}}catch(e){}
el('gnm').onchange=function(){O.gnm=this.checked;};
drawHome();
view('home');
var it=Android.initTopic();
if(it){
  var il=Android.initLen();
  if(il)O.len=il;
  drawHome();
  el('topic').value=it;
  go();
}
</script></body></html>"""
