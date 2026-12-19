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
import android.graphics.RectF
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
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
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.WeakHashMap
import kotlin.math.min

// ---------- Gemini ला सूचना (किट) ----------

private const val YK_J =
    """{"titles":["","","","",""],"best_title":"","hook":"","script":{"intro":"","parts":[{"heading":"","text":"","minutes":""}],"outro":""},"description":"","tags":["",""],"hashtags":["",""],"chapters":[{"time":"00:00","title":""}],"thumbnail":{"text":"","idea":"","colors":""},"pinned_comment":"","post":{"text":"","poll_question":"","poll_options":["",""]},"shorts":[{"idea":"","hook":"","script":""}],"disclaimer":""}"""

private fun ykSystem(lang: String, fmt: String, kind: String): String {
    val lg = when (lang) {
        "hi" -> "Write all text in simple Hindi (Devanagari)."
        "en" -> "Write all text in clear, simple English."
        else -> "Write all text in simple Marathi (Devanagari)."
    }
    val f = if (fmt == "shorts") {
        "This is a YouTube Short of 30 to 45 seconds: one strong hook, 3 to 5 short script lines, and no chapters (leave chapters as an empty list)."
    } else {
        "This is a normal YouTube video of about 5 to 8 minutes: an intro, 3 to 5 parts with approximate minutes, an outro with a call to action, and chapters with timestamps that match the parts."
    }
    val k = when (kind) {
        "health" -> " The topic is health awareness: be accurate and careful, do not diagnose, do not give drug doses or treatment orders, say consult a doctor, and never mention any real patient."
        "study" -> " The topic is exam study help for GNM nursing students: be accurate, simple and exam oriented; for doses or procedures say check your textbook or teacher."
        else -> ""
    }
    return "You are a YouTube growth coach and scriptwriter for a small new channel run by an Indian nursing student. " +
        "Output JSON only in exactly this form: " + YK_J + " " +
        "Rules: titles has 5 different titles, each at most 70 characters, honest and not misleading; best_title is the one you recommend. " +
        "hook is the first 10 seconds spoken line. script.parts each have a heading, the spoken text in short natural sentences, and approximate minutes. " +
        "description is 80 to 150 words, starts with the main keyword, and has no hashtags and no chapters inside it. " +
        "tags has 10 to 15 tags mixing the chosen language and English search words, total under 450 characters. " +
        "hashtags has 3 to 5 items each starting with #. chapters start at 00:00. " +
        "thumbnail.text is at most 4 words; thumbnail.idea says what to show; thumbnail.colors names 2 or 3 colors. " +
        "pinned_comment is a friendly question to start a discussion. " +
        "post.text is a short community post of 2 to 4 lines with an optional poll question and 2 to 4 poll options. " +
        "shorts has 3 ideas to cut from this video, each with a hook and a 20 second script. " +
        "disclaimer is one short line: educational only, not medical advice. " +
        "Be accurate and never invent facts or statistics. " + lg + " " + f + k
}

private fun ykJson(s: String): String {
    val a = s.indexOf('{')
    val b = s.lastIndexOf('}')
    return if (a >= 0 && b > a) s.substring(a, b + 1) else s
}

