package com.luckyai.assistant

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

class BackupRestoreActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("lucky_ai_private", MODE_PRIVATE) }
    private val createBackupRequest = 810
    private val restoreBackupRequest = 811

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 36, 36, 36)
        }
        layout.addView(TextView(this).apply {
            text = "LUCKY AI • BACKUP & RESTORE\n\nBackup exports chat history and settings. API keys and encrypted credentials are deliberately excluded for safety."
            textSize = 17f
        })
        layout.addView(Button(this).apply {
            text = "EXPORT BACKUP"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                    putExtra(Intent.EXTRA_TITLE, "lucky-ai-backup.json")
                }
                startActivityForResult(intent, createBackupRequest)
            }
        })
        layout.addView(Button(this).apply {
            text = "RESTORE BACKUP"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "application/json"
                }
                startActivityForResult(intent, restoreBackupRequest)
            }
        })
        layout.addView(Button(this).apply {
            text = "BACK"
            setOnClickListener { finish() }
        })
        setContentView(layout)
    }

    @Deprecated("Android compatibility callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val uri = data?.data ?: return
        try {
            when (requestCode) {
                createBackupRequest -> {
                    val settings = JSONObject()
                    for ((key, value) in prefs.all) {
                        if (isSensitive(key)) continue
                        when (value) {
                            is String -> settings.put(key, value)
                            is Boolean, is Int, is Long, is Float -> settings.put(key, value)
                        }
                    }
                    val backup = JSONObject()
                        .put("format", "lucky-ai-backup")
                        .put("version", 1)
                        .put("settings", settings)
                    contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                        it.write(backup.toString(2))
                    } ?: throw IllegalStateException("Could not open backup file")
                    toast("Backup exported. API keys were not included.")
                }
                restoreBackupRequest -> {
                    val raw = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Could not read backup file")
                    val backup = JSONObject(raw)
                    require(backup.optString("format") == "lucky-ai-backup" && backup.optInt("version") == 1) {
                        "Unsupported backup format"
                    }
                    val settings = backup.optJSONObject("settings") ?: throw IllegalArgumentException("Backup settings missing")
                    val editor = prefs.edit()
                    val keys = settings.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (isSensitive(key)) continue
                        val value = settings.get(key)
                        when (value) {
                            is String -> editor.putString(key, value)
                            is Boolean -> editor.putBoolean(key, value)
                            is Int -> editor.putInt(key, value)
                            is Long -> editor.putLong(key, value)
                            is Double -> editor.putFloat(key, value.toFloat())
                        }
                    }
                    editor.apply()
                    toast("Backup restored. API keys were left unchanged; reopen Lucky AI.")
                    finish()
                }
            }
        } catch (e: Exception) {
            toast("Backup operation failed: ${e.message ?: "invalid file"}")
        }
    }

    private fun isSensitive(key: String): Boolean {
        val normalized = key.lowercase()
        return normalized.contains("api_key") || normalized.contains("token") ||
            normalized.contains("secret") || normalized.contains("password")
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
