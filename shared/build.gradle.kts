plugins {
    alias(libs.plugins.android.library)
    kotlin("plugin.serialization")
    // Markdown is drawn by one renderer for phone and watch (MarkdownView.kt)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.decoapps.mealieapp.shared"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 31

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // R8 rules for the libraries this module brings in; applied to the phone and watch apps.
        consumerProguardFiles("consumer-rules.pro")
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
    buildFeatures {
        compose = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(platform(libs.compose.bom))
    api(libs.ui.graphics)
    // Markdown in recipe steps, descriptions and notes (pure Kotlin, multiplatform)
    implementation(libs.markdown)
    api(libs.ui.text)
    implementation(libs.androidx.foundation)
    implementation(libs.core.ktx)
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.datetime)
    api(libs.ktor.client.core)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.ktor.client.content.negotiation)
    implementation(libs.ktor.serialization.kotlinx.json)
    // Sends shopping list ticks made offline, even with the app closed
    implementation(libs.work.runtime)
    // Cooking progress shared by phone and watch (Wearable Data Layer)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.mock)
    // Real HTTPS server with a self-signed certificate for the TOFU tests
    testImplementation(libs.okhttp.tls)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}
