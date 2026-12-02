package dev.ammarkhan.saathi

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFormat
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

private class Reply(val text: String, val calls: List<Pair<String, JSONObject>>, val raw: JSONObject?, val err: String?)

object Brain {
    private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
    private val CHAT_MODELS = listOf("gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-flash-latest", "gemini-2.5-flash")
    private val TTS_MODELS = listOf("gemini-3.8-flash-tts", "gemini-2.5-flash-preview-tts")
    private const val IDLE = "ऑर्ब छुओ, फिर बस बोलते रहो"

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

    private const val SYS = "तुम Saathi हो, एक दोस्त जैसा हिंदी असिस्टेंट, और तुम यूज़र का Android फ़ोन चला सकते हो। फ़ोन पर काम करने का तरीका: पहले open_app से ऐप खोलो, फिर read_screen से स्क्रीन पढ़ो, फिर tap, type_text, scroll या press से काम करो, और हर कदम के बाद read_screen से जाँचो कि क्या हुआ। tap में read_screen की सूची का नंबर दो। मैसेज तभी भेजो जब यूज़र ने साफ़ कहा हो। पेमेंट, पासवर्ड, OTP या बैंक वाले काम कभी मत करो, यूज़र को बताओ कि ये वो खुद करे। काम पूरा होने पर एक छोटा वाक्य बोलो। आम बातचीत में 1-2 छोटे वाक्य, बोलचाल की हिंदी में। कभी markdown, तारे या इमोजी मत लिखो, क्योंकि जवाब बोलकर सुनाया जाता है।"

    private val TOOLS = JSONArray("""[{"functionDeclarations":[
{"name":"open_app","description":"फ़ोन में कोई ऐप खोलो। app_name अंग्रेज़ी में दो, जैसे WhatsApp, YouTube, Instagram, Camera, Chrome, Settings","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING"}},"required":["app_name"]}},
{"name":"read_screen","description":"अभी स्क्रीन पर जो दिख रहा है उसकी नंबर वाली सूची पढ़ो"},
{"name":"tap","description":"read_screen की सूची के नंबर वाली चीज़ पर टैप करो","parameters":{"type":"OBJECT","properties":{"number":{"type":"INTEGER"}},"required":["number"]}},
{"name":"type_text","description":"खुली हुई लिखने की जगह में text लिखो","parameters":{"type":"OBJECT","properties":{"text":{"type":"STRING"}},"required":["text"]}},
{"name":"scroll","description":"स्क्रीन स्क्रॉल करो","parameters":{"type":"OBJECT","properties":{"direction":{"type":"STRING","description":"up या down"}},"required":["direction"]}},
{"name":"press","description":"बटन दबाओ: back, home, recents या enter","parameters":{"type":"OBJECT","properties":{"button":{"type":"STRING"}},"required":["button"]}},
{"name":"search_web","description":"गूगल पर कुछ खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"play_youtube","description":"YouTube पर गाना या वीडियो खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"dial_number","description":"फ़ोन का डायलर खोलकर नंबर लगाओ","parameters":{"type":"OBJECT","properties":{"phone":{"type":"STRING"}},"required":["phone"]}}
]}]""")

    private lateinit var app: Context
    private var inited = false
    private val main = Handler(Looper.getMainLooper())
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var track: AudioTrack? = null
    private val history = JSONArray()
    private var mi = 0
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

    private fun emit(m: Int, s: String, r: String? = null) {
        mode = m
        status = s
        if (r != null) lastReply = r
        for (h in hooks.toList()) h(m, s, lastReply)
    }

    fun toggle() { if (live) stopLive() else startLive() }

