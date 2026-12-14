package com.luckyai.assistant

import android.app.Activity
import android.app.ActivityManager
import android.os.Bundle
import android.os.Environment
import android.os.StatFs
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.io.File

class UpgradeCenterActivity : Activity() {
    private lateinit var report: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 28, 32, 28)
        }
        root.addView(TextView(this).apply {
            text = "LUCKY AI • UPGRADE CENTER"
            textSize = 22f
        })
        root.addView(TextView(this).apply {
            text = "Manage the next upgrades from one place. A module is marked ready only after its code and device tests pass."
            textSize = 14f
        })
        report = TextView(this).apply { textSize = 15f; setPadding(0, 24, 0, 24) }
        root.addView(report)
        root.addView(Button(this).apply {
            text = "CHECK DEVICE READINESS"
            setOnClickListener { refreshReport() }
        })
        root.addView(Button(this).apply {
            text = "BACK"
            setOnClickListener { finish() }
        })
        setContentView(root)
        refreshReport()
    }

    private fun refreshReport() {
        val memory = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memory)
        val stat = StatFs(Environment.getDataDirectory().path)
        val freeStorage = stat.availableBytes / (1024L * 1024L)
        val totalStorage = stat.totalBytes / (1024L * 1024L)
        val freeRam = memory.availMem / (1024L * 1024L)
        val totalRam = memory.totalMem / (1024L * 1024L)
        val modelDir = File(filesDir, "models")
        val modelBytes = modelDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        val modelMb = modelBytes / (1024L * 1024L)
        report.text = """
            DEVICE READINESS
            Available RAM: ${freeRam} MB / ${totalRam} MB
            Free storage: ${freeStorage} MB / ${totalStorage} MB
            Lucky AI model files: ${modelMb} MB

            CURRENT MODULE STATUS
            Online AI: available when a valid provider key is configured
            Provider fallback: implemented for compatible providers
            Voice: implemented; device test required
            Screen understanding: permission-based capture; device/provider test required
            Backup & Restore: added; build and restore test pending
            APK Builder: starter ZIP + GitHub Actions workflow; not one-tap

            NEXT UPGRADES — NOT YET INSTALLED
            Offline model runtime: pending
            Automatic online/offline routing: pending
            Signed model/extension updates: pending
            PC companion: architecture only

            OFFLINE MODEL SAFETY
            A 2 GB model file does not mean it can run in 2 GB RAM.
            Runtime memory and speed must be benchmarked on this phone before enabling downloads.
        """.trimIndent()
    }
}
