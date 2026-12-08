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
import android.widget.TextView
import java.util.WeakHashMap

private val ezWatched = WeakHashMap<TextView, Boolean>()
private val ezLoopId = WeakHashMap<Activity, Int>()
private var ezCounter = 0

private fun ezCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            ezCollect(v.getChildAt(i), out)
        }
    }
}

private fun ezIsJarvis(s: String): Boolean {
    return s != "JARVIS" && s.replace(".", "").replace(" ", "").uppercase() == "JARVIS"
}

// नाव "JARVIS" करतो आणि 🕘 घड्याळ लपवतो (हिस्टरी ⚙ मध्येच आहे)
private fun ezFixHeader(act: Activity) {
    try {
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
        val header = gear?.parent as? ViewGroup ?: return
        val inside = ArrayList<View>()
        ezCollect(header, inside)
        for (v in inside) {
            if (v is TextView) {
                val s = v.text?.toString() ?: ""
                if (s.contains("🕘")) {
                    if (v.visibility != View.GONE) {
                        v.visibility = View.GONE
                    }
                } else if (v !is Button && ezIsJarvis(s)) {
                    v.text = "JARVIS"
                }
                if (v !is Button && ezWatched[v] != true) {
                    ezWatched[v] = true
                    val tv = v
                    tv.addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                        override fun afterTextChanged(s: Editable?) {
                            val x = s?.toString() ?: ""
                            if (ezIsJarvis(x)) {
                                tv.post { tv.text = "JARVIS" }
                            }
                        }
                    })
                }
            }
        }
    } catch (e: Exception) {
    }
}

private object EzHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        ezFixHeader(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        ezCounter++
        val id = ezCounter
        ezLoopId[activity] = id
        val h = Handler(Looper.getMainLooper())
        val r = object : Runnable {
            override fun run() {
                if (ezLoopId[activity] != id || activity.isFinishing) return
                ezFixHeader(activity)
                h.postDelayed(this, 1500L)
            }
        }
        h.post(r)
    }

    override fun onActivityPaused(activity: Activity) {
        ezLoopId[activity] = -1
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
