package com.jarvis.ai

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import java.util.WeakHashMap

private val hfWatched = WeakHashMap<TextView, Boolean>()
private val hfLoopId = WeakHashMap<Activity, Int>()
private var hfCounter = 0
private var hfTitleOk = false
private var hfClockOk = false
private var hfToastDone = false

private fun hfCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            hfCollect(v.getChildAt(i), out)
        }
    }
}

private fun hfLetters(s: String): String {
    val sb = StringBuilder()
    for (ch in s) {
        if (ch.isLetter()) sb.append(ch)
    }
    return sb.toString().uppercase()
}

// "J.A.R.V.I.S" सारखं कोणतंही रूप ओळखतो
private fun hfIsOldTitle(s: String): Boolean {
    return s.length <= 20 && s != "JARVIS" && hfLetters(s) == "JARVIS"
}

// घड्याळाचं कोणतंही इमोजी (एकटं चिन्ह असेल तरच)
private fun hfIsClock(s: String): Boolean {
    val t = s.replace("\uFE0F", "").trim()
    if (t.isEmpty()) return false
    if (t.codePointCount(0, t.length) != 1) return false
    val cp = t.codePointAt(0)
    return (cp in 0x1F550..0x1F567) || cp == 0x1F570 || cp == 0x231A
}

private fun hfFix(act: Activity) {
    try {
        val all = ArrayList<View>()
        hfCollect(act.window.decorView, all)
        for (v in all) {
            if (v is TextView) {
                val s = v.text?.toString() ?: ""
                if (hfIsClock(s)) {
                    if (v.visibility != View.GONE) {
                        v.visibility = View.GONE
                    }
                    hfClockOk = true
                } else if (v !is Button && hfIsOldTitle(s)) {
                    v.text = "JARVIS"
                    hfTitleOk = true
                    if (hfWatched[v] != true) {
                        hfWatched[v] = true
                        val tv = v
                        tv.addTextChangedListener(object : TextWatcher {
                            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                            override fun afterTextChanged(s: Editable?) {
                                val x = s?.toString() ?: ""
                                if (hfIsOldTitle(x)) {
                                    tv.post { tv.text = "JARVIS" }
                                }
                            }
                        })
                    }
                }
            } else if (v is ImageView) {
                val d = v.contentDescription?.toString()?.lowercase() ?: ""
                if (d.contains("history") || d.contains("session") || d.contains("हिस्टरी")) {
                    if (v.visibility != View.GONE) {
                        v.visibility = View.GONE
                    }
                    hfClockOk = true
                }
            }
        }
    } catch (e: Exception) {
    }
}

private object HfHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        hfFix(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        hfCounter++
        val id = hfCounter
        hfLoopId[activity] = id
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable {
            override fun run() {
                if (hfLoopId[activity] != id || activity.isFinishing) return
                hfFix(activity)
                h.postDelayed(this, 1500L)
            }
        }
        h.post(r)
        if (!hfToastDone) {
            hfToastDone = true
            h.postDelayed({
                try {
                    Toast.makeText(
                        activity,
                        "HeaderFix चालू — नाव: " + (if (hfTitleOk) "✓" else "✗") +
                            ", घड्याळ: " + (if (hfClockOk) "✓" else "✗"),
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                }
            }, 4000L)
        }
    }

    override fun onActivityPaused(activity: Activity) {
        hfLoopId[activity] = -1
    }

    override fun onActivityStopped(activity: Activity) {}

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {}
}

// नाव EnglishZeroInit तेच ठेवलं आहे, कारण manifest मध्ये तेच नाव आहे
class EnglishZeroInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        val app = c?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(HfHook)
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
