package com.jarvis.ai

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.media.Image
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.view.WindowManager
import org.json.JSONObject
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// ---------- MP4 बनवणारा भाग ----------

private const val VW = 1280
private const val VH = 720
private const val VFPS = 12
private const val TX = 200
private const val TY = 150
private const val TW = 1040
private const val TH = 370
private const val GAP_MS = 700L

private class YkCancelled : RuntimeException()

private object YkMp4 {
    @Volatile var running = false
    @Volatile var cancelFlag = false
}

private class AudSample(val data: ByteArray, val pts: Long)

// अक्षर-गट (मराठी जोडाक्षरं तुटू नयेत म्हणून)
private fun ykBounds(s: String): IntArray {
    val out = ArrayList<Int>()
    try {
        val bi = android.icu.text.BreakIterator.getCharacterInstance()
        bi.setText(s)
        var b = bi.first()
        while (b != android.icu.text.BreakIterator.DONE) {
            out.add(b)
            b = bi.next()
        }
    } catch (e: Throwable) {
        out.clear()
        for (i in 0..s.length) {
            out.add(i)
        }
    }
    if (out.isEmpty() || out[0] != 0) out.add(0, 0)
    if (out[out.size - 1] != s.length) out.add(s.length)
    return out.toIntArray()
}

private class Scn(
    val title: String,
    val bullets: List<String>,
    val emoji: String,
    val text: String,
    val audioMs: Long,
    paint: TextPaint
) {
    val bounds: IntArray = ykBounds(text)
    val tBounds: IntArray = ykBounds(title)
    val cum = DoubleArray(max(0, bounds.size - 1))
    var total = 0.0
    val sp = SpannableStringBuilder(text)
    val layout: StaticLayout
    var hideSpan: ForegroundColorSpan? = null
    var hlSpan: BackgroundColorSpan? = null

    init {
        var t = 0.0
        for (k in 0 until bounds.size - 1) {
            val ch = if (bounds[k] < text.length) text[bounds[k]] else ' '
            t += when {
                "।.?!".indexOf(ch) >= 0 -> 9.0
                ",;:".indexOf(ch) >= 0 -> 4.0
                ch == ' ' -> 0.6
                else -> 1.0
            }
            cum[k] = t
        }
        total = t
        layout = StaticLayout.Builder.obtain(sp, 0, sp.length, paint, TW)
            .setIncludePad(false)
            .setLineSpacing(8f, 1f)
            .build()
    }

    fun typedAt(frac: Double): Int {
        if (cum.isEmpty()) return 0
        val target = frac * total
        var lo = 0
        var hi = cum.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (cum[mid] < target) lo = mid + 1 else hi = mid
        }
        return min(cum.size, lo)
    }
}

private fun ykPaper(): Bitmap {
    val bm = Bitmap.createBitmap(VW, VH, Bitmap.Config.ARGB_8888)
    val c = Canvas(bm)
    c.drawColor(0xFFFFFDF2.toInt())
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = 0xFFBFD7EA.toInt()
    p.strokeWidth = 2f
    var y = 100f
    while (y < VH) {
        c.drawLine(0f, y, VW.toFloat(), y, p)
        y += 44f
    }
    p.color = 0xFFE57373.toInt()
    p.strokeWidth = 3f
    c.drawLine(176f, 0f, 176f, VH.toFloat(), p)
    p.color = 0xFF0B0F14.toInt()
    p.style = Paint.Style.FILL
    var hy = 60f
    while (hy < VH) {
        c.drawCircle(52f, hy, 16f, p)
        hy += 110f
    }
    return bm
}

private class YkPage {
    val bm: Bitmap = Bitmap.createBitmap(VW, VH, Bitmap.Config.ARGB_8888)
    private val cv = Canvas(bm)
    private val paper = ykPaper()
    val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val notePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val emojiPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val caretPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val noteFill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val noteStroke = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val rect = RectF()

    private var sc: Scn? = null
    private var typed = 0
    private var charIdx = 0
    private var titleN = 0
    private var shown = 0
    private var firstVis = 0
    private var blink = 0

