package com.luckyai.assistant

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class AppBuilderActivity : Activity() {
    private lateinit var projectName: EditText
    private lateinit var packageName: EditText
    private var pendingZip: ByteArray? = null
    private val saveRequest = 811

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(24, 24, 24, 24)
            setBackgroundColor(Color.rgb(7, 13, 27))
        }
        root.addView(TextView(this).apply {
            text = "LUCKY AI • APK BUILDER STUDIO"
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.rgb(65, 211, 245))
        })
        root.addView(TextView(this).apply {
            text = "Create an Android starter project and export its ZIP. GitHub Actions builds the APK in the cloud, so your phone does not compile Android locally."
            setTextColor(Color.LTGRAY)
            textSize = 14f
        })
        projectName = EditText(this).apply { hint = "Project name"; setTextColor(Color.WHITE); setSingleLine(true) }
        packageName = EditText(this).apply { hint = "Package name"; setText("com.example.myapp"); setTextColor(Color.WHITE); setSingleLine(true) }
        root.addView(projectName)
        root.addView(packageName)
        root.addView(button("CREATE PROJECT ZIP") { createZip() })
        root.addView(button("OPEN GITHUB ACTIONS") {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/ganga1111marlboro-jpg/Lucky-ai-/actions")))
        })
        root.addView(button("BACK") { finish() })
        root.addView(TextView(this).apply {
            text = "After export: upload/extract the ZIP into a GitHub repository, open Actions, run Android APK Build, then download the APK artifact. GitHub sign-in and write access are required. Cloud usage is subject to GitHub limits."
            setTextColor(Color.LTGRAY)
            textSize = 12f
        })
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        setTextColor(Color.WHITE)
        setBackgroundColor(Color.rgb(34, 57, 83))
        setOnClickListener { action() }
    }

    private fun createZip() {
        val name = projectName.text.toString().filter { it in "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789 _-" }.take(40).trim().ifBlank { "My Android App" }
        val pkg = packageName.text.toString().trim()
        if (!pkg.matches(Regex("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)+"))) {
            Toast.makeText(this, "Invalid package. Example: com.example.myapp", Toast.LENGTH_LONG).show()
            return
        }
        val safe = name.replace(Regex("[^A-Za-z0-9_-]"), "-").trim('-').ifBlank { "MyApp" }
        val pkgPath = pkg.replace('.', '/')
        val files = linkedMapOf(
            "README.md" to "Created with Lucky AI APK Builder. Upload this project to GitHub, then run Android APK Build in Actions.",
            "settings.gradle.kts" to "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\ndependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); repositories { google(); mavenCentral() } }\nrootProject.name = \"$safe\"\ninclude(\":app\")\n",
            "build.gradle.kts" to "plugins { id(\"com.android.application\") version \"8.7.3\" apply false; id(\"org.jetbrains.kotlin.android\") version \"2.0.21\" apply false }\n",
            "gradle.properties" to "org.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8\nandroid.useAndroidX=true\nkotlin.code.style=official\n",
            "app/build.gradle.kts" to "plugins { id(\"com.android.application\"); id(\"org.jetbrains.kotlin.android\") }\nandroid { namespace = \"$pkg\"; compileSdk = 35; defaultConfig { applicationId = \"$pkg\"; minSdk = 23; targetSdk = 35; versionCode = 1; versionName = \"1.0\" } }\n",
            "app/src/main/AndroidManifest.xml" to "<manifest xmlns:android=\"http://schemas.android.com/apk/res/android\"><application android:theme=\"@android:style/Theme.Material.Light.NoActionBar\" android:label=\"$name\"><activity android:name=\".MainActivity\" android:exported=\"true\"><intent-filter><action android:name=\"android.intent.action.MAIN\"/><category android:name=\"android.intent.category.LAUNCHER\"/></intent-filter></activity></application></manifest>",
            "app/src/main/java/$pkgPath/MainActivity.kt" to "package $pkg\n\nimport android.app.Activity\nimport android.os.Bundle\nimport android.widget.TextView\n\nclass MainActivity : Activity() { override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContentView(TextView(this).apply { text = \"$name is ready. Built with Lucky AI.\"; textSize = 22f }) } }\n",
            ".github/workflows/android-build.yml" to "name: Android APK Build\non:\n  workflow_dispatch:\n  push:\n    branches: [ main ]\npermissions:\n  contents: read\njobs:\n  build:\n    runs-on: ubuntu-latest\n    steps:\n      - uses: actions/checkout@v4\n      - uses: actions/setup-java@v4\n        with:\n          distribution: temurin\n          java-version: \"17\"\n      - uses: android-actions/setup-android@v3\n      - uses: gradle/actions/setup-gradle@v4\n        with:\n          gradle-version: \"8.9\"\n      - name: Build debug APK\n        run: gradle --no-daemon :app:assembleDebug\n      - uses: actions/upload-artifact@v4\n        with:\n          name: android-debug-apk\n          path: app/build/outputs/apk/debug/*.apk\n          if-no-files-found: error\n"
        )
        try {
            val out = java.io.ByteArrayOutputStream()
            ZipOutputStream(out).use { zip ->
                files.forEach { (path, content) ->
                    zip.putNextEntry(ZipEntry("$safe/$path"))
                    zip.write(content.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            pendingZip = out.toByteArray()
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "application/zip"
                putExtra(Intent.EXTRA_TITLE, "$safe-project.zip")
            }
            startActivityForResult(intent, saveRequest)
        } catch (e: Exception) {
            Toast.makeText(this, "ZIP create failed: " + (e.message ?: "unknown"), Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Android compatibility callback")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == saveRequest && resultCode == RESULT_OK) {
            val uri = data?.data
            val bytes = pendingZip
            if (uri != null && bytes != null) {
                try {
                    contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                    Toast.makeText(this, "Project ZIP saved. Upload it to GitHub to build the APK.", Toast.LENGTH_LONG).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "ZIP export failed: " + (e.message ?: "unknown"), Toast.LENGTH_LONG).show()
                }
            }
            pendingZip = null
        }
    }
}
