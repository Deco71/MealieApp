plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.decoapps.mealieapp.wear"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    dependenciesInfo {
        // Disables dependency metadata when building APKs.
        includeInApk = false
        // Disables dependency metadata when building Android App Bundles.
        includeInBundle = false
    }

    defaultConfig {
        // Must match the phone app's applicationId for the Wearable Data Layer to work.
        applicationId = "com.decoapps.mealieapp"
        minSdk = 35
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.compose.ui)
    implementation(libs.play.services.wearable)
    implementation(libs.datastore.preferences)

    val composeBom = platform(libs.compose.bom)

    // General compose dependencies
    implementation(composeBom)
    implementation(libs.activity.compose)
    implementation(libs.androidx.ui.tooling.preview)

    // Compose for Wear OS dependencies
    implementation(libs.compose.material3)
    implementation(libs.material.icons.extended)

    // Foundation is additive, so you can use the mobile version in your Wear OS app.
    implementation(libs.compose.foundation)

    // Wear OS preview annotations
    implementation(libs.androidx.compose.ui.tooling)

    // View model and lifecycle dependencies
    implementation(libs.lifecycle.runtime.ktx)
    implementation(libs.lifecycle.viewmodel.compose)

    // Compose Navigation for Wear OS (NOT the mobile version)
    implementation(libs.androidx.compose.navigation)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit.v113)
    androidTestImplementation(libs.androidx.espresso.core.v340)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
}
