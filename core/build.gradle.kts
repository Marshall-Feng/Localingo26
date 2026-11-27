// core/build.gradle.kts
//
// What this file does: it builds the "core" module. Core is plain Kotlin that runs on the Java virtual machine. It has
// no Android code and no library besides the Kotlin standard library.
//
// How it fits: the Android app (the ":app" module) uses core. Core holds the saved data and Gallito's rig engine
// (com.localingo.model) and the presenters (com.localingo.controller); it uses the AI module (com.localingo.ai), which
// is a module of its own (":AI_architecture", in AI_architecture/). The code is in core/src/main/java/, the standard
// place, so this file needs no folder settings. Because core has no Android classes, an Android import in this code
// does not compile.
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    // The Kotlin plugin for plain Kotlin. Its version is in gradle/libs.versions.toml.
    alias(libs.plugins.kotlin.jvm)
}

// Java 17 is the level the Android app is built for, so the code of this module may only use what runs there.
java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        // The same level for the Kotlin compiler. It is set here by hand because the usual way (a Gradle "toolchain")
        // would download a Java version when the running one is not 17, and nothing may be downloaded.
        jvmTarget = JvmTarget.JVM_17
    }
}

dependencies {
    // The AI module. "api" hands it on to every module that uses core, so the app reaches com.localingo.ai too.
    api(project(":AI_architecture"))
}
