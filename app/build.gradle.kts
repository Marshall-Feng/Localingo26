// app/build.gradle.kts
//
// What this file does: it builds the "app" module, the Android application, in Android Studio's standard folders
// (app/src/main/...). Every page is drawn by Jetpack Compose, with Compose's foundation library alone and no Material
// library; the colors, fonts and shapes come from the app's own theme files (res/values/theme_*.xml).
//
// How it fits: the library and the plugins are listed in gradle/libs.versions.toml.

plugins {
    // Kotlin support is built into this plugin (since version 9), so no Kotlin plugin is applied here.
    alias(libs.plugins.android.application)
    // The Compose compiler plugin: it turns the @Composable functions of the pages into code.
    alias(libs.plugins.kotlin.compose)
}

android {
    // The package name of the generated R class (R.string, R.color, ...) and the base of relative class names in the
    // manifest. The application id below is the app's identity on a phone.
    namespace = "com.localingo"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.localingo"
        // Android 12 and later.
        minSdk = 31
        // An app that targets Android 15 (API 35) or later is drawn edge to edge, behind the status bar and the
        // navigation bar; MainActivity asks for the same on older versions, and the pages keep clear of the bars.
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    // Only the app's own languages are packed: English, Spanish and Chinese (the folders values, values-es and
    // values-zh). A library's translations into other languages are left out, so the app never looks half translated.
    androidResources {
        localeFilters += listOf("en", "es", "zh")
    }

    buildFeatures {
        // Every page is drawn by Compose.
        compose = true
    }

    buildTypes {
        // The release build is unsigned: the demo needs no signed release, and it is built only to check that the
        // shrunk app still builds. The demo runs as a debug build.
        getByName("release") {
            // R8 removes the code and the resources nothing uses; the keep rules are in proguard-rules.pro.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    // Android's lint runs as `./gradlew lintDebug` (it needs one online run to fetch its own tool). It is left out of
    // the release build, where it would make assembleRelease fail on a computer that has not had that online run.
    lint {
        checkReleaseBuilds = false
    }

    // Java 17 for Java and Kotlin.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Jetpack Compose's foundation, which brings Compose's ui, runtime and animation at the same version, and
    // kotlinx-coroutines.
    implementation(libs.compose.foundation)
    constraints {
        // Compose brings kotlinx-coroutines 1.9.0; this raises it to 1.11.0, the version in the offline cache (see
        // gradle/libs.versions.toml). A constraint adds no library: it only sets the version of one already there.
        implementation(libs.kotlinx.coroutines.android)
    }
    // Gallito, the app's animated rooster: his own module (gallito/), used through com.localingo.gallito.Gallito.kt.
    implementation(project(":gallito"))
    // WorkManager dependency
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    implementation(libs.core)
}
