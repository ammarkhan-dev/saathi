package dev.ammarkhan.saathi

import android.annotation.SuppressLint
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.os.Handler
import android.os.Looper
import android.util.Base64
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

object Live {
    // true = speaker mode: mic pauses while Elara talks (no echo). false = earphones: you can interrupt her.
    private const val ECHO_GUARD = false
    private val MODELS = listOf("gemini-3.8-live", "gemini-2.5-flash-native-audio-latest")
    private val main = Handler(Looper.getMainLooper())
    private val client = OkHttpClient.Builder().pingInterval(20, TimeUnit.SECONDS).build()
    private var ws: WebSocket? = null
    private var rec: AudioRecord? = null
    private var track: AudioTrack? = null
    private val q = LinkedBlockingQueue<ByteArray>()
    @Volatile var active = false
    @Volatile private var pending: String? = null
    @Volatile private var pendingImg: Pair<String, String>? = null
    @Volatile var muted = false
    @Volatile var level = 0f

    fun toggleMute() {
        if (!active) return
        muted = !muted
        ui(if (muted) 0 else 1, if (muted) "Muted - tap Mute to resume" else "Listening...")
    }
    @Volatile private var ready = false
    @Volatile private var session = 0
    @Volatile private var speakingUntil = 0L
    private var modelIdx = 0
    private var uText = ""
    private var bText = ""

    private fun ui(m: Int, s: String, r: String? = null) { main.post { Brain.emit(m, s, r) } }
    private fun transcript(): String = "You: " + uText + "\n\nElara: " + bText

    fun toggle() { if (active) stop() else start() }

    fun start(first: String? = null) {
        pending = first
        val k = Brain.key()
        if (k.isEmpty()) { ui(0, "Open Elara once and add your Gemini key"); return }
        if (!Brain.hasMic()) { ui(0, "Open Elara once and allow the microphone"); return }
        Brain.stopLive()
        active = true
        Brain.audioMode(true)
        Brain.keepAlive(true)
        modelIdx = 0
        connect(k)
    }

    fun stop() {
        active = false
        teardown()
        ui(0, "Tap the orb and start talking")
    }

    private fun teardown() {
        Brain.audioMode(false)
        Brain.keepAlive(false)
        session++
        ready = false
        try { ws?.close(1000, null) } catch (e: Exception) {}
        ws = null
        stopMic()
        stopPlayer()
    }

    private fun connect(k: String) {
        try { ws?.cancel() } catch (e: Exception) {}
        val my = ++session
        ready = false
        uText = ""
        bText = ""
        muted = false
        ui(2, "Connecting...")
        val url = "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent?key=" + k
        ws = client.newWebSocket(Request.Builder().url(url).build(), object : WebSocketListener() {
            override fun onOpen(w: WebSocket, r: Response) { if (my == session) w.send(setup().toString()) }
            override fun onMessage(w: WebSocket, text: String) { if (my == session) handle(text) }
            override fun onMessage(w: WebSocket, bytes: ByteString) { if (my == session) handle(bytes.utf8()) }
            override fun onClosing(w: WebSocket, code: Int, reason: String) { w.close(1000, null) }
            override fun onFailure(w: WebSocket, t: Throwable, r: Response?) {
                if (my == session) failed(k, "connection: " + (t.message ?: "error"))
            }
            override fun onClosed(w: WebSocket, code: Int, reason: String) {
                if (my == session) failed(k, "closed " + code + " " + reason)
            }
        })
    }

    private fun failed(k: String, why: String) {
        if (!active) return
        if (!ready && modelIdx < MODELS.size - 1) {
            modelIdx++
            main.post { if (active) connect(k) }
            return
        }
        active = false
        teardown()
        ui(0, "Live ended: " + why.take(90).replace(k, "KEY") + ". Tap the orb to retry")
    }

    private fun setup(): JSONObject {
        val sys = Brain.SYS + Brain.langBlock() + Brain.memoryBlock()
        val gen = JSONObject()
            .put("responseModalities", JSONArray().put("AUDIO"))
            .put("speechConfig", JSONObject().put("voiceConfig", JSONObject()
                .put("prebuiltVoiceConfig", JSONObject().put("voiceName", Brain.voice()))))
        val s = JSONObject()
            .put("model", "models/" + MODELS[modelIdx])
            .put("generationConfig", gen)
            .put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", sys))))
            .put("tools", Brain.TOOLS)
            .put("inputAudioTranscription", JSONObject())
            .put("outputAudioTranscription", JSONObject())
            .put("realtimeInputConfig", JSONObject().put("automaticActivityDetection", JSONObject().put("startOfSpeechSensitivity", "START_SENSITIVITY_LOW")))
        return JSONObject().put("setup", s)
    }

    fun sendImage(b64: String, q: String) {
        if (active && ready) {
            doSendImage(b64, q)
        } else {
            pendingImg = Pair(b64, q)
            if (!active) start()
        }
    }

    private fun doSendImage(b64: String, q: String) {
        ws?.send(JSONObject().put("realtimeInput", JSONObject().put("video",
            JSONObject().put("data", b64).put("mimeType", "image/jpeg"))).toString())
        ws?.send(JSONObject().put("realtimeInput", JSONObject().put("text", "I just showed you a photo. " + q)).toString())
        uText = q
        bText = ""
        ui(2, "Looking...", transcript())
    }

