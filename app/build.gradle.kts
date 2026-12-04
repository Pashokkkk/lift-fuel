import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Secrets stay out of git: local.properties is in .gitignore.
// Add a line GEMINI_API_KEY=... (free key from Google AI Studio) to analyse meal photos with Gemini;
// without it the app uses the offline demo analyzer.
val localProperties = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "com.example.liftfuel"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.liftfuel"
        // Android 8.0+: java.time is built in and this covers nearly every phone still in use.
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField("String", "GEMINI_API_KEY", "\"${localProperties.getProperty("GEMINI_API_KEY", "")}\"")
        // A stable Flash model with a free tier; if it is busy the app also tries Flash-Lite and the newest Flash.
        buildConfigField("String", "GEMINI_MODEL", "\"${localProperties.getProperty("GEMINI_MODEL", "gemini-3.5-flash")}\"")
    }

    buildTypes {
        debug {
            // Debug builds start with the demo user "Alex" and five weeks of history.
            buildConfigField("boolean", "SEED_DEMO_DATA", "true")
        }
        release {
            // Release builds only get the food / exercise / template catalog.
            buildConfigField("boolean", "SEED_DEMO_DATA", "false")
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    // Room writes the schema as JSON to app/schemas. Commit it: it documents the database
    // and is needed later to test migrations.
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)

    // MVVM: viewModel() in Compose and collectAsStateWithLifecycle()
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // Local database
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Barcode scanner (Google Play services, no camera permission)
    implementation(libs.play.services.code.scanner)
    // Daily reminders: runs survive app restarts and reboots.
    implementation(libs.androidx.work.runtime)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
