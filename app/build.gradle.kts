plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
dependencies {
    implementation("com.tom-roush:pdfbox-android:2.0.27.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
android {
    namespace = "com.luckyai.assistant"
    compileSdk = 35
    defaultConfig { applicationId = "com.luckyai.assistant"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1.0" }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}