import java.util.Properties

plugins {
    id("com.android.application")
}

// The key that signs release builds. GitHub Actions passes it in environment variables; on your own
// PC it's read from a file outside the project, which scripts/new-release-key.ps1 writes. Without
// either, the release APK is built unsigned (and won't install).
val releaseSigning: Map<String, String>? = run {
    val env = System.getenv()
    val keystore = env["ALOG_KEYSTORE_FILE"]
    if (keystore != null) {
        val password = env["ALOG_KEYSTORE_PASSWORD"]
            ?: error("ALOG_KEYSTORE_FILE is set but ALOG_KEYSTORE_PASSWORD isn't")
        mapOf(
            "storeFile" to keystore,
            "storePassword" to password,
            "keyAlias" to (env["ALOG_KEY_ALIAS"] ?: "activity-logger"),
            "keyPassword" to (env["ALOG_KEY_PASSWORD"] ?: password),
        )
    } else {
        val file = File(System.getProperty("user.home"), ".android-release/activity-logger.properties")
        if (!file.isFile) {
            null
        } else {
            val properties = Properties().apply { file.inputStream().use { load(it) } }
            properties.stringPropertyNames().associateWith { properties.getProperty(it) }
        }
    }
}

android {
    namespace = "com.wspai.activitylogger"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.wspai.activitylogger"
        minSdk = 26
        targetSdk = 36
        // Raise both for every release; the release tag must be "v" + versionName.
        versionCode = 2
        versionName = "0.2.0"
    }

    signingConfigs {
        if (releaseSigning != null) {
            create("release") {
                storeFile = file(releaseSigning.getValue("storeFile"))
                storePassword = releaseSigning.getValue("storePassword")
                keyAlias = releaseSigning.getValue("keyAlias")
                keyPassword = releaseSigning.getValue("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
        }
    }

    buildFeatures {
        viewBinding = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.health.connect:connect-client:1.1.0")
    implementation("androidx.appcompat:appcompat:1.8.0")
    implementation("com.google.android.material:material:1.14.0")
    implementation("androidx.activity:activity-ktx:1.13.0")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
}