    private fun calcLevel(b: ByteArray): Float {
        var sum = 0.0
        var n = 0
        var i = 0
        while (i + 1 < b.size) {
            val v = ((b[i + 1].toInt() shl 8) or (b[i].toInt() and 0xFF)).toShort().toInt()
            sum += (v * v).toDouble()
            n++
            i += 16
        }
        if (n == 0) return 0f
        val rms = Math.sqrt(sum / n) / 32768.0
        return (rms * 5).coerceAtMost(1.0).toFloat()
    }

    fun sendFrame(b64: String): Boolean {
        if (!active || !ready) return false
        ws?.send(JSONObject().put("realtimeInput", JSONObject().put("video",
            JSONObject().put("data", b64).put("mimeType", "image/jpeg"))).toString())
        return true
    }

    fun sendText(t: String) {
        ws?.send(JSONObject().put("realtimeInput", JSONObject().put("text", t)).toString())
        uText = t
        bText = ""
        ui(2, "Thinking...", transcript())
    }

    private fun handle(raw: String) {
        val d = try { JSONObject(raw) } catch (e: Exception) { return }
        if (d.has("setupComplete")) {
            ready = true
            startPlayer()
            startMic()
            ui(1, "Listening...")
            pending?.let { pending = null; sendText(it) }
            pendingImg?.let { pendingImg = null; doSendImage(it.first, it.second) }
            return
        }
        val sc = d.optJSONObject("serverContent")
        if (sc != null) {
            if (sc.optBoolean("interrupted")) {
                q.clear()
                flushPlayer()
                ui(1, "Listening...")
            }
            val parts = sc.optJSONObject("modelTurn")?.optJSONArray("parts")
            if (parts != null) {
                for (i in 0 until parts.length()) {
                    val b64 = parts.optJSONObject(i)?.optJSONObject("inlineData")?.optString("data") ?: ""
                    if (b64.isNotEmpty()) {
                        val pcm = Base64.decode(b64, Base64.DEFAULT)
                        speakingUntil = maxOf(System.currentTimeMillis(), speakingUntil) + pcm.size / 48
                        q.put(pcm)
                        ui(3, "Speaking...")
                    }
                }
            }
            val inT = sc.optJSONObject("inputTranscription")?.optString("text") ?: ""
            if (inT.isNotEmpty()) {
                if (bText.isNotEmpty()) { uText = ""; bText = "" }
                uText += inT
                ui(1, "Listening...", transcript())
            }
            val outT = sc.optJSONObject("outputTranscription")?.optString("text") ?: ""
            if (outT.isNotEmpty()) {
                bText += outT
                ui(3, "Speaking...", transcript())
            }
            if (sc.optBoolean("turnComplete")) {
                ui(1, "Listening...", transcript())
                if (uText.isNotBlank() || bText.isNotBlank()) {
                    val u = uText
                    val b = bText
                    uText = ""
                    bText = ""
                    main.post { Brain.saveTurn(u, b) }
                }
            }
        }
        val calls = d.optJSONObject("toolCall")?.optJSONArray("functionCalls")
        if (calls != null) {
            ui(2, "Working on it...")
            Thread {
                val arr = JSONArray()
                for (i in 0 until calls.length()) {
                    val c = calls.getJSONObject(i)
                    val name = c.optString("name")
                    val args = c.optJSONObject("args") ?: JSONObject()
                    val res = try { Brain.runTool(name, args) } catch (e: Exception) { "error: " + e.message }
                    arr.put(JSONObject().put("id", c.optString("id")).put("name", name)
                        .put("response", JSONObject().put("result", res)))
                }
                ws?.send(JSONObject().put("toolResponse", JSONObject().put("functionResponses", arr)).toString())
            }.start()
        }
    }

    private fun startPlayer() {
        val min = AudioTrack.getMinBufferSize(24000, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val t = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(24000)
                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
            .setBufferSizeInBytes(min * 4)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        track = t
        t.play()
        val my = session
        Thread {
            while (my == session) {
                val b = q.poll(200, TimeUnit.MILLISECONDS)
                if (b == null) { level = 0f; continue }
                level = calcLevel(b)
                try { t.write(b, 0, b.size) } catch (e: Exception) {}
            }
        }.start()
    }

    private fun flushPlayer() {
        try { track?.pause(); track?.flush(); track?.play() } catch (e: Exception) {}
        speakingUntil = 0L
    }

    private fun stopPlayer() {
        q.clear()
        try { track?.stop(); track?.release() } catch (e: Exception) {}
        track = null
    }

    @SuppressLint("MissingPermission")
    private fun startMic() {
        val min = AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, 16000,
            AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 6400))
        rec = r
        try {
            if (AcousticEchoCanceler.isAvailable()) AcousticEchoCanceler.create(r.audioSessionId)?.setEnabled(true)
        } catch (e: Exception) {}
        r.startRecording()
        val my = session
        Thread {
            val buf = ByteArray(3200)
            while (my == session) {
                val n = r.read(buf, 0, buf.size)
                if (n < 0) break
                if (n == 0) continue
                if (muted) continue
                if (ECHO_GUARD && System.currentTimeMillis() < speakingUntil + 350) continue
                val b64 = Base64.encodeToString(buf, 0, n, Base64.NO_WRAP)
                val m = JSONObject().put("realtimeInput", JSONObject().put("audio",
                    JSONObject().put("data", b64).put("mimeType", "audio/pcm;rate=16000")))
                ws?.send(m.toString())
            }
        }.start()
    }

    private fun stopMic() {
        try { rec?.stop(); rec?.release() } catch (e: Exception) {}
        rec = null
    }
}