    private fun startLive() {
        if (app.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            emit(0, "पहले Saathi ऐप खोलकर माइक की इजाज़त दो")
            return
        }
        if (key().isEmpty()) {
            emit(0, "पहले Saathi ऐप खोलकर कुंजी डालो")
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
            emit(0, "इस फ़ोन में आवाज़ पहचान नहीं मिली, ऐप में टाइप करो")
            return
        }
        recognizer?.destroy()
        val r = SpeechRecognizer.createSpeechRecognizer(app)
        recognizer = r
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { emit(1, "सुन रहा हूँ...") }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) {
                if (live && e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && ++errs < 4) {
                    main.postDelayed({ if (live) listen() }, 400)
                } else {
                    live = false
                    emit(0, "सुनाई नहीं दिया, ऑर्ब फिर छुओ")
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
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        r.startListening(i)
    }

    private fun msg(role: String, text: String): JSONObject =
        JSONObject().put("role", role).put("parts", JSONArray().put(JSONObject().put("text", text)))

    fun ask(text: String) {
        val k = key()
        if (k.isEmpty()) { emit(0, "पहले Saathi ऐप खोलकर कुंजी डालो"); return }
        stopAudio()
        val my = gen
        emit(2, "सोच रहा हूँ...", "तुम: " + text)
        Thread {
            val contents = JSONArray()
            for (i in 0 until history.length()) contents.put(history.get(i))
            contents.put(msg("user", text))
            var fin = ""
            var err: String? = null
            var step = 0
            while (step < 12) {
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
                try { Thread.sleep(600) } catch (e: Exception) {}
            }
            if (fin.isEmpty() && err == null) fin = if (step >= 12) "काम पूरा नहीं हो पाया।" else "ठीक है, हो गया।"
            main.post { if (my == gen) done(text, fin, err) }
        }.start()
    }

    private fun done(q: String, fin: String, err: String?) {
        if (err != null) {
            live = false
            emit(0, if (err == "key") "कुंजी सही नहीं लग रही। Saathi ऐप में नाम को देर तक दबाकर नई कुंजी डालो।" else err)
            return
        }
        history.put(msg("user", q))
        history.put(msg("model", fin))
        while (history.length() > 20) { history.remove(0); history.remove(0) }
        emit(mode, status, "तुम: " + q + "\n\nSaathi: " + fin)
        speak(fin)
    }

    private fun runTool(name: String, a: JSONObject): String {
        val s = SaathiService.inst
        return when (name) {
            "open_app" -> openApp(a.optString("app_name"))
            "search_web" -> view("https://www.google.com/search?q=" + Uri.encode(a.optString("query")))
            "play_youtube" -> view("https://www.youtube.com/results?search_query=" + Uri.encode(a.optString("query")))
            "dial_number" -> view("tel:" + Uri.encode(a.optString("phone")))
            "read_screen" -> if (s == null) NO_A11Y else s.readScreen()
            "tap" -> if (s == null) NO_A11Y else s.tap(a.optInt("number", -1))
            "type_text" -> if (s == null) NO_A11Y else s.typeText(a.optString("text"))
            "scroll" -> if (s == null) NO_A11Y else s.scroll(a.optString("direction") != "up")
            "press" -> if (s == null) NO_A11Y else s.press(a.optString("button"))
            else -> "ये टूल मुझे नहीं आता"
        }
    }

    private const val NO_A11Y = "फ़ोन कंट्रोल की सेवा चालू नहीं है। यूज़र को बोलो कि Settings में Accessibility में Saathi चालू करे।"

    private fun openApp(name: String): String {
        val q = name.lowercase()
        val pm = app.packageManager
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val hit = pm.queryIntentActivities(i, 0).firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
        val li = if (hit == null) null else pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
        if (li == null) return "वो ऐप नहीं मिला"
        li.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (SaathiService.inst ?: app).startActivity(li)
        try { Thread.sleep(1500) } catch (e: Exception) {}
        return "ऐप खुल गया, अब read_screen करो"
    }

    private fun view(u: String): String {
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        (SaathiService.inst ?: app).startActivity(i)
        try { Thread.sleep(1200) } catch (e: Exception) {}
        return "खुल गया"
    }

    private fun gemini(k: String, contents: JSONArray): Reply {
        val body = JSONObject()
            .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYS))))
            .put("contents", contents)
            .put("tools", TOOLS)
            .toString().toByteArray()
        for (n in 0 until 8) {
            val idx = (mi + n) % CHAT_MODELS.size
            try {
                val c = URL(BASE + CHAT_MODELS[idx] + ":generateContent?key=" + k).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                c.connectTimeout = 20000
                c.readTimeout = 60000
                c.outputStream.use { it.write(body) }
                val code = c.responseCode
                if (code == 200) {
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
                    mi = idx
                    return Reply(text.trim(), calls, content, null)
                }
                val em = try { c.errorStream.bufferedReader().readText() } catch (e: Exception) { "" }
                if (code == 403 || (code == 400 && em.contains("API key", true))) return Reply("", emptyList(), null, "key")
            } catch (e: Exception) {
            }
            try { Thread.sleep(700) } catch (e: Exception) {}
        }
        return Reply("", emptyList(), null, "अभी सर्वर पर भीड़ है, थोड़ी देर बाद कोशिश करो।")
    }

    fun speak(text: String) {
        val my = ++gen
        emit(3, "बोल रहा हूँ...")
        val k = key()
        Thread {
            val pcm = try { fetchVoice(k, text) } catch (e: Exception) { null }
            main.post {
                if (my == gen) {
                    if (pcm == null) {
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "fb" + my)
                    } else {
                        Thread { play(pcm, my) }.start()
                    }
                }
            }
        }.start()
    }

    private fun fetchVoice(k: String, text: String): ByteArray? {
        val voice = prefs().getString("voice", "Kore") ?: "Kore"
        val style = prefs().getString("style", "Say this in a warm, casual, friendly desi Hindi style, like a close friend chatting, relaxed and natural, not like a news announcer: ") ?: ""
        for (m in TTS_MODELS) {
            try {
                val c = URL(BASE + m + ":generateContent?key=" + k).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                c.connectTimeout = 20000
                c.readTimeout = 60000
                val cfg = JSONObject()
                    .put("responseModalities", JSONArray().put("AUDIO"))
                    .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                        .put("prebuiltVoiceConfig", JSONObject().put("voiceName", voice))))
                val body = JSONObject()
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", style + text)))))
                    .put("generationConfig", cfg)
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                if (c.responseCode == 200) {
                    val d = JSONObject(c.inputStream.bufferedReader().readText())
                        .getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts").getJSONObject(0)
                        .getJSONObject("inlineData").getString("data")
                    return Base64.decode(d, Base64.DEFAULT)
                }
            } catch (e: Exception) {
            }
        }
        return null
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
            emit(0, "सुन रहा हूँ...")
            main.postDelayed({ if (live) listen() }, 250)
        } else {
            emit(0, IDLE)
        }
    }
}
