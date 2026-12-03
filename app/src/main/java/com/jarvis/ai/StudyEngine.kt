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
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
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
import java.util.WeakHashMap
import kotlin.math.min

// ---------- GNM अभ्यासक्रम (वर्ष | विषय | मराठी नाव | शोधशब्द | chapters) ----------
// हा INC च्या GNM आराखड्यावर आधारित अंदाजे आराखडा आहे. तुमच्या पुस्तकातील chapter क्रमांक वेगळे असू शकतात.

private val ST_SYLLABUS: String = StudySyllabus.TEXT
private const val ST_SYLLABUS_OLD =
    "1|Anatomy & Physiology|शरीररचना व शरीरक्रियाशास्त्र|anatomy,physiology,a&p,शरीररचना,शरीरक्रिया|" +
        "Introduction to anatomy and physiology;Cell and tissues;Skeletal system (bones and joints);Muscular system;Blood and lymphatic system;Cardiovascular system;Respiratory system;Digestive system;Excretory (urinary) system;Nervous system;Endocrine system;Reproductive system;Sensory organs and skin\n" +
        "1|Microbiology|सूक्ष्मजीवशास्त्र|microbiology,micro,सूक्ष्मजीव|" +
        "Introduction and classification of microorganisms;Morphology and growth of bacteria;Sterilization and disinfection;Infection and its spread;Immunity;Bacteria of medical importance;Viruses of medical importance;Fungi;Parasites (protozoa and helminths);Collection and transport of specimens;Hospital infection and biomedical waste\n" +
        "1|Psychology|मानसशास्त्र|psychology,मानसशास्त्र|" +
        "Introduction to psychology;Biology of behaviour;Sensation, attention and perception;Learning;Memory and forgetting;Thinking, reasoning and intelligence;Motivation and emotions;Personality;Attitudes and interests;Adjustment, frustration, conflict and defence mechanisms;Growth and development;Psychological tests;Applied psychology in nursing\n" +
        "1|Sociology|समाजशास्त्र|sociology,समाजशास्त्र|" +
        "Introduction to sociology;Individual and society;Culture;Social groups;Family and marriage;Community;Social institutions;Social stratification (caste and class);Social change;Social control;Social problems;Social factors affecting health\n" +
        "1|Fundamentals of Nursing|नर्सिंगची मूलतत्त्वे|fundamentals,fon,nursing foundation,मूलतत्त्वे,first aid|" +
        "Introduction to nursing and nursing as a profession;Health and illness;Admission, transfer and discharge;Nursing process;Communication, recording and reporting;Vital signs;Hygiene and patient comfort;Bed making and positioning;Infection control and asepsis;Nutrition and feeding;Elimination needs;Oxygen needs;Medication administration;Wound care, dressings and bandages;Hot and cold applications;Specimen collection;Care of the dying and death;First aid and emergencies;Ethics and legal aspects\n" +
        "1|Community Health Nursing I|समुदाय आरोग्य नर्सिंग १|community health nursing i,community health nursing 1,chn 1,chn i,community health,chn,समुदाय आरोग्य|" +
        "Introduction to community health nursing;Concepts of health and disease;Determinants of health;Basics of epidemiology;Environmental sanitation;Nutrition in the community;Communicable diseases and control;Health education and communication;Health team and primary health care;Home visit and community nursing procedures;Vital statistics and demography;Health care delivery system\n" +
        "1|Nutrition & Biochemistry|पोषण व जैवरसायनशास्त्र|nutrition,biochemistry,diet,पोषण,आहार|" +
        "Introduction to nutrition;Carbohydrates;Proteins;Fats;Vitamins;Minerals;Water and electrolytes;Energy and BMR;Balanced diet and food groups;Cooking and food preservation;Nutrition in the life cycle;Therapeutic diets;Nutritional deficiency disorders;National nutrition programmes;Food safety and adulteration;Basics of biochemistry and enzymes\n" +
        "1|Reproductive System|प्रजनन संस्था|reproductive,प्रजनन|" +
        "Male reproductive system;Female reproductive system;Menstrual cycle and hormones;Fertilization and implantation;Changes during pregnancy;Contraception basics;Common reproductive health problems\n" +
        "1|English|इंग्रजी|english,इंग्रजी|" +
        "Grammar;Vocabulary and medical terminology;Reading comprehension;Letter and application writing;Report writing;Spoken communication;Essay and precis writing\n" +
        "1|Computer Education|संगणक शिक्षण|computer,संगणक,ms office|" +
        "Introduction to computers;Hardware and software;Operating system;MS Word;MS Excel;MS PowerPoint;Internet and email;Computers in health care and nursing informatics\n" +
        "2|Medical-Surgical Nursing I|वैद्यकीय-शल्य नर्सिंग १|medical surgical nursing i,medical surgical nursing 1,msn 1,msn i,med surg 1,medical surgical,msn,वैद्यकीय शल्य नर्सिंग 1|" +
        "Introduction to medical-surgical nursing;Nursing assessment and health history;Fluid, electrolyte and acid-base balance;Pain management;Perioperative nursing;Respiratory disorders;Cardiovascular disorders;Blood and haematological disorders;Gastrointestinal disorders;Hepatobiliary and pancreatic disorders;Renal and urinary disorders;Endocrine disorders;Musculoskeletal disorders;Neurological disorders;Skin disorders and burns\n" +
        "2|Medical-Surgical Nursing II|वैद्यकीय-शल्य नर्सिंग २|medical surgical nursing ii,medical surgical nursing 2,msn 2,msn ii,med surg 2,वैद्यकीय शल्य नर्सिंग 2|" +
        "ENT nursing;Eye nursing;Oncology nursing;Orthopaedic nursing and rehabilitation;Emergency and trauma nursing;Critical care nursing;Geriatric nursing;Communicable diseases nursing;Operation theatre technique;Blood transfusion and IV therapy;Palliative and terminal care\n" +
        "2|Mental Health Nursing|मानसिक आरोग्य नर्सिंग|mental health,psychiatric,psychiatry,मानसिक आरोग्य|" +
        "Introduction to mental health and psychiatric nursing;Mental health assessment;Therapeutic communication and nurse-patient relationship;Defence mechanisms and psychopathology;Causes of mental disorders;Organic mental disorders;Schizophrenia and psychotic disorders;Mood disorders;Neurotic and stress-related disorders;Substance use disorders;Personality disorders;Child and adolescent psychiatry;Therapies in psychiatry;Psychiatric emergencies;Community mental health and legal aspects\n" +
        "2|Child Health Nursing|बाल आरोग्य नर्सिंग|child health,paediatric,pediatric,paediatrics,बाल आरोग्य,बालरोग|" +
        "Introduction to child health nursing;Growth and development;Care of the newborn;Neonatal problems;Nutrition and breastfeeding;Immunization;Common childhood illnesses;Paediatric respiratory and cardiac conditions;Paediatric gastrointestinal and renal conditions;Paediatric neurological conditions;Blood disorders and childhood cancers;Infectious diseases in children;Congenital anomalies;The hospitalized child and play therapy;Behavioural problems;Child welfare services and IMNCI;Paediatric emergencies and poisoning\n" +
        "2|Pharmacology|औषधशास्त्र|pharmacology,drugs,औषध,औषधशास्त्र|" +
        "Introduction, sources and forms of drugs;Routes and administration;Pharmacokinetics and pharmacodynamics;Drug calculation and prescription;Drugs acting on the autonomic nervous system;Drugs acting on the central nervous system;Cardiovascular drugs;Respiratory drugs;Gastrointestinal drugs;Antimicrobial drugs;Hormones and endocrine drugs;Analgesics and anti-inflammatory drugs;Vitamins and minerals;Emergency drugs;Responsibilities of the nurse in drug administration\n" +
        "3|Midwifery & Gynaecological Nursing|प्रसूती व स्त्रीरोग नर्सिंग|midwifery,obstetrics,gynaecology,gynecology,maternity,प्रसूती,स्त्रीरोग|" +
        "Introduction to midwifery;Female and male reproductive system;Conception and fetal development;Normal pregnancy and antenatal care;Normal labour;Normal puerperium;Care of the newborn;High-risk pregnancy;Abnormal labour;Obstetric operations;Complications of the puerperium;Family planning and contraception;Gynaecological nursing;Infertility;Maternal and child health programmes;Legal and ethical aspects in midwifery\n" +
        "3|Community Health Nursing II|समुदाय आरोग्य नर्सिंग २|community health nursing ii,community health nursing 2,chn ii,chn 2,समुदाय आरोग्य नर्सिंग 2|" +
        "Health care delivery system in India;National health programmes;Maternal and child health and family welfare;School health services;Occupational health;Geriatric and community mental health;Rural and urban community health nursing;Role of the community health nurse and supervision;Disaster management;Biomedical waste management;Health information and records;Epidemic investigation\n" +
        "3|Nursing Education|नर्सिंग शिक्षण|nursing education,teaching,शिक्षण|" +
        "Introduction to education;Teaching-learning process;Principles of teaching;Methods of teaching;Audio-visual aids;Curriculum planning;Evaluation and assessment;Clinical teaching;Guidance and counselling;In-service education\n" +
        "3|Nursing Administration & Ward Management|नर्सिंग प्रशासन|nursing administration,ward management,administration,प्रशासन|" +
        "Introduction to administration and management;Ward management;Staffing and duty roster;Records and reports;Supervision and leadership;Hospital organization;Office management;Quality assurance;Budget and inventory;Staff development and appraisal;Legal aspects in administration\n" +
        "3|Nursing Research & Statistics|नर्सिंग संशोधन व सांख्यिकी|nursing research,statistics,संशोधन,सांख्यिकी|" +
        "Introduction to research;Research problem and objectives;Review of literature;Research approaches and designs;Sampling;Data collection methods and tools;Data analysis and interpretation;Statistics: central tendency and dispersion;Graphs and correlation;Research report writing;Research ethics;Using research in practice\n" +
        "3|Professional Trends & Adjustment|व्यावसायिक प्रवृत्ती|professional trends,professional adjustment,trends,adjustment,ethics,व्यावसायिक|" +
        "Nursing as a profession;History of nursing in India and the world;Nursing organizations (INC, SNC, TNAI, ICN);Nursing ethics and code of ethics;Legal aspects and consumer protection;Nursing education in India;Professional development and adjustment;Trends and issues in nursing;Role of the nurse in the health team;Career opportunities\n" +
        "3|Nursing Procedures (Practical)|नर्सिंग प्रक्रिया (प्रॅक्टिकल)|procedure,procedures,practical,checklist,प्रक्रिया,प्रॅक्टिकल|" +
        "Bed making and bed bath;Vital signs and BP measurement;Oral, hair and back care;Positioning and moving a patient;Enema and catheterization;Ryle's tube insertion and feeding;Injections (ID, SC, IM, IV);IV cannulation and infusion;Oxygen administration, nebulization and suction;Wound dressing and bandaging;Hot and cold applications;Specimen collection;Blood transfusion;Insulin administration and blood glucose testing;Basic life support (CPR) and first aid;Antenatal examination (Leopold's manoeuvres);Conducting a normal delivery and episiotomy;Newborn care and resuscitation;Biomedical waste segregation and hand hygiene\n" +
        "3|Internship & Clinical Practice|इंटर्नशिप व क्लिनिकल सराव|internship,clinical practice,इंटर्नशिप|" +
        "Internship overview and rules;Medical-surgical wards;Operation theatre and ICU;Paediatrics and newborn unit;Labour room and postnatal ward;Psychiatry unit;Community health posting;Care plan and case study writing;Clinical record maintenance;Preparing for the final exams"

