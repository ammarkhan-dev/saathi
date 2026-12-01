package dev.ammarkhan.saathi

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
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
    private val hook: (Int, String, String) -> Unit = { m, s, r ->
        orb.mode = m
        status.text = s
        reply.text = r
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)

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
        status.textSize = 14f
        status.setTextColor(Color.parseColor("#94A3B8"))
        status.gravity = Gravity.CENTER
        root.addView(status)

        access = TextView(this)
        access.textSize = 14f
        access.setTextColor(Color.parseColor("#FBBF24"))
        access.gravity = Gravity.CENTER
        access.setPadding(0, dp(8), 0, dp(8))
        access.setOnClickListener { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
        root.addView(access)

        orb = OrbView(this)
        orb.setOnClickListener { Brain.toggle() }
        root.addView(orb, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

        val scroll = ScrollView(this)
        reply = TextView(this)
        reply.textSize = 16f
        reply.setTextColor(Color.parseColor("#E2E8F0"))
        scroll.addView(reply)
        root.addView(scroll, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(130)))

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
                Brain.ask(t)
            }
        }
        row.addView(send)
        root.addView(row)

        setContentView(root)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
        if (Brain.key().isEmpty()) askKey()
    }

    override fun onResume() {
        super.onResume()
        Brain.hooks.add(hook)
        orb.mode = Brain.mode
        status.text = Brain.status
        reply.text = Brain.lastReply
        access.text = if (SaathiService.inst != null) "✓ फ़ोन कंट्रोल चालू है" else "फ़ोन कंट्रोल बंद है, यहाँ टैप करके चालू करो"
    }

    override fun onPause() {
        Brain.hooks.remove(hook)
        super.onPause()
    }

    private fun askKey() {
        val e = EditText(this)
        e.hint = "अपनी Gemini API कुंजी यहाँ डालो"
        AlertDialog.Builder(this)
            .setTitle("Gemini कुंजी")
            .setMessage("ये कुंजी सिर्फ़ तुम्हारे फ़ोन में रहेगी। बदलने के लिए Saathi नाम को देर तक दबाओ।")
            .setView(e)
            .setPositiveButton("सेव") { _, _ -> Brain.setKey(e.text.toString().trim()) }
            .show()
    }

    private fun pickVoice() {
        val names = Brain.VOICES.map { it.first + " - " + it.second }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("आवाज़ चुनो")
            .setItems(names) { _, i ->
                Brain.setVoice(Brain.VOICES[i].first)
                Brain.speak("नमस्ते भाई, मेरी आवाज़ कैसी लग रही है?")
            }
            .show()
    }
}
