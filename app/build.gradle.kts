import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val suuntoProps = Properties().apply {
    val file = rootProject.file("suunto.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun suuntoProp(key: String, default: String = ""): String {
    val value = suuntoProps.getProperty(key, default).trim()
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
    return "\"$value\""
}

android {
    namespace = "com.juanluishg.suuntohealthsync"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.juanluishg.suuntohealthsync"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"

        buildConfigField("String", "SUUNTO_BASE_URL", suuntoProp("SUUNTO_BASE_URL", "https://cloudapi.suunto.com"))
        buildConfigField("String", "SUUNTO_SUBSCRIPTION_KEY", suuntoProp("SUUNTO_SUBSCRIPTION_KEY"))
        buildConfigField("String", "SUUNTO_CLIENT_ID", suuntoProp("SUUNTO_CLIENT_ID"))
        buildConfigField("String", "SUUNTO_CLIENT_SECRET", suuntoProp("SUUNTO_CLIENT_SECRET"))
        buildConfigField("String", "SUUNTO_REDIRECT_URI", suuntoProp("SUUNTO_REDIRECT_URI", "suuntohealthsync://oauth/callback"))
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.androidx.compose.ui.tooling)

    // Health Connect SDK
    implementation("androidx.health.connect:connect-client:1.1.0")

    // WorkManager + Coroutines
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Red y JSON ligero
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.json:json:20240303")
}
