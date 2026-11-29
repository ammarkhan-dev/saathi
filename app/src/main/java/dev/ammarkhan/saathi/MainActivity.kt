package dev.ammarkhan.saathi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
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

private const val SYS = "तुम Saathi हो, एक दोस्त जैसा हिंदी असिस्टेंट। छोटे, बोलचाल वाले जवाब दो, 2-3 वाक्य से ज़्यादा नहीं।"

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var orb: OrbView
    private lateinit var status: TextView
    private lateinit var reply: TextView
    private lateinit var input: EditText
    private var tts: TextToSpeech? = null
    private var recognizer: SpeechRecognizer? = null
    private val history = JSONArray()
    private val main = Handler(Looper.getMainLooper())

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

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
        title.setOnLongClickListener { askKey(); true }
        root.addView(title)

        status = TextView(this)
        status.text = "ऑर्ब को छूकर बोलो"
        status.textSize = 14f
        status.setTextColor(Color.parseColor("#94A3B8"))
        status.gravity = Gravity.CENTER
        root.addView(status)

        orb = OrbView(this)
        orb.setOnClickListener { listen() }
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

    private fun key(): String = getSharedPreferences("saathi", MODE_PRIVATE).getString("key", "") ?: ""

    private fun askKey() {
        val e = EditText(this)
        e.hint = "अपनी Gemini API कुंजी यहाँ डालो"
        AlertDialog.Builder(this)
            .setTitle("Gemini कुंजी")
            .setMessage("ये कुंजी सिर्फ़ तुम्हारे फ़ोन में रहेगी। बाद में बदलने के लिए Saathi नाम को देर तक दबाओ।")
            .setView(e)
            .setPositiveButton("सेव") { _, _ ->
                getSharedPreferences("saathi", MODE_PRIVATE).edit()
                    .putString("key", e.text.toString().trim()).apply()
            }
            .show()
    }

    override fun onInit(s: Int) {
        if (s == TextToSpeech.SUCCESS) {
            tts?.language = Locale("hi", "IN")
            tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(id: String?) {}
                override fun onDone(id: String?) {
                    main.post { orb.mode = 0; status.text = "ऑर्ब को छूकर बोलो" }
                }
                @Deprecated("deprecated")
                override fun onError(id: String?) {
                    main.post { orb.mode = 0 }
                }
            })
        }
    }

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.text = "इस फ़ोन में आवाज़ पहचान नहीं मिली, नीचे टाइप करो"
            return
        }
        tts?.stop()
        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(p: Bundle?) { orb.mode = 1; status.text = "सुन रहा हूँ..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(v: Float) {}
            override fun onBufferReceived(b: ByteArray?) {}
            override fun onEndOfSpeech() {}
            override fun onError(e: Int) { orb.mode = 0; status.text = "सुनाई नहीं दिया, ऑर्ब फिर छुओ" }
            override fun onResults(r: Bundle?) {
                val t = r?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                if (t.isNullOrEmpty()) { orb.mode = 0; status.text = "सुनाई नहीं दिया, ऑर्ब फिर छुओ" } else ask(t)
            }
            override fun onPartialResults(p: Bundle?) {}
            override fun onEvent(t: Int, p: Bundle?) {}
        })
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
        recognizer?.startListening(i)
    }

    override fun onRequestPermissionsResult(code: Int, perms: Array<out String>, res: IntArray) {
        super.onRequestPermissionsResult(code, perms, res)
        if (res.isNotEmpty() && res[0] == PackageManager.PERMISSION_GRANTED) listen()
    }

    private fun ask(text: String) {
        val k = key()
        if (k.isEmpty()) { askKey(); return }
        reply.text = "तुम: $text"
        orb.mode = 2
        status.text = "सोच रहा हूँ..."
        history.put(JSONObject().put("role", "user").put("parts", JSONArray().put(JSONObject().put("text", text))))
        Thread {
            var ans = "अभी सर्वर पर भीड़ है, थोड़ी देर बाद कोशिश करो।"
            for (n in 0 until 5) {
                try {
                    val u = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash:generateContent?key=$k")
                    val c = u.openConnection() as HttpURLConnection
                    c.requestMethod = "POST"
                    c.setRequestProperty("Content-Type", "application/json")
                    c.doOutput = true
                    c.connectTimeout = 20000
                    c.readTimeout = 60000
                    val body = JSONObject()
                        .put("system_instruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", SYS))))
                        .put("contents", history)
                    c.outputStream.use { it.write(body.toString().toByteArray()) }
                    val code = c.responseCode
                    if (code == 200) {
                        val r = c.inputStream.bufferedReader().readText()
                        ans = JSONObject(r).getJSONArray("candidates").getJSONObject(0)
                            .getJSONObject("content").getJSONArray("parts").getJSONObject(0).getString("text")
                        history.put(JSONObject().put("role", "model").put("parts", JSONArray().put(JSONObject().put("text", ans))))
                        break
                    } else if (code == 400 || code == 403) {
                        ans = "कुंजी सही नहीं लग रही। Saathi नाम को देर तक दबाकर नई कुंजी डालो।"
                        break
                    }
                } catch (e: Exception) {
                }
                Thread.sleep(3000)
            }
            main.post { show(ans) }
        }.start()
    }

    private fun show(ans: String) {
        reply.text = reply.text.toString() + "\n\nSaathi: " + ans
        orb.mode = 3
        status.text = "बोल रहा हूँ..."
        tts?.speak(ans, TextToSpeech.QUEUE_FLUSH, null, "u1")
    }

    override fun onDestroy() {
        tts?.shutdown()
        recognizer?.destroy()
        super.onDestroy()
    }
}
