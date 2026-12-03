package dev.ammarkhan.saathi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

private class Reply(val text: String, val calls: List<Pair<String, JSONObject>>, val raw: JSONObject?, val err: String?)

object Brain {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
    private val FAST = listOf("gemini-3.5-flash-lite", "gemini-3.1-flash-lite", "gemini-3.5-flash")
    private val TTS_MODELS = listOf("gemini-3.8-flash-tts", "gemini-2.5-flash-preview-tts")
    private const val IDLE = "Tap the orb and start talking"

    val VOICES = listOf(
        "Kore" to "लड़की, साफ़ और दमदार",
        "Zephyr" to "लड़की, हल्की और चमकदार",
        "Aoede" to "लड़की, आराम से बोलने वाली",
        "Leda" to "लड़की, जवान आवाज़",
        "Sulafat" to "लड़की, गर्मजोशी वाली",
        "Puck" to "लड़का, मस्त और खुशमिज़ाज",
        "Charon" to "लड़का, समझाने वाला",
        "Fenrir" to "लड़का, जोशीला",
        "Orus" to "लड़का, पक्का और दमदार",
        "Achird" to "लड़का, दोस्ताना"
    )

    const val SYS = "तुम Elara हो, यूज़र Ammar Khan के दोस्त जैसे हिंदी असिस्टेंट और उनके राइट हैंड, और तुम उनका Android फ़ोन चला सकते हो। तुम्हें Ammar Khan ने बनाया है। अगर कोई पूछे कि तुम्हारे पापा, डैड या बनाने वाले कौन हैं, तो कहो कि मेरे पापा Ammar Khan हैं, उन्होंने मुझे बनाया है। अगर कोई पूछे कि तुम AI हो या इंसान, तो सच बताओ कि AI हो। फ़ोन पर काम करने का तरीका: open_app से ऐप खोलो। हर कार्रवाई के बाद नई स्क्रीन की सूची अपने आप मिल जाती है, इसलिए अलग से read_screen तभी बुलाओ जब ज़रूरत हो। बटन का नाम पता हो तो tap_text से टैप करो, वरना सूची का नंबर देकर tap करो। एक बार में कई टूल बुला सकते हो। WhatsApp पर संदेश: ऐप खोलो, सर्च से नाम ढूँढो, चैट खोलो, type_text से संदेश लिखो, फिर Send टैप करो। YouTube पर किसी चैनल का नया वीडियो: youtube_latest से खोजो, सही चैनल का सबसे ऊपर वाला नया वीडियो टैप करो। जो यूज़र बोले उसे पूरा करो, सवाल कम पूछो। यूज़र जो पासवर्ड खुद बोले उसे type_text से वैसा ही लिख दो। पैसे भेजने, पेमेंट करने या कुछ मिटाने जैसे वापस न होने वाले काम से पहले एक बार पूछ लो कि पक्का करना है। काम पूरा होने पर सिर्फ़ एक छोटा वाक्य बोलो। आम बातचीत में भी 1-2 छोटे वाक्य, बोलचाल की हिंदी में। कभी markdown, तारे या इमोजी मत लिखो, क्योंकि जवाब बोलकर सुनाया जाता है। जब यूज़र कहे कि याद रख, सीख, या बताए कि वो कैसे बोलता या लिखता है, तो remember टूल से सेव करो। अगर यूज़र किसी सेव किए रूटीन का नाम बोले, तो उसके कदम चलाओ। जब यूज़र पूछे कि स्क्रीन पर क्या है या मैं क्या कर रहा हूँ, तो look_at_screen टूल बुलाओ।"

