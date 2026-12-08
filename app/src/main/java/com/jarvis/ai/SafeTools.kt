package com.jarvis.ai

import android.app.Activity
import android.app.AlertDialog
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
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.WeakHashMap
import kotlin.math.min

// ---------- बॅकअपची फाईल बनवणं आणि परत लावणं ----------

private fun sfDump(ctx: Context): String {
    val sp = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    val out = JSONObject()
    for (entry in sp.all.entries) {
        val k = entry.key
        val v = entry.value
        if (k == "key" || v == null) continue
        val o = JSONObject()
        var ok = true
        if (v is String) {
            o.put("t", "s")
            o.put("v", v)
        } else if (v is Boolean) {
            o.put("t", "b")
            o.put("v", v)
        } else if (v is Int) {
            o.put("t", "i")
            o.put("v", v)
        } else if (v is Long) {
            o.put("t", "l")
            o.put("v", v)
        } else if (v is Float) {
            o.put("t", "f")
            o.put("v", v.toDouble())
        } else if (v is Set<*>) {
            val a = JSONArray()
            for (e in v) {
                a.put(e.toString())
            }
            o.put("t", "x")
            o.put("v", a)
        } else {
            ok = false
        }
        if (ok) out.put(k, o)
    }
    val root = JSONObject()
    root.put("app", "JARVIS")
    root.put("version", 1)
    root.put("saved", System.currentTimeMillis())
    root.put("prefs", out)
    return root.toString()
}

// फाईलमधलं सगळं परत लावतो. Gemini key कधीच बदलत नाही.
private fun sfApply(ctx: Context, json: String): Int {
    val root = JSONObject(json)
    if (root.optString("app") != "JARVIS") return -1
    val p = root.getJSONObject("prefs")
    val ed = ctx.getSharedPreferences("jarvis", Context.MODE_PRIVATE).edit()
    var n = 0
    val it = p.keys()
    while (it.hasNext()) {
        val k = it.next()
        if (k == "key") continue
        val o = p.getJSONObject(k)
        val t = o.optString("t")
        if (t == "s") {
            ed.putString(k, o.optString("v"))
            n++
        } else if (t == "b") {
            ed.putBoolean(k, o.optBoolean("v"))
            n++
        } else if (t == "i") {
            ed.putInt(k, o.optInt("v"))
            n++
        } else if (t == "l") {
            ed.putLong(k, o.optLong("v"))
            n++
        } else if (t == "f") {
            ed.putFloat(k, o.optDouble("v").toFloat())
            n++
        } else if (t == "x") {
            val a = o.optJSONArray("v")
            val s = HashSet<String>()
            if (a != null) {
                for (i in 0 until a.length()) {
                    s.add(a.getString(i))
                }
            }
            ed.putStringSet(k, s)
            n++
        }
    }
    ed.commit()
    return n
}

