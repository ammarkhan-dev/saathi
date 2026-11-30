package dev.ammarkhan.saathi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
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
import android.view.Gravity
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

private const val BASE = "https://generativelanguage.googleapis.com/v1beta/models/"
private val CHAT_MODELS = listOf("gemini-3.5-flash", "gemini-3.5-flash-lite", "gemini-2.5-flash", "gemini-flash-latest")
private val TTS_MODELS = listOf("gemini-3.8-flash-tts", "gemini-2.5-flash-preview-tts")
private val VOICES = listOf(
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

private const val SYS = "तुम Saathi हो, एक दोस्त जैसा हिंदी असिस्टेंट। तुम इस फ़ोन को चला सकते हो: ऐप खोलना, गूगल या YouTube पर खोजना, WhatsApp संदेश तैयार करना, नंबर डायल करना। जब यूज़र ऐसा कुछ कहे, तो सही फ़ंक्शन बुलाओ और एक छोटी पुष्टि बोलो। बाकी बातों पर 1-2 छोटे वाक्य में बोलचाल की हिंदी में जवाब दो। कभी markdown, तारे या इमोजी मत लिखो, क्योंकि तुम्हारा जवाब बोलकर सुनाया जाता है।"

private val TOOLS = JSONArray("""[{"functionDeclarations":[
{"name":"open_app","description":"फ़ोन में कोई ऐप खोलो। app_name अंग्रेज़ी में दो, जैसे WhatsApp, YouTube, Instagram, Camera, Chrome","parameters":{"type":"OBJECT","properties":{"app_name":{"type":"STRING"}},"required":["app_name"]}},
{"name":"search_web","description":"गूगल पर कुछ खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"play_youtube","description":"YouTube पर गाना या वीडियो खोजो","parameters":{"type":"OBJECT","properties":{"query":{"type":"STRING"}},"required":["query"]}},
{"name":"whatsapp_message","description":"किसी नंबर पर WhatsApp संदेश तैयार करो। phone देश कोड के साथ बिना प्लस के, जैसे 919876543210","parameters":{"type":"OBJECT","properties":{"phone":{"type":"STRING"},"message":{"type":"STRING"}},"required":["phone","message"]}},
{"name":"dial_number","description":"फ़ोन का डायलर खोलकर नंबर लगाओ","parameters":{"type":"OBJECT","properties":{"phone":{"type":"STRING"}},"required":["phone"]}}
]}]""")

private class Reply(val text: String, val calls: List<Pair<String, JSONObject>>, val err: String?)

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var orb: OrbView
    private lateinit var status: TextView
    private lateinit var reply: TextView
    private lateinit var input: EditText
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private var track: AudioTrack? = null
    private val history = JSONArray()
    private val main = Handler(Looper.getMainLooper())
    private var live = false
    private var gen = 0
    private var errs = 0

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun prefs() = getSharedPreferences("saathi", MODE_PRIVATE)
    private fun key(): String = prefs().getString("key", "") ?: ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(Color.parseColor("#0B1020"))
        root.setPadding(dp(20), dp(48), dp(20), dp(16))

        val title = TextView(this)
        title.text = "Saathi"
        title.textSize = 26f
        title.typeface = Typeface.DEFAULT_BOLD
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER
        title.setOnClickListener { pickVoice() }
        title.setOnLongClickListener { askKey(); true }
        root.addView(title)

        status = TextView(this)
        status.text = "ऑर्ब छुओ, फिर बस बोलते रहो"
        status.textSize = 14f
        status.setTextColor(Color.parseColor("#94A3B8"))
        status.gravity = Gravity.CENTER
        root.addView(status)

        orb = OrbView(this)
        orb.setOnClickListener { if (live) stopLive() else startLive() }
        root.addView(orb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val scroll = ScrollView(this)
        reply = TextView(this)
        reply.textSize = 16f
        reply.setTextColor(Color.parseColor("#E2E8F0"))
        scroll.addView(reply)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(150)))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        input = EditText(this)
        input.hint = "यहाँ लिखो..."
        input.setHintTextColor(Color.parseColor("#64748B"))
        input.setTextColor(Color.WHITE)
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val send = Button(this)
        send.text = "भेजो"
        send.setOnClickListener {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                input.setText("")
                ask(t)
            }
        }
        row.addView(send)
        root.addView(row)

        setContentView(root)
        if (key().isEmpty()) askKey()
    }

    private fun askKey() {
        val e = EditText(this)
        e.hint = "अपनी Gemini API कुंजी यहाँ डालो"
        AlertDialog.Builder(this)
            .setTitle("Gemini कुंजी")
            .setMessage("ये कुंजी सिर्फ़ तुम्हारे फ़ोन में रहेगी। बदलने के लिए Saathi नाम को देर तक दबाओ।")
            .setView(e)
            .setPositiveButton("सेव") { _, _ ->
                prefs().edit().putString("key", e.text.toString().trim()).apply()
            }
            .show()
    }

    private fun pickVoice() {
        val names = VOICES.map { it.first + " - " + it.second }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("आवाज़ चुनो")
            .setItems(names) { _, i ->
                prefs().edit().putString("voice", VOICES[i].first).apply()
                speak("नमस्ते भाई, मेरी आवाज़ कैसी लग रही है?")
            }
            .show()
    }

    override fun onInit(s: Int) {
        if (s == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) { main.post { spoken() } }
                @Deprecated("deprecated")
                override fun onError(id: String?) { main.post { spoken() } }
            })
        }
    }

    private fun startLive() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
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

    private fun stopLive() {
        live = false
        stopAudio()
        recognizer?.destroy()
        recognizer = null
        orb.mode = 0
        status.text = "ऑर्ब छुओ, फिर बस बोलते रहो"
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) startLive()
    }

    private fun listen() {
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            live = false
            status.text = "इस फ़ोन में आवाज़ पहचान नहीं मिली, नीचे टाइप करो"
            return
        }
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { orb.mode = 1; status.text = "सुन रहा हूँ..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) {
                orb.mode = 0
                if (live && e != SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS && ++errs < 4) {
                    main.postDelayed({ if (live) listen() }, 400)
                } else {
                    live = false
                    status.text = "सुनाई नहीं दिया, ऑर्ब फिर छुओ"
                }
            }
            override fun onResults(r: Bundle?) {
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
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
        recognizer?.startListening(i)
    }

    private fun ask(text: String) {
        val k = key()
        if (k.isEmpty()) { askKey(); return }
        stopAudio()
        val my = gen
        reply.text = "तुम: $text"
        orb.mode = 2
        status.text = "सोच रहा हूँ..."
        history.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        while (history.length() > 20) { history.remove(0); history.remove(0) }
        Thread {
            val r = gemini(k)
            main.post { if (my == gen) onReply(text, r) }
        }.start()
    }

    private fun onReply(q: String, r: Reply) {
        if (r.err != null) {
            history.remove(history.length() - 1)
            live = false
            orb.mode = 0
            status.text = if (r.err == "key") "कुंजी सही नहीं लग रही। Saathi नाम को देर तक दबाकर नई कुंजी डालो।" else r.err
            return
        }
        var out = r.text
        var launched = false
        for ((n, a) in r.calls) {
            val bad = act(n, a)
            if (bad == null) launched = true else out = (out + " " + bad).trim()
        }
        if (out.isEmpty()) out = "ठीक है, हो गया।"
        history.put(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", out))))
        reply.text = "तुम: $q\n\nSaathi: $out"
        if (launched) live = false
        speak(out)
    }

    private fun act(name: String, a: JSONObject): String? {
        return try {
            when (name) {
                "open_app" -> {
                    val q = a.optString("app_name").lowercase()
                    val pm = packageManager
                    val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    val hit = pm.queryIntentActivities(i, 0).firstOrNull { it.loadLabel(pm).toString().lowercase().contains(q) }
                    val li = if (hit == null) null else pm.getLaunchIntentForPackage(hit.activityInfo.packageName)
                    if (li == null) "वो ऐप मुझे नहीं मिला।" else { startActivity(li); null }
                }
                "search_web" -> { view("https://www.google.com/search?q=" + Uri.encode(a.optString("query"))); null }
                "play_youtube" -> { view("https://www.youtube.com/results?search_query=" + Uri.encode(a.optString("query"))); null }
                "whatsapp_message" -> {
                    val p = a.optString("phone").filter { it.isDigit() }
                    view("https://wa.me/" + p + "?text=" + Uri.encode(a.optString("message")))
                    null
                }
                "dial_number" -> { view("tel:" + Uri.encode(a.optString("phone"))); null }
                else -> "ये काम मुझे अभी नहीं आता।"
            }
        } catch (e: Exception) {
            "ये नहीं हो पाया।"
        }
    }

    private fun view(u: String) {
        startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)))
    }

    private fun gemini(k: String): Reply {
        for (n in 0 until 8) {
            try {
                val c = URL(BASE + CHAT_MODELS[n % CHAT_MODELS.size] + ":generateContent?key=" + k).openConnection() as HttpURLConnection
                c.requestMethod = "POST"
                c.setRequestProperty("Content-Type", "application/json")
                c.doOutput = true
                c.connectTimeout = 20000
                c.readTimeout = 60000
                val body = JSONObject()
                    .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYS))))
                    .put("contents", history)
                    .put("tools", TOOLS)
                c.outputStream.use { it.write(body.toString().toByteArray()) }
                val code = c.responseCode
                if (code == 200) {
                    val parts = JSONObject(c.inputStream.bufferedReader().readText())
                        .getJSONArray("candidates").getJSONObject(0)
                        .getJSONObject("content").getJSONArray("parts")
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
                    return Reply(text.trim(), calls, null)
                }
                if (code == 400 || code == 403) return Reply("", emptyList(), "key")
            } catch (e: Exception) {
            }
            Thread.sleep(800)
        }
        return Reply("", emptyList(), "अभी सर्वर पर भीड़ है, थोड़ी देर बाद कोशिश करो।")
    }

    private fun speak(text: String) {
        val my = ++gen
        orb.mode = 3
        status.text = "बोल रहा हूँ..."
        val k = key()
        Thread {
            val pcm = try { fetchVoice(k, text) } catch (e: Exception) { null }
            main.post {
                if (my == gen) {
                    if (pcm == null) {
                        tts?.speak(text, TextToSpeech.QUEUE_FLUSH, null, "u1")
                    } else {
                        Thread { play(pcm, my) }.start()
                    }
                }
            }
        }.start()
    }

    private fun fetchVoice(k: String, text: String): ByteArray? {
        val voice = prefs().getString("voice", "Kore") ?: "Kore"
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
                    .put("contents", JSONArray().put(JSONObject().put("parts", JSONArray().put(JSONObject().put("text", text)))))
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
        orb.mode = 0
        if (live) {
            main.postDelayed({ if (live) listen() }, 250)
        } else {
            status.text = "ऑर्ब छुओ, फिर बस बोलते रहो"
        }
    }

    override fun onDestroy() {
        live = false
        tts?.shutdown()
        recognizer?.destroy()
        super.onDestroy()
    }
}
