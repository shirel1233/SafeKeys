plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "app.safekeys"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.safekeys"
        minSdk = 26
        targetSdk = 35
        versionCode = 5
        versionName = "0.5.0"

        // Server for the optional analysis (see network/). Release must be HTTPS.
        // Placeholder until a real HTTPS host exists; until then release uses local mode only.
        buildConfigField("String", "SERVER_BASE_URL", "\"https://safekeys-server.invalid\"")
    }

    buildTypes {
        debug {
            // USB: run `adb reverse tcp:8000 tcp:8000` and this reaches the laptop's uvicorn.
            // Emulator: change it in Settings (debug builds only, long-press the server status line)
            // to http://10.0.2.2:8000.
            buildConfigField("String", "SERVER_BASE_URL", "\"http://localhost:8000\"")
        }
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    lint {
        // Newer AndroidX versions need compileSdk 36, which is not installed here.
        // Re-enable after installing SDK 36 and bumping compileSdk.
        disable += "GradleDependency"
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")

    // Local storage: settings, muted conversations (hashed) and anonymous daily counts only.
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.core:core-splashscreen:1.0.1")

    // Network for the optional server analysis. OkHttp: timeouts, connection handling, MockWebServer in tests.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // Gson: parses the small JSON responses. Reflection-free use (JsonParser) and no compiler plugin.
    implementation("com.google.code.gson:gson:2.11.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
