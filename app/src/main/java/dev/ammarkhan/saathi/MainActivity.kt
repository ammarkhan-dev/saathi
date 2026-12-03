package dev.ammarkhan.saathi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var orb: OrbView
    private lateinit var status: TextView
    private lateinit var reply: TextView
    private lateinit var access: TextView
    private lateinit var input: EditText
    private lateinit var voiceChip: TextView
    private lateinit var langChip: TextView
    private lateinit var muteChip: TextView
    private lateinit var modeChip: TextView
    private lateinit var progressChip: TextView
    private val hook: (Int, String, String) -> Unit = { m, s, r ->
        orb.mode = m
        status.text = s
        reply.text = r
        refreshChips()
    }

    private val girls = listOf(
        "Kore" to "clear and confident",
        "Zephyr" to "bright and airy",
        "Aoede" to "calm and relaxed",
        "Leda" to "youthful",
        "Sulafat" to "warm"
    )
    private val boys = listOf(
        "Puck" to "upbeat and fun",
        "Charon" to "informative",
        "Fenrir" to "energetic",
        "Orus" to "firm and steady",
        "Achird" to "friendly"
    )
    private val langKeys = arrayOf("hinglish", "hindi", "english")
    private val langNames = arrayOf("Hinglish (default)", "Hindi", "English")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun shape(fill: Int, stroke: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(r).toFloat()
        g.setStroke(dp(1), stroke)
        return g
    }

    private fun chip(): TextView {
        val t = TextView(this)
        t.textSize = 13f
        t.setTextColor(Color.parseColor("#C7D2FE"))
        t.setPadding(dp(14), dp(8), dp(14), dp(8))
        t.background = shape(Color.parseColor("#151B3B"), Color.parseColor("#2A3166"), 20)
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#12173F"), Color.parseColor("#080B1C"), Color.parseColor("#04060F"))
        )
        root.setPadding(dp(20), dp(44), dp(20), dp(16))

        val title = TextView(this)
        title.text = "Elara"
        title.textSize = 30f
        title.typeface = Typeface.DEFAULT_BOLD
        title.letterSpacing = 0.05f
        title.setTextColor(Color.WHITE)
        title.setOnLongClickListener { askKey(); true }
        root.addView(title)

        val sub = TextView(this)
        sub.text = "Your voice co-pilot"
        sub.textSize = 13f
        sub.setTextColor(Color.parseColor("#8B9BCB"))
        root.addView(sub)

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.setPadding(0, dp(14), 0, 0)
        voiceChip = chip()
        langChip = chip()
        muteChip = chip()
        voiceChip.setOnClickListener { pickVoice() }
        langChip.setOnClickListener { pickLang() }
        muteChip.setOnClickListener { Live.toggleMute(); refreshChips() }
        val gap = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        gap.setMargins(0, 0, dp(10), 0)
        chips.addView(voiceChip, gap)
        chips.addView(langChip, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).also { it.setMargins(0, 0, dp(10), 0) })
        chips.addView(muteChip)
        root.addView(chips)
        modeChip = chip()
        modeChip.setOnClickListener { pickMode() }
        val row2 = LinearLayout(this)
        row2.setPadding(0, dp(10), 0, 0)
        row2.addView(modeChip)
        progressChip = chip()
        progressChip.text = "📈 Progress"
        progressChip.setOnClickListener { showProgress() }
        val pl = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        pl.setMargins(dp(10), 0, 0, 0)
        row2.addView(progressChip, pl)
        root.addView(row2)
        val row3 = LinearLayout(this)
        row3.setPadding(0, dp(10), 0, 0)
        val histChip = chip()
        histChip.text = "📜 History"
        histChip.setOnClickListener { showHistory() }
        val newChip = chip()
        newChip.text = "➕ New chat"
        newChip.setOnClickListener {
            if (Live.active) Live.stop()
            Brain.newChat()
        }
        row3.addView(histChip)
        val nl = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        nl.setMargins(dp(10), 0, 0, 0)
        row3.addView(newChip, nl)
        root.addView(row3)

        access = TextView(this)
        access.textSize = 12f
        access.setPadding(0, dp(10), 0, 0)
        access.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        root.addView(access)

        orb = OrbView(this)
        orb.setOnClickListener { Brain.toggle() }
        root.addView(orb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        status = TextView(this)
        status.textSize = 15f
        status.gravity = Gravity.CENTER
        status.setTextColor(Color.parseColor("#A5B4FC"))
        status.setPadding(0, 0, 0, dp(10))
        root.addView(status, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = shape(Color.parseColor("#0D1230"), Color.parseColor("#232A5C"), 18)
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        val scroll = ScrollView(this)
        reply = TextView(this)
        reply.textSize = 15f
        reply.setTextColor(Color.parseColor("#E2E8F0"))
        scroll.addView(reply)
        card.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(120)))
        val cardLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        cardLp.setMargins(0, 0, 0, dp(12))
        root.addView(card, cardLp)

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        input = EditText(this)
        input.hint = "Type a message..."
        input.setHintTextColor(Color.parseColor("#64748B"))
        input.setTextColor(Color.WHITE)
        input.textSize = 15f
        input.background = shape(Color.parseColor("#0D1230"), Color.parseColor("#2A3166"), 24)
        input.setPadding(dp(18), dp(12), dp(18), dp(12))
        row.addView(input, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val send = TextView(this)
        send.text = "Send"
        send.textSize = 15f
        send.typeface = Typeface.DEFAULT_BOLD
        send.setTextColor(Color.WHITE)
        send.setPadding(dp(22), dp(12), dp(22), dp(12))
        send.background = shape(Color.parseColor("#7C5CFF"), Color.parseColor("#7C5CFF"), 24)
        send.setOnClickListener {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                input.setText("")
                Brain.ask(t)
            }
        }
        val sendLp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        sendLp.setMargins(dp(10), 0, 0, 0)
        row.addView(send, sendLp)
        root.addView(row)

        setContentView(root)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED || checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"), 1)
        }
        if (Brain.key().isEmpty()) askKey()
    }

    override fun onResume() {
        super.onResume()
        Brain.hooks.add(hook)
        orb.mode = Brain.mode
        status.text = Brain.status
        reply.text = Brain.lastReply
        refreshChips()
        if (SaathiService.inst != null) {
            access.text = "● Phone control is on"
            access.setTextColor(Color.parseColor("#34D399"))
        } else {
            access.text = "● Phone control is off, tap to enable"
            access.setTextColor(Color.parseColor("#FBBF24"))
        }
    }

    override fun onPause() {
        Brain.hooks.remove(hook)
        super.onPause()
    }

    private fun refreshChips() {
        val v = Brain.voice()
        val g = if (girls.any { it.first == v }) "♀" else "♂"
        voiceChip.text = g + " " + v + "  ▾"
        val i = langKeys.indexOf(Brain.lang()).let { if (it < 0) 0 else it }
        modeChip.text = "🧠 " + modeName() + "  ▾"
        muteChip.text = if (Live.muted) "🔇 Muted" else "🎙 Mute"
        langChip.text = "🌐 " + langNames[i].substringBefore(" (") + "  ▾"
    }

    private fun sample(): String = when (Brain.lang()) {
        "english" -> "Hi, I am Elara. How do I sound?"
        "hindi" -> "नमस्ते, मैं Elara हूँ। मेरी आवाज़ कैसी लग रही है?"
        else -> "Hi, main Elara hoon. Meri awaaz kaisi lag rahi hai?"
    }

    private fun pickVoice() {
        val items = ArrayList<Pair<String, String>>()
        for ((n, d) in girls) items.add(n to "Girl · " + n + " - " + d)
        for ((n, d) in boys) items.add(n to "Boy · " + n + " - " + d)
        AlertDialog.Builder(this)
            .setTitle("Choose a voice")
            .setItems(items.map { it.second }.toTypedArray()) { _, i ->
                Brain.setVoice(items[i].first)
                refreshChips()
                Brain.speak(sample())
            }
            .show()
    }

    private val modeKeys = arrayOf("chat", "study", "coach", "jigri")
    private val modeNames = arrayOf("Friend chat", "Study buddy (JEE)", "English coach", "Jigri dost")

    private fun modeName(): String {
        val i = modeKeys.indexOf(Brain.persona())
        return modeNames[if (i < 0) 0 else i]
    }

    private fun pickMode() {
        AlertDialog.Builder(this)
            .setTitle("Choose a mode")
            .setItems(modeNames) { _, i ->
                Brain.setPersona(modeKeys[i])
                refreshChips()
                if (Live.active) Live.stop()
            }
            .show()
    }

    private fun showProgress() {
        AlertDialog.Builder(this)
            .setTitle("English progress")
            .setMessage(Brain.progressText())
            .setPositiveButton("OK", null)
            .setNeutralButton("Reset") { _, _ -> getSharedPreferences("saathi", MODE_PRIVATE).edit().remove("elog").apply() }
            .show()
    }

    private fun showHistory() {
        val list = Brain.chatList()
        if (list.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Chat history")
                .setMessage("No saved chats yet.").setPositiveButton("OK", null).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Chat history")
            .setItems(list.map { it.second }.toTypedArray()) { _, i -> showChat(list[i].first) }
            .setNeutralButton("Clear all") { _, _ -> Brain.clearChats() }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showChat(id: String) {
        AlertDialog.Builder(this)
            .setTitle("Chat")
            .setMessage(Brain.chatText(id))
            .setPositiveButton("Close", null)
            .setNegativeButton("Delete") { _, _ -> Brain.deleteChat(id) }
            .show()
    }

    private fun pickLang() {
        AlertDialog.Builder(this)
            .setTitle("Language")
            .setItems(langNames) { _, i ->
                Brain.setLang(langKeys[i])
                refreshChips()
            }
            .show()
    }

    private fun askKey() {
        val e = EditText(this)
        e.hint = "Paste your Gemini API key"
        AlertDialog.Builder(this)
            .setTitle("Gemini key")
            .setMessage("Your key stays only on this phone. Long-press the Elara title to change it later.")
            .setView(e)
            .setPositiveButton("Save") { _, _ -> Brain.setKey(e.text.toString().trim()) }
            .show()
    }
}