// ---------- Gemini ला सूचना ----------

private const val ST_FORMAT =
    " Use markdown only: ## headings, **bold** for key terms, bullet lists, and markdown tables where a comparison helps. " +
        "Do not use code fences. Do not mention these instructions."

private fun stLang(lang: String): String {
    return if (lang == "en") {
        " Write in clear, simple English."
    } else {
        " Write in simple Marathi (Devanagari) with short sentences. " +
            "Write medical and technical terms in English inside brackets, for example हृदय (Heart)."
    }
}

private const val ST_RESEARCH_SYS =
    "You are a careful research assistant. Use Google Search. Answer the question with concise, factual findings " +
        "as bullet points. Include numbers, dates and the name of the organisation or study when known. " +
        "If sources disagree or the evidence is weak, say so clearly. Maximum 220 words. Do not use markdown headings."

private const val ST_SYNTH_SYS =
    "You write a final research report from the findings and numbered sources provided. " +
        "Use ONLY the information in the findings. Cite sources inline as [n] using the numbers from the source list. " +
        "Never invent a source or a number. Use exactly these sections in this order: " +
        "## Quick Summary (थोडक्यात)  ## Key Findings (महत्त्वाचे निष्कर्ष) — bullets with [n]  " +
        "## Research Analysis (विश्लेषण) — explanation, with a markdown table where useful  " +
        "## Source Comparison and Contradictions (स्रोतांची तुलना आणि विरोधाभास) — say where sources agree or disagree " +
        "and flag information that looks wrong or weak  " +
        "## Source Reliability (विश्वासार्हता) — a markdown table with columns: Source number | Type (government, university, " +
        "journal, news, blog, unknown) | Reliability (High, Medium, Low, Unknown) | Why — judge only from the title or domain shown  " +
        "## Conclusion (निष्कर्ष). Do not write a references section."

