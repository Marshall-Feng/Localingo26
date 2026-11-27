// app/build.gradle.kts
//
// What this file does: it builds the "app" module, the Android application: the screens, the phone services and the
// app's resources and assets, in Android Studio's standard folders (app/src/main/..., and app/src/debug/... for what
// only a debug build carries: the Demo's scripted replies and the sample learners). There is no AndroidX, no Material
// Components and no Compose: the screens use the Android framework's own views and XML layouts, and Gallito is drawn by
// the app's own rig engine.
//
// How it fits: the app uses the ":core" module (the saved data, the presenters, and through it the AI module of
// ":AI_architecture") and one library,
// LiteRT-LM (the engine that runs a language model on the phone), listed in gradle/libs.versions.toml.

import java.io.File
import java.util.Base64
import java.util.Properties

plugins {
    // Kotlin support is built into this plugin (since version 9), so no Kotlin plugin is applied here.
    alias(libs.plugins.android.application)
}

// ---- The release signing key ----
// The key that signs a release build is the team's and lives outside the repository: a properties file with four lines
// (storeFile, storePassword, keyAlias, keyPassword) at ~/.localingo/keystore.properties, or where the environment
// variable LOCALINGO_KEYSTORE_PROPERTIES says. Nothing of it is ever committed. Without that file a release build is
// simply unsigned, which is fine for checking that it builds.
val keystoreProperties: Properties = Properties()
val keystorePath: String = System.getenv("LOCALINGO_KEYSTORE_PROPERTIES")
    ?: "${System.getProperty("user.home")}/.localingo/keystore.properties"
val keystoreFile: File = File(keystorePath)
if (keystoreFile.isFile) {
    keystoreFile.inputStream().use { input -> keystoreProperties.load(input) }
}

// ---- The test keys of a debug build ----
// The team keeps one key file for each provider outside every repository: ~/.localingo/test_keys/<provider>.txt
// (groq.txt, gemini.txt, openrouter.txt; the environment variable LOCALINGO_TEST_KEYS_DIR can name another folder). A
// DEBUG build reads the files that exist (trimmed) into the BuildConfig field TEST_KEYS, and at its start the app saves
// each key into its encrypted key store (App.kt, TestKeys.kt). The text is "provider:base64,provider:base64": a light
// encoding so that a text search of the build folders does not show a key as it is. It is against accidental printing,
// not a protection: the key is plain text for anyone who unpacks a debug APK, so a debug APK is never shared. The
// RELEASE build type sets the same field to an empty text and reads no key file, so a release build never carries a
// key. Nothing here prints a key. A debug build without the keys (it then uses the Demo) is made with the Gradle
// property localingo.testKeys set to off.
fun testKeysField(): String {
    if (providers.gradleProperty("localingo.testKeys").orNull == "off") {
        return ""
    }
    val keyFolder = File(
        System.getenv("LOCALINGO_TEST_KEYS_DIR") ?: "${System.getProperty("user.home")}/.localingo/test_keys",
    )
    val entries = ArrayList<String>()
    for (provider in listOf("groq", "gemini", "openrouter")) {
        val keyFile = File(keyFolder, "$provider.txt")
        if (!keyFile.isFile) {
            continue
        }
        val key = keyFile.readText(Charsets.UTF_8).trim()
        if (key.isNotEmpty()) {
            entries.add(provider + ":" + Base64.getEncoder().encodeToString(key.toByteArray(Charsets.UTF_8)))
        }
    }
    return entries.joinToString(",")
}

android {
    // The package name of the generated R class (R.string, R.color, ...) and the base of relative class names in the
    // manifest. The application id below is the app's identity on a phone.
    namespace = "com.localingo"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.localingo"
        // Android 12: the first version with the on-device speech recognizer the app uses.
        minSdk = 31
        // An app that targets Android 15 (API 35) or later is drawn edge to edge, behind the status bar and the
        // navigation bar (see SystemBars.kt and Insets.kt).
        targetSdk = 37
        versionCode = 1
        versionName = "0.1"
    }

    signingConfigs {
        // Made only when the team's properties file names a key store.
        if (keystoreProperties.containsKey("storeFile")) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    // Only the app's own languages are packed: English, Spanish and Chinese (UI_LANGUAGES in UiLanguages.kt and the
    // folders values, values-es and values-zh). A library's translations into other languages are left out, so the app
    // never looks half translated; a new app language is added here, in that list and as a resource folder.
    androidResources {
        localeFilters += listOf("en", "es", "zh")
    }

    buildFeatures {
        // The generated BuildConfig class carries the field TEST_KEYS (see above).
        buildConfig = true
    }

    buildTypes {
        getByName("debug") {
            buildConfigField("String", "TEST_KEYS", "\"${testKeysField()}\"")
        }
        getByName("release") {
            // A release build never carries a key.
            buildConfigField("String", "TEST_KEYS", "\"\"")
            // null when there is no key: the release build is then unsigned.
            signingConfig = signingConfigs.findByName("release")
            // R8 removes the code and the resources nothing uses; the keep rules are proguard-rules.pro and
            // res/raw/keep.xml.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Only 64-bit ARM phones: the model engine's native library is large, and other phones are rare.
            ndk { abiFilters += "arm64-v8a" }
        }
    }

    // Android's lint runs as `./gradlew lintDebug` (it needs one online run to fetch its own tool). It is left out of
    // the release build, where it would make assembleRelease fail on a computer that has not had that online run.
    lint {
        checkReleaseBuilds = false
    }

    // Java 17 for Java and Kotlin, the same level as the core module.
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    // The saved data and the presenters, and through core the AI module (":AI_architecture").
    implementation(project(":core"))
    // LiteRT-LM, the engine that runs a language model file on the phone (used only in view/platform, GemmaEngine.kt).
    implementation(libs.litertlm.android)
}