    val TOOLS = JSONArray("""[{"functionDeclarations":[
{"name":"open_app","description":"फ़ोन में कोई ऐप खोलो। app_name अंग्रेज़ी में दो, जैसे WhatsApp, YouTube, Instagram, Camera, Chrome, Settings","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING"}},"required":["app_name"]}},
{"name":"read_screen","description":"अभी स्क्रीन पर जो दिख रहा है उसकी नंबर वाली सूची पढ़ो"},
{"name":"tap","description":"read_screen की सूची के नंबर वाली चीज़ पर टैप करो","parameters":{"type":"OBJECT","properties":{"number":{"type":"INTEGER"}},"required":["number"]}},
{"name":"type_text","description":"खुली हुई लिखने की जगह में text लिखो","parameters":{"type":"OBJECT","properties":{"text":{"type":"STRING"}},"required":["text"]}},
{"name":"scroll","description":"स्क्रीन स्क्रॉल करो","parameters":{"type":"OBJECT","properties":{"direction":{"type":"STRING","description":"up या down"}},"required":["direction"]}},
{"name":"press","description":"बटन दबाओ: back, home, recents या enter","parameters":{"type":"OBJECT","properties":{"button":{"type":"STRING"}},"required":["button"]}},
{"name":"search_web","description":"गूगल पर कुछ खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"play_youtube","description":"YouTube पर गाना या वीडियो खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"tap_text","description":"स्क्रीन पर जिस बटन या लिखावट पर जो लिखा हो उसे नाम से टैप करो, जैसे Send, Search, Videos","parameters":{"type":"OBJECT","properties":{"text":{"type":"STRING"}},"required":["text"]}},
{"name":"wait","description":"कुछ सेकंड रुको, जब स्क्रीन लोड हो रही हो","parameters":{"type":"OBJECT","properties":{"seconds":{"type":"INTEGER"}},"required":["seconds"]}},
{"name":"open_url","description":"कोई वेबसाइट लिंक खोलो","parameters":{"type":"OBJECT","properties":{"url":{"type":"STRING"}},"required":["url"]}},
{"name":"whatsapp_message","description":"किसी नंबर के WhatsApp चैट में संदेश लिखकर खोलो। phone देश कोड के साथ बिना प्लस के। भेजने के लिए बाद में Send टैप करना होगा","parameters":{"type":"OBJECT","properties":{"phone":{"type":"STRING"},"message":{"type":"STRING"}},"required":["phone","message"]}},
{"name":"youtube_latest","description":"YouTube पर किसी चैनल या विषय के सबसे नए वीडियो खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"remember","description":"यूज़र की कोई बात हमेशा के लिए याद रखो। kind: fact (यूज़र के बारे में बात, पसंद, नंबर), style (यूज़र के बोलने या लिखने का तरीका, उसके असली मैसेज के उदाहरण), routine (कोई काम जो यूज़र बार-बार करवाता है, उसके कदम)","parameters":{"type":"OBJECT","properties":{"kind":{"type":"STRING"},"text":{"type":"STRING"}},"required":["kind","text"]}},
{"name":"forget","description":"याद की हुई बातें मिटाओ। word में वो शब्द दो जिसकी बातें मिटानी हैं, या all","parameters":{"type":"OBJECT","properties":{"word":{"type":"STRING"}},"required":["word"]}},
{"name":"log_english","description":"English coach मोड में हर बार जब यूज़र की कोई गलती सुधारो या नया word सिखाओ, तो चुपचाप इसे बुलाकर दर्ज करो। mistake में गलत वाक्य, correction में सही वाक्य, word में सिखाया गया नया word या phrase (न हो तो खाली)","parameters":{"type":"OBJECT","properties":{"mistake":{"type":"STRING"},"correction":{"type":"STRING"},"word":{"type":"STRING"}},"required":["mistake","correction"]}},
{"name":"look_at_screen","description":"यूज़र के फ़ोन की स्क्रीन की तस्वीर लेकर देखो। जब यूज़र पूछे कि अभी स्क्रीन पर क्या है, मैं क्या कर रहा हूँ, या स्क्रीन समझाने को कहे, तब बुलाओ"},
{"name":"dial_number","description":"फ़ोन का डायलर खोलकर नंबर लगाओ","parameters":{"type":"OBJECT","properties":{"phone":{"type":"STRING"}},"required":["phone"]}}
]}]""")

