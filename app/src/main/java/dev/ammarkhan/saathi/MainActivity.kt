package dev.ammarkhan.saathi

import android.Manifest
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {
    private lateinit var avatar: ImageView
    private lateinit var orb: OrbView
    private lateinit var subtitle: TextView
    private lateinit var netPill: TextView
    private lateinit var muteChip: TextView
    private lateinit var statusText: TextView
    private lateinit var bubbles: LinearLayout
    private lateinit var userBubble: TextView
    private lateinit var elaraBubble: TextView
    private lateinit var input: EditText
    private lateinit var micBtn: TextView
    private val main = Handler(Looper.getMainLooper())
    private var breath: ValueAnimator? = null
    private lateinit var glow: View
    private var curMode = 0
    private var smooth = 0f

    private val fade = Runnable {
        bubbles.animate().alpha(0f).translationY(-dp(40).toFloat()).setDuration(700).start()
    }

    private val hook: (Int, String, String) -> Unit = { m, s, r ->
        orb.mode = m
        curMode = m
        setGlowColor(m)
        statusText.text = s
        statusText.setTextColor(when (m) {
            1 -> Color.parseColor("#22D3EE")
            2 -> Color.parseColor("#F59E0B")
            3 -> Color.parseColor("#A78BFA")
            else -> Color.parseColor("#94A3B8")
        })
        showChat(r)
        refreshTop()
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
    private val modeKeys = arrayOf("chat", "study", "coach", "jigri")
    private val modeNames = arrayOf("Friend chat", "Study buddy (JEE)", "English coach", "Jigri dost")

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun glass(fill: Int, stroke: Int, r: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(r).toFloat()
        g.setStroke(dp(1), stroke)
        return g
    }

    private fun pill(): TextView {
        val t = TextView(this)
        t.textSize = 12f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(Color.WHITE)
        t.setPadding(dp(12), dp(6), dp(12), dp(6))
        t.background = glass(Color.parseColor("#88101535"), Color.parseColor("#44FFFFFF"), 16)
        return t
    }

    private fun roundBtn(label: String, size: Int, click: () -> Unit): TextView {
        val t = TextView(this)
        t.text = label
        t.textSize = 20f
        t.gravity = Gravity.CENTER
        t.setTextColor(Color.WHITE)
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(Color.parseColor("#88101535"))
        g.setStroke(dp(1), Color.parseColor("#44FFFFFF"))
        t.background = g
        t.setOnClickListener { click() }
        t.layoutParams = LinearLayout.LayoutParams(dp(size), dp(size))
        return t
    }

    private fun bubble(fill: Int, stroke: Int): TextView {
        val t = TextView(this)
        t.textSize = 16f
        t.typeface = Typeface.DEFAULT_BOLD
        t.setTextColor(Color.WHITE)
        t.maxLines = 7
        t.ellipsize = android.text.TextUtils.TruncateAt.END
        t.maxWidth = (resources.displayMetrics.widthPixels * 0.82).toInt()
        t.setPadding(dp(16), dp(12), dp(16), dp(12))
        t.background = glass(fill, stroke, 20)
        return t
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Brain.init(this)
        val sh = resources.displayMetrics.heightPixels
        val mp = FrameLayout.LayoutParams.MATCH_PARENT
        val wc = FrameLayout.LayoutParams.WRAP_CONTENT

        val root = FrameLayout(this)
        root.setBackgroundColor(Color.parseColor("#04060F"))

        avatar = ImageView(this)
        avatar.scaleType = ImageView.ScaleType.CENTER_CROP
        root.addView(avatar, FrameLayout.LayoutParams(mp, (sh * 0.72).toInt(), Gravity.TOP))

        orb = OrbView(this)
        val olp = FrameLayout.LayoutParams(mp, (sh * 0.5).toInt(), Gravity.TOP)
        olp.topMargin = dp(60)
        root.addView(orb, olp)

        val scrim = View(this)
        scrim.background = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(Color.parseColor("#66000000"), Color.parseColor("#00000000"),
                Color.parseColor("#EE04060F"), Color.parseColor("#FF04060F"))
        )
        root.addView(scrim, FrameLayout.LayoutParams(mp, mp))
        glow = View(this)
        val gd = GradientDrawable()
        gd.setColor(Color.TRANSPARENT)
        gd.cornerRadius = dp(34).toFloat()
        gd.setStroke(dp(3), Color.parseColor("#A78BFA"))
        glow.background = gd
        glow.alpha = 0f
        root.addView(glow, FrameLayout.LayoutParams(mp, mp))
        avatar.post {
            avatar.pivotX = avatar.width / 2f
            avatar.pivotY = avatar.height * 0.35f
        }

        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.setPadding(dp(18), dp(40), dp(18), 0)
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        val title = TextView(this)
        title.text = "Elara"
        title.textSize = 28f
        title.typeface = Typeface.DEFAULT_BOLD
        title.letterSpacing = 0.05f
        title.setTextColor(Color.WHITE)
        title.setShadowLayer(8f, 0f, 2f, Color.BLACK)
        subtitle = TextView(this)
        subtitle.textSize = 13f
        subtitle.setTextColor(Color.parseColor("#C7D2FE"))
        subtitle.setShadowLayer(6f, 0f, 1f, Color.BLACK)
        val pills = LinearLayout(this)
        pills.orientation = LinearLayout.HORIZONTAL
        pills.setPadding(0, dp(8), 0, 0)
        netPill = pill()
        muteChip = pill()
        muteChip.setOnClickListener { Live.toggleMute(); refreshTop() }
        val pg = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        pg.setMargins(0, 0, dp(8), 0)
        pills.addView(netPill, pg)
        pills.addView(muteChip)
        left.addView(title)
        left.addView(subtitle)
        left.addView(pills)
        top.addView(left, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        val b1 = roundBtn("✨", 46) { showFeatures() }
        val b2 = roundBtn("⚙", 46) { showSettings() }
        (b2.layoutParams as LinearLayout.LayoutParams).setMargins(dp(10), 0, 0, 0)
        top.addView(b1)
        top.addView(b2)
        root.addView(top, FrameLayout.LayoutParams(mp, wc, Gravity.TOP))

        val bottom = LinearLayout(this)
        bottom.orientation = LinearLayout.VERTICAL
        bottom.setPadding(dp(16), 0, dp(16), dp(16))

        statusText = TextView(this)
        statusText.textSize = 14f
        statusText.typeface = Typeface.DEFAULT_BOLD
        statusText.gravity = Gravity.CENTER
        statusText.setTextColor(Color.parseColor("#94A3B8"))
        statusText.text = "Tap the mic and start talking"
        statusText.setPadding(0, 0, 0, dp(10))
        bottom.addView(statusText, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        bubbles = LinearLayout(this)
        bubbles.orientation = LinearLayout.VERTICAL
        bubbles.alpha = 0f
        userBubble = bubble(Color.parseColor("#CC5B3FE0"), Color.parseColor("#667C5CFF"))
        elaraBubble = bubble(Color.parseColor("#CC0D1230"), Color.parseColor("#66A78BFA"))
        val ul = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        ul.gravity = Gravity.END
        ul.setMargins(0, 0, 0, dp(8))
        val el = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        el.gravity = Gravity.START
        el.setMargins(0, 0, 0, dp(12))
        bubbles.addView(userBubble, ul)
        bubbles.addView(elaraBubble, el)
        bottom.addView(bubbles, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        micBtn = TextView(this)
        micBtn.textSize = 26f
        micBtn.gravity = Gravity.CENTER
        micBtn.setTextColor(Color.WHITE)
        val mg = GradientDrawable(GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#7C5CFF"), Color.parseColor("#22D3EE")))
        mg.shape = GradientDrawable.OVAL
        micBtn.background = mg
        micBtn.setOnClickListener { Brain.toggle() }
        row.addView(micBtn, LinearLayout.LayoutParams(dp(62), dp(62)))
        val cam = roundBtn("📷", 48) { showCamera() }
        val cl = LinearLayout.LayoutParams(dp(48), dp(48))
        cl.setMargins(dp(10), 0, 0, 0)
        cam.layoutParams = cl
        row.addView(cam)
        input = EditText(this)
        input.hint = "Type a message..."
        input.setHintTextColor(Color.parseColor("#64748B"))
        input.setTextColor(Color.WHITE)
        input.textSize = 15f
        input.background = glass(Color.parseColor("#CC0D1230"), Color.parseColor("#442A3166"), 26)
        input.setPadding(dp(18), dp(13), dp(18), dp(13))
        val il = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        il.setMargins(dp(10), 0, dp(10), 0)
        row.addView(input, il)
        val send = roundBtn("➤", 48) {
            val t = input.text.toString().trim()
            if (t.isNotEmpty()) {
                input.setText("")
                Brain.ask(t)
            }
        }
        row.addView(send)
        bottom.addView(row)
        root.addView(bottom, FrameLayout.LayoutParams(mp, wc, Gravity.BOTTOM))

        setContentView(root)

        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, "android.permission.POST_NOTIFICATIONS"), 1)
        }
        loadAvatar()
        if (Brain.key().isEmpty()) askKey()
    }

    override fun onResume() {
        super.onResume()
        Brain.hooks.add(hook)
        orb.mode = Brain.mode
        statusText.text = Brain.status
        refreshTop()
        breath = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 3200
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            addUpdateListener {
                frame()
                
                
            }
            start()
        }
    }

    override fun onPause() {
        Brain.hooks.remove(hook)
        breath?.cancel()
        main.removeCallbacks(fade)
        super.onPause()
    }

    private fun setGlowColor(m: Int) {
        val c = when (m) {
            1 -> "#22D3EE"
            2 -> "#F59E0B"
            else -> "#A78BFA"
        }
        (glow.background as GradientDrawable).setStroke(dp(3), Color.parseColor(c))
    }

    private fun frame() {
        val t = System.currentTimeMillis() / 1000.0
        val speaking = curMode == 3
        smooth = smooth * 0.7f + (if (speaking) Live.level else 0f) * 0.3f
        val sc = 1.02f + 0.01f * Math.sin(t * 1.3).toFloat() + smooth * 0.035f
        avatar.scaleX = sc
        avatar.scaleY = sc
        avatar.rotation = (Math.sin(t * 0.7) * (if (curMode == 2) 1.4 else 0.6)).toFloat()
        avatar.translationX = (Math.sin(t * 0.5) * dp(3)).toFloat()
        val target = when (curMode) {
            1 -> 0.55f + 0.25f * Math.sin(t * 3).toFloat()
            2 -> 0.45f + 0.35f * Math.sin(t * 5).toFloat()
            3 -> 0.35f + 0.65f * smooth
            else -> 0f
        }
        glow.alpha = glow.alpha * 0.8f + target * 0.2f
    }

    private fun online(): Boolean {
        return try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager
            val n = cm.activeNetwork ?: return false
            val c = cm.getNetworkCapabilities(n) ?: return false
            c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            true
        }
    }

    private fun modeName(): String {
        val i = modeKeys.indexOf(Brain.persona())
        return modeNames[if (i < 0) 0 else i]
    }

    private fun refreshTop() {
        val on = online()
        netPill.text = if (on) "● Online" else "● Offline"
        netPill.setTextColor(Color.parseColor(if (on) "#34D399" else "#F87171"))
        subtitle.text = modeName()
        muteChip.visibility = if (Live.active) View.VISIBLE else View.GONE
        muteChip.text = if (Live.muted) "🔇 Muted" else "🎙 Mute"
        micBtn.text = if (Live.active) "⏹" else "🎙"
    }

    private fun showChat(r: String) {
        val parts = r.split("\n\nElara: ", limit = 2)
        val u = parts[0].removePrefix("You: ").trim()
        val b = if (parts.size > 1) parts[1].trim() else ""
        if (u.isEmpty() && b.isEmpty()) return
        userBubble.text = u
        userBubble.visibility = if (u.isEmpty()) View.GONE else View.VISIBLE
        elaraBubble.text = b
        elaraBubble.visibility = if (b.isEmpty()) View.GONE else View.VISIBLE
        bubbles.animate().cancel()
        bubbles.alpha = 1f
        bubbles.translationY = 0f
        main.removeCallbacks(fade)
        main.postDelayed(fade, 9000)
    }

    private fun loadAvatar() {
        val f = File(filesDir, "avatar.jpg")
        val bmp = if (f.exists()) BitmapFactory.decodeFile(f.path) else null
        if (bmp != null) {
            avatar.setImageBitmap(bmp)
            avatar.visibility = View.VISIBLE
            orb.visibility = View.GONE
        } else {
            avatar.visibility = View.GONE
            orb.visibility = View.VISIBLE
        }
    }

    private fun pickAvatar() {
        val i = Intent(Intent.ACTION_GET_CONTENT)
        i.type = "image/*"
        startActivityForResult(i, 21)
    }

    @Deprecated("deprecated")
    override fun onActivityResult(req: Int, res: Int, data: Intent?) {
        super.onActivityResult(req, res, data)
        val uri = data?.data
        val cu = camUri
        if (res == RESULT_OK && req == 31 && cu != null) { handlePhoto(cu); return }
        if (res == RESULT_OK && req == 32 && uri != null) { handlePhoto(uri); return }
        if (req == 21 && res == RESULT_OK && uri != null) {
            try {
                val o1 = BitmapFactory.Options()
                o1.inJustDecodeBounds = true
                contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o1) }
                var s = 1
                while (o1.outHeight / s > 2000 || o1.outWidth / s > 2000) s *= 2
                val o2 = BitmapFactory.Options()
                o2.inSampleSize = s
                val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
                if (bmp != null) {
                    FileOutputStream(File(filesDir, "avatar.jpg")).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
                    loadAvatar()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Could not load that photo", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var camUri: android.net.Uri? = null

    private fun showCamera() {
        AlertDialog.Builder(this)
            .setTitle("Show Elara something")
            .setItems(arrayOf("📷 Take a photo", "🖼 Choose from gallery")) { _, i ->
                if (i == 0) {
                    val v = android.content.ContentValues()
                    v.put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, "elara_" + System.currentTimeMillis() + ".jpg")
                    v.put(android.provider.MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                    val u = contentResolver.insert(android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v)
                    if (u == null) {
                        Toast.makeText(this, "Could not open the camera", Toast.LENGTH_SHORT).show()
                    } else {
                        camUri = u
                        val c = Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                        c.putExtra(android.provider.MediaStore.EXTRA_OUTPUT, u)
                        try {
                            startActivityForResult(c, 31)
                        } catch (e: Exception) {
                            Toast.makeText(this, "No camera app found", Toast.LENGTH_SHORT).show()
                        }
                    }
                } else {
                    val g = Intent(Intent.ACTION_GET_CONTENT)
                    g.type = "image/*"
                    startActivityForResult(g, 32)
                }
            }
            .show()
    }

    private fun handlePhoto(uri: android.net.Uri) {
        try {
            val o1 = BitmapFactory.Options()
            o1.inJustDecodeBounds = true
            contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o1) }
            var s = 1
            while (o1.outHeight / s > 1400 || o1.outWidth / s > 1400) s *= 2
            val o2 = BitmapFactory.Options()
            o2.inSampleSize = s
            val bmp = contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, o2) }
            if (bmp == null) {
                Toast.makeText(this, "Could not read that photo", Toast.LENGTH_SHORT).show()
                return
            }
            val rot = try {
                contentResolver.openInputStream(uri)?.use {
                    android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)
                } ?: 1
            } catch (e: Exception) { 1 }
            val deg = when (rot) { 6 -> 90f; 3 -> 180f; 8 -> 270f; else -> 0f }
            val fixed = if (deg != 0f) {
                val m = android.graphics.Matrix()
                m.postRotate(deg)
                Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
            } else bmp
            val bo = java.io.ByteArrayOutputStream()
            fixed.compress(Bitmap.CompressFormat.JPEG, 80, bo)
            val b64 = android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP)
            val e = EditText(this)
            e.setText("Ye kya hai?")
            AlertDialog.Builder(this)
                .setTitle("Ask about this photo")
                .setView(e)
                .setPositiveButton("Ask") { _, _ ->
                    Live.sendImage(b64, e.text.toString().trim().ifEmpty { "What is this?" })
                }
                .setNegativeButton("Cancel", null)
                .show()
        } catch (e: Exception) {
            Toast.makeText(this, "Could not use that photo", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showFeatures() {
        val cur = modeKeys.indexOf(Brain.persona())
        val items = ArrayList<String>()
        for (i in modeNames.indices) items.add((if (i == cur) "✓ " else "") + modeNames[i])
        items.add("📈 English progress")
        items.add("📜 Chat history")
        items.add("➕ New chat")
        AlertDialog.Builder(this)
            .setTitle("Features")
            .setItems(items.toTypedArray()) { _, i ->
                when {
                    i < modeKeys.size -> {
                        Brain.setPersona(modeKeys[i])
                        if (Live.active) Live.stop()
                        refreshTop()
                    }
                    i == modeKeys.size -> showProgress()
                    i == modeKeys.size + 1 -> showHistory()
                    else -> {
                        if (Live.active) Live.stop()
                        Brain.newChat()
                    }
                }
            }
            .show()
    }

    private fun showSettings() {
        val li = langKeys.indexOf(Brain.lang()).let { if (it < 0) 0 else it }
        val items = arrayOf(
            "🎙 Voice: " + Brain.voice(),
            "🌐 Language: " + langNames[li].substringBefore(" ("),
            "🧠 Memory",
            "🖼 Avatar photo",
            "📱 Phone control: " + (if (SaathiService.inst != null) "on" else "off (tap to enable)"),
            "🔑 Gemini key"
        )
        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setItems(items) { _, i ->
                when (i) {
                    0 -> pickVoice()
                    1 -> pickLang()
                    2 -> showMemory()
                    3 -> pickAvatar()
                    4 -> startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                    else -> askKey()
                }
            }
            .show()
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
                if (Live.active) Live.stop()
                Toast.makeText(this, "Voice: " + items[i].first + ". Tap the mic to talk.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun pickLang() {
        AlertDialog.Builder(this)
            .setTitle("Language")
            .setItems(langNames) { _, i ->
                Brain.setLang(langKeys[i])
                if (Live.active) Live.stop()
                Toast.makeText(this, "Language saved. Tap the mic to talk.", Toast.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showMemory() {
        val l = Brain.notesList()
        if (l.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Memory")
                .setMessage("Nothing saved yet. Tell Elara: remember my favourite subject is Physics.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Memory (tap one to delete)")
            .setItems(l.toTypedArray()) { _, i ->
                AlertDialog.Builder(this)
                    .setMessage("Delete this?\n\n" + l[i])
                    .setPositiveButton("Delete") { _, _ -> Brain.deleteNote(i) }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
            .setNeutralButton("Clear all") { _, _ -> Brain.clearNotes() }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showProgress() {
        AlertDialog.Builder(this)
            .setTitle("English progress")
            .setMessage(Brain.progressText())
            .setPositiveButton("OK", null)
            .setNeutralButton("Reset") { _, _ ->
                getSharedPreferences("saathi", MODE_PRIVATE).edit().remove("elog").apply()
            }
            .show()
    }

    private fun showHistory() {
        val list = Brain.chatList()
        if (list.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("Chat history")
                .setMessage("No saved chats yet.")
                .setPositiveButton("OK", null)
                .show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Chat history")
            .setItems(list.map { it.second }.toTypedArray()) { _, i -> showSavedChat(list[i].first) }
            .setNeutralButton("Clear all") { _, _ -> Brain.clearChats() }
            .setPositiveButton("Close", null)
            .show()
    }

    private fun showSavedChat(id: String) {
        AlertDialog.Builder(this)
            .setTitle("Chat")
            .setMessage(Brain.chatText(id))
            .setPositiveButton("Close", null)
            .setNegativeButton("Delete") { _, _ -> Brain.deleteChat(id) }
            .show()
    }

    private fun askKey() {
        val e = EditText(this)
        e.hint = "Paste your Gemini API key"
        AlertDialog.Builder(this)
            .setTitle("Gemini key")
            .setMessage("Your key stays only on this phone.")
            .setView(e)
            .setPositiveButton("Save") { _, _ -> Brain.setKey(e.text.toString().trim()) }
            .show()
    }
}
