plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

val ciStorePath = System.getenv("LUCKY_SIGNING_STORE_FILE")
val ciStorePassword = System.getenv("LUCKY_SIGNING_STORE_PASSWORD")
val ciKeyAlias = System.getenv("LUCKY_SIGNING_KEY_ALIAS")
val ciKeyPassword = System.getenv("LUCKY_SIGNING_KEY_PASSWORD")
val hasCiSigning = !ciStorePath.isNullOrBlank() &&
    !ciStorePassword.isNullOrBlank() &&
    !ciKeyAlias.isNullOrBlank() &&
    !ciKeyPassword.isNullOrBlank()

android {
    namespace = "com.luckyai.assistant"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.luckyai.assistant"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
    }
    if (hasCiSigning) {
        signingConfigs {
            create("ciStable") {
                storeFile = file(ciStorePath!!)
                storePassword = ciStorePassword
                keyAlias = ciKeyAlias
                keyPassword = ciKeyPassword
            }
        }
    }
    buildTypes {
        getByName("debug") {
            if (hasCiSigning) signingConfig = signingConfigs.getByName("ciStable")
        }
        getByName("release") {
            isMinifyEnabled = false
            if (hasCiSigning) signingConfig = signingConfigs.getByName("ciStable")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
