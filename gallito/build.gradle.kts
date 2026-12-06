// gallito/build.gradle.kts
//
// What this file does: it builds the "gallito" module, an Android library: Gallito, the app's animated rooster, with
// his own rig engine (the code that reads and draws his clips), his life on a page, his hint, and his clips in
// res/raw. Pages use him through the small Compose API of com.localingo.gallito.Gallito.kt and nothing else.
//
// How it fits: settings.gradle.kts includes this module and the app depends on it (app/build.gradle.kts). Its one
// library is Jetpack Compose's foundation (the version catalog's compose-foundation entry), the same one the app uses.
// The Android library plugin comes from the same Android Gradle plugin as the app's plugin, which the root build file
// already puts on the build's classpath, so it needs no version here.

plugins {
    // An Android library (Kotlin support is built into this plugin since version 9).
    id("com.android.library")
    // The Compose compiler plugin: it turns the @Composable functions of Gallito.kt into code.
    alias(libs.plugins.kotlin.compose)
}

android {
    // The package of the module's code and of its generated R class (R.raw.gallito_...).
    namespace = "com.localingo.gallito"
    compileSdk = 37

    defaultConfig {
        // The same lowest Android version as the app.
        minSdk = 31
    }

    buildFeatures {
        // The composables of Gallito.kt.
        compose = true
    }

    // Java 17 for Java and Kotlin, the same level as the app.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // Jetpack Compose's foundation, which brings Compose's ui, runtime and animation. "api" hands it on to the app:
    // the module's public functions use Compose's own types (Modifier, Dp, @Composable).
    api(libs.compose.foundation)
    constraints {
        // Not a new library: the version of one that Compose brings. Compose 1.12.1 asks for kotlinx-coroutines 1.9.0,
        // whose files the offline Gradle cache of this computer does not hold; it holds 1.11.0. This takes 1.11.0 here
        // too (the version catalog's entry, the same one the app uses), so the module builds offline.
        implementation(libs.kotlinx.coroutines.android)
    }
}


// This module is used only inside this project: the app builds with its code and resources directly and never needs
// the module packed as an AAR file (the file a library is published as). Packing that file reads the code's
// annotations with Android's lint tool, which comes only with an online build (the app's build file says the same of
// lint). So the three packing tasks are switched off, and the module and the app build offline, also with
// "./gradlew --offline assembleDebug" at the top of the project.
val aarPackingTasks: Set<String> = setOf(
    "extractDebugAnnotations", "syncDebugLibJars", "bundleDebugAar",
    "extractReleaseAnnotations", "syncReleaseLibJars", "bundleReleaseAar",
)
tasks.configureEach {
    if (name in aarPackingTasks) {
        enabled = false
    }
}