private fun ykCall(key: String, system: String, prompt: String): String? {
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

// ---------- video खर्डा: दृश्यं ठरवणं ----------

private const val YK_J_SCENES =
    """{"scenes":[{"title":"","bullets":["",""],"emoji":"","narration":""}]}"""

private fun ykScenesSystem(lang: String, fmt: String): String {
    val lg = when (lang) {
        "hi" -> "Write in simple Hindi (Devanagari)."
        "en" -> "Write in clear, simple English."
        else -> "Write in simple Marathi (Devanagari)."
    }
    val n = if (fmt == "shorts") {
        "4 to 6 scenes, each narration at most 200 characters"
    } else {
        "8 to 12 scenes, each narration at most 420 characters"
    }
    return "You turn a YouTube script into video scenes for slides with a voiceover. " +
        "Output JSON only in exactly this form: " + YK_J_SCENES + " " +
        "Rules: make " + n + ". title is at most 6 words. bullets has 2 to 4 short points of at most 8 words each, plain text. " +
        "emoji is one emoji that suits the scene. narration is natural spoken text that flows from the previous scene, " +
        "with no emojis, no markdown, no hashtags and no stage directions. The first scene starts with the hook. " +
        "The last scene ends with a friendly call to action. Keep every fact exactly as in the script and never add new facts. " + lg
}

private fun ykScriptText(kitJson: String): String {
    return try {
        val d = JSONObject(kitJson)
        val sb = StringBuilder()
        sb.append("HOOK: ").append(d.optString("hook")).append("\n")
        val s = d.optJSONObject("script")
        if (s != null) {
            sb.append("INTRO: ").append(s.optString("intro")).append("\n")
            val p = s.optJSONArray("parts")
            if (p != null) {
                for (i in 0 until p.length()) {
                    val o = p.getJSONObject(i)
                    sb.append("PART ").append(i + 1).append(" ").append(o.optString("heading"))
                        .append(": ").append(o.optString("text")).append("\n")
                }
            }
            sb.append("OUTRO: ").append(s.optString("outro")).append("\n")
        }
        sb.toString()
    } catch (e: Exception) {
        kitJson.take(6000)
    }
}

// ---------- आवाज (Charon, तोच जो JARVIS चा आहे) ----------

private const val YK_TTS_VOICE = "Charon"
private val YK_TTS_MODELS = listOf("gemini-3.8-flash-lite-tts", "gemini-3.8-flash-tts")
@Volatile private var ykLastCode = 0
@Volatile private var ykGoodModel: String? = null

private fun ykTtsOnce(m: String, text: String, key: String): ByteArray? {
    try {
        val part = JSONObject().put("text", text)
        val content = JSONObject().put("role", "user").put("parts", JSONArray().put(part))
        val audio = JSONObject().put("mimeType", "AUDIO_L16").put("sampleRate", 24000)
        val cfg = JSONObject()
        cfg.put("responseModalities", JSONArray().put("AUDIO"))
        cfg.put("responseFormat", JSONObject().put("audio", audio))
        cfg.put("speechConfig", JSONObject().put("voiceConfig", JSONObject().put("voice", YK_TTS_VOICE)))
        val body = JSONObject()
        body.put("contents", JSONArray().put(content))
        body.put("generationConfig", cfg)

        val url = URL("https://generativelanguage.googleapis.com/v1beta/models/" + m + ":generateContent")
        val conn = url.openConnection() as HttpURLConnection
        conn.requestMethod = "POST"
        conn.setRequestProperty("Content-Type", "application/json")
        conn.setRequestProperty("x-goog-api-key", key)
        conn.connectTimeout = 10000
        conn.readTimeout = 70000
        conn.doOutput = true
        conn.outputStream.use { it.write(body.toString().toByteArray()) }

        val code = conn.responseCode
        ykLastCode = code
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val resp = stream?.bufferedReader()?.use { it.readText() } ?: ""
        if (code !in 200..299) return null

        val parts = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts")
        for (k in 0 until parts.length()) {
            val data = parts.getJSONObject(k).optJSONObject("inlineData")?.optString("data", "") ?: ""
            if (data.isNotEmpty()) {
                var bytes = Base64.decode(data, Base64.DEFAULT)
                if (bytes.size > 44 && bytes[0] == 82.toByte() && bytes[1] == 73.toByte() &&
                    bytes[2] == 70.toByte() && bytes[3] == 70.toByte()
                ) {
                    bytes = bytes.copyOfRange(44, bytes.size)
                }
                return bytes
            }
        }
    } catch (e: Exception) {
    }
    return null
}

private fun ykFetchPcm(text: String, key: String): ByteArray? {
    val order = ArrayList<String>()
    val g = ykGoodModel
    if (g != null) order.add(g)
    for (m in YK_TTS_MODELS) {
        if (!order.contains(m)) order.add(m)
    }
    val start = System.currentTimeMillis()
    for (attempt in 0 until 3) {
        for (m in order) {
            val r = ykTtsOnce(m, text, key)
            if (r != null) {
                ykGoodModel = m
                return r
            }
        }
        if (System.currentTimeMillis() - start > 60000L) break
        try {
            Thread.sleep(if (attempt == 0) 2000L else 5000L)
        } catch (e: Exception) {
        }
    }
    return null
}

private fun ykWriteWav(f: File, pcm: ByteArray) {
    val rate = 24000
    val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
    h.put("RIFF".toByteArray())
    h.putInt(36 + pcm.size)
    h.put("WAVE".toByteArray())
    h.put("fmt ".toByteArray())
    h.putInt(16)
    h.putShort(1.toShort())
    h.putShort(1.toShort())
    h.putInt(rate)
    h.putInt(rate * 2)
    h.putShort(2.toShort())
    h.putShort(16.toShort())
    h.put("data".toByteArray())
    h.putInt(pcm.size)
    f.outputStream().use {
        it.write(h.array())
        it.write(pcm)
    }
}

// ---------- HTML स्क्रीनशी जोड ----------

private class YkBridge(
    private val act: Activity,
    private val web: WebView,
    private val onClose: () -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var gen = 0
    @Volatile private var dead = false
    @Volatile private var posMs = 0
    private var player: MediaPlayer? = null

    // आवाज किती पुढे गेला हे दर थोड्या वेळाने नोंदवतो (अक्षरं लिहिण्यासाठी)
    private val posTick = object : Runnable {
        override fun run() {
            val p = player
            if (p != null) {
                try {
                    posMs = p.currentPosition
                } catch (e: Exception) {
                }
                ui.postDelayed(this, 60L)
            }
        }
    }

    private fun prefs() = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE)

    fun shutdown() {
        dead = true
        gen++
        stopPlayInternal()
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

    private fun saveKit(title: String, json: String) {
        if (incognito()) return
        try {
            val sp = prefs()
            val old = JSONArray(sp.getString("yk_kits", "[]") ?: "[]")
            val out = JSONArray()
            val o = JSONObject()
            o.put("id", System.currentTimeMillis().toString())
            o.put("title", title.take(80))
            o.put("json", json.take(60000))
            out.put(o)
            for (i in 0 until min(old.length(), 19)) {
                out.put(old.getJSONObject(i))
            }
            sp.edit().putString("yk_kits", out.toString()).apply()
        } catch (e: Exception) {
        }
    }

    // ----- खर्ड्याची साठवण -----

    private fun draftDir(): File {
        val d = File(act.filesDir, "ykdraft")
        if (!d.exists()) d.mkdirs()
        return d
    }

    private fun draftObj(): JSONObject {
        return try {
            JSONObject(prefs().getString("yk_draft", "{}") ?: "{}")
        } catch (e: Exception) {
            JSONObject()
        }
    }

    private fun pushDraft() {
        call("ykDraft", prefs().getString("yk_draft", "") ?: "", "")
    }

    private fun stopPlayInternal() {
        ui.removeCallbacks(posTick)
        posMs = 0
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        try {
            player?.release()
        } catch (e: Exception) {
        }
        player = null
    }

    // जे भाग आवाजाविना आहेत त्यांचा आवाज बनवतो
    private fun genAudio(my: Int, key: String) {
        val d = draftObj()
        val arr = d.optJSONArray("scenes") ?: return
        val n = arr.length()
        for (i in 0 until n) {
            if (my != gen) return
            val sc = arr.getJSONObject(i)
            val f = sc.optString("file", "")
            if (sc.optInt("ms", 0) > 0 && f.isNotEmpty() && File(f).exists()) continue
            val text = sc.optString("narration", "").trim()
            if (text.isEmpty()) continue
            call("ykProg", "आवाज " + (i + 1) + " / " + n + " बनवतोय…")
            val pcm = ykFetchPcm(text, key)
            if (my != gen) return
            if (pcm == null) {
                val why = if (ykLastCode == 429) {
                    "Gemini आवाजाची मर्यादा संपली."
                } else {
                    "आवाज बनला नाही (इंटरनेट किंवा मर्यादा)."
                }
                call("ykProg", why + " थोड्या वेळाने 'राहिलेला आवाज बनवा' दाबा.")
                pushDraft()
                return
            }
            val file = File(draftDir(), "s" + i + "_" + System.currentTimeMillis() + ".wav")
            ykWriteWav(file, pcm)
            sc.put("file", file.absolutePath)
            sc.put("ms", (pcm.size / 2L) * 1000L / 24000L)
            prefs().edit().putString("yk_draft", d.toString()).apply()
            pushDraft()
        }
        call("ykProg", "सगळा आवाज तयार ✓")
        pushDraft()
    }

    @JavascriptInterface
    fun hasKey(): Boolean = (prefs().getString("key", "") ?: "").isNotEmpty()

    @JavascriptInterface
    fun optsGet(): String = prefs().getString("yk_opts", "{}") ?: "{}"

    @JavascriptInterface
    fun optsPut(json: String) {
        prefs().edit().putString("yk_opts", json).apply()
    }

    @JavascriptInterface
    fun cancel() {
        gen++
    }

    @JavascriptInterface
    fun close() {
        ui.post { onClose() }
    }

    // पुढच्या सोयी (MP4 वगैरे) वेगळ्या फाईलमध्ये आहेत
    @JavascriptInterface
    fun ext(name: String, arg: String): String {
        return try {
            ykExtCall(act, name, arg) { fn, a -> call(fn, *a) }
        } catch (e: Exception) {
            ""
        }
    }

    @JavascriptInterface
    fun copy(text: String) {
        ui.post {
            try {
                val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                cm.setPrimaryClip(ClipData.newPlainText("JARVIS YouTube", text))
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

    @JavascriptInterface
    fun openYouTube() {
        ui.post {
            try {
                val li = act.packageManager.getLaunchIntentForPackage("com.google.android.youtube")
                if (li != null) {
                    li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    act.startActivity(li)
                } else {
                    Toast.makeText(act, "YouTube app सापडलं नाही", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
            }
        }
    }

    @JavascriptInterface
    fun openStudio() {
        ui.post {
            try {
                act.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://studio.youtube.com")))
            } catch (e: Exception) {
                Toast.makeText(act, "Studio उघडता आलं नाही", Toast.LENGTH_LONG).show()
            }
        }
    }

    @JavascriptInterface
    fun listKits(): String {
        val out = JSONArray()
        try {
            val arr = JSONArray(prefs().getString("yk_kits", "[]") ?: "[]")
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
    fun getKit(id: String): String {
        try {
            val arr = JSONArray(prefs().getString("yk_kits", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("id") == id) return o.optString("json")
            }
        } catch (e: Exception) {
        }
        return ""
    }

    @JavascriptInterface
    fun delKit(id: String) {
        try {
            val sp = prefs()
            val arr = JSONArray(sp.getString("yk_kits", "[]") ?: "[]")
            val out = JSONArray()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("id") != id) out.put(o)
            }
            sp.edit().putString("yk_kits", out.toString()).apply()
        } catch (e: Exception) {
        }
    }

    @JavascriptInterface
    fun run(topic: String, lang: String, fmt: String, kind: String) {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("ykRes", "", "Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.")
            return
        }
        Thread {
            try {
                val r = ykCall(key, ykSystem(lang, fmt, kind), "Video topic: " + topic)
                if (my == gen) {
                    if (r == null) {
                        call("ykRes", "", "Gemini कडून उत्तर आलं नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
                    } else {
                        val js = ykJson(r)
                        var ok = false
                        var title = topic
                        try {
                            val o = JSONObject(js)
                            ok = o.has("titles")
                            val best = o.optString("best_title", "")
                            if (best.isNotEmpty()) title = best
                        } catch (e: Exception) {
                        }
                        if (!ok) {
                            call("ykRes", "", "उत्तर नीट आलं नाही. पुन्हा प्रयत्न करा.")
                        } else {
                            saveKit(title, js)
                            call("ykRes", js, "")
                        }
                    }
                }
            } catch (e: Exception) {
                if (my == gen) call("ykRes", "", "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }

    // ----- Video खर्डा -----

    @JavascriptInterface
    fun draftGet(): String = prefs().getString("yk_draft", "") ?: ""

    @JavascriptInterface
    fun draftClear() {
        gen++
        ui.post { stopPlayInternal() }
        try {
            draftDir().listFiles()?.forEach {
                try {
                    it.delete()
                } catch (e: Exception) {
                }
            }
        } catch (e: Exception) {
        }
        prefs().edit().remove("yk_draft").apply()
    }

    @JavascriptInterface
    fun makeDraft(kitJson: String, lang: String, fmt: String) {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("ykDraft", "", "Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.")
            return
        }
        Thread {
            try {
                call("ykProg", "दृश्यं ठरवतोय…")
                val r = ykCall(key, ykScenesSystem(lang, fmt), "Script and hook:\n" + ykScriptText(kitJson))
                if (my != gen) return@Thread
                if (r == null) {
                    call("ykDraft", "", "Gemini कडून उत्तर आलं नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
                    return@Thread
                }
                val arr = JSONObject(ykJson(r)).getJSONArray("scenes")
                val outArr = JSONArray()
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val sc = JSONObject()
                    sc.put("title", s.optString("title", ""))
                    sc.put("bullets", s.optJSONArray("bullets") ?: JSONArray())
                    sc.put("emoji", s.optString("emoji", ""))
                    sc.put("narration", s.optString("narration", ""))
                    sc.put("ms", 0)
                    sc.put("file", "")
                    outArr.put(sc)
                }
                if (outArr.length() == 0) {
                    call("ykDraft", "", "दृश्यं बनली नाहीत. पुन्हा प्रयत्न करा.")
                    return@Thread
                }
                draftDir().listFiles()?.forEach {
                    try {
                        it.delete()
                    } catch (e: Exception) {
                    }
                }
                val d = JSONObject()
                d.put("lang", lang)
                d.put("fmt", fmt)
                d.put("scenes", outArr)
                prefs().edit().putString("yk_draft", d.toString()).apply()
                pushDraft()
                genAudio(my, key)
            } catch (e: Exception) {
                if (my == gen) call("ykDraft", "", "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }

    @JavascriptInterface
    fun moreAudio() {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("ykProg", "Gemini key नाही.")
            return
        }
        Thread {
            try {
                genAudio(my, key)
            } catch (e: Exception) {
                if (my == gen) call("ykProg", "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }

    @JavascriptInterface
    fun saveScene(i: Int, title: String, bulletsJson: String, narration: String) {
        try {
            val d = draftObj()
            val sc = d.getJSONArray("scenes").getJSONObject(i)
            sc.put("title", title)
            sc.put("bullets", JSONArray(bulletsJson))
            sc.put("narration", narration)
            sc.put("ms", 0)
            val old = sc.optString("file", "")
            if (old.isNotEmpty()) {
                try {
                    File(old).delete()
                } catch (e: Exception) {
                }
            }
            sc.put("file", "")
            prefs().edit().putString("yk_draft", d.toString()).apply()
            pushDraft()
        } catch (e: Exception) {
        }
        moreAudio()
    }

    @JavascriptInterface
    fun playScene(i: Int) {
        ui.post {
            try {
                stopPlayInternal()
                val sc = draftObj().getJSONArray("scenes").getJSONObject(i)
                val path = sc.optString("file", "")
                if (path.isEmpty() || !File(path).exists()) {
                    call("ykSceneDone", i.toString(), "noaudio")
                    return@post
                }
                val mp = MediaPlayer()
                mp.setDataSource(path)
                mp.setOnCompletionListener { call("ykSceneDone", i.toString(), "") }
                mp.prepare()
                mp.start()
                player = mp
                posMs = 0
                ui.removeCallbacks(posTick)
                ui.post(posTick)
            } catch (e: Exception) {
                call("ykSceneDone", i.toString(), "err")
            }
        }
    }

    // आवाज आत्ता किती मिलिसेकंद पुढे गेला (अक्षरं लिहिण्यासाठी)
    @JavascriptInterface
    fun pos(): Int = posMs

    @JavascriptInterface
    fun stopPlay() {
        ui.post { stopPlayInternal() }
    }
}

// ---------- किटची स्क्रीन ----------

private class YkSheet(private val act: Activity) {
    private val d = act.resources.displayMetrics.density
    val root = FrameLayout(act)
    private val web = WebView(act)
    private var bridge: YkBridge? = null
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
        title.text = "YouTube किट"
        title.textSize = 17f
        title.letterSpacing = 0.05f
        title.setTextColor(Color.parseColor("#FF6B6B"))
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

        val br = YkBridge(act, web) { close() }
        bridge = br
        web.addJavascriptInterface(br, "Android")
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        val html = YK_PAGE_HTML.replace("</body>", "<script>" + YK_EXTRA_JS + "</script></body>")
        web.loadDataWithBaseURL("https://jarvis.local/", html, "text/html", "UTF-8", null)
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

// ---------- खालच्या डाव्या कोपऱ्यातलं ▶ बटण ----------

private class YkIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
        canvas.scale(s, s)
        p.style = Paint.Style.FILL
        p.color = Color.parseColor("#FF3D3D")
        canvas.drawRoundRect(RectF(2f, 5f, 22f, 19f), 4f, 4f, p)
        p.color = Color.WHITE
        path.reset()
        path.moveTo(10f, 9f)
        path.lineTo(16f, 12f)
        path.lineTo(10f, 15f)
        path.close()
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

private val ykSheets = WeakHashMap<Activity, YkSheet>()
private val ykFabs = WeakHashMap<Activity, Button>()
private val ykLoopId = WeakHashMap<Activity, Int>()
private var ykCounter = 0

private fun ykOpen(act: Activity) {
    try {
        ykSheets.remove(act)?.close()
        val s = YkSheet(act)
        ykSheets[act] = s
        s.show()
    } catch (e: Exception) {
        Toast.makeText(act, "किट उघडता आलं नाही: " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

private fun ykPatchFab(act: Activity) {
    try {
        val old = ykFabs[act]
        if (old != null && old.parent != null) return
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
        bg.setStroke((1.5f * d).toInt(), Color.parseColor("#55FF6B6B"))
        val layers = LayerDrawable(arrayOf<Drawable>(bg, YkIcon()))
        val inset = (9f * d).toInt()
        layers.setLayerInset(1, inset, inset, inset, inset)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.WHITE)
        btn.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), layers, mask)
        btn.contentDescription = "YouTube kit"
        btn.setOnClickListener { ykOpen(act) }
        val size = (44f * d + 0.5f).toInt()
        val lp = FrameLayout.LayoutParams(size, size, Gravity.BOTTOM or Gravity.START)
        lp.leftMargin = (14f * d).toInt()
        lp.bottomMargin = (146f * d).toInt()
        content.addView(btn, lp)
        ykFabs[act] = btn
    } catch (e: Exception) {
    }
}

private object YkHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        ykPatchFab(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        ykCounter++
        val id = ykCounter
        ykLoopId[activity] = id
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable {
            override fun run() {
                if (ykLoopId[activity] != id || activity.isFinishing) return
                ykPatchFab(activity)
                h.postDelayed(this, 1500L)
            }
        }
        h.post(r)
    }

    override fun onActivityPaused(activity: Activity) {
        ykLoopId[activity] = -1
    }

    override fun onActivityStopped(activity: Activity) {
        ykSheets.remove(activity)?.close()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        ykSheets.remove(activity)?.close()
        ykFabs.remove(activity)
    }
}

// app सुरू होताना हा आपोआप चालतो
class YouTubeKitInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(YkHook)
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
