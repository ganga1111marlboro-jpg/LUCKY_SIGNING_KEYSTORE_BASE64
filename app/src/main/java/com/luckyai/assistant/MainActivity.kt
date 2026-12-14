package com.luckyai.assistant

import android.app.Activity
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.media.projection.MediaProjectionManager
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
import android.content.Context
import android.widget.*
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity(), TextToSpeech.OnInitListener {
    private lateinit var root: LinearLayout
    private lateinit var messages: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private lateinit var status: TextView
    private lateinit var sendButton: Button
    private lateinit var tts: TextToSpeech
    private val prefs by lazy { getSharedPreferences("lucky_ai_private", MODE_PRIVATE) }
    private val history = JSONArray()
    private val worker = Executors.newSingleThreadExecutor()
    private val navy = Color.rgb(7, 13, 27)
    private val card = Color.rgb(17, 29, 50)
    private val accent = Color.rgb(65, 211, 245)
    private val muted = Color.rgb(160, 178, 201)
    private val voiceRequest = 701
    private val exportRequest = 702
    private val screenRequest = 703
    private val notificationRequest = 704
    private var retryingLastMessage = false
    private var pendingScreenImage: String? = null
    private var screenReceiverRegistered = false
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val error = intent?.getStringExtra("error")
            if (!error.isNullOrBlank()) {
                toast("$error. Dobara SCREEN dabakar try karo.")
                return
            }
            val path = intent?.getStringExtra("path") ?: return
            try {
                val bytes = java.io.File(path).readBytes()
                pendingScreenImage = Base64.encodeToString(bytes, Base64.NO_WRAP)
                toast("Screen captured. Ab Lucky AI mein lautkar apna sawaal bhejo.")
            } catch (_: Exception) { toast("Screen image read nahi ho payi. Dobara try karo.") }
        }
    }
    private var busy = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        tts = TextToSpeech(this, this)
        migrateApiKey()
        restoreHistory()
        window.statusBarColor = navy
        window.navigationBarColor = navy
        buildUi()
        renderHistory()
        updateStatus()
        val filter = IntentFilter("com.luckyai.assistant.SCREEN_CAPTURED")
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        else registerReceiver(screenReceiver, filter)
        screenReceiverRegistered = true
    }

    private fun buildUi() {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(10))
            setBackgroundColor(navy)
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        header.addView(TextView(this).apply {
            text = "LUCKY AI"; textSize = 29f; letterSpacing = .12f; gravity = Gravity.CENTER
            setTextColor(accent); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
        status = TextView(this).apply {
            textSize = 11f; gravity = Gravity.CENTER; setTextColor(muted); setPadding(0, dp(5), 0, dp(12))
        }
        header.addView(status)
        root.addView(header, match())
        val tools = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val toolsTop = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        toolsTop.addView(actionButton("SETTINGS") { showSettings() }, weight())
        toolsTop.addView(actionButton("DEVICE") { showDeviceInfo() }, weight())
        toolsTop.addView(actionButton("CLEAR CHAT") { clearMemory() }, weight())
        toolsTop.addView(actionButton("SCREEN") { requestScreenCapture() }, weight())
        val toolsBottom = LinearLayout(this).apply { gravity = Gravity.CENTER; orientation = LinearLayout.HORIZONTAL }
        toolsBottom.addView(actionButton("MEMORY") { editPersonalMemory() }, weight())
        toolsBottom.addView(actionButton("EXPORT") { exportConversation() }, weight())
        toolsBottom.addView(actionButton("SHARE") { shareLatestAnswer() }, weight())
        toolsBottom.addView(actionButton("NOTES") { editNotes() }, weight())
        toolsBottom.addView(actionButton("BACKUP") { startActivity(Intent(this, BackupRestoreActivity::class.java)) }, weight())
        toolsBottom.addView(actionButton("CUSTOMIZE") { showCustomization() }, weight())
        toolsBottom.addView(actionButton("APK BUILDER") { startActivity(Intent(this, AppBuilderActivity::class.java)) }, weight())
        toolsBottom.addView(actionButton("UPGRADES") { startActivity(Intent(this, UpgradeCenterActivity::class.java)) }, weight())
        tools.addView(toolsTop, match())
        tools.addView(toolsBottom, match())
        root.addView(tools, match())

        scroll = ScrollView(this).apply { isFillViewport = true; clipToPadding = false }
        messages = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(14), 0, dp(14)) }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        input = EditText(this).apply {
            hint = "Message Lucky AI…"; textSize = 15f; setSingleLine(true)
            setTextColor(Color.WHITE); setHintTextColor(muted)
            setPadding(dp(14), dp(10), dp(10), dp(10))
            setBackgroundColor(card)
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(52), 1f))
        composer.addView(actionButton("MIC") { startVoiceInput() }, LinearLayout.LayoutParams(dp(66), dp(52)))
        sendButton = actionButton("SEND") { sendMessage() }
        composer.addView(sendButton, LinearLayout.LayoutParams(dp(76), dp(52)))
        root.addView(composer, match())
        setContentView(root)
    }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 10f; isAllCaps = false
        setTextColor(Color.WHITE); setBackgroundColor(Color.rgb(34, 57, 83))
        setPadding(dp(4), 0, dp(4), 0); setOnClickListener { action() }
    }
    private fun weight() = LinearLayout.LayoutParams(0, dp(44), 1f).apply { setMargins(dp(3), 0, dp(3), 0) }
    private fun match() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun renderHistory() {
        messages.removeAllViews()
        if (history.length() == 0) {
            addMessage("LUCKY AI", "Welcome. Connect an AI provider in Settings to start online conversations. Offline model is not installed in this build.", false)
        } else for (i in 0 until history.length()) {
            val item = history.optJSONObject(i) ?: continue
            addMessage(if (item.optString("role") == "user") "YOU" else "LUCKY AI", item.optString("content"), item.optString("role") == "user")
        }
    }

    private fun addMessage(who: String, body: String, fromUser: Boolean) {
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = if (fromUser) Gravity.END else Gravity.START
            setPadding(0, 0, 0, dp(10))
        }
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(14), dp(11), dp(14), dp(11))
            setBackgroundColor(if (fromUser) Color.rgb(24, 65, 92) else card)
        }
        bubble.addView(TextView(this).apply {
            text = who; textSize = 10f; letterSpacing = .08f
            setTextColor(if (fromUser) accent else muted); typeface = Typeface.DEFAULT_BOLD
        })
        bubble.addView(TextView(this).apply {
            text = body; textSize = 15f; setTextColor(Color.WHITE); setPadding(0, dp(5), 0, 0)
        })
        val max = (resources.displayMetrics.widthPixels * .84f).toInt()
        wrap.addView(bubble, LinearLayout.LayoutParams(max, -2))
        messages.addView(wrap, match())
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun editPersonalMemory() {
        val editor = EditText(this).apply {
            minLines = 4
            gravity = Gravity.TOP
            hint = "Useful facts Lucky AI should remember (preferences, goals, notes)…"
            setText(prefs.getString("personal_memory", "").orEmpty())
        }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(TextView(this@MainActivity).apply {
                text = "Stored only on this phone. This note is added to online AI context when you chat. Do not save passwords or highly sensitive information."
                textSize = 12f
                setTextColor(muted)
            })
            addView(editor)
        }
        AlertDialog.Builder(this).setTitle("Personal memory").setView(box)
            .setPositiveButton("SAVE") { _, _ ->
                prefs.edit().putString("personal_memory", editor.text.toString().trim()).apply()
                toast("Personal memory saved on this device")
            }
            .setNeutralButton("DELETE") { _, _ ->
                prefs.edit().remove("personal_memory").apply()
                toast("Personal memory cleared")
            }
            .setNegativeButton("CANCEL", null).show()
    }

    private fun exportConversation() {
        if (history.length() == 0) {
            toast("There is no chat to export")
            return
        }
        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "application/json"
            putExtra(Intent.EXTRA_TITLE, "Lucky-AI-chat.json")
        }
        try { startActivityForResult(intent, exportRequest) }
        catch (_: Exception) { toast("File picker is unavailable") }
    }

    private fun shareLatestAnswer() {
        var latest = ""
        for (i in history.length() - 1 downTo 0) {
            val item = history.optJSONObject(i) ?: continue
            if (item.optString("role") == "assistant") {
                latest = item.optString("content")
                break
            }
        }
        if (latest.isBlank()) {
            toast("No AI response is available to share yet")
            return
        }
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Lucky AI response")
            putExtra(Intent.EXTRA_TEXT, latest)
        }
        startActivity(Intent.createChooser(send, "Share Lucky AI response"))
    }

    private fun editNotes() {
        val editor = EditText(this).apply {
            minLines = 7
            gravity = Gravity.TOP
            hint = "Write your notes here…"
            setText(prefs.getString("quick_notes", "").orEmpty())
        }
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(TextView(this@MainActivity).apply {
                text = "Notes are stored locally on this phone. They are not sent to the AI provider."
                textSize = 12f
                setTextColor(muted)
            })
            addView(editor)
        }
        AlertDialog.Builder(this).setTitle("My notes").setView(container)
            .setPositiveButton("SAVE") { _, _ ->
                prefs.edit().putString("quick_notes", editor.text.toString()).apply()
                toast("Notes saved on this device")
            }
            .setNeutralButton("DELETE ALL") { _, _ ->
                prefs.edit().remove("quick_notes").apply()
                toast("Local notes deleted")
            }
            .setNegativeButton("CANCEL", null).show()
    }

    private fun showCustomization() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val name = EditText(this).apply { hint = "Assistant name"; setSingleLine(true); setText(prefs.getString("assistant_name", "Lucky AI")) }
        val languages = listOf("Auto", "Hindi", "Hinglish", "English")
        val details = listOf("Concise", "Balanced", "Detailed")
        val tones = listOf("Friendly", "Professional", "Direct", "Creative")
        val language = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, languages); setSelection(languages.indexOf(prefs.getString("reply_language", "Auto")).coerceAtLeast(0)) }
        val detail = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, details); setSelection(details.indexOf(prefs.getString("reply_detail", "Balanced")).coerceAtLeast(0)) }
        val tone = Spinner(this).apply { adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, tones); setSelection(tones.indexOf(prefs.getString("reply_tone", "Friendly")).coerceAtLeast(0)) }
        val customRules = EditText(this).apply { hint = "Your own instructions (optional)"; minLines = 3; setText(prefs.getString("custom_instructions", "")) }
        box.addView(TextView(this).apply { text = "ASSISTANT NAME"; setTextColor(accent) }); box.addView(name)
        box.addView(TextView(this).apply { text = "REPLY LANGUAGE"; setTextColor(accent) }); box.addView(language)
        box.addView(TextView(this).apply { text = "RESPONSE DETAIL"; setTextColor(accent) }); box.addView(detail)
        box.addView(TextView(this).apply { text = "PERSONALITY / TONE"; setTextColor(accent) }); box.addView(tone)
        box.addView(TextView(this).apply { text = "MY CUSTOM INSTRUCTIONS"; setTextColor(accent) }); box.addView(customRules)
        AlertDialog.Builder(this).setTitle("Customize Lucky AI").setView(box)
            .setPositiveButton("SAVE") { _, _ ->
                prefs.edit()
                    .putString("assistant_name", name.text.toString().trim().ifBlank { "Lucky AI" })
                    .putString("reply_language", language.selectedItem.toString())
                    .putString("reply_detail", detail.selectedItem.toString())
                    .putString("reply_tone", tone.selectedItem.toString())
                    .putString("custom_instructions", customRules.text.toString().trim().take(2000)).apply()
                toast("Customization saved")
            }.setNeutralButton("RESET") { _, _ ->
                prefs.edit().remove("assistant_name").remove("reply_language").remove("reply_detail")
                    .remove("reply_tone").remove("custom_instructions").apply()
                toast("Customization reset")
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun showDeviceInfo() {
        val manager = getSystemService(ACTIVITY_SERVICE) as ActivityManager
        val memory = ActivityManager.MemoryInfo().also { manager.getMemoryInfo(it) }
        val stat = StatFs(Environment.getDataDirectory().path)
        val gb = 1024.0 * 1024.0 * 1024.0
        val details = "RAM total: %.1f GB\nRAM available now: %.1f GB\nFree storage: %.1f GB\nTotal storage: %.1f GB".format(
            memory.totalMem / gb, memory.availMem / gb, stat.availableBytes / gb, stat.totalBytes / gb
        )
        AlertDialog.Builder(this).setTitle("Device diagnostics").setMessage(details).setPositiveButton("OK", null).show()
    }

    private fun showSettings() {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        fun field(h: String, v: String, secret: Boolean = false) = EditText(this).apply {
            hint = h; setSingleLine(true); setText(v)
            if (secret) inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        val endpoint = field("Primary HTTPS API endpoint", prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions").orEmpty())
        val model = field("Primary model ID", prefs.getString("model", "gpt-4o-mini").orEmpty())
        val key = field("Primary provider API key", readApiKey(), true)
        val secondaryEndpoint = field("Fallback HTTPS API endpoint (optional)", prefs.getString("secondary_endpoint", "").orEmpty())
        val secondaryModel = field("Fallback model ID (optional)", prefs.getString("secondary_model", "").orEmpty())
        val secondaryKey = field("Fallback provider API key (optional)", readSecondaryApiKey(), true)
        box.addView(TextView(this).apply { text = "PRIMARY AI PROVIDER"; setTextColor(accent); textSize = 12f })
        box.addView(endpoint); box.addView(model); box.addView(key)
        box.addView(TextView(this).apply { text = "AUTOMATIC FALLBACK PROVIDER"; setTextColor(accent); textSize = 12f; setPadding(0, dp(12), 0, 0) })
        box.addView(secondaryEndpoint); box.addView(secondaryModel); box.addView(secondaryKey)
        box.addView(TextView(this).apply {
            text = "If the primary provider fails, Lucky AI tries this fallback. Both endpoints must support OpenAI Chat Completions and HTTPS. API usage may cost money. Keys are encrypted on this phone."
            setTextColor(muted); textSize = 12f; setPadding(0, dp(12), 0, 0)
        })
        AlertDialog.Builder(this).setTitle("Lucky AI AI engines").setView(box)
            .setPositiveButton("SAVE") { _, _ ->
                val primaryUrl = endpoint.text.toString().trim()
                val fallbackUrl = secondaryEndpoint.text.toString().trim()
                if (!primaryUrl.startsWith("https://", true) || (fallbackUrl.isNotBlank() && !fallbackUrl.startsWith("https://", true))) {
                    toast("Use HTTPS URLs for both providers")
                    return@setPositiveButton
                }
                prefs.edit().putString("endpoint", primaryUrl).putString("model", model.text.toString().trim())
                    .putString("secondary_endpoint", fallbackUrl).putString("secondary_model", secondaryModel.text.toString().trim()).apply()
                try {
                    writeApiKey(key.text.toString().trim())
                    writeSecondaryApiKey(secondaryKey.text.toString().trim())
                    updateStatus()
                    toast("AI engine settings saved securely")
                } catch (e: Exception) { toast("Could not encrypt API key: ${e.message}") }
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun updateStatus() {
        val primary = if (readApiKey().isBlank()) "PRIMARY: OFF" else "PRIMARY: READY"
        val fallback = if (readSecondaryApiKey().isBlank()) "FALLBACK: OFF" else "FALLBACK: READY"
        status.text = "$primary   •   $fallback   •   OFFLINE: NOT INSTALLED"
    }

    private fun sendMessage() {
        val prompt = input.text.toString().trim()
        if (prompt.isEmpty() || busy) return
        input.text.clear()
        (getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager).hideSoftInputFromWindow(input.windowToken, 0)
        if (retryingLastMessage) {
            retryingLastMessage = false
        } else {
            history.put(JSONObject().put("role", "user").put("content", prompt))
            saveHistory()
            addMessage("YOU", prompt, true)
        }
        val primaryKey = readApiKey()
        val secondaryKey = readSecondaryApiKey()
        if (primaryKey.isBlank() && secondaryKey.isBlank()) {
            addMessage("LUCKY AI", "No online provider is connected. Open Settings and add a primary or fallback API key. Offline model is not installed.", false)
            return
        }
        busy = true; sendButton.isEnabled = false
        val thinking = TextView(this).apply { text = "LUCKY AI  •  Thinking…"; setTextColor(muted); textSize = 13f; setPadding(dp(8), dp(8), dp(8), dp(12)) }
        messages.addView(thinking)
        val endpoint = prefs.getString("endpoint", "https://api.openai.com/v1/chat/completions").orEmpty()
        val model = prefs.getString("model", "gpt-4o-mini").orEmpty()
        val secondaryEndpoint = prefs.getString("secondary_endpoint", "").orEmpty()
        val secondaryModel = prefs.getString("secondary_model", "").orEmpty()
        val personalMemory = prefs.getString("personal_memory", "").orEmpty()
        val screenImage = pendingScreenImage
        pendingScreenImage = null
        val snapshot = JSONArray()
        val start = (history.length() - 20).coerceAtLeast(0)
        for (i in start until history.length()) snapshot.put(history.optJSONObject(i))
        worker.execute {
            try {
                val assistantName = prefs.getString("assistant_name", "Lucky AI").orEmpty()
                val replyLanguage = prefs.getString("reply_language", "Auto").orEmpty()
                val replyDetail = prefs.getString("reply_detail", "Balanced").orEmpty()
                val replyTone = prefs.getString("reply_tone", "Friendly").orEmpty()
                val customInstructions = prefs.getString("custom_instructions", "").orEmpty()
                val systemPrompt = buildString {
                    append(
                        """You are $assistantName, a thoughtful, capable personal AI assistant. Have a natural, warm, human-like conversation rather than sounding like a form, bot, or error manual.
                        |Understand the user's intent and the context of the conversation before answering. Use the recent chat history; do not ask for information the user has already provided.
                        |LANGUAGE PREFERENCE: $replyLanguage. Auto means match the user's language and script; Hinglish means clear Roman Hindi/Hinglish.
                        |RESPONSE DETAIL: $replyDetail. Concise means brief; Balanced means useful detail; Detailed means thorough steps and examples when helpful.
                        |PERSONALITY: $replyTone.
                        |QUALITY: Answer the actual question first. Be clear, useful, specific, and honest. Avoid generic filler, repeated points, fake enthusiasm, and unnecessary disclaimers.
                        |CONVERSATION: Remember relevant details from earlier messages in this chat. Ask only one short clarification when an essential detail is missing. If the user is frustrated, acknowledge the exact issue and solve it directly without arguing.
                        |TRUTH: Never invent facts, sources, device access, completed actions, or background work. Clearly distinguish what you know from what you infer. If uncertain, say so and explain what would verify it.
                        |LIMITS: You cannot operate the phone, browse live information, or perform external actions unless a connected tool actually provides that ability. Do not pretend otherwise.
                        |""".trimMargin()
                    )
                    if (customInstructions.isNotBlank()) {
                        append("\n\nUser's custom assistant instructions (follow when safe and relevant):\n")
                        append(customInstructions)
                    }
                    if (personalMemory.isNotBlank()) {
                        append("\n\nUser-approved personal memory (context only):\n")
                        append(personalMemory.take(4000))
                    }
                }
                val providers = listOf(
                    Triple(endpoint, model, primaryKey),
                    Triple(secondaryEndpoint, secondaryModel, secondaryKey)
                ).filter { it.third.isNotBlank() && it.first.startsWith("https://", true) && it.second.isNotBlank() }
                if (providers.isEmpty()) throw Exception("No valid HTTPS AI provider is configured. Check Settings.")
                var answer = ""
                val failures = mutableListOf<String>()
                for ((index, provider) in providers.withIndex()) {
                    try {
                        answer = requestProvider(provider.first, provider.second, provider.third, snapshot, systemPrompt, screenImage)
                        break
                    } catch (e: Exception) {
                        failures.add("Provider ${index + 1}: ${e.message ?: "request failed"}")
                        if (index == providers.lastIndex) throw Exception(failures.joinToString(" | "))
                    }
                }
                runOnUiThread {
                    messages.removeView(thinking); addMessage("LUCKY AI", answer, false)
                    history.put(JSONObject().put("role", "assistant").put("content", answer)); saveHistory()
                    tts.speak(answer, TextToSpeech.QUEUE_FLUSH, null, "lucky-answer")
                    busy = false; sendButton.isEnabled = true
                }
            } catch (e: Exception) {
                val raw = e.message ?: e.javaClass.simpleName
                val detail = when {
                    raw.contains("UnknownHost", true) || raw.contains("Unable to resolve", true) ->
                        "Internet/DNS connection failed. Check your network and try again."
                    raw.contains("SocketTimeout", true) || raw.contains("timed out", true) ->
                        "The AI server took too long to respond. You can retry."
                    raw.contains("SSL", true) || raw.contains("CertPath", true) ->
                        "Secure connection failed. Check device date/time and network."
                    raw.contains("HTTP 529", true) || raw.contains("HTTP 503", true) || raw.contains("HTTP 502", true) ->
                        "AI provider is overloaded or temporarily unavailable. Wait briefly, then retry."
                    raw.contains("HTTP 401", true) ->
                        "API key was rejected. Check that the key belongs to this provider."
                    raw.contains("credit_balance_exhausted", true) || raw.contains("insufficient_quota", true) || raw.contains("credits are exhausted", true) ->
                        "Your API account has no credits left. Add credits or connect a different provider. This is not an internet problem."
                    raw.contains("HTTP 429", true) ->
                        "The provider rate limit was reached. Wait and retry, or check your provider usage limits."
                    else -> raw.take(260)
                }
                runOnUiThread {
                    messages.removeView(thinking)
                    if (!screenImage.isNullOrBlank()) pendingScreenImage = screenImage
                    addMessage("LUCKY AI", "I couldn't complete that request. $detail", false)
                    lateinit var retryButton: Button
                    retryButton = actionButton("RETRY LAST MESSAGE") {
                        retryButton.isEnabled = false
                        retryingLastMessage = true
                        input.setText(prompt)
                        input.setSelection(input.text.length)
                        sendMessage()
                    }
                    retryButton.setTextColor(accent)
                    messages.addView(retryButton, LinearLayout.LayoutParams(-1, dp(44)).apply {
                        setMargins(0, 0, 0, dp(12))
                    })
                    busy = false; sendButton.isEnabled = true
                }
            }
        }
    }

    private fun requestProvider(endpoint: String, model: String, key: String, snapshot: JSONArray, systemPrompt: String, screenImage: String? = null): String {
        val msgs = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
        for (i in 0 until snapshot.length()) {
            val item = snapshot.getJSONObject(i)
            if (!screenImage.isNullOrBlank() && i == snapshot.length() - 1 && item.optString("role") == "user") {
                val parts = JSONArray()
                    .put(JSONObject().put("type", "text").put("text", item.optString("content")))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,$screenImage")))
                msgs.put(JSONObject().put("role", "user").put("content", parts))
            } else {
                msgs.put(item)
            }
        }
        val body = JSONObject().put("model", model).put("messages", msgs).put("temperature", 0.7)
        var lastError = "Unknown provider error"
        for (attempt in 0..2) {
            var connection: HttpURLConnection? = null
            try {
                val current = URL(endpoint).openConnection() as HttpURLConnection
                connection = current
                current.requestMethod = "POST"
                current.connectTimeout = 20000
                current.readTimeout = 45000
                current.doOutput = true
                current.setRequestProperty("Content-Type", "application/json")
                current.setRequestProperty("Authorization", "Bearer $key")
                current.setRequestProperty("Accept", "application/json")
                current.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = current.responseCode
                val response = (if (code in 200..299) current.inputStream else current.errorStream)?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code in 200..299) {
                    val content = JSONObject(response).getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
                    if (content.isBlank()) throw Exception("Provider returned an empty answer")
                    return content
                }
                val providerError = try { JSONObject(response).optJSONObject("error") ?: JSONObject() } catch (_: Exception) { JSONObject() }
                val providerMessage = providerError.optString("message")
                val providerCode = providerError.optString("code")
                val providerType = providerError.optString("type")
                val quotaExhausted = providerCode == "insufficient_quota" ||
                    providerCode == "credit_balance_exhausted" || providerType == "insufficient_quota" ||
                    providerMessage.contains("no credits remaining", true) ||
                    providerMessage.contains("credit balance", true)
                val explanation = when {
                    quotaExhausted -> "API credits are exhausted. This is a billing/credits issue, not an internet problem."
                    code == 401 -> "API key rejected"
                    code == 403 -> "Provider access or billing denied"
                    code == 404 -> "Endpoint or model not found"
                    code == 429 -> "Provider rate limit reached"
                    code == 529 || code == 503 || code == 502 || code == 500 -> "Provider temporarily unavailable"
                    else -> "HTTP $code"
                }
                lastError = "HTTP $code: $explanation ${providerMessage.take(140)}"
                val retryable = !quotaExhausted && (code == 408 || code == 429 || code == 500 || code == 502 || code == 503 || code == 504 || code == 529)
                if (!retryable || attempt == 2) throw Exception(lastError)
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                val retryable = lastError.contains("HTTP 408") || lastError.contains("HTTP 429") ||
                    lastError.contains("HTTP 500") || lastError.contains("HTTP 502") ||
                    lastError.contains("HTTP 503") || lastError.contains("HTTP 504") ||
                    lastError.contains("HTTP 529") || lastError.contains("timed out", true) ||
                    lastError.contains("UnknownHost", true)
                if (!retryable || attempt == 2) throw Exception(lastError)
            } finally { connection?.disconnect() }
            Thread.sleep(1200L * (attempt + 1))
        }
        throw Exception(lastError)
    }


    private fun requestScreenCapture() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), notificationRequest)
            return
        }
        launchScreenCapturePermission()
    }

    private fun launchScreenCapturePermission() {
        try {
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), screenRequest)
        } catch (_: Exception) { toast("Screen capture is not available on this device") }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == notificationRequest) {
            if (grantResults.firstOrNull() == android.content.pm.PackageManager.PERMISSION_GRANTED) launchScreenCapturePermission()
            else toast("Notification permission is needed to show the one-time Capture now action.")
        }
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Lucky AI")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) { toast("Speech recognition is unavailable on this device") }
    }

    @Deprecated("Android compatibility callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == screenRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, ScreenCaptureService::class.java).apply {
                putExtra("resultCode", resultCode)
                putExtra("resultData", data)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            toast("Permission mil gayi. Jis app ki screen dekhni hai use kholo, phir notification mein Capture now dabao.")
        } else if (requestCode == voiceRequest && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); input.setSelection(input.text.length) }
        } else if (requestCode == exportRequest && resultCode == RESULT_OK) {
            val uri = data?.data
            if (uri != null) {
                try {
                    contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { it.write(history.toString(2)) }
                    toast("Chat exported successfully")
                } catch (e: Exception) {
                    toast("Export failed: " + (e.message ?: "unknown error"))
                }
            }
        }
    }

    private fun restoreHistory() {
        try {
            val arr = JSONArray(prefs.getString("chat_history", "[]") ?: "[]")
            for (i in 0 until arr.length()) history.put(arr.getJSONObject(i))
        } catch (_: Exception) { prefs.edit().remove("chat_history").apply() }
    }
    private fun saveHistory() { prefs.edit().putString("chat_history", history.toString()).apply() }
    private fun clearMemory() {
        AlertDialog.Builder(this).setTitle("Clear chat history?")
            .setMessage("This deletes the saved conversation from this device.")
            .setPositiveButton("DELETE") { _, _ ->
                while (history.length() > 0) history.remove(history.length() - 1)
                prefs.edit().remove("chat_history").apply()
                renderHistory()
            }.setNegativeButton("CANCEL", null).show()
    }

    // API key encryption uses an AES key protected by Android Keystore.
    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val alias = "LuckyAI.ApiKey.AES"
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setRandomizedEncryptionRequired(true).build())
        return generator.generateKey()
    }
    private fun encryptSecret(value: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val encrypted = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(encrypted, Base64.NO_WRAP)
    }
    private fun decryptSecret(encrypted: String): String {
        val bytes = Base64.decode(encrypted, Base64.NO_WRAP)
        val iv = bytes.copyOfRange(0, 12)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), javax.crypto.spec.GCMParameterSpec(128, iv))
        return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }
    private fun writeApiKey(value: String) {
        if (value.isBlank()) { prefs.edit().remove("api_key_enc").remove("api_key").apply(); return }
        prefs.edit().putString("api_key_enc", encryptSecret(value)).remove("api_key").apply()
    }
    private fun readApiKey(): String {
        val encrypted = prefs.getString("api_key_enc", null)
        if (encrypted.isNullOrBlank()) return prefs.getString("api_key", "").orEmpty()
        return try { decryptSecret(encrypted) } catch (_: Exception) { "" }
    }
    private fun writeSecondaryApiKey(value: String) {
        if (value.isBlank()) prefs.edit().remove("secondary_api_key_enc").apply()
        else prefs.edit().putString("secondary_api_key_enc", encryptSecret(value)).apply()
    }
    private fun readSecondaryApiKey(): String {
        val encrypted = prefs.getString("secondary_api_key_enc", null).orEmpty()
        return if (encrypted.isBlank()) "" else try { decryptSecret(encrypted) } catch (_: Exception) { "" }
    }

    private fun migrateApiKey() {
        val old = prefs.getString("api_key", "").orEmpty()
        if (old.isNotBlank() && prefs.getString("api_key_enc", null).isNullOrBlank()) {
            try { writeApiKey(old) } catch (_: Exception) { }
        }
    }
    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onInit(result: Int) { if (result == TextToSpeech.SUCCESS) tts.language = Locale("hi", "IN") }
    override fun onDestroy() {
        if (screenReceiverRegistered) {
            try { unregisterReceiver(screenReceiver) } catch (_: Exception) { }
            screenReceiverRegistered = false
        }
        worker.shutdownNow()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
