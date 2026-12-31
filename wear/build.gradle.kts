plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.decoapps.mealieapp.wear"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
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
        minSdk = 33
        targetSdk = 36
        // Both from appVersion in gradle.properties: 1.2.3 is code 10203.
        // Phone: code × 10; watch: × 10 + 1, so the two never share a version code on Play.
        val appVersion = providers.gradleProperty("appVersion").get()
        versionCode = appVersion.split(".").fold(0) { code, part -> code * 100 + part.toInt() } * 10 + 1
        versionName = appVersion
    }

    signingConfigs {
        // The release key comes from the environment (GitHub secrets in CI).
        // Without it, release builds come out unsigned, as before.
        val keystore = providers.environmentVariable("RELEASE_KEYSTORE").orNull
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = providers.environmentVariable("RELEASE_KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("RELEASE_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("RELEASE_KEY_PASSWORD").get()
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            // No isShrinkResources: it drops the list in res/values/wear.xml, which only Google Play
            // Services reads, and then phone and watch never find each other.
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
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Robolectric downloads android-all from Maven Central (not its default mirror).
                it.systemProperty("robolectric.dependency.repo.url", "https://repo1.maven.org/maven2")
                // Screenshots are written only when asked: ./gradlew :wear:testDebugUnitTest -Proborazzi.record
                if (project.hasProperty("roborazzi.record")) it.systemProperty("roborazzi.test.record", "true")
            }
        }
    }
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.compose.ui)
    implementation(libs.play.services.wearable)
    implementation(libs.kotlinx.coroutines.play.services)
    // Recipe images, loaded through the phone relay (Ktor engine)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)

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
    implementation(libs.lifecycle.runtime.compose)

    // Compose Navigation for Wear OS (NOT the mobile version)
    implementation(libs.androidx.compose.navigation)

    // Testing
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    // Screenshot tests: Compose rendered on the JVM, no device needed.
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    // Fake image loading for screenshots
    testImplementation(libs.coil.test)
    testImplementation(libs.ktor.client.mock)
    testImplementation(composeBom)
    testImplementation(libs.ui.test.junit4)
    androidTestImplementation(libs.androidx.junit.v113)
    androidTestImplementation(libs.androidx.espresso.core.v340)
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.ui.test.manifest)
}
