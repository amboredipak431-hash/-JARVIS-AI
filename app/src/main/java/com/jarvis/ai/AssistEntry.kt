package com.jarvis.ai

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService
import android.speech.RecognitionListener
import android.speech.RecognitionService
import android.speech.SpeechRecognizer
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import java.lang.ref.WeakReference

// ---------- JARVIS उघडल्यावर आपोआप व्हॉइस मोड सुरू करणं ----------

private var asCurrent: WeakReference<Activity>? = null
@Volatile private var asRequestAt = 0L
private var asLoopRunning = false

private fun asCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            asCollect(v.getChildAt(i), out)
        }
    }
}

// 🎤 (Speak) बटण शोधून दाबतो
private fun asClickSpeak(act: Activity): Boolean {
    try {
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return false
        val all = ArrayList<View>()
        asCollect(content, all)
        for (v in all) {
            if (v is Button) {
                val desc = v.contentDescription?.toString() ?: ""
                val t = v.text?.toString() ?: ""
                if ((desc == "Speak" || t == "SPEAK") && v.isShown) {
                    v.performClick()
                    return true
                }
            }
        }
    } catch (e: Exception) {
    }
    return false
}

private fun asStartLoop() {
    if (asLoopRunning) return
    asLoopRunning = true
    val h = Handler(Looper.getMainLooper())
    var tries = 0
    val r = object : Runnable {
        override fun run() {
            tries++
            val fresh = System.currentTimeMillis() - asRequestAt < 10000L
            if (!fresh || tries > 30) {
                asLoopRunning = false
                return
            }
            val act = asCurrent?.get()
            if (act != null && !act.isFinishing && asClickSpeak(act)) {
                asRequestAt = 0L
                asLoopRunning = false
                return
            }
            h.postDelayed(this, 400L)
        }
    }
    h.postDelayed(r, 700L)
}

private object AsHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
    override fun onActivityStarted(activity: Activity) {}

    override fun onActivityResumed(activity: Activity) {
        asCurrent = WeakReference(activity)
    }

    override fun onActivityPaused(activity: Activity) {
        if (asCurrent?.get() === activity) {
            asCurrent = null
        }
    }

    override fun onActivityStopped(activity: Activity) {}
    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
    override fun onActivityDestroyed(activity: Activity) {}
}

// app सुरू होताना हा आपोआप चालतो
class AssistEntryInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val app = context?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(AsHook)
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

// ---------- असिस्टंट म्हणून नोंदणी ----------

// फोन याच नावाने JARVIS ला "डिफॉल्ट असिस्टंट" म्हणून ओळखतो
class JarvisAssistService : VoiceInteractionService()

class JarvisSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession {
        return JarvisSession(this)
    }
}

// पॉवर बटण दाबून धरलं की हे चालतं
class JarvisSession(ctx: Context) : VoiceInteractionSession(ctx) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        try {
            val i = Intent(context, AssistActivity::class.java)
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startAssistantActivity(i)
            } catch (e: Exception) {
                context.startActivity(i)
            }
        } catch (e: Exception) {
        }
        hide()
    }
}

// छोटी पारदर्शक खिडकी: JARVIS उघडते आणि स्वतः बंद होते
class AssistActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        asRequestAt = System.currentTimeMillis()
        try {
            val li = packageManager.getLaunchIntentForPackage(packageName)
            if (li != null) {
                li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(li)
            }
        } catch (e: Exception) {
        }
        asStartLoop()
        finish()
    }
}

// सुरक्षा: फोनची "बोलून लिहिणं" सेवा JARVIS कडे वळली तरी ती Google च्या सेवेकडेच पाठवतो
class JarvisRecognitionService : RecognitionService() {
    private var inner: SpeechRecognizer? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onStartListening(recognizerIntent: Intent?, listener: RecognitionService.Callback?) {
        main.post {
            try {
                inner?.destroy()
                val cn = ComponentName(
                    "com.google.android.googlequicksearchbox",
                    "com.google.android.voicesearch.serviceapi.GoogleRecognitionService"
                )
                val sr = SpeechRecognizer.createSpeechRecognizer(this, cn)
                inner = sr
                sr.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        try {
                            listener?.readyForSpeech(params ?: Bundle())
                        } catch (e: Exception) {
                        }
                    }

                    override fun onBeginningOfSpeech() {
                        try {
                            listener?.beginningOfSpeech()
                        } catch (e: Exception) {
                        }
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        try {
                            listener?.rmsChanged(rmsdB)
                        } catch (e: Exception) {
                        }
                    }

                    override fun onBufferReceived(buffer: ByteArray?) {
                        try {
                            listener?.bufferReceived(buffer ?: ByteArray(0))
                        } catch (e: Exception) {
                        }
                    }

                    override fun onEndOfSpeech() {
                        try {
                            listener?.endOfSpeech()
                        } catch (e: Exception) {
                        }
                    }

                    override fun onError(error: Int) {
                        try {
                            listener?.error(error)
                        } catch (e: Exception) {
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        try {
                            listener?.results(results ?: Bundle())
                        } catch (e: Exception) {
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        try {
                            listener?.partialResults(partialResults ?: Bundle())
                        } catch (e: Exception) {
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                sr.startListening(recognizerIntent ?: Intent())
            } catch (e: Exception) {
                try {
                    listener?.error(SpeechRecognizer.ERROR_CLIENT)
                } catch (x: Exception) {
                }
            }
        }
    }

    override fun onCancel(listener: RecognitionService.Callback?) {
        main.post {
            try {
                inner?.cancel()
            } catch (e: Exception) {
            }
        }
    }

    override fun onStopListening(listener: RecognitionService.Callback?) {
        main.post {
            try {
                inner?.stopListening()
            } catch (e: Exception) {
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        main.post {
            try {
                inner?.destroy()
            } catch (e: Exception) {
            }
        }
    }
}