// पडद्यामागचा छोटा भाग: फाईल निवडणं आणि लिहिणं/वाचणं
class BackupActivity : Activity() {
    private var mode = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = intent.getStringExtra("mode") ?: ""
        if (savedInstanceState != null) return
        try {
            if (mode == "export") {
                val i = Intent(Intent.ACTION_CREATE_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "application/json"
                i.putExtra(
                    Intent.EXTRA_TITLE,
                    "JARVIS-backup-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".json"
                )
                startActivityForResult(i, 71)
            } else {
                val i = Intent(Intent.ACTION_OPEN_DOCUMENT)
                i.addCategory(Intent.CATEGORY_OPENABLE)
                i.type = "*/*"
                startActivityForResult(i, 72)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "फाईल निवडता आली नाही", Toast.LENGTH_LONG).show()
            finish()
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val uri = data?.data
        if (resultCode != RESULT_OK || uri == null) {
            finish()
            return
        }
        if (requestCode == 71) {
            try {
                contentResolver.openOutputStream(uri)?.use {
                    it.write(sfDump(this).toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(
                    this,
                    "बॅकअप सेव्ह झाला. ही फाईल सुरक्षित ठेव. Gemini key यात नाही.",
                    Toast.LENGTH_LONG
                ).show()
            } catch (e: Exception) {
                Toast.makeText(this, "बॅकअप सेव्ह होऊ शकला नाही", Toast.LENGTH_LONG).show()
            }
            finish()
        } else if (requestCode == 72) {
            var text = ""
            try {
                text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            } catch (e: Exception) {
            }
            var valid = false
            try {
                valid = JSONObject(text).optString("app") == "JARVIS"
            } catch (e: Exception) {
            }
            if (!valid) {
                Toast.makeText(this, "ही JARVIS ची बॅकअप फाईल नाही", Toast.LENGTH_LONG).show()
                finish()
                return
            }
            AlertDialog.Builder(this)
                .setTitle("बॅकअप परत आणायचा?")
                .setMessage("आत्ताच्या chats आणि नोट्स या बॅकअपने बदलल्या जातील. Gemini key बदलत नाही.")
                .setPositiveButton("हो") { _, _ ->
                    val n = try {
                        sfApply(this, text)
                    } catch (e: Exception) {
                        -1
                    }
                    if (n >= 0) {
                        Toast.makeText(this, "परत आणलं ($n नोंदी). JARVIS पुन्हा उघडतो.", Toast.LENGTH_LONG).show()
                        val li = packageManager.getLaunchIntentForPackage(packageName)
                        if (li != null) {
                            li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                            startActivity(li)
                        }
                    } else {
                        Toast.makeText(this, "परत आणता आलं नाही", Toast.LENGTH_LONG).show()
                    }
                    finish()
                }
                .setNegativeButton("नाही") { _, _ -> finish() }
                .setOnCancelListener { finish() }
                .show()
        } else {
            finish()
        }
    }
}

// ---------- Crash सांगणारा भाग ----------

private fun sfInstallCrash(ctx: Context) {
    val prev = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { t, e ->
        try {
            val sw = StringWriter()
            e.printStackTrace(PrintWriter(sw))
            val head = SimpleDateFormat("dd MMM HH:mm", Locale.getDefault()).format(Date()) + " (" + t.name + ")\n"
            ctx.getSharedPreferences("jarvis_crash", Context.MODE_PRIVATE)
                .edit().putString("last", head + sw.toString().take(3500)).commit()
        } catch (x: Throwable) {
        }
        prev?.uncaughtException(t, e)
    }
}

private var sfCrashShown = false

private fun sfCheckCrash(act: Activity) {
    if (sfCrashShown || act is BackupActivity || act.isFinishing) return
    val sp = act.getSharedPreferences("jarvis_crash", Context.MODE_PRIVATE)
    val full = sp.getString("last", null) ?: return
    sfCrashShown = true
    sp.edit().remove("last").commit()
    val lines = full.split("\n")
    var first = ""
    for (l in lines) {
        if (l.contains("Exception") || l.contains("Error")) {
            first = l
            break
        }
    }
    if (first.isEmpty()) first = lines[0]
    val where = StringBuilder()
    var n = 0
    for (l in lines) {
        if (l.contains("com.jarvis") && n < 5) {
            where.append(l.trim()).append("\n")
            n++
        }
    }
    val msg = "कारण:\n" + first.take(300) + "\n\nजागा:\n" + where
    try {
        AlertDialog.Builder(act)
            .setTitle("app मागच्या वेळी बंद पडलं")
            .setMessage(msg)
            .setPositiveButton("Copy") { _, _ ->
                try {
                    val cm = act.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("JARVIS crash", full))
                    Toast.makeText(act, "Copy केलं. हे मला पाठव.", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                }
            }
            .setNegativeButton("ठीक आहे", null)
            .show()
    } catch (e: Exception) {
    }
}

// ---------- वरच्या पट्टीतलं 💾 बटण ----------

private class SfIcon : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
        canvas.scale(s, s)
        p.color = Color.parseColor("#9BE7A0")
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = 1.8f
        path.reset()
        path.moveTo(12f, 4f)
        path.lineTo(12f, 14f)
        path.moveTo(8f, 10.5f)
        path.lineTo(12f, 14.5f)
        path.lineTo(16f, 10.5f)
        path.moveTo(5f, 15f)
        path.lineTo(5f, 19.5f)
        path.lineTo(19f, 19.5f)
        path.lineTo(19f, 15f)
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

private val sfBtns = WeakHashMap<Activity, Button>()
private val sfLoopId = WeakHashMap<Activity, Int>()
private var sfCounter = 0

private fun sfCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            sfCollect(v.getChildAt(i), out)
        }
    }
}

private fun sfStart(act: Activity, mode: String) {
    try {
        val i = Intent(act, BackupActivity::class.java)
        i.putExtra("mode", mode)
        act.startActivity(i)
    } catch (e: Exception) {
        Toast.makeText(act, "manifest मध्ये BackupActivity जोडलं का ते बघ", Toast.LENGTH_LONG).show()
    }
}

private fun sfMenu(act: Activity) {
    try {
        AlertDialog.Builder(act)
            .setTitle("बॅकअप")
            .setItems(arrayOf("💾 बॅकअप सेव्ह करा", "♻️ बॅकअप परत आणा")) { _, which ->
                sfStart(act, if (which == 0) "export" else "import")
            }
            .setNegativeButton("रद्द", null)
            .show()
    } catch (e: Exception) {
    }
}

private fun sfPatch(act: Activity) {
    try {
        if (sfBtns.containsKey(act)) return
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val all = ArrayList<View>()
        sfCollect(content, all)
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
        val layers = LayerDrawable(arrayOf<Drawable>(bg, SfIcon()))
        val inset = (11f * d).toInt()
        layers.setLayerInset(1, inset, inset, inset, inset)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.WHITE)
        btn.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), layers, mask)
        btn.contentDescription = "Backup"
        btn.setOnClickListener { sfMenu(act) }
        val size = (44f * d + 0.5f).toInt()
        header.addView(btn, header.indexOfChild(g), LinearLayout.LayoutParams(size, size))
        sfBtns[act] = btn
    } catch (e: Exception) {
    }
}

private object SfHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        sfPatch(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        sfCounter++
        val id = sfCounter
        sfLoopId[activity] = id
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable {
            override fun run() {
                if (sfLoopId[activity] != id || activity.isFinishing) return
                sfPatch(activity)
                h.postDelayed(this, 1500L)
            }
        }
        h.post(r)
        h.postDelayed({ sfCheckCrash(activity) }, 1500L)
    }

    override fun onActivityPaused(activity: Activity) {
        sfLoopId[activity] = -1
    }

    override fun onActivityStopped(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        sfBtns.remove(activity)
    }
}

// app सुरू होताना हा आपोआप चालतो
class SafeToolsInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        if (c != null) {
            try {
                sfInstallCrash(c.applicationContext)
            } catch (e: Exception) {
            }
            val app = c.applicationContext as? Application
            app?.registerActivityLifecycleCallbacks(SfHook)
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