    init {
        bodyPaint.color = 0xFF1B3A8A.toInt()
        bodyPaint.textSize = 34f
        titlePaint.color = 0xFFC62828.toInt()
        titlePaint.textSize = 50f
        titlePaint.typeface = Typeface.DEFAULT_BOLD
        notePaint.color = 0xFF7A4B00.toInt()
        notePaint.textSize = 28f
        emojiPaint.textSize = 76f
        wavePaint.color = 0xFFC62828.toInt()
        wavePaint.style = Paint.Style.STROKE
        wavePaint.strokeWidth = 3f
        caretPaint.color = 0xFFC62828.toInt()
        caretPaint.strokeWidth = 3f
        noteFill.color = 0xFFFFF59D.toInt()
        noteFill.style = Paint.Style.FILL
        noteStroke.color = 0xFFF9A825.toInt()
        noteStroke.style = Paint.Style.STROKE
        noteStroke.strokeWidth = 3f
    }

    // या वेळी पानावर काय दिसेल ते ठरवतो आणि त्याची "खूण" (key) देतो
    fun prepare(s: Scn, sceneIdx: Int, localMs: Long): Long {
        sc = s
        val frac = min(1.0, localMs.toDouble() / max(1.0, s.audioMs * 0.93))
        typed = s.typedAt(frac)
        val done = frac >= 1.0
        titleN = min(s.tBounds.size - 1, (localMs / 45L).toInt())
        val nb = min(4, s.bullets.size)
        var sh = 0
        for (k in 0 until nb) {
            val th = 0.5 + 0.4 * (k.toDouble() / nb)
            if (frac >= th) sh++
        }
        shown = sh
        charIdx = s.bounds[min(typed, s.bounds.size - 1)]
        val lh = max(1, s.layout.getLineBottom(0) - s.layout.getLineTop(0))
        val vis = max(1, TH / lh)
        val line = if (s.text.isEmpty()) 0 else s.layout.getLineForOffset(min(charIdx, s.text.length))
        firstVis = max(0, line - (vis - 1))
        blink = if (!done && (localMs / 400L) % 2L == 0L) 1 else 0
        return ((((sceneIdx.toLong() * 4096L + typed) * 256L + titleN) * 8L + shown) * 64L + firstVis) * 2L + blink
    }

    private fun wave(x1: Float, x2: Float, y: Float) {
        path.reset()
        var x = x1
        path.moveTo(x, y)
        while (x < x2) {
            x += 6f
            path.lineTo(x, y + (3.0 * sin(x / 8.0)).toFloat())
        }
        cv.drawPath(path, wavePaint)
    }