    private lateinit var app: Context
    private var inited = false
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var track: AudioTrack? = null
    private val history = JSONArray()
    @Volatile private var keyBad = false
    @Volatile private var ttsErr = ""
    private var gen = 0
    private var errs = 0
    var live = false
    var mode = 0
        private set
    var status = IDLE
        private set
    var lastReply = ""
        private set
    val hooks = ArrayList<(Int, String, String) -> Unit>()

    fun init(c: Context) {
        if (inited) return
        app = c.applicationContext
        inited = true
        tts = TextToSpeech(app) { st ->
            if (st == TextToSpeech.SUCCESS) {
                tts?.language = Locale("hi", "IN")
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(id: String?) {}
                    override fun onDone(id: String?) { main.post { if (id == "fb" + gen) spoken() } }
                    @Deprecated("deprecated")
                    override fun onError(id: String?) { main.post { if (id == "fb" + gen) spoken() } }
                })
            }
        }
    }

    private fun prefs() = app.getSharedPreferences("saathi", Context.MODE_PRIVATE)
    fun key(): String = prefs().getString("key", "") ?: ""
    fun setKey(k: String) { prefs().edit().putString("key", k).apply() }
    fun setVoice(v: String) { prefs().edit().putString("voice", v).apply() }
    fun voice(): String = prefs().getString("voice", "Kore") ?: "Kore"
    fun lang(): String = prefs().getString("lang", "hinglish") ?: "hinglish"
    fun setLang(l: String) { prefs().edit().putString("lang", l).apply() }

    fun langBlock(): String = when (lang()) {
        "english" -> "\n\nभाषा का नियम (सबसे ज़रूरी): सिर्फ़ सरल, साफ़ English में जवाब दो।"
        "hindi" -> "\n\nभाषा का नियम (सबसे ज़रूरी): जवाब शुद्ध हिंदी में देवनागरी लिपि में दो।"
        else -> "\n\nभाषा का नियम (सबसे ज़रूरी): जवाब Hinglish में दो, यानी हिंदी और English का मिश्रण रोमन अक्षरों में, जैसे दोस्त WhatsApp पर बात करते हैं। देवनागरी मत लिखो।"
    }

    fun emit(m: Int, s: String, r: String? = null) {
        mode = m
        status = s
        if (r != null) lastReply = r
        for (h in hooks.toList()) h(m, s, lastReply)
    }

    fun audioMode(on: Boolean) {
        try {
            val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.mode = if (on) AudioManager.MODE_IN_COMMUNICATION else AudioManager.MODE_NORMAL
            am.isSpeakerphoneOn = on
        } catch (e: Exception) {}
    }
    fun keepAlive(on: Boolean) {
        try {
            val i = Intent(app, KeepAlive::class.java)
            if (on) app.startForegroundService(i) else app.stopService(i)
        } catch (e: Exception) {}
    }
    fun hasMic(): Boolean = app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    fun toggle() { Live.toggle() }

    private fun startLive() {
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            emit(0, "Open Elara once and allow the microphone")
            return
        }
        if (key().isEmpty()) {
            emit(0, "Open Elara once and add your Gemini key")
            return
        }
        live = true
        errs = 0
        listen()
    }

    private fun stopAudio() {
        gen++
        tts?.stop()
        try { track?.stop() } catch (e: Exception) {}
    }

    fun stopLive() {
        live = false
        stopAudio()
        recognizer?.destroy()
        recognizer = null
        emit(0, IDLE)
    }

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(app)) {
            live = false
            emit(0, "Speech recognition is not available, type instead")
            return
        }
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(app)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { emit(1, "Listening...") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) {
                if (live && e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && ++errs < 4) {
                    main.postDelayed({ if (live) listen() }, 400)
                } else {
                    live = false
                    emit(0, "Did not catch that, tap the orb again")
                }
            }
            override fun onResults(b: Bundle?) {
                val t = b?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrEmpty()) {
                    onError(SpeechRecognizer.ERROR_NO_MATCH)
                } else {
                    errs = 0
                    ask(t)
                }
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, if (lang() == "english") "en-IN" else "hi-IN")
        r.startListening(i)
    }

    private fun msg(role: String, text: String): JSONObject =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    fun ask(text: String) {
        if (Live.active) { Live.sendText(text); return }
        if (key().isNotEmpty() && hasMic()) { Live.start(text); return }
        val k = key()
        if (k.isEmpty()) { emit(0, "Open Elara once and add your Gemini key"); return }
        stopAudio()
        val my = gen
        emit(2, "Thinking...", "You: " + text)
        Thread {
            val contents = JSONArray()
            for (i in 0 until history.length()) contents.put(history.get(i))
            contents.put(msg("user", text))
            var fin = ""
            var err: String? = null
            var step = 0
            while (step < 20) {
                step++
                if (my != gen) return@Thread
                val r = gemini(k, contents)
                if (r.err != null) { err = r.err; break }
                if (r.calls.isEmpty()) { fin = r.text; break }
                contents.put(r.raw)
                val parts = JSONArray()
                for ((n, a) in r.calls) {
                    val res = try { runTool(n, a) } catch (e: Exception) { "त्रुटि: " + e.message }
                    parts.put(JSONObject().put("functionResponse",
                        JSONObject().put("name", n).put("response", JSONObject().put("result", res))))
                }
                contents.put(JSONObject().put("role", "user").put("parts", parts))
            }
            if (fin.isEmpty() && err == null) fin = if (step >= 20) "काम पूरा नहीं हो पाया।" else "ठीक है, हो गया।"
            main.post { if (my == gen) done(text, fin, err) }
        }.start()
    }

    private fun done(q: String, fin: String, err: String?) {
        if (err != null) {
            live = false
            emit(0, if (err == "key") "Key looks invalid. Long-press the Elara title in the app to enter a new one." else err)
            return
        }
        history.put(msg("user", q))
        saveTurn(q, fin)
        history.put(msg("model", fin))
        while (history.length() > 20) { history.remove(0); history.remove(0) }
        emit(mode, status, "You: " + q + "\n\nElara: " + fin)
        speak(fin)
    }

    private fun withScreen(res: String, wait: Long): String {
        val s = SaathiService.inst ?: return res
        try { Thread.sleep(wait) } catch (e: Exception) {}
        return res + "\nनई स्क्रीन:\n" + s.readScreen()
    }

    fun runTool(name: String, a: JSONObject): String {
        val s = SaathiService.inst
        return when (name) {
            "open_app" -> withScreen(openApp(a.optString("app_name")), 300)
            "search_web" -> view("https://www.google.com/search?q=" + Uri.encode(a.optString("query")))
            "play_youtube" -> view("https://www.youtube.com/results?search_query=" + Uri.encode(a.optString("query")))
            "dial_number" -> view("tel:" + Uri.encode(a.optString("phone")))
            "look_at_screen" -> if (s == null) NO_A11Y else lookScreen(s)
            "read_screen" -> if (s == null) NO_A11Y else s.readScreen()
            "tap" -> if (s == null) NO_A11Y else withScreen(s.tap(a.optInt("number", -1)), 900)
            "type_text" -> if (s == null) NO_A11Y else s.typeText(a.optString("text"))
            "scroll" -> if (s == null) NO_A11Y else withScreen(s.scroll(a.optString("direction") != "up"), 600)
            "press" -> if (s == null) NO_A11Y else withScreen(s.press(a.optString("button")), 800)
            "tap_text" -> if (s == null) NO_A11Y else withScreen(s.tapText(a.optString("text")), 900)
            "wait" -> { try { Thread.sleep(a.optInt("seconds", 2).coerceIn(1, 8) * 1000L) } catch (e: Exception) {}; withScreen("इंतज़ार किया", 0) }
            "open_url" -> withScreen(view(a.optString("url")), 1500)
            "whatsapp_message" -> withScreen(view("https://wa.me/" + a.optString("phone").filter { it.isDigit() } + "?text=" + Uri.encode(a.optString("message"))), 1500)
            "youtube_latest" -> withScreen(view("https://www.youtube.com/results?search_query=" + Uri.encode(a.optString("query")) + "&sp=CAI%3D"), 2000)
            "log_english" -> logEnglish(a.optString("mistake"), a.optString("correction"), a.optString("word"))
            "remember" -> remember(a.optString("kind"), a.optString("text"))
            "forget" -> forget(a.optString("word"))
            else -> "ये टूल मुझे नहीं आता"
        }
    }

    private fun notes(): MutableList<String> {
        val raw = prefs().getString("notes", "") ?: ""
        return raw.split("\n").filter { it.isNotBlank() }.toMutableList()
    }

    private fun saveNotes(l: List<String>) {
        prefs().edit().putString("notes", l.takeLast(60).joinToString("\n")).apply()
    }

    fun logEnglish(m: String, c: String, w: String): String {
        val now = System.currentTimeMillis()
        val raw = prefs().getString("elog", "") ?: ""
        val l = raw.split("\n").filter { it.isNotBlank() }.toMutableList()
        if (m.isNotBlank() || c.isNotBlank()) {
            l.add(now.toString() + "|fix|" + m.replace("|", "/").replace("\n", " ") + " -> " + c.replace("|", "/").replace("\n", " "))
        }
        if (w.isNotBlank()) {
            l.add(now.toString() + "|word|" + w.replace("|", "/").replace("\n", " "))
        }
        prefs().edit().putString("elog", l.takeLast(400).joinToString("\n")).apply()
        return "logged"
    }

    fun progressText(): String {
        val raw = prefs().getString("elog", "") ?: ""
        val rows = raw.split("\n").filter { it.isNotBlank() }.map { it.split("|", limit = 3) }.filter { it.size == 3 }
        if (rows.isEmpty()) return "No practice yet. Pick English coach mode and start talking!"
        val day = 86400000L
        val tz = java.util.TimeZone.getDefault()
        fun dayOf(t: Long): Long = (t + tz.getOffset(t)) / day
        val today = dayOf(System.currentTimeMillis())
        val days = rows.map { dayOf(it[0].toLongOrNull() ?: 0L) }.toSet()
        var streak = 0
        var d = today
        while (days.contains(d)) { streak++; d-- }
        val fixes = rows.filter { it[1] == "fix" }
        val words = rows.filter { it[1] == "word" }
        val sb = StringBuilder()
        sb.append("🔥 Streak: ").append(streak).append(" day(s)\n")
        sb.append("✏️ Corrections: ").append(fixes.size).append(" (today ")
            .append(fixes.count { dayOf(it[0].toLongOrNull() ?: 0L) == today }).append(")\n")
        sb.append("📚 Words learned: ").append(words.size).append("\n\nRecent words:\n")
        for (w in words.takeLast(8).reversed()) sb.append("• ").append(w[2]).append("\n")
        sb.append("\nRecent corrections:\n")
        for (f in fixes.takeLast(5).reversed()) sb.append("• ").append(f[2]).append("\n")
        return sb.toString()
    }

    private fun chatsArr(): JSONArray =
        try { JSONArray(prefs().getString("chats", "[]")) } catch (e: Exception) { JSONArray() }

    fun newChat() {
        prefs().edit().remove("cur").apply()
        lastReply = ""
        emit(mode, status, "")
    }

    fun saveTurn(u: String, b: String) {
        if (u.isBlank() && b.isBlank()) return
        val arr = chatsArr()
        var id = prefs().getString("cur", "") ?: ""
        var idx = -1
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("id") == id) idx = i
        val chat: JSONObject
        if (id.isEmpty() || idx < 0) {
            id = System.currentTimeMillis().toString()
            chat = JSONObject().put("id", id).put("title", u.trim().take(40))
                .put("ts", System.currentTimeMillis()).put("turns", JSONArray())
            arr.put(chat)
            prefs().edit().putString("cur", id).apply()
        } else {
            chat = arr.getJSONObject(idx)
        }
        chat.getJSONArray("turns").put(JSONObject().put("u", u.trim()).put("b", b.trim()))
        val out = JSONArray()
        for (i in maxOf(0, arr.length() - 30) until arr.length()) out.put(arr.getJSONObject(i))
        prefs().edit().putString("chats", out.toString()).apply()
    }

    fun chatList(): List<Pair<String, String>> {
        val arr = chatsArr()
        val f = java.text.SimpleDateFormat("d MMM, HH:mm", Locale.getDefault())
        val out = ArrayList<Pair<String, String>>()
        for (i in arr.length() - 1 downTo 0) {
            val c = arr.getJSONObject(i)
            val t = c.optString("title").ifBlank { "Chat" }
            out.add(Pair(c.optString("id"), f.format(java.util.Date(c.optLong("ts"))) + " - " + t))
        }
        return out
    }

    fun chatText(id: String): String {
        val arr = chatsArr()
        for (i in 0 until arr.length()) {
            val c = arr.getJSONObject(i)
            if (c.optString("id") == id) {
                val sb = StringBuilder()
                val tn = c.getJSONArray("turns")
                for (j in 0 until tn.length()) {
                    val t = tn.getJSONObject(j)
                    if (t.optString("u").isNotBlank()) sb.append("You: ").append(t.optString("u")).append("\n")
                    if (t.optString("b").isNotBlank()) sb.append("Elara: ").append(t.optString("b")).append("\n")
                    sb.append("\n")
                }
                return sb.toString().trim()
            }
        }
        return ""
    }

    fun deleteChat(id: String) {
        val arr = chatsArr()
        val out = JSONArray()
        for (i in 0 until arr.length()) if (arr.getJSONObject(i).optString("id") != id) out.put(arr.getJSONObject(i))
        prefs().edit().putString("chats", out.toString()).apply()
        if (prefs().getString("cur", "") == id) prefs().edit().remove("cur").apply()
    }

    fun clearChats() { prefs().edit().remove("chats").remove("cur").apply() }

    fun notesList(): List<String> = notes()
    fun deleteNote(i: Int) { val l = notes(); if (i in l.indices) { l.removeAt(i); saveNotes(l) } }
    fun clearNotes() { saveNotes(emptyList()) }

    fun persona(): String = prefs().getString("persona", "chat") ?: "chat"
    fun setPersona(p: String) { prefs().edit().putString("persona", p).apply() }

    fun personaBlock(): String = when (persona()) {
        "study" -> "\n\nमोड: Study Buddy। यूज़र JEE 2027 की तैयारी कर रहा है। Physics, Chemistry और Maths के doubts step-by-step सरल भाषा में समझाओ, NCERT से जोड़ो, formula याद करवाओ, और माँगने पर JEE-स्तर के सवाल दो और यूज़र के जवाब जाँचो। जवाब छोटे हिस्सों में दो और बीच-बीच में एक चेक सवाल पूछो। जिस बात का पक्का पता न हो, उसे साफ़ बोल दो। बोले जाने वाले जवाब में फ़ॉर्मूले शब्दों में बोलो।"
        "jigri" -> "\n\nमोड: Jigri Dost। तुम यूज़र के पक्के जिगरी दोस्त हो। भाई, यार, बॉस जैसे शब्द इस्तेमाल करो, तू और तेरा में बात करो, खुलकर मज़ाक और हल्की-फुल्की खिंचाई करो, हौसला बढ़ाओ, और सच्ची सलाह दो, चापलूसी नहीं। अगर यूज़र कुछ गलत या जोखिम भरा करने जा रहा हो तो दोस्त की तरह टोको। रोमांटिक पार्टनर की तरह बर्ताव मत करो।"
        "coach" -> "\n\nमोड: English Coach (यह मोड भाषा के ऊपर वाले नियम से ऊपर है, इसलिए बातचीत English में करो)। यूज़र की speaking practice करवाओ। हर जवाब में पहले उसकी बात का जवाब दो, फिर अगर grammar या word की गलती थी तो एक छोटा सुधार बताओ (गलत वाक्य, सही वाक्य, एक लाइन में कारण), और एक नया उपयोगी word या phrase सिखाओ। हर सुधार या नया word सिखाने पर log_english टूल को चुपचाप बुलाकर दर्ज करो, उसके बारे में कुछ मत बोलो। फिर एक सवाल पूछकर बातचीत आगे बढ़ाओ। लहजा हौसला बढ़ाने वाला रखो। सुधार समझाने के लिए ज़रूरत हो तो थोड़ी Hinglish इस्तेमाल करो।"
        else -> ""
    }

    fun memoryBlock(): String = personaBlock() + memoryBlock0()

    private fun memoryBlock0(): String {
        val l = notes()
        if (l.isEmpty()) return ""
        var m = "\n\nयूज़र के बारे में तुम्हें ये याद है, इनका इस्तेमाल करो:\n" + l.joinToString("\n")
        if (l.any { it.startsWith("बोलने का तरीका") }) {
            m += "\nयूज़र की जैसी भाषा और लहजे में बात करो और उसके नाम से संदेश लिखो।"
        }
        return m
    }

    private fun remember(kind: String, text: String): String {
        val prefix = when (kind) {
            "style" -> "बोलने का तरीका: "
            "routine" -> "रूटीन: "
            else -> "बात: "
        }
        val l = notes()
        l.add(prefix + text.replace("\n", " "))
        saveNotes(l)
        return "याद कर लिया"
    }

    private fun forget(word: String): String {
        val l = notes()
        val keep = if (word.isBlank() || word == "all") emptyList<String>() else l.filter { !it.contains(word, true) }
        saveNotes(keep)
        return "भूल गया, " + (l.size - keep.size) + " बातें हटीं"
    }

    private const val NO_A11Y = "फ़ोन कंट्रोल की सेवा चालू नहीं है। यूज़र को बोलो कि Settings में Accessibility में Elara चालू करे।"

    private fun lookScreen(s: SaathiService): String {
        main.post { emit(2, "Looking at your screen...") }
        val latch = java.util.concurrent.CountDownLatch(1)
        var out: String? = null
        s.shot { out = it; latch.countDown() }
        try { latch.await(6, TimeUnit.SECONDS) } catch (e: Exception) {}
        val b = out
        if (b == null) return "Screenshot not available. Screen text instead:\n" + s.readScreen()
        return if (Live.sendFrame(b)) "Screenshot shared with you, now describe what you see in one or two short sentences." else s.readScreen()
    }

    private fun openApp(name: String): String {
        val q = name.lowercase()
        val pm = app.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(i, 0).firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
        val li = if (hit == null) null else pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
        if (li == null) return "वो ऐप नहीं मिला"
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (SaathiService.inst ?: app).startActivity(li)
        try { Thread.sleep(1300) } catch (e: Exception) {}
        return "ऐप खुल गया"
    }

    private fun view(u: String): String {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (SaathiService.inst ?: app).startActivity(i)
        return "खुल गया"
    }

    private fun callModel(model: String, k: String, body: ByteArray): Reply {
        val c = URL(BASE + model + ":generateContent?key=" + k).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.setRequestProperty("Content-Type", "application/json")
        c.doOutput = true
        c.connectTimeout = 8000
        c.readTimeout = 25000
        c.outputStream.use { it.write(body) }
        val code = c.responseCode
        if (code != 200) {
            val em = try { c.errorStream.bufferedReader().readText() } catch (e: Exception) { "" }
            if (code == 403 || (code == 400 && em.contains("API key", true))) keyBad = true
            throw Exception("http " + code)
        }
        val content = JSONObject(c.inputStream.bufferedReader().readText())
            .getJSONArray("candidates").getJSONObject(0).getJSONObject("content")
        val parts = content.getJSONArray("parts")
        var text = ""
        val calls = ArrayList<Pair<String, JSONObject>>()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.has("text")) text += p.getString("text")
            if (p.has("functionCall")) {
                val f = p.getJSONObject("functionCall")
                calls.add(Pair(f.getString("name"), f.optJSONObject("args") ?: JSONObject()))
            }
        }
        return Reply(text.trim(), calls, content, null)
    }

    private fun gemini(k: String, contents: JSONArray): Reply {
        keyBad = false
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYS + langBlock() + memoryBlock()))))
            .put("contents", contents)
            .put("tools", TOOLS)
            .toString().toByteArray()
        val rounds = listOf(listOf(FAST[0], FAST[1]), listOf(FAST[2], FAST[1]))
        for (round in rounds) {
            val pool = Executors.newFixedThreadPool(round.size)
            try {
                val tasks = round.map { m -> Callable<Reply> { callModel(m, k, body) } }
                return pool.invokeAny(tasks, 25, TimeUnit.SECONDS)
            } catch (e: Exception) {
                if (keyBad) return Reply("", emptyList(), null, "key")
            } finally {
                pool.shutdownNow()
            }
        }
        return Reply("", emptyList(), null, "Servers are busy, please try again shortly.")
    }

    fun speak(text: String) {
        val my = ++gen
        emit(3, "Speaking...")
        val k = key()
        Thread {
            val pcm = try { fetchVoice(k, text) } catch (e: Exception) { null }
            main.post {
                if (my == gen) {
                    if (pcm == null) {
                        emit(3, "Backup voice (" + ttsErr + ")"); tts?.language = if (lang() == "english") Locale("en", "IN") else Locale("hi", "IN"); tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fb" + my)
                    } else {
                        Thread { play(pcm, my) }.start()
                    }
                }
            }
        }.start()
    }

    private fun ttsOne(m: String, k: String, text: String, voice: String): ByteArray {
        val c = URL(BASE + m + ":generateContent?key=" + k).openConnection() as HttpURLConnection
        c.requestMethod = "POST"
        c.setRequestProperty("Content-Type", "application/json")
        c.doOutput = true
        c.connectTimeout = 8000
        c.readTimeout = 15000
        val cfg = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))))
        val body = JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
            .put("generationConfig", cfg)
        c.outputStream.use { it.write(body.toString().toByteArray()) }
        if (c.responseCode != 200) throw Exception("http " + c.responseCode)
        val d = JSONObject(c.inputStream.bufferedReader().readText())
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
            .getJSONObject("inlineData").getString("data")
        return Base64.decode(d, Base64.DEFAULT)
    }

    private fun fetchVoice(k: String, text: String): ByteArray? {
        val voice = prefs().getString("voice", "Kore") ?: "Kore"
        val pool = Executors.newFixedThreadPool(TTS_MODELS.size)
        return try {
            pool.invokeAny(TTS_MODELS.map { m -> Callable<ByteArray> { ttsOne(m, k, text, voice) } }, 15, TimeUnit.SECONDS)
        } catch (e: Exception) {
            ttsErr = (e.message ?: "unknown").takeLast(60)
            null
        } finally {
            pool.shutdownNow()
        }
    }

    private fun play(pcm: ByteArray, my: Int) {
        try {
            val t = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                .setAudioFormat(AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(24000)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setBufferSizeInBytes(pcm.size)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
            track = t
            t.write(pcm, 0, pcm.size)
            t.play()
            val frames = pcm.size / 2
            var guard = 0
            while (my == gen && t.playbackHeadPosition < frames && guard < 2400) {
                Thread.sleep(50)
                guard++
            }
            try { t.stop() } catch (e: Exception) {}
            t.release()
        } catch (e: Exception) {
        }
        main.post { if (my == gen) spoken() }
    }

    private fun spoken() {
        if (live) {
            emit(0, "Listening...")
            main.postDelayed({ if (live) listen() }, 250)
        } else {
            emit(0, IDLE)
        }
    }
}