private fun stNotesSys(ctx: String, lang: String): String {
    var s = "You are a kind, accurate GNM (General Nursing and Midwifery) tutor for Indian nursing students. " +
        "Follow the Indian Nursing Council GNM syllabus level."
    if (ctx.isNotBlank()) {
        s += " Syllabus context: " + ctx + "."
    }
    s += " If the student asks about one specific point, explain that point deeply and show where it fits in the chapter. " +
        "If the student only names a chapter or subject, give complete notes for it. " +
        "Use these sections in this order: " +
        "## Definition (व्याख्या)  ## Explanation (सविस्तर स्पष्टीकरण)  ## Functions and importance (कार्ये आणि महत्त्व)  " +
        "## Table (तक्ता) — a markdown table that summarises the key points  " +
        "## Key Notes (महत्त्वाचे मुद्दे) — bullet points with **bold** key words  " +
        "## Exam Preparation (परीक्षा तयारी) — 3 short-answer questions, 1 long-answer question and 5 MCQs, each with its answer  " +
        "## Summary (सारांश). If drug doses or clinical procedures appear, add the line: check with your textbook or teacher. " +
        "Be accurate and never invent facts."
    return s + ST_FORMAT + stLang(lang)
}

private fun stExamSys(kind: String, ctx: String, lang: String): String {
    var s = "You are an exam coach for GNM (General Nursing and Midwifery) students in India, at Indian Nursing Council syllabus level."
    if (ctx.isNotBlank()) {
        s += " Syllabus context: " + ctx + "."
    }
    s += when (kind) {
        "long" -> " Create 3 important long-answer questions on the topic. For each, give a complete exam-style answer with headings (introduction, main points, a table if useful, conclusion)."
        "mcq" -> " Create 15 MCQs on the topic, each with 4 options (A to D), the correct answer and a one-line explanation."
        "viva" -> " Create 15 viva questions on the topic with short model answers."
        "defs" -> " List 12 important definitions on the topic as a markdown table with columns: Term | Definition | Remember."
        "revision" -> " Create quick revision notes: key points as bullets with **bold** key words, one comparison table, a mnemonic if possible, and 5 last-minute points."
        "diagram" -> " Explain the important diagram or diagrams a student must draw for this topic: what to draw, the labelled parts as a table, the flow or sequence, and tips to score marks. You cannot draw, so describe clearly."
        "qwise" -> " If the student gave several questions, answer each one in exam style with headings. If only a topic was given, choose the 5 most important exam questions and answer them in detail."
        else -> " Create 10 important short-answer questions on the topic, each followed by a model answer of 3 to 4 lines. Number them."
    }
    s += " If drug doses or clinical procedures appear, add the line: check with your textbook or teacher. Be accurate and never invent facts."
    return s + ST_FORMAT + stLang(lang)
}

private fun stAnswerSys(lang: String): String {
    return "You are an expert tutor who writes research-quality answers. Use these sections where they fit: " +
        "a direct answer in 2 sentences first, ## Definitions (व्याख्या), ## Explanation (स्पष्टीकरण), " +
        "## Table (तक्ता) when a comparison helps, ## Examples (उदाहरणे), ## Comparison (तुलना) if relevant, " +
        "## Key Notes (मुद्दे) with **bold** key words, ## Quick Summary (थोडक्यात), ## Conclusion (निष्कर्ष). " +
        "Match the length to the difficulty of the question. If drug doses or treatment appear, add the line: " +
        "check with your textbook or teacher. Be accurate and never invent facts." + ST_FORMAT + stLang(lang)
}

private fun stQuizSys(ctx: String, lang: String, n: Int): String {
    var s = "You write multiple-choice practice tests for GNM (General Nursing and Midwifery) students in India. " +
        "Output JSON only in exactly this form: " +
        "{\"title\":\"...\",\"questions\":[{\"q\":\"...\",\"options\":[\"...\",\"...\",\"...\",\"...\"],\"answer\":0,\"explanation\":\"...\"}]}. " +
        "Write exactly " + n + " questions with 4 options each. answer is the 0-based index of the correct option. " +
        "Questions must be accurate, exam-relevant and not repeated. Do not use markdown."
    if (ctx.isNotBlank()) {
        s += " Syllabus context: " + ctx + "."
    }
    return s + stLang(lang)
}

private fun stJson(s: String): String {
    val a = s.indexOf('{')
    val b = s.lastIndexOf('}')
    return if (a >= 0 && b > a) s.substring(a, b + 1) else s
}

private class StRes(val text: String, val sources: List<Pair<String, String>>)