    fun draw() {
        val s = sc ?: return
        cv.drawBitmap(paper, 0f, 0f, null)
        if (s.emoji.isNotEmpty()) {
            cv.drawText(s.emoji, (VW - 170).toFloat(), 105f, emojiPaint)
        }
        val tp = s.title.substring(0, s.tBounds[min(titleN, s.tBounds.size - 1)])
        if (tp.isNotEmpty()) {
            val tl = StaticLayout.Builder.obtain(tp, 0, tp.length, titlePaint, 1000)
                .setIncludePad(false)
                .build()
            cv.save()
            cv.translate(TX.toFloat(), 34f)
            tl.draw(cv)
            cv.restore()
            wave(TX.toFloat(), TX + tl.getLineRight(tl.lineCount - 1), 34f + tl.height + 8f)
        }

        // अजून न लिहिलेला मजकूर पारदर्शक, सध्याचा शब्द पिवळा
        val old1 = s.hideSpan
        if (old1 != null) s.sp.removeSpan(old1)
        val old2 = s.hlSpan
        if (old2 != null) s.sp.removeSpan(old2)
        s.hideSpan = null
        s.hlSpan = null
        val len = s.text.length
        if (len > 0 && charIdx < len) {
            val h = ForegroundColorSpan(0x00000000)
            s.sp.setSpan(h, charIdx, len, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.hideSpan = h
        }
        if (len > 0 && charIdx > 0 && charIdx <= len) {
            var ws = charIdx
            while (ws > 0 && s.text[ws - 1] != ' ' && s.text[ws - 1] != '\n') ws--
            if (ws < charIdx && charIdx < len) {
                val hl = BackgroundColorSpan(0xFFFFF176.toInt())
                s.sp.setSpan(hl, ws, charIdx, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                s.hlSpan = hl
            }
        }

        cv.save()
        cv.clipRect(TX, TY, TX + TW, TY + TH)
        val scroll = s.layout.getLineTop(firstVis)
        cv.translate(TX.toFloat(), (TY - scroll).toFloat())
        s.layout.draw(cv)
        if (blink == 1 && len > 0) {
            val ln = s.layout.getLineForOffset(min(charIdx, len))
            val cx = s.layout.getPrimaryHorizontal(min(charIdx, len))
            cv.drawLine(cx + 2f, s.layout.getLineTop(ln).toFloat(), cx + 2f, s.layout.getLineBottom(ln).toFloat(), caretPaint)
        }
        cv.restore()

        val nb = min(4, s.bullets.size)
        for (k in 0 until min(shown, nb)) {
            val col = k % 2
            val row = k / 2
            val x = TX + col * 530
            val y = 545 + row * 72
            rect.set(x.toFloat(), y.toFloat(), (x + 510).toFloat(), (y + 60).toFloat())
            cv.drawRoundRect(rect, 12f, 12f, noteFill)
            cv.drawRoundRect(rect, 12f, 12f, noteStroke)
            val txt = TextUtils.ellipsize("📌 " + s.bullets[k], notePaint, 470f, TextUtils.TruncateAt.END).toString()
            cv.drawText(txt, (x + 18).toFloat(), (y + 40).toFloat(), notePaint)
        }
    }
}

// चित्राचे रंग video च्या रंगांत बदलणं (YUV)
private fun ykToYuv(px: IntArray, y: ByteArray, u: ByteArray, v: ByteArray) {
    var yi = 0
    for (j in 0 until VH) {
        val base = j * VW
        for (i in 0 until VW) {
            val c = px[base + i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            y[yi++] = (((66 * r + 129 * g + 25 * b + 128) shr 8) + 16).toByte()
        }
    }
    var ui = 0
    var j = 0
    while (j < VH) {
        val base = j * VW
        var i = 0
        while (i < VW) {
            val c = px[base + i]
            val r = (c shr 16) and 0xFF
            val g = (c shr 8) and 0xFF
            val b = c and 0xFF
            var uu = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
            var vv = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
            if (uu < 0) uu = 0
            if (uu > 255) uu = 255
            if (vv < 0) vv = 0
            if (vv > 255) vv = 255
            u[ui] = uu.toByte()
            v[ui] = vv.toByte()
            ui++
            i += 2
        }
        j += 2
    }
}

private fun ykFillChroma(buf: ByteBuffer, rowStride: Int, pixelStride: Int, arr: ByteArray) {
    val cw = VW / 2
    for (j in 0 until VH / 2) {
        if (pixelStride == 1) {
            buf.position(j * rowStride)
            buf.put(arr, j * cw, cw)
        } else {
            for (i in 0 until cw) {
                buf.put(j * rowStride + i * pixelStride, arr[j * cw + i])
            }
        }
    }
}

private fun ykWritePlanes(img: Image, y: ByteArray, u: ByteArray, v: ByteArray) {
    val planes = img.planes
    val yp = planes[0]
    val yb = yp.buffer
    for (j in 0 until VH) {
        yb.position(j * yp.rowStride)
        yb.put(y, j * VW, VW)
    }
    ykFillChroma(planes[1].buffer, planes[1].rowStride, planes[1].pixelStride, u)
    ykFillChroma(planes[2].buffer, planes[2].rowStride, planes[2].pixelStride, v)
}

// आवाज (PCM) AAC मध्ये बदलणं
private fun ykEncodeAudio(pcm: ByteArray, chk: () -> Unit, fmtOut: Array<MediaFormat?>): ArrayList<AudSample> {
    val fmt = MediaFormat.createAudioFormat("audio/mp4a-latm", 24000, 1)
    fmt.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
    fmt.setInteger(MediaFormat.KEY_BIT_RATE, 64000)
    fmt.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
    val enc = MediaCodec.createEncoderByType("audio/mp4a-latm")
    val out = ArrayList<AudSample>()
    try {
        enc.configure(fmt, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        enc.start()
        val info = MediaCodec.BufferInfo()
        var pos = 0
        val total = pcm.size
        var inDone = false
        var outDone = false
        var idle = 0
        while (!outDone) {
            chk()
            if (!inDone) {
                val i = enc.dequeueInputBuffer(10000)
                if (i >= 0) {
                    val b = enc.getInputBuffer(i)!!
                    b.clear()
                    val n = min(b.capacity(), total - pos)
                    val pts = pos / 2L * 1000000L / 24000L
                    if (n <= 0) {
                        enc.queueInputBuffer(i, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                        inDone = true
                    } else {
                        b.put(pcm, pos, n)
                        enc.queueInputBuffer(i, 0, n, pts, 0)
                        pos += n
                    }
                }
            }
            val o = enc.dequeueOutputBuffer(info, 10000)
            if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                fmtOut[0] = enc.outputFormat
            } else if (o >= 0) {
                idle = 0
                val ob = enc.getOutputBuffer(o)
                if (ob != null && info.size > 0 && (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                    val d = ByteArray(info.size)
                    ob.position(info.offset)
                    ob.limit(info.offset + info.size)
                    ob.get(d)
                    out.add(AudSample(d, info.presentationTimeUs))
                }
                enc.releaseOutputBuffer(o, false)
                if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true
            } else {
                idle++
                if (idle > 3000) throw RuntimeException("आवाज बनवता आला नाही")
            }
        }
    } finally {
        try {
            enc.stop()
        } catch (e: Exception) {
        }
        try {
            enc.release()
        } catch (e: Exception) {
        }
    }
    return out
}

private fun ykSaveToMovies(act: Activity, tmp: File, name: String): Uri? {
    val cv = ContentValues()
    cv.put(MediaStore.Video.Media.DISPLAY_NAME, name)
    cv.put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
    if (Build.VERSION.SDK_INT >= 29) {
        cv.put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/JARVIS")
        cv.put(MediaStore.Video.Media.IS_PENDING, 1)
    }
    val uri = act.contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, cv) ?: return null
    act.contentResolver.openOutputStream(uri)?.use { out ->
        tmp.inputStream().use { it.copyTo(out) }
    }
    if (Build.VERSION.SDK_INT >= 29) {
        val c2 = ContentValues()
        c2.put(MediaStore.Video.Media.IS_PENDING, 0)
        act.contentResolver.update(uri, c2, null, null)
    }
    return uri
}

private fun ykExport(act: Activity, js: (String, Array<String>) -> Unit) {
    fun prog(p: Int, m: String) {
        js("ykMp4Prog", arrayOf(p.toString(), m))
    }

    fun chk() {
        if (YkMp4.cancelFlag) throw YkCancelled()
    }

    act.runOnUiThread {
        try {
            act.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } catch (e: Exception) {
        }
    }
    prog(1, "खर्डा वाचतोय…")

    val sp = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE)
    val d = JSONObject(sp.getString("yk_draft", "{}") ?: "{}")
    val arr = d.optJSONArray("scenes") ?: throw RuntimeException("video खर्डा नाही")
    val n = arr.length()
    if (n == 0) throw RuntimeException("video खर्डा रिकामा आहे")

    val gapBytes = (24000L * 2L * GAP_MS / 1000L).toInt()
    val pcms = ArrayList<ByteArray>()
    val startMs = LongArray(n)
    val endMs = LongArray(n)
    val audMs = LongArray(n)
    var totalBytes = 0
    var cumMs = 0L
    for (i in 0 until n) {
        val sc = arr.getJSONObject(i)
        val f = File(sc.optString("file", ""))
        if (!f.exists()) throw RuntimeException("भाग " + (i + 1) + " चा आवाज नाही. आधी आवाज बनवा.")
        val bytes = f.readBytes()
        val pcm = if (bytes.size > 44) bytes.copyOfRange(44, bytes.size) else ByteArray(0)
        pcms.add(pcm)
        audMs[i] = (pcm.size / 2L) * 1000L / 24000L
        startMs[i] = cumMs
        cumMs += audMs[i] + GAP_MS
        endMs[i] = cumMs
        totalBytes += pcm.size + gapBytes
    }
    val all = ByteArray(totalBytes)
    var off = 0
    for (i in 0 until n) {
        System.arraycopy(pcms[i], 0, all, off, pcms[i].size)
        off += pcms[i].size + gapBytes
    }
    pcms.clear()

    // आवाज AAC मध्ये
    prog(3, "आवाज तयार करतोय…")
    val audFmtBox = arrayOfNulls<MediaFormat>(1)
    val aud = ykEncodeAudio(all, { chk() }, audFmtBox)
    val audFormat = audFmtBox[0] ?: throw RuntimeException("आवाजाचा प्रकार मिळाला नाही")

    // दृश्यं
    val page = YkPage()
    val scenes = ArrayList<Scn>()
    for (i in 0 until n) {
        val sc = arr.getJSONObject(i)
        val bl = ArrayList<String>()
        val ba = sc.optJSONArray("bullets")
        if (ba != null) {
            for (k in 0 until ba.length()) {
                bl.add(ba.optString(k, ""))
            }
        }
        scenes.add(Scn(sc.optString("title", ""), bl, sc.optString("emoji", ""), sc.optString("narration", ""), audMs[i], page.bodyPaint))
    }

    val tmp = File(act.cacheDir, "yk_export.mp4")
    if (tmp.exists()) tmp.delete()
    val muxer = MediaMuxer(tmp.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
    val vf = MediaFormat.createVideoFormat("video/avc", VW, VH)
    vf.setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible)
    vf.setInteger(MediaFormat.KEY_BIT_RATE, 1500000)
    vf.setInteger(MediaFormat.KEY_FRAME_RATE, VFPS)
    vf.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 2)
    val venc = MediaCodec.createEncoderByType("video/avc")
    var started = false
    var vTrack = -1
    var aTrack = -1
    var ai = 0
    try {
        venc.configure(vf, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        venc.start()
        val info = MediaCodec.BufferInfo()

        fun writeAudioUpTo(ptsUs: Long) {
            while (ai < aud.size && aud[ai].pts <= ptsUs) {
                val s = aud[ai]
                val bi = MediaCodec.BufferInfo()
                bi.set(0, s.data.size, s.pts, 0)
                muxer.writeSampleData(aTrack, ByteBuffer.wrap(s.data), bi)
                ai++
            }
        }

        fun drain(eos: Boolean) {
            var idle = 0
            while (true) {
                val o = venc.dequeueOutputBuffer(info, if (eos) 10000L else 0L)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (!eos) return
                    idle++
                    if (idle > 1500) throw RuntimeException("video बनवता आला नाही")
                } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    vTrack = muxer.addTrack(venc.outputFormat)
                    aTrack = muxer.addTrack(audFormat)
                    muxer.start()
                    started = true
                } else if (o >= 0) {
                    idle = 0
                    val ob = venc.getOutputBuffer(o)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) info.size = 0
                    if (info.size > 0 && started && ob != null) {
                        writeAudioUpTo(info.presentationTimeUs)
                        ob.position(info.offset)
                        ob.limit(info.offset + info.size)
                        muxer.writeSampleData(vTrack, ob, info)
                    }
                    venc.releaseOutputBuffer(o, false)
                    if ((info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) return
                }
            }
        }

        val totalMs = cumMs
        val totalFrames = ((totalMs * VFPS + 999L) / 1000L).toInt()
        val yArr = ByteArray(VW * VH)
        val uArr = ByteArray(VW * VH / 4)
        val vArr = ByteArray(VW * VH / 4)
        val px = IntArray(VW * VH)
        var lastKey = -1L
        var si = 0
        for (gi in 0 until totalFrames) {
            chk()
            val tMs = gi * 1000L / VFPS
            while (si < n - 1 && tMs >= endMs[si]) si++
            val key = page.prepare(scenes[si], si, tMs - startMs[si])
            if (key != lastKey) {
                page.draw()
                page.bm.getPixels(px, 0, VW, 0, 0, VW, VH)
                ykToYuv(px, yArr, uArr, vArr)
                lastKey = key
            }
            var idx = -1
            var tries = 0
            while (idx < 0 && tries < 800) {
                idx = venc.dequeueInputBuffer(10000)
                if (idx < 0) drain(false)
                tries++
            }
            if (idx < 0) throw RuntimeException("video बनवणारा भाग व्यस्त आहे")
            val img = venc.getInputImage(idx) ?: throw RuntimeException("हा फोन या पद्धतीला साथ देत नाही")
            ykWritePlanes(img, yArr, uArr, vArr)
            venc.queueInputBuffer(idx, 0, VW * VH * 3 / 2, gi * 1000000L / VFPS, 0)
            drain(false)
            if (gi % 12 == 0) {
                val p = 8 + (gi * 88L / max(1, totalFrames)).toInt()
                prog(p, "video बनवतोय… " + (gi * 100L / max(1, totalFrames)) + "%")
            }
        }
        // शेवट
        var eIdx = -1
        var et = 0
        while (eIdx < 0 && et < 800) {
            eIdx = venc.dequeueInputBuffer(10000)
            if (eIdx < 0) drain(false)
            et++
        }
        if (eIdx < 0) throw RuntimeException("video पूर्ण करता आला नाही")
        venc.queueInputBuffer(eIdx, 0, 0, totalFrames * 1000000L / VFPS, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
        drain(true)
        if (!started) throw RuntimeException("video बनला नाही")
        writeAudioUpTo(Long.MAX_VALUE)
        muxer.stop()
    } finally {
        try {
            venc.stop()
        } catch (e: Exception) {
        }
        try {
            venc.release()
        } catch (e: Exception) {
        }
        try {
            muxer.release()
        } catch (e: Exception) {
        }
    }

    prog(98, "फोनमध्ये साठवतोय…")
    val name = "JARVIS-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date()) + ".mp4"
    val uri = ykSaveToMovies(act, tmp, name) ?: throw RuntimeException("फाईल साठवता आली नाही")
    try {
        tmp.delete()
    } catch (e: Exception) {
    }
    sp.edit().putString("yk_mp4_last", uri.toString() + "|" + name).apply()
    js("ykMp4Done", arrayOf(name, ""))
}

private fun ykMp4Open(act: Activity, share: Boolean) {
    val s = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("yk_mp4_last", "") ?: ""
    if (s.isEmpty()) return
    val uri = Uri.parse(s.substringBefore("|"))
    act.runOnUiThread {
        try {
            if (share) {
                val i = Intent(Intent.ACTION_SEND)
                i.type = "video/mp4"
                i.putExtra(Intent.EXTRA_STREAM, uri)
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                act.startActivity(Intent.createChooser(i, "Share"))
            } else {
                val i = Intent(Intent.ACTION_VIEW)
                i.setDataAndType(uri, "video/mp4")
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                act.startActivity(i)
            }
        } catch (e: Exception) {
        }
    }
}

// किटच्या स्क्रीनमधून येणाऱ्या अतिरिक्त आज्ञा
internal fun ykExtCall(act: Activity, name: String, arg: String, js: (String, Array<String>) -> Unit): String {
    when (name) {
        "mp4Start" -> {
            if (YkMp4.running) return "busy"
            YkMp4.running = true
            YkMp4.cancelFlag = false
            Thread {
                try {
                    ykExport(act, js)
                } catch (e: YkCancelled) {
                    js("ykMp4Done", arrayOf("", "रद्द केलं."))
                } catch (e: Throwable) {
                    js("ykMp4Done", arrayOf("", "MP4 बनली नाही: " + (e.message ?: e.javaClass.simpleName)))
                } finally {
                    YkMp4.running = false
                    act.runOnUiThread {
                        try {
                            act.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                        } catch (e: Exception) {
                        }
                    }
                }
            }.start()
            return "ok"
        }
        "mp4Cancel" -> {
            YkMp4.cancelFlag = true
            return ""
        }
        "mp4Play" -> {
            ykMp4Open(act, false)
            return ""
        }
        "mp4Share" -> {
            ykMp4Open(act, true)
            return ""
        }
        "mp4Last" -> {
            val s = act.getSharedPreferences("jarvis", Context.MODE_PRIVATE).getString("yk_mp4_last", "") ?: ""
            return if (s.contains("|")) s.substringAfter("|") else ""
        }
    }
    return ""
}

// ---------- किटच्या स्क्रीनमध्ये जोडला जाणारा JavaScript ----------

internal const val YK_EXTRA_JS = """
(function(){
  var bar=document.querySelector('#draft > div');
  if(bar){
    var b=document.createElement('button');
    b.className='btn p';b.id='mp4b';b.textContent='🎞️ MP4 बनवा';
    b.onclick=function(){mp4Start();};
    bar.appendChild(b);
    var l=document.createElement('button');
    l.className='btn';l.textContent='📁 मागचा MP4';
    l.onclick=function(){mp4Last();};
    bar.appendChild(l);
  }
  var box=document.createElement('div');
  box.id='mp4box';box.className='card hide';
  var after=document.getElementById('dstat');
  if(after&&after.parentNode){after.parentNode.insertBefore(box,after.nextSibling);}
})();
function mp4Show(h){
  var b=document.getElementById('mp4box');
  if(!b)return;
  b.className='card';b.innerHTML=h;
}
function mp4Start(){
  if(!DR||!DR.scenes){return;}
  var n=DR.scenes.length,i;
  for(i=0;i<n;i++){
    if(!(DR.scenes[i].ms>0)){
      mp4Show('<div class="h">🎞️ MP4</div><p class="small">आधी सगळ्या भागांचा आवाज बनवा. वरचं 🎙️ राहिलेला आवाज बनवा दाबा.</p>');
      return;
    }
  }
  stopAll();
  var r=Android.ext('mp4Start','');
  if(r==='busy'){
    mp4Show('<div class="h">🎞️ MP4</div><p class="small">MP4 आधीच बनत आहे. थांबा.</p>');
    return;
  }
  mp4Show('<div class="h">🎞️ MP4 बनवतोय…</div><div id="mp4p" class="small">सुरू…</div><div style="background:#1B2A3A;border-radius:8px;height:10px;margin:8px 0"><div id="mp4bar" style="background:#FF6B6B;height:10px;width:0%;border-radius:8px"></div></div><button class="btn" onclick="Android.ext(\'mp4Cancel\',\'\')">रद्द करा</button><div class="small">app उघडं ठेवा. स्क्रीन चालू राहील. 2 ते 6 मिनिटं लागू शकतात.</div>');
}
function ykMp4Prog(p,m){
  var a=document.getElementById('mp4bar'),t=document.getElementById('mp4p');
  if(a)a.style.width=p+'%';
  if(t)t.textContent=m;
}
function mp4Buttons(name){
  return '<div class="h">✅ MP4 तयार</div><p class="small">'+name+'<br>फोनमध्ये: Movies / JARVIS</p><button class="btn p" onclick="Android.ext(\'mp4Play\',\'\')">▶ पहा</button><button class="btn" onclick="Android.ext(\'mp4Share\',\'\')">Share</button><button class="btn" onclick="Android.openStudio()">Studio उघडा</button><div class="small">YouTube वर टाकण्याआधी video पूर्ण पाहा. आरोग्याची माहिती पुस्तक किंवा शिक्षकांकडून तपासा. AI आवाज असेल तर YouTube च्या प्रश्नाला खरं उत्तर द्या.</div>';
}
function ykMp4Done(name,err){
  if(err){mp4Show('<div class="h">🎞️ MP4</div><p class="small err">'+err+'</p>');return;}
  mp4Show(mp4Buttons(name));
}
function mp4Last(){
  var s=Android.ext('mp4Last','');
  if(!s){mp4Show('<div class="h">🎞️ MP4</div><p class="small">अजून MP4 बनवलेली नाही.</p>');return;}
  mp4Show(mp4Buttons(s));
}
"""
