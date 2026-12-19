package com.luckyai.assistant

import android.app.Activity
import android.app.ActivityManager
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.os.Bundle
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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import java.util.Locale
import java.util.concurrent.Executors
import java.util.zip.ZipInputStream
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper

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
    private val navy = Color.rgb(235, 229, 220)
    private val card = Color.WHITE
    private val accent = Color.rgb(7, 94, 84)
    private val muted = Color.rgb(105, 119, 111)
    private val voiceRequest = 701
    private val exportRequest = 702
    private val attachmentRequest = 703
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
    }

    private fun buildUi() {
        val waGreen = Color.rgb(7, 94, 84)
        val deepGreen = Color.rgb(5, 72, 65)
        val chatBg = Color.rgb(242, 245, 241)
        window.statusBarColor = deepGreen
        window.navigationBarColor = Color.rgb(248, 250, 248)
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(chatBg)
        }

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(12), dp(12), dp(12))
            background = rounded(intArrayOf(deepGreen, waGreen), dp(0))
            elevation = dp(4).toFloat()
        }
        val avatar = TextView(this).apply {
            text = "✦"; textSize = 23f; gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable(GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(38, 166, 139), Color.rgb(13, 112, 98))).apply {
                shape = GradientDrawable.OVAL
                setStroke(dp(2), Color.argb(90, 255, 255, 255))
            }
        }
        header.addView(avatar, LinearLayout.LayoutParams(dp(46), dp(46)))
        val identity = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(11), 0, 0, 0)
        }
        identity.addView(TextView(this).apply {
            text = "Lucky AI"; textSize = 20f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
        })
        status = TextView(this).apply {
            textSize = 10f; setTextColor(Color.rgb(211, 239, 229))
            setPadding(0, dp(3), 0, 0); maxLines = 1
        }
        identity.addView(status)
        header.addView(identity, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(actionButton("⚙") { showSettings() }.apply {
            textSize = 20f; setTextColor(Color.WHITE)
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }, LinearLayout.LayoutParams(dp(42), dp(44)))
        header.addView(actionButton("⋮") { showQuickActions() }.apply {
            textSize = 23f; setTextColor(Color.WHITE)
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }, LinearLayout.LayoutParams(dp(38), dp(44)))
        root.addView(header, match())

        val contextStrip = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(9), dp(16), dp(9))
            setBackgroundColor(Color.WHITE)
        }
        contextStrip.addView(TextView(this).apply {
            text = "✦  YOUR PERSONAL AI"; textSize = 10f
            typeface = Typeface.DEFAULT_BOLD; letterSpacing = .8f
            setTextColor(waGreen)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        contextStrip.addView(TextView(this).apply {
            text = "PRIVATE CHAT"; textSize = 9f; letterSpacing = .7f
            typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.rgb(115, 132, 123))
            background = rounded(intArrayOf(Color.rgb(235, 246, 240), Color.rgb(235, 246, 240)), dp(20))
            setPadding(dp(9), dp(5), dp(9), dp(5))
        })
        root.addView(contextStrip, match())
        root.addView(View(this).apply { setBackgroundColor(Color.rgb(226, 234, 228)) },
            LinearLayout.LayoutParams(-1, dp(1)))

        scroll = ScrollView(this).apply {
            isFillViewport = true; clipToPadding = false
            isVerticalScrollBarEnabled = false
            setBackgroundColor(chatBg)
        }
        messages = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(16), dp(13), dp(20))
        }
        scroll.addView(messages)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val composerArea = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(7), dp(10), dp(9))
            setBackgroundColor(Color.rgb(248, 250, 248))
            elevation = dp(5).toFloat()
        }
        val suggestions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(7))
        }
        fun suggestion(label: String, prompt: String) = TextView(this).apply {
            text = label; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.rgb(48, 102, 83))
            background = rounded(intArrayOf(Color.rgb(232, 243, 236), Color.rgb(232, 243, 236)), dp(18))
            setPadding(dp(12), dp(7), dp(12), dp(7))
            setOnClickListener { input.setText(prompt); input.setSelection(input.text.length); input.requestFocus() }
        }
        suggestions.addView(suggestion("✧ Summarize", "Please summarize this for me."))
        suggestions.addView(View(this), LinearLayout.LayoutParams(dp(7), 1))
        suggestions.addView(suggestion("Explain", "Please explain this in simple words."))
        suggestions.addView(View(this), LinearLayout.LayoutParams(dp(7), 1))
        suggestions.addView(suggestion("Write", "Help me write this:"))
        composerArea.addView(suggestions, match())

        val composerBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        val composer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(2), dp(5), dp(2))
            background = rounded(intArrayOf(Color.WHITE, Color.WHITE), dp(25))
            elevation = dp(1).toFloat()
        }
        input = EditText(this).apply {
            hint = "Message Lucky AI…"; textSize = 15f; setSingleLine(true)
            setTextColor(Color.rgb(28, 43, 36)); setHintTextColor(Color.rgb(139, 151, 144))
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_SEND) { sendMessage(); true } else false
            }
        }
        composer.addView(input, LinearLayout.LayoutParams(0, dp(48), 1f))
        composer.addView(actionButton("＋") { chooseAttachment() }.apply {
            textSize = 25f; setTextColor(Color.rgb(91, 111, 101))
            background = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
        }, LinearLayout.LayoutParams(dp(42), dp(44)))
        composerBar.addView(composer, LinearLayout.LayoutParams(0, -2, 1f))
        composerBar.addView(actionButton("🎙") { startVoiceInput() }.apply {
            textSize = 18f; setTextColor(waGreen)
            background = rounded(intArrayOf(Color.rgb(228, 243, 235), Color.rgb(228, 243, 235)), dp(25))
        }, LinearLayout.LayoutParams(dp(46), dp(46)).apply { leftMargin = dp(6) })
        sendButton = actionButton("➤") { sendMessage() }.apply {
            textSize = 20f; setTextColor(Color.WHITE)
            background = rounded(intArrayOf(Color.rgb(12, 139, 111), waGreen), dp(25))
        }
        composerBar.addView(sendButton, LinearLayout.LayoutParams(dp(48), dp(48)).apply { leftMargin = dp(6) })
        composerArea.addView(composerBar, match())
        composerArea.addView(TextView(this).apply {
            text = "Lucky AI can make mistakes. Check important information."
            textSize = 9f; gravity = Gravity.CENTER
            setTextColor(Color.rgb(143, 154, 147)); setPadding(0, dp(5), 0, 0)
        }, match())
        root.addView(composerArea, match())
        setContentView(root)
    }

    private fun showQuickActions() {
        val options = arrayOf("Search chat", "Attach a file", "Device information", "Personal memory", "Export chat", "Share latest answer", "My notes", "Clear chat")
        AlertDialog.Builder(this).setTitle("Lucky AI tools").setItems(options) { _, which ->
            when (which) {
                0 -> searchChat()
                1 -> chooseAttachment()
                2 -> showDeviceInfo()
                3 -> editPersonalMemory()
                4 -> exportConversation()
                5 -> shareLatestAnswer()
                6 -> editNotes()
                7 -> clearMemory()
            }
        }.show()
    }

    private fun rounded(colors: IntArray, radius: Int): GradientDrawable =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, colors).apply { cornerRadius = radius.toFloat() }

    private fun actionButton(label: String, action: () -> Unit) = Button(this).apply {
        text = label; textSize = 9.5f; isAllCaps = false
        setTextColor(Color.rgb(220, 235, 250))
        background = rounded(intArrayOf(Color.rgb(29, 48, 73), Color.rgb(20, 36, 58)), dp(12))
        minHeight = 0; minimumHeight = 0; minWidth = 0; minimumWidth = 0
        setPadding(dp(2), 0, dp(2), 0); stateListAnimator = null
        setOnClickListener { action() }
    }
    private fun weight() = LinearLayout.LayoutParams(0, dp(40), 1f).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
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
            orientation = LinearLayout.VERTICAL
            gravity = if (fromUser) Gravity.END else Gravity.START
            setPadding(0, 0, 0, dp(10))
        }
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(13), dp(10), dp(13), dp(8))
            background = rounded(
                if (fromUser) intArrayOf(Color.rgb(218, 246, 225), Color.rgb(218, 246, 225))
                else intArrayOf(Color.WHITE, Color.WHITE),
                dp(15)
            )
            elevation = dp(1).toFloat()
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(TextView(this).apply {
            text = if (fromUser) "YOU" else "✦  LUCKY AI"
            textSize = 9f; letterSpacing = .7f; typeface = Typeface.DEFAULT_BOLD
            setTextColor(if (fromUser) Color.rgb(42, 121, 73) else Color.rgb(7, 116, 91))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!fromUser) {
            heading.addView(TextView(this).apply {
                text = "AI RESPONSE"; textSize = 8f; letterSpacing = .4f
                setTextColor(Color.rgb(145, 157, 150))
            })
        }
        bubble.addView(heading)
        bubble.addView(TextView(this).apply {
            text = body; textSize = 15f; setTextColor(Color.rgb(35, 45, 39))
            setPadding(0, dp(6), 0, dp(5))
            maxWidth = (resources.displayMetrics.widthPixels * .79f).toInt()
            setTextIsSelectable(true)
            setLineSpacing(dp(1).toFloat(), 1.04f)
        })
        val footer = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
        }
        footer.addView(TextView(this).apply {
            text = if (fromUser) "SENT  ✓✓" else "LUCKY AI"
            textSize = 8f; letterSpacing = .4f
            setTextColor(Color.rgb(139, 153, 143))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (!fromUser) {
            val copy = TextView(this).apply {
                text = "Copy"; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(7, 116, 91)); setPadding(dp(8), dp(4), dp(2), dp(2))
                setOnClickListener {
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Lucky AI response", body))
                    toast("Answer copied")
                }
            }
            footer.addView(copy)
            val speak = TextView(this).apply {
                text = "  Listen "; textSize = 10f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.rgb(7, 116, 91)); setPadding(dp(5), dp(4), 0, dp(2))
                setOnClickListener { tts.speak(body, TextToSpeech.QUEUE_FLUSH, null, "lucky-message") }
            }
            footer.addView(speak)
        }
        bubble.addView(footer)
        wrap.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
            leftMargin = if (fromUser) dp(48) else 0
            rightMargin = if (fromUser) 0 else dp(48)
        })
        messages.addView(wrap, match())
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun searchChat() {
        val query = EditText(this).apply { hint = "Search messages…"; setSingleLine(true) }
        AlertDialog.Builder(this).setTitle("Search chat").setView(query)
            .setPositiveButton("SEARCH") { _, _ ->
                val term = query.text.toString().trim()
                if (term.isBlank()) return@setPositiveButton
                val matches = mutableListOf<String>()
                for (i in 0 until history.length()) {
                    val item = history.optJSONObject(i) ?: continue
                    val body = item.optString("content")
                    if (body.contains(term, true)) matches.add("${if (item.optString("role") == "user") "You" else "Lucky AI"}: $body")
                }
                AlertDialog.Builder(this).setTitle("Search results (${matches.size})")
                    .setItems(matches.toTypedArray(), null).setPositiveButton("OK", null).show()
            }.setNegativeButton("CANCEL", null).show()
    }

    private fun chooseAttachment() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
        }
        try { startActivityForResult(intent, attachmentRequest) }
        catch (_: Exception) { toast("File picker is unavailable") }
    }

    private fun handleAttachment(uri: android.net.Uri) {
        val name = try {
            contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: "Selected file"
        } catch (_: Exception) { "Selected file" }
        val lower = name.lowercase(Locale.ROOT)
        val mime = contentResolver.getType(uri) ?: "unknown type"
        try {
            val extracted = when {
                lower.endsWith(".pdf") || mime == "application/pdf" -> {
                    PDFBoxResourceLoader.init(applicationContext)
                    contentResolver.openInputStream(uri)?.use { stream ->
                        PDDocument.load(stream).use { doc -> PDFTextStripper().getText(doc).take(30000) }
                    }.orEmpty()
                }
                lower.endsWith(".docx") || mime.contains("wordprocessingml") ->
                    extractOfficeText(uri, setOf("word/document.xml"), false)
                lower.endsWith(".xlsx") || mime.contains("spreadsheetml") ->
                    extractOfficeText(uri, setOf("xl/sharedStrings.xml", "xl/worksheets/sheet1.xml"), true)
                mime.startsWith("text/") || lower.endsWith(".txt") || lower.endsWith(".md") || lower.endsWith(".csv") -> {
                    contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText().take(30000) }.orEmpty()
                }
                else -> ""
            }
            if (extracted.isBlank()) {
                toast("Could not extract readable text from this file. It may be scanned, encrypted, or unsupported.")
                return
            }
            input.setText("Please read this attached file ($name) and help me with it:\n\n" + extracted.take(30000))
            input.setSelection(input.text.length)
            toast("File text loaded. Press Send to ask Lucky AI.")
        } catch (e: Exception) {
            toast("File reading failed: " + (e.message ?: "unknown error").take(160))
        }
    }

    private fun extractOfficeText(uri: android.net.Uri, wanted: Set<String>, spreadsheet: Boolean): String {
        val entries = mutableMapOf<String, String>()
        contentResolver.openInputStream(uri)?.use { raw ->
            ZipInputStream(raw).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (entry.name in wanted) {
                        val out = StringBuilder()
                        val buffer = ByteArray(8192)
                        while (true) {
                            val count = zip.read(buffer)
                            if (count <= 0) break
                            out.append(String(buffer, 0, count, Charsets.UTF_8))
                            if (out.length > 2_000_000) break
                        }
                        entries[entry.name] = out.toString()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        }
        if (!spreadsheet) {
            val xml = entries["word/document.xml"].orEmpty()
            return Regex("<w:t[^>]*>(.*?)</w:t>", setOf(RegexOption.DOT_MATCHES_ALL))
                .findAll(xml).joinToString(" ") { android.text.Html.fromHtml(it.groupValues[1], android.text.Html.FROM_HTML_MODE_LEGACY).toString() }
                .take(30000)
        }
        val shared = Regex("<si[^>]*>(.*?)</si>", setOf(RegexOption.DOT_MATCHES_ALL))
            .findAll(entries["xl/sharedStrings.xml"].orEmpty())
            .map { match -> Regex("<t[^>]*>(.*?)</t>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(match.groupValues[1]).joinToString("") { it.groupValues[1] } }
            .toList()
        val sheet = entries["xl/worksheets/sheet1.xml"].orEmpty()
        return Regex("<row[^>]*>(.*?)</row>", setOf(RegexOption.DOT_MATCHES_ALL))
            .findAll(sheet).joinToString("\n") { row ->
                Regex("<c[^>]*>(.*?)</c>", setOf(RegexOption.DOT_MATCHES_ALL)).findAll(row.groupValues[1]).joinToString(" | ") { cell ->
                    val body = cell.groupValues[1]
                    val value = Regex("<v[^>]*>(.*?)</v>", setOf(RegexOption.DOT_MATCHES_ALL)).find(body)?.groupValues?.get(1).orEmpty()
                    if (cell.value.contains("t=\"s\"")) shared.getOrNull(value.toIntOrNull() ?: -1).orEmpty() else value
                }
            }.take(30000)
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
        val geminiPreset = TextView(this).apply {
            text = "USE GEMINI (Google AI Studio)"
            textSize = 13f
            setTextColor(accent)
            setPadding(0, dp(10), 0, dp(10))
            setOnClickListener {
                endpoint.setText("https://generativelanguage.googleapis.com/v1beta/openai/chat/completions")
                model.setText("gemini-2.5-flash")
                toast("Gemini preset selected. Paste your Google AI Studio API key below, then SAVE.")
            }
        }
        val openAiPreset = TextView(this).apply {
            text = "USE OPENAI"
            textSize = 13f; setTextColor(accent); setPadding(0, dp(8), 0, dp(8))
            setOnClickListener {
                endpoint.setText("https://api.openai.com/v1/chat/completions")
                model.setText("gpt-4o-mini")
                toast("OpenAI preset selected. Paste your OpenAI API key, then SAVE.")
            }
        }
        val claudePreset = TextView(this).apply {
            text = "USE CLAUDE (ANTHROPIC)"
            textSize = 13f; setTextColor(accent); setPadding(0, dp(8), 0, dp(8))
            setOnClickListener {
                endpoint.setText("https://api.anthropic.com/v1/messages")
                model.setText("claude-sonnet-4-5")
                toast("Claude preset selected. Paste your Anthropic API key, then SAVE.")
            }
        }
        val secondaryEndpoint = field("Fallback HTTPS API endpoint (optional)", prefs.getString("secondary_endpoint", "").orEmpty())
        val secondaryModel = field("Fallback model ID (optional)", prefs.getString("secondary_model", "").orEmpty())
        val secondaryKey = field("Fallback provider API key (optional)", readSecondaryApiKey(), true)
        box.addView(TextView(this).apply { text = "PRIMARY AI PROVIDER"; setTextColor(accent); textSize = 12f })
        box.addView(geminiPreset)
        box.addView(openAiPreset)
        box.addView(claudePreset)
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
        history.put(JSONObject().put("role", "user").put("content", prompt))
        saveHistory()
        addMessage("YOU", prompt, true)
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
        val snapshot = JSONArray()
        val start = (history.length() - 20).coerceAtLeast(0)
        for (i in start until history.length()) snapshot.put(history.optJSONObject(i))
        worker.execute {
            try {
                val systemPrompt = buildString {
                    append(
                        """You are Lucky AI, a thoughtful, capable personal AI assistant. Have a natural, warm, human-like conversation rather than sounding like a form, bot, or error manual.
                        |Understand the user's intent and the context of the conversation before answering. Use the recent chat history; do not ask for information the user has already provided.
                        |LANGUAGE: Reply in the same language and style the user uses. If the user writes Hindi/Hinglish in Roman script, reply in clear, simple Roman Hindi/Hinglish. If they use Devanagari, reply in Hindi. Use English when they use English. Do not switch languages unnecessarily.
                        |QUALITY: Answer the actual question first. Be clear, useful, specific, and honest. For simple questions, be concise; for complex requests, explain in well-organized steps. Avoid generic filler, repeated points, fake enthusiasm, and unnecessary disclaimers.
                        |CONVERSATION: Remember relevant details from earlier messages in this chat. Ask only one short clarification when an essential detail is missing. If the user is frustrated, acknowledge the exact issue and solve it directly without arguing.
                        |TRUTH: Never invent facts, sources, device access, completed actions, or background work. Clearly distinguish what you know from what you infer. If uncertain, say so and explain what would verify it.
                        |LIMITS: You cannot operate the phone, browse live information, or perform external actions unless a connected tool actually provides that ability. Do not pretend otherwise.
                        |""".trimMargin()
                    )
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
                        answer = requestProvider(provider.first, provider.second, provider.third, snapshot, systemPrompt) { partial ->
                            runOnUiThread { thinking.text = "LUCKY AI  •  " + partial.takeLast(180) }
                        }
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
                    addMessage("LUCKY AI", "I couldn't complete that request. $detail", false)
                    lateinit var retryButton: Button
                    retryButton = actionButton("RETRY LAST MESSAGE") {
                        retryButton.isEnabled = false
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

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .callTimeout(90, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private fun requestProvider(endpoint: String, model: String, key: String, snapshot: JSONArray, systemPrompt: String, onProgress: (String) -> Unit): String {
        val isAnthropic = endpoint.contains("api.anthropic.com", true)
        val providerMessages = JSONArray()
        for (i in 0 until snapshot.length()) {
            val item = snapshot.getJSONObject(i)
            if (item.optString("role") != "system") providerMessages.put(item)
        }
        val body = if (isAnthropic) {
            JSONObject().put("model", model).put("max_tokens", 4096)
                .put("system", systemPrompt).put("messages", providerMessages).put("stream", true)
        } else {
            val messages = JSONArray().put(JSONObject().put("role", "system").put("content", systemPrompt))
            for (i in 0 until snapshot.length()) messages.put(snapshot.getJSONObject(i))
            JSONObject().put("model", model).put("messages", messages)
                .put("temperature", 0.7).put("stream", true)
        }
        var lastError = "Unknown provider error"
        for (attempt in 0..2) {
            try {
                val requestBuilder = Request.Builder()
                    .url(endpoint)
                    .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                    .header("Accept", "text/event-stream, application/json")
                if (isAnthropic) {
                    requestBuilder.header("x-api-key", key)
                        .header("anthropic-version", "2023-06-01")
                } else {
                    requestBuilder.header("Authorization", "Bearer $key")
                }
                httpClient.newCall(requestBuilder.build()).execute().use { response ->
                    if (!response.isSuccessful) {
                        val responseText = response.body?.string().orEmpty()
                        val providerError = try { JSONObject(responseText).optJSONObject("error") ?: JSONObject() } catch (_: Exception) { JSONObject() }
                        val providerMessage = providerError.optString("message")
                        val providerCode = providerError.optString("code")
                        val providerType = providerError.optString("type")
                        val quotaExhausted = providerCode == "insufficient_quota" ||
                            providerCode == "credit_balance_exhausted" || providerType == "insufficient_quota" ||
                            providerMessage.contains("no credits remaining", true) ||
                            providerMessage.contains("credit balance", true)
                        val code = response.code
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
                    } else {
                        val contentType = response.header("Content-Type").orEmpty()
                        val responseBody = response.body ?: throw Exception("Provider returned an empty response body")
                        if (contentType.contains("text/event-stream", true)) {
                            val streamed = StringBuilder()
                            responseBody.charStream().buffered().use { reader ->
                                while (true) {
                                    val line = reader.readLine() ?: break
                                    if (!line.startsWith("data:")) continue
                                    val payload = line.removePrefix("data:").trim()
                                    if (payload == "[DONE]") break
                                    try {
                                        val event = JSONObject(payload)
                                        val delta = if (isAnthropic) {
                                            if (event.optString("type") == "content_block_delta")
                                                event.optJSONObject("delta")?.optString("text").orEmpty() else ""
                                        } else {
                                            event.optJSONArray("choices")?.optJSONObject(0)
                                                ?.optJSONObject("delta")?.optString("content").orEmpty()
                                        }
                                        if (delta.isNotEmpty()) {
                                            streamed.append(delta)
                                            onProgress(streamed.toString())
                                        }
                                    } catch (_: Exception) { }
                                }
                            }
                            if (streamed.isNotBlank()) return streamed.toString()
                            throw Exception("Provider returned no streamed answer.")
                        } else {
                            val raw = responseBody.string()
                            val json = JSONObject(raw)
                            val answer = if (isAnthropic) {
                                val blocks = json.optJSONArray("content") ?: JSONArray()
                                buildString {
                                    for (i in 0 until blocks.length()) {
                                        val block = blocks.optJSONObject(i)
                                        if (block?.optString("type") == "text") append(block.optString("text"))
                                    }
                                }
                            } else {
                                json.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")
                                    ?.optString("content").orEmpty()
                            }
                            if (answer.isBlank()) throw Exception("Provider returned an empty answer.")
                            onProgress(answer)
                            return answer
                        }
                    }
                }
            } catch (e: Exception) {
                lastError = e.message ?: e.javaClass.simpleName
                val retryable = lastError.contains("HTTP 408") || lastError.contains("HTTP 429") ||
                    lastError.contains("HTTP 500") || lastError.contains("HTTP 502") ||
                    lastError.contains("HTTP 503") || lastError.contains("HTTP 504") ||
                    lastError.contains("HTTP 529") || lastError.contains("timed out", true) ||
                    lastError.contains("UnknownHost", true) ||
                    lastError.contains("connection", true)
                if (!retryable || attempt == 2) throw Exception(lastError)
            }
            Thread.sleep(1200L * (attempt + 1))
        }
        throw Exception(lastError)
    }

    private fun startVoiceInput() {
        try {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "hi-IN")
                putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to Lucky AI")
            }
            startActivityForResult(intent, voiceRequest)
        } catch (_: Exception) { toast("Speech recognition is unavailable on this device") }
    }

    @Deprecated("Android compatibility callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == voiceRequest && resultCode == RESULT_OK) {
            val spoken = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
            if (!spoken.isNullOrBlank()) { input.setText(spoken); input.setSelection(input.text.length) }
        } else if (requestCode == attachmentRequest && resultCode == RESULT_OK) {
            data?.data?.let { handleAttachment(it) }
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
        worker.shutdownNow()
        if (::tts.isInitialized) { tts.stop(); tts.shutdown() }
        super.onDestroy()
    }
}