private fun stCall(key: String, system: String, prompt: String, search: Boolean, json: Boolean): StRes? {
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
                val gc = JSONObject().put("maxOutputTokens", 8192)
                if (json) {
                    gc.put("responseMimeType", "application/json")
                }
                body.put("generationConfig", gc)
                if (search) {
                    body.put("tools", JSONArray().put(JSONObject().put("google_search", JSONObject())))
                }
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
                if (code !in 200..299) continue
                val cand = JSONObject(resp).getJSONArray("candidates").getJSONObject(0)
                val parts = cand.optJSONObject("content")?.optJSONArray("parts")
                val sb = StringBuilder()
                if (parts != null) {
                    for (k in 0 until parts.length()) {
                        sb.append(parts.getJSONObject(k).optString("text", ""))
                    }
                }
                val sources = ArrayList<Pair<String, String>>()
                val chunks = cand.optJSONObject("groundingMetadata")?.optJSONArray("groundingChunks")
                if (chunks != null) {
                    for (k in 0 until chunks.length()) {
                        val w = chunks.getJSONObject(k).optJSONObject("web")
                        if (w != null) {
                            val u = w.optString("uri", "")
                            val ti = w.optString("title", u)
                            if (u.isNotEmpty()) {
                                sources.add(Pair(ti, u))
                            }
                        }
                    }
                }
                if (sb.isNotEmpty()) {
                    return StRes(sb.toString(), sources)
                }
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

private fun stRefs(sources: List<Pair<String, String>>): String {
    if (sources.isEmpty()) return ""
    val sb = StringBuilder("\n\n## References (संदर्भ)\n")
    for ((i, s) in sources.withIndex()) {
        sb.append("- [").append(i + 1).append("] [")
            .append(s.first.replace("[", "(").replace("]", ")"))
            .append("](").append(s.second).append(")\n")
    }
    return sb.toString()
}

// ---------- HTML स्क्रीनशी जोड ----------

private class StudyBridge(
    private val act: Activity,
    private val web: WebView,
    private val onClose: () -> Unit,
    private val onLink: (String) -> Unit
) {
    private val ui = Handler(Looper.getMainLooper())
    @Volatile private var gen = 0
    @Volatile private var dead = false

    fun shutdown() {
        dead = true
        gen++
    }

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

    private fun fail(my: Int, msg: String) {
        if (my == gen) {
            call("jError", msg)
        }
    }

    private fun status(my: Int, msg: String) {
        if (my == gen) {
            call("jStatus", msg)
        }
    }

    private fun incognito(): Boolean {
        return (prefs().getString("notes", "") ?: "").contains("INCOGNITO:")
    }

    private fun saveHist(title: String, mode: String, md: String) {
        if (incognito()) return
        try {
            val sp = prefs()
            val old = JSONArray(sp.getString("study_hist", "[]") ?: "[]")
            val out = JSONArray()
            val o = JSONObject()
            o.put("id", System.currentTimeMillis().toString())
            o.put("title", title.take(80))
            o.put("mode", mode)
            o.put("md", md.take(60000))
            out.put(o)
            for (i in 0 until min(old.length(), 14)) {
                out.put(old.getJSONObject(i))
            }
            sp.edit().putString("study_hist", out.toString()).apply()
        } catch (e: Exception) {
        }
    }

    private fun finish(my: Int, mode: String, title: String, md: String) {
        if (my != gen) return
        saveHist(title, mode, md)
        call("jResult", title, md, mode)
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

    @JavascriptInterface
    fun syllabus(): String = ST_SYLLABUS

    @JavascriptInterface
    fun isMarathi(): Boolean {
        return (field("marathi") as? Boolean) ?: true
    }

    @JavascriptInterface
    fun hasKey(): Boolean {
        return (prefs().getString("key", "") ?: "").isNotEmpty()
    }

    @JavascriptInterface
    fun lastAnswer(): String {
        return (field("lastAnswer") as? String) ?: ""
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
    fun link(url: String) {
        ui.post { onLink(url) }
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
    fun history(): String {
        val out = JSONArray()
        try {
            val arr = JSONArray(prefs().getString("study_hist", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val r = JSONObject()
                r.put("id", o.optString("id"))
                r.put("title", o.optString("title"))
                r.put("mode", o.optString("mode"))
                out.put(r)
            }
        } catch (e: Exception) {
        }
        return out.toString()
    }

    @JavascriptInterface
    fun historyGet(id: String): String {
        try {
            val arr = JSONArray(prefs().getString("study_hist", "[]") ?: "[]")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                if (o.optString("id") == id) return o.optString("md")
            }
        } catch (e: Exception) {
        }
        return ""
    }

    @JavascriptInterface
    fun historyClear() {
        prefs().edit().remove("study_hist").apply()
    }

    @JavascriptInterface
    fun run(mode: String, ctx: String, kind: String, topic: String, lang: String, search: Boolean, count: Int) {
        val my = ++gen
        val key = prefs().getString("key", "") ?: ""
        if (key.isEmpty()) {
            call("jError", "Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.")
            return
        }
        Thread {
            try {
                pipeline(my, key, mode, ctx, kind, topic, lang, search, count)
            } catch (e: Exception) {
                fail(my, "काहीतरी चुकलं: " + (e.message ?: ""))
            }
        }.start()
    }

    private fun pipeline(
        my: Int, key: String, mode: String, ctx: String, kind: String,
        topic: String, lang: String, search: Boolean, count: Int
    ) {
        when (mode) {
            "research" -> research(my, key, topic, lang)
            "notes" -> simple(my, key, stNotesSys(ctx, lang), topic, search, "GNM: " + topic, "notes")
            "exam" -> simple(my, key, stExamSys(kind, ctx, lang), topic, search, "परीक्षा: " + topic, "exam")
            "answer" -> simple(my, key, stAnswerSys(lang), topic, search, topic, "answer")
            "test" -> quiz(my, key, ctx, topic, lang, count)
            else -> fail(my, "हा प्रकार माहीत नाही.")
        }
    }

    private fun simple(my: Int, key: String, system: String, topic: String, search: Boolean, title: String, mode: String) {
        status(my, "लिहितोय…")
        val r = stCall(key, system, topic, search, false)
        if (r == null) {
            fail(my, "Gemini कडून उत्तर आलं नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
            return
        }
        val uniq = ArrayList<Pair<String, String>>()
        for (s in r.sources) {
            var dup = false
            for (u in uniq) {
                if (u.second == s.second) dup = true
            }
            if (!dup) uniq.add(s)
        }
        finish(my, mode, title, r.text.trim() + stRefs(uniq))
    }

    private fun quiz(my: Int, key: String, ctx: String, topic: String, lang: String, count: Int) {
        status(my, "टेस्ट बनवतोय…")
        val n = if (count >= 20) 20 else 10
        val r = stCall(key, stQuizSys(ctx, lang, n), topic, false, true)
        if (r == null) {
            fail(my, "टेस्ट बनवता आली नाही. थोड्या वेळाने पुन्हा प्रयत्न करा.")
            return
        }
        if (my == gen) {
            call("jQuiz", stJson(r.text))
        }
    }

    private fun research(my: Int, key: String, topic: String, lang: String) {
        status(my, "योजना बनवतोय…")
        val plan = stCall(
            key,
            "You are a research planner. Output JSON only in exactly this form: {\"questions\":[\"...\"]}. " +
                "Give 4 to 6 short, distinct research questions that together cover the topic well " +
                "(definition, causes or mechanism, evidence, current guidelines or recent updates, controversies, practical points). " +
                "Use the same language as the topic.",
            topic, false, true
        )
        val qs = ArrayList<String>()
        try {
            val arr = JSONObject(stJson(plan?.text ?: "")).getJSONArray("questions")
            for (i in 0 until min(arr.length(), 6)) {
                qs.add(arr.getString(i))
            }
        } catch (e: Exception) {
        }
        if (qs.isEmpty()) qs.add(topic)

        val global = ArrayList<Pair<String, String>>()
        val findings = StringBuilder()
        for ((i, q) in qs.withIndex()) {
            if (my != gen) return
            status(my, "शोधतोय " + (i + 1) + "/" + qs.size + ": " + q)
            val r = stCall(key, ST_RESEARCH_SYS, q, true, false)
            if (r == null) {
                findings.append("Q").append(i + 1).append(": ").append(q).append("\n(no result)\n\n")
                continue
            }
            val nums = ArrayList<Int>()
            for (s in r.sources) {
                var idx = -1
                for ((gi, g) in global.withIndex()) {
                    if (g.second == s.second) idx = gi
                }
                if (idx < 0) {
                    global.add(s)
                    idx = global.size - 1
                }
                if (!nums.contains(idx + 1)) nums.add(idx + 1)
            }
            findings.append("Q").append(i + 1).append(": ").append(q).append("\n")
                .append(r.text.take(1800)).append("\nSources: ")
                .append(nums.joinToString(", ") { "[" + it + "]" }).append("\n\n")
        }
        if (my != gen) return
        status(my, "तपासणी आणि रिपोर्ट बनवतोय…")
        val src = StringBuilder()
        for ((i, s) in global.withIndex()) {
            src.append("[").append(i + 1).append("] ").append(s.first).append(" — ").append(s.second).append("\n")
        }
        val rep = stCall(
            key, ST_SYNTH_SYS + ST_FORMAT + stLang(lang),
            "TOPIC: " + topic + "\n\nFINDINGS:\n" + findings + "\nSOURCE LIST:\n" + src,
            false, false
        )
        if (rep == null) {
            fail(my, "रिपोर्ट बनवता आला नाही (इंटरनेट किंवा मर्यादा). थोड्या वेळाने पुन्हा प्रयत्न करा.")
            return
        }
        finish(my, "research", "रिसर्च: " + topic, rep.text.trim() + stRefs(global))
    }
}

// ---------- खालून येणारी अभ्यास-स्क्रीन ----------

private class StudySheet(private val act: Activity) {
    private val d = act.resources.displayMetrics.density
    val root = FrameLayout(act)
    private val web = WebView(act)
    private var viewerBox: FrameLayout? = null
    private var viewerWeb: WebView? = null
    private var bridge: StudyBridge? = null
    private var closed = false

    private fun dp(v: Int): Int = (v * d + 0.5f).toInt()

    init {
        root.setBackgroundColor(Color.parseColor("#0B0F14"))
        root.isClickable = true
        root.isFocusableInTouchMode = true
        val keyL = View.OnKeyListener { _, keyCode, ev ->
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                if (ev.action == KeyEvent.ACTION_UP) {
                    onBack()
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
        title.text = "JARVIS अभ्यास"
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

        val br = StudyBridge(act, web, { close() }, { u -> openLink(u) })
        bridge = br
        web.addJavascriptInterface(br, "Android")
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return true
                if ((u.startsWith("http://") || u.startsWith("https://")) && !u.startsWith("https://jarvis.local")) {
                    openLink(u)
                }
                return true
            }
        }
        col.addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        root.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        web.loadDataWithBaseURL("https://jarvis.local/", ST_HTML, "text/html", "UTF-8", null)
    }

    fun show() {
        val content = act.findViewById<ViewGroup>(android.R.id.content)
        content.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.requestFocus()
    }

    private fun onBack() {
        if (viewerBox != null) {
            closeViewer()
        } else {
            close()
        }
    }

    fun close() {
        if (closed) return
        closed = true
        try {
            bridge?.shutdown()
        } catch (e: Exception) {
        }
        closeViewer()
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

    private fun closeViewer() {
        val box = viewerBox
        val w = viewerWeb
        viewerBox = null
        viewerWeb = null
        try {
            if (box != null) {
                (box.parent as? ViewGroup)?.removeView(box)
            }
        } catch (e: Exception) {
        }
        try {
            if (w != null) {
                w.stopLoading()
                w.loadUrl("about:blank")
                w.destroy()
            }
        } catch (e: Exception) {
        }
    }

    // संदर्भाचे links JARVIS च्या आतच उघडतात
    fun openLink(url: String) {
        if (!(url.startsWith("http://") || url.startsWith("https://"))) return
        closeViewer()
        val box = FrameLayout(act)
        box.setBackgroundColor(Color.parseColor("#0B0F14"))
        box.isClickable = true
        val col = LinearLayout(act)
        col.orientation = LinearLayout.VERTICAL
        col.setPadding(0, dp(26), 0, 0)
        val bar = LinearLayout(act)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        val w = WebView(act)
        w.settings.javaScriptEnabled = true
        w.settings.domStorageEnabled = true
        w.webViewClient = WebViewClient()
        val back = TextView(act)
        back.text = "←"
        back.textSize = 22f
        back.setTextColor(Color.parseColor("#C9D6E4"))
        back.setPadding(dp(16), dp(6), dp(16), dp(6))
        back.setOnClickListener {
            if (w.canGoBack()) w.goBack() else closeViewer()
        }
        val host = TextView(act)
        host.text = Uri.parse(url).host ?: url
        host.textSize = 13f
        host.setTextColor(Color.parseColor("#8FA3B8"))
        host.maxLines = 1
        val x = TextView(act)
        x.text = "✕"
        x.textSize = 22f
        x.setTextColor(Color.parseColor("#C9D6E4"))
        x.setPadding(dp(16), dp(6), dp(16), dp(6))
        x.setOnClickListener { closeViewer() }
        bar.addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        bar.addView(host, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(x, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(w, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        box.addView(col, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(box, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        viewerBox = box
        viewerWeb = w
        w.loadUrl(url)
    }
}

// ---------- वरच्या पट्टीतलं ✦ बटण ----------

private class StarIcon(private val color: Int) : Drawable() {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()

    override fun draw(canvas: Canvas) {
        val b = bounds
        val s = min(b.width(), b.height()) / 24f
        canvas.save()
        canvas.translate(b.left + (b.width() - 24f * s) / 2f, b.top + (b.height() - 24f * s) / 2f)
        canvas.scale(s, s)
        p.color = color
        p.style = Paint.Style.STROKE
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        p.strokeWidth = 1.8f
        path.reset()
        path.moveTo(12f, 3f)
        path.lineTo(13.9f, 10.1f)
        path.lineTo(21f, 12f)
        path.lineTo(13.9f, 13.9f)
        path.lineTo(12f, 21f)
        path.lineTo(10.1f, 13.9f)
        path.lineTo(3f, 12f)
        path.lineTo(10.1f, 10.1f)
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

private val stBtns = WeakHashMap<Activity, Button>()
private val stSheets = WeakHashMap<Activity, StudySheet>()

private fun stCollect(v: View, out: MutableList<View>) {
    out.add(v)
    if (v is ViewGroup) {
        for (i in 0 until v.childCount) {
            stCollect(v.getChildAt(i), out)
        }
    }
}

private fun stOpen(act: Activity) {
    try {
        stSheets.remove(act)?.close()
        val s = StudySheet(act)
        stSheets[act] = s
        s.show()
    } catch (e: Exception) {
        Toast.makeText(act, "अभ्यास-स्क्रीन उघडता आली नाही: " + (e.message ?: ""), Toast.LENGTH_LONG).show()
    }
}

private fun stPatch(act: Activity) {
    try {
        if (stBtns.containsKey(act)) return
        val content = act.findViewById<ViewGroup>(android.R.id.content) ?: return
        val all = ArrayList<View>()
        stCollect(content, all)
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
        val layers = LayerDrawable(arrayOf<Drawable>(bg, StarIcon(Color.parseColor("#7DF9FF"))))
        val inset = (11f * d).toInt()
        layers.setLayerInset(1, inset, inset, inset, inset)
        val mask = GradientDrawable()
        mask.shape = GradientDrawable.OVAL
        mask.setColor(Color.WHITE)
        btn.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#33FFFFFF")), layers, mask)
        btn.contentDescription = "Study"
        btn.setOnClickListener { stOpen(act) }
        val size = (44f * d + 0.5f).toInt()
        header.addView(btn, header.indexOfChild(g), LinearLayout.LayoutParams(size, size))
        stBtns[act] = btn
    } catch (e: Exception) {
    }
}

private object StudyHook : Application.ActivityLifecycleCallbacks {
    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

    override fun onActivityStarted(activity: Activity) {
        stPatch(activity)
    }

    override fun onActivityResumed(activity: Activity) {
        stPatch(activity)
        val h = Handler(Looper.getMainLooper())
        h.postDelayed({ stPatch(activity) }, 800L)
        h.postDelayed({ stPatch(activity) }, 2500L)
    }

    override fun onActivityPaused(activity: Activity) {}

    override fun onActivityStopped(activity: Activity) {
        stSheets.remove(activity)?.close()
    }

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

    override fun onActivityDestroyed(activity: Activity) {
        stSheets.remove(activity)?.close()
        stBtns.remove(activity)
    }
}

// app सुरू होताना हा आपोआप चालतो
class StudyInit : ContentProvider() {
    override fun onCreate(): Boolean {
        val c = context
        val app = c?.applicationContext as? Application
        app?.registerActivityLifecycleCallbacks(StudyHook)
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

private const val ST_HTML = """<!DOCTYPE html>
<html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
*{box-sizing:border-box}
body{margin:0;padding:14px;background:#0B0F14;color:#E6E8EB;font-family:sans-serif;font-size:16px;line-height:1.55}
.chips{display:flex;flex-wrap:wrap;gap:8px;margin:6px 0 10px}
.chip{padding:8px 14px;border-radius:20px;background:#141C26;border:1px solid #223042;color:#C9D6E4;font-size:14px}
.chip.on{background:#00E5FF;color:#001018;border-color:#00E5FF;font-weight:bold}
.hide{display:none}
textarea{width:100%;min-height:96px;background:#121A24;color:#fff;border:1px solid #223042;border-radius:14px;padding:12px;font-size:16px;font-family:inherit;margin-top:8px}
select{background:#121A24;color:#fff;border:1px solid #223042;border-radius:10px;padding:8px;max-width:100%;font-size:14px}
.btn{padding:12px 18px;border-radius:24px;border:0;font-size:15px;background:#1B2A3A;color:#00E5FF;margin:8px 8px 0 0}
.btn.p{background:#00E5FF;color:#001018;font-weight:bold}
.small{font-size:12px;color:#8A8F98;margin-top:8px}
.err{color:#FF8A8A}
.bar{margin-bottom:6px}
#status{padding:16px;border-radius:14px;background:#10161F;color:#7DF9FF;margin:12px 0}
h1{font-size:21px;color:#fff;margin:8px 0}
details{background:#0F151C;border:1px solid #1E2A38;border-radius:14px;margin:10px 0}
summary{padding:12px 14px;font-weight:bold;font-size:17px;color:#7DF9FF}
.sb{padding:0 14px 12px}
h3{font-size:16px;color:#fff;margin:14px 0 6px}
h4{font-size:15px;color:#C9D6E4}
b{color:#FFD76A}
table{border-collapse:collapse;min-width:100%;font-size:14px}
.tw{overflow-x:auto;margin:10px 0}
th,td{border:1px solid #2A3646;padding:8px;text-align:left;vertical-align:top}
th{background:#16202C;color:#7DF9FF}
a{color:#5BB8FF}
sup.c{color:#7DF9FF;font-size:11px}
blockquote{border-left:3px solid #00E5FF;margin:10px 0;padding:4px 12px;color:#C9D6E4}
ul,ol{padding-left:22px}
code{background:#16202C;padding:1px 5px;border-radius:5px}
.q{background:#10161F;border-radius:14px;padding:14px;margin:10px 0}
.o{display:block;width:100%;text-align:left;margin:8px 0;padding:12px;border-radius:12px;border:1px solid #2A3646;background:#141C26;color:#E6E8EB;font-size:15px}
.o.ok{background:#0E3B2A;border-color:#1FBF7A}
.o.no{background:#3B1420;border-color:#E5484D}
</style></head><body>

<div id="home">
  <div class="chips" id="modes"></div>
  <div id="gnm" class="hide">
    <div class="small">वर्ष</div><div class="chips" id="years"></div>
    <div class="small">विषय</div><div class="chips" id="subj"></div>
    <div class="small">Chapter</div>
    <select id="chs" onchange="chIdx=this.selectedIndex;"></select>
  </div>
  <div id="kinds" class="chips hide"></div>
  <div class="small">
    <label id="srchbox"><input type="checkbox" id="srch"> इंटरनेट शोध (Google Search)</label>
    <span id="cntbox" class="hide">&nbsp; प्रश्न: <select id="cnt"><option value="10">10</option><option value="20">20</option></select></span>
    &nbsp; भाषा: <select id="lang"><option value="mr">मराठी</option><option value="en">English</option></select>
  </div>
  <textarea id="topic"></textarea>
  <div>
    <button class="btn p" onclick="go()">सुरू करा</button>
    <button class="btn" onclick="showHist()">मागचे</button>
    <button class="btn" onclick="lastA()">मागचं JARVIS उत्तर</button>
  </div>
  <div id="err" class="small err"></div>
  <div class="small">तुमचे प्रश्न Google च्या Gemini कडे (आणि डीप रिसर्चमध्ये Google Search कडे) जातात. AI चुकू शकतो. डोस, उपचार आणि पद्धती पुस्तक किंवा शिक्षकांकडून तपासा. chapter क्रमांक तुमच्या पुस्तकाशी जुळत नसतील तर chapter चं नाव टाइप करा.</div>
</div>

<div id="status" class="hide"><div id="stmsg"></div><button class="btn" onclick="Android.cancel();view('home')">रद्द करा</button></div>

<div id="result" class="hide">
  <div class="bar">
    <button class="btn" onclick="view('home')">← नवीन</button>
    <button class="btn" onclick="Android.copy(md)">Copy</button>
    <button class="btn" onclick="Android.share(md)">Share</button>
    <button class="btn" onclick="tgl(true)">सगळे उघडा</button>
    <button class="btn" onclick="tgl(false)">सगळे बंद</button>
  </div>
  <div id="doc"></div>
</div>

<div id="quiz" class="hide"></div>
<div id="histbox" class="hide"></div>

<script>
var MODES=[['notes','GNM नोट्स'],['research','डीप रिसर्च'],['exam','परीक्षा तयारी'],['test','सराव टेस्ट'],['answer','सविस्तर उत्तर']];
var KINDS=[['short','Short Q'],['long','Long Q'],['mcq','MCQ'],['viva','Viva'],['defs','Definitions'],['revision','Revision'],['diagram','Diagram'],['qwise','Q-wise']];
var PH={notes:'उदा. Anatomy and Physiology chapter 3 मधला synovial joint समजून सांग',research:'विषय लिहा. उदा. डायबेटीसचे नवीन उपचार',exam:'टॉपिक लिहा. उदा. Anemia',test:'टॉपिक लिहा. उदा. Cell structure',answer:'प्रश्न लिहा'};
var VIEWS=['home','status','result','quiz','histbox'];
var mode='notes',kind='short',yr=0,subj=-1,chIdx=0,md='',SYL=[];
var Q=[],qi=0,sc=0,wr=[];

(function(){
  var L=Android.syllabus().split('\n');
  for(var i=0;i<L.length;i++){
    var p=L[i].split('|');
    if(p.length<5)continue;
    SYL.push({y:parseInt(p[0]),n:p[1],m:p[2],a:p[3].split(','),c:p[4].split(';')});
  }
})();

function el(i){return document.getElementById(i);}
function nd(s){return s.replace(/[०-९]/g,function(c){return String(c.charCodeAt(0)-2406);});}
function esc(s){return s.replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;');}
function L(a){Android.link(a.getAttribute('href'));return false;}

function inl(s){
  s=esc(s);
  s=s.replace(/`([^`]+)`/g,'<code>$1</code>');
  s=s.replace(/\[([^\]]+)\]\((https?:[^)\s]+)\)/g,'<a href="$2" onclick="return L(this)">$1</a>');
  s=s.replace(/\*\*([^*]+)\*\*/g,'<b>$1</b>');
  s=s.replace(/(^|[^*])\*([^*\s][^*]*)\*/g,'$1<i>$2</i>');
  s=s.replace(/\[(\d{1,2})\]/g,'<sup class="c">$1</sup>');
  return s;
}
function tcells(r){
  var t=r.trim();
  if(t.charAt(0)==='|')t=t.substring(1);
  if(t.charAt(t.length-1)==='|')t=t.substring(0,t.length-1);
  return t.split('|');
}
function md2html(src){
  var Ls=src.replace(/\r/g,'').split('\n'),h='',i=0,sec=false;
  function close(){if(sec){h+='</div></details>';sec=false;}}
  var listRe=/^([-*•])\s+/, numRe=/^\d+[.)]\s+/;
  while(i<Ls.length){
    var t=Ls[i].trim();
    if(t===''){i++;continue;}
    var m=t.match(/^(#{1,4})\s+(.*)/);
    if(m){
      var n=m[1].length;
      if(n===1){close();h+='<h1>'+inl(m[2])+'</h1>';}
      else if(n===2){close();h+='<details open><summary>'+inl(m[2])+'</summary><div class="sb">';sec=true;}
      else{h+='<h'+n+'>'+inl(m[2])+'</h'+n+'>';}
      i++;continue;
    }
    if(t.charAt(0)==='|'){
      var rows=[];
      while(i<Ls.length&&Ls[i].trim().charAt(0)==='|'){rows.push(Ls[i]);i++;}
      var hd=tcells(rows[0]),bs=1;
      if(rows.length>1&&rows[1].indexOf('--')>=0)bs=2;
      var tb='<div class="tw"><table><tr>';
      for(var a=0;a<hd.length;a++)tb+='<th>'+inl(hd[a].trim())+'</th>';
      tb+='</tr>';
      for(var r=bs;r<rows.length;r++){
        var cs=tcells(rows[r]);
        tb+='<tr>';
        for(var c=0;c<cs.length;c++)tb+='<td>'+inl(cs[c].trim())+'</td>';
        tb+='</tr>';
      }
      h+=tb+'</table></div>';
      continue;
    }
    if(listRe.test(t)){
      h+='<ul>';
      while(i<Ls.length&&listRe.test(Ls[i].trim())){h+='<li>'+inl(Ls[i].trim().replace(listRe,''))+'</li>';i++;}
      h+='</ul>';continue;
    }
    if(numRe.test(t)){
      h+='<ol>';
      while(i<Ls.length&&numRe.test(Ls[i].trim())){h+='<li>'+inl(Ls[i].trim().replace(numRe,''))+'</li>';i++;}
      h+='</ol>';continue;
    }
    if(t.charAt(0)==='>'){h+='<blockquote>'+inl(t.replace(/^>\s*/,''))+'</blockquote>';i++;continue;}
    if(t.length>=3&&t.replace(/[-*]/g,'')===''){h+='<hr>';i++;continue;}
    var p=[];
    while(i<Ls.length&&Ls[i].trim()!==''){
      var u=Ls[i].trim();
      if(/^(#{1,4}\s)/.test(u)||u.charAt(0)==='|'||listRe.test(u)||numRe.test(u)||u.charAt(0)==='>')break;
      p.push(u);i++;
    }
    if(p.length===0){p.push(t);i++;}
    h+='<p>'+inl(p.join(' '))+'</p>';
  }
  close();
  return h;
}

function view(n){
  for(var i=0;i<VIEWS.length;i++){el(VIEWS[i]).className=(VIEWS[i]===n)?'':'hide';}
  window.scrollTo(0,0);
}
function chips(id,arr,cur,cb){
  var d=el(id);d.innerHTML='';
  for(var i=0;i<arr.length;i++){
    (function(v,l){
      var b=document.createElement('div');
      b.className='chip'+(v===cur?' on':'');
      b.textContent=l;
      b.onclick=function(){cb(v);};
      d.appendChild(b);
    })(arr[i][0],arr[i][1]);
  }
}
function isGn(){return mode==='notes'||mode==='exam'||mode==='test';}
function draw(){
  chips('modes',MODES,mode,function(v){mode=v;draw();});
  el('gnm').className=isGn()?'':'hide';
  el('kinds').className='chips'+(mode==='exam'?'':' hide');
  el('cntbox').className=(mode==='test')?'':'hide';
  el('srchbox').className=(mode==='research')?'hide':'';
  chips('kinds',KINDS,kind,function(v){kind=v;draw();});
  el('topic').placeholder=PH[mode];
  if(isGn()){
    var ys=[[0,'सगळे'],[1,'1st Year'],[2,'2nd Year'],[3,'3rd Year']];
    chips('years',ys,yr,function(v){yr=v;subj=-1;chIdx=0;draw();});
    var sa=[];
    for(var i=0;i<SYL.length;i++){if(yr===0||SYL[i].y===yr)sa.push([i,SYL[i].n]);}
    chips('subj',sa,subj,function(v){subj=v;chIdx=0;draw();});
    var sel=el('chs');sel.innerHTML='';
    var o=document.createElement('option');
    o.text=(subj<0)?'आधी विषय निवडा':'सगळे chapters / मी टाइप करतो';
    sel.add(o);
    if(subj>=0){
      for(var k=0;k<SYL[subj].c.length;k++){
        var oo=document.createElement('option');
        oo.text=(k+1)+'. '+SYL[subj].c[k];
        sel.add(oo);
      }
    }
    sel.selectedIndex=chIdx;
  }
}

function detect(t){
  var s=nd(t.toLowerCase()),best=-1,bl=0;
  for(var i=0;i<SYL.length;i++){
    var al=SYL[i].a.slice(0);
    al.push(SYL[i].n.toLowerCase());
    al.push(SYL[i].m);
    for(var k=0;k<al.length;k++){
      var a=nd(al[k].trim().toLowerCase());
      if(a.length>1&&s.indexOf(a)>=0&&a.length>bl){bl=a.length;best=i;}
    }
  }
  var ch=0;
  var m=s.match(/(chapter|chap|ch|unit|धडा|धडे|प्रकरण|युनिट|घटक)\s*(no\.?|नं\.?|क्रमांक)?\s*(\d{1,2})/);
  if(m){ch=parseInt(m[3]);}
  else{
    var m2=s.match(/(\d{1,2})\s*(वा|वी|ला|th|rd|nd|st)?\s*(chapter|धडा|प्रकरण|unit|युनिट)/);
    if(m2)ch=parseInt(m2[1]);
  }
  return {i:best,ch:ch};
}

function go(){
  el('err').textContent='';
  var t=el('topic').value.trim();
  var gn=isGn(),si=subj,ci=chIdx;
  if(gn){
    var d=detect(t);
    if(si<0&&d.i>=0){si=d.i;}
    if(si>=0&&ci===0&&d.ch>0&&d.ch<=SYL[si].c.length){ci=d.ch;}
  }
  if(!t&&!(gn&&si>=0)){el('topic').focus();return;}
  if(!Android.hasKey()){el('err').textContent='Gemini key नाही. JARVIS च्या ⚙ मध्ये key टाका.';return;}
  var cx='';
  if(gn&&si>=0){
    cx='GNM Year '+SYL[si].y+', Subject: '+SYL[si].n;
    if(ci>0)cx+=', Chapter '+ci+': '+SYL[si].c[ci-1];
  }
  var tp=t;
  if(!tp){tp=(ci>0)?'Give complete notes for this chapter.':'Give an overview of this subject with its main chapters.';}
  jStatus('सुरू करतोय…');
  Android.run(mode,cx,kind,tp,el('lang').value,el('srch').checked,parseInt(el('cnt').value));
}

function jStatus(m){view('status');el('stmsg').textContent=m;}
function jError(m){view('home');el('err').textContent=m;}
function jResult(title,m,md0){md=m;view('result');el('doc').innerHTML=md2html(m);}
function jQuiz(js){
  try{startQuiz(JSON.parse(js));}
  catch(e){jError('टेस्ट बनवता आली नाही. पुन्हा प्रयत्न करा.');}
}
function tgl(o){var d=document.querySelectorAll('details');for(var i=0;i<d.length;i++)d[i].open=o;}

function lastA(){
  var t=Android.lastAnswer();
  if(!t){el('err').textContent='अजून JARVIS चं उत्तर नाही.';return;}
  md=t;view('result');el('doc').innerHTML=md2html(t);
}
function showHist(){
  var a=[];
  try{a=JSON.parse(Android.history());}catch(e){}
  var h='<div class="bar"><button class="btn" onclick="view(\'home\')">← मागे</button><button class="btn" onclick="clr()">सगळं पुसा</button></div>';
  if(a.length===0)h+='<p class="small">अजून काही नाही.</p>';
  for(var i=0;i<a.length;i++){
    h+='<div class="q" onclick="openH(\''+a[i].id+'\')"><b>'+esc(a[i].title)+'</b><div class="small">'+esc(a[i].mode)+'</div></div>';
  }
  el('histbox').innerHTML=h;view('histbox');
}
function openH(id){md=Android.historyGet(id);view('result');el('doc').innerHTML=md2html(md);}
function clr(){Android.historyClear();showHist();}

function startQuiz(d){
  Q=d.questions||[];qi=0;sc=0;wr=[];
  for(var i=0;i<Q.length;i++){Q[i].answer=parseInt(Q[i].answer);}
  if(Q.length===0){jError('टेस्ट बनवता आली नाही.');return;}
  view('quiz');qShow();
}
function qShow(){
  if(qi>=Q.length){qEnd();return;}
  var q=Q[qi];
  var h='<div class="bar"><button class="btn" onclick="view(\'home\')">← बंद</button><span class="small">'+(qi+1)+' / '+Q.length+'</span></div>';
  h+='<div class="q"><b>'+esc(q.q)+'</b>';
  for(var i=0;i<q.options.length;i++)h+='<button class="o" id="o'+i+'" onclick="pick('+i+')">'+esc(q.options[i])+'</button>';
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
  var h='<div class="q"><h1>गुण: '+sc+' / '+Q.length+'</h1>';
  if(wr.length>0){
    h+='<p>चुकलेले प्रश्न:</p>';
    for(var i=0;i<wr.length;i++){
      var q=Q[wr[i]];
      h+='<p><b>'+esc(q.q)+'</b><br>बरोबर उत्तर: '+esc(q.options[q.answer])+'<br><span class="small">'+esc(q.explanation||'')+'</span></p>';
    }
  }
  h+='<button class="btn p" onclick="view(\'home\')">पुन्हा</button></div>';
  el('quiz').innerHTML=h;
}

el('lang').value=Android.isMarathi()?'mr':'en';
draw();
view('home');
</script></body></html>"""
