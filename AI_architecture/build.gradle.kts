// AI_architecture/build.gradle.kts
//
// What this file does: it builds the AI module (the package com.localingo.ai) as a module of its own, and runs its
// tests. The module is plain Kotlin on the Java virtual machine: no Android code and no library besides the Kotlin
// standard library. Its tests may use two test-only libraries: kotlin.test on JUnit 5, and
// LiteRT-LM's desktop build, which runs the phone's own Gemma file on this computer. Neither is ever part of the app.
//
// How it fits: ":core" uses this module (and hands it on to ":app"). The code is in AI_architecture/src/main/java/ and
// the tests in AI_architecture/src/test/java/, the standard places. The tests read the prompts and the Demo's replies
// where the app keeps them (app/src/main/assets/ai/ and app/src/debug/assets/ai/) and the local models in AI_models/.
// One command runs every test./gradlew --offline:AI_architecture:test (AI_architecture/README.md).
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
    // kotlin.test on JUnit 5: the test functions (@Test) and checks (assertEquals, assertIs). It brings JUnit 5 and the
    // part that lets Gradle and Android Studio run JUnit tests. JUnit's "apiguardian" jar is left out: it only marks
    // the status of JUnit's own functions (annotations for JUnit's developers), and the tests compile and run without it.
    testImplementation(libs.kotlin.test.junit5) {
        exclude(group = "org.apiguardian")
    }
    // LiteRT-LM's desktop build: the model tests run Gemma with it through the module's phone port, as the app does.
    testImplementation(libs.litertlm.jvm)
}

// The one online step of the tests: it downloads the test libraries above into Gradle's cache, so that every later run
// works offline. The team runs it once on a computer (and again only when a test library changes):
//./gradlew:AI_architecture:getTestLibraries
tasks.register("getTestLibraries") {
    doLast {
        // Both lists: what the tests are compiled with and what they run with.
        val compileFiles = configurations.getByName("testCompileClasspath").resolve()
        val runFiles = configurations.getByName("testRuntimeClasspath").resolve()
        println("The test libraries are in Gradle's cache (${compileFiles.size} and ${runFiles.size} files). " +
            "The tests now run offline.")
    }
}

tasks.test {
    useJUnitPlatform {
        // "-PaiTests=fast" leaves out the tests that run a local model (they take minutes); without it every test runs,
        // and a model test whose file is missing from AI_models/ is skipped with the reason.
        if (providers.gradleProperty("aiTests").orNull == "fast") {
            excludeTags("model")
        }
    }
    // The tests find the project's files (the prompts, the Demo's replies, AI_models/) from this folder.
    systemProperty("localingo.projectFolder", rootDir.path)
    // Gemma runs on the CPU in the tests; "-PaiGemmaBackend=GPU" tries the GPU (LiteRtPhoneWriters.kt says why).
    systemProperty("localingo.gemmaBackend", providers.gradleProperty("aiGemmaBackend").getOrElse("CPU"))
    // The Gemma tests run Gemma 4 E2B; "-PaiGemmaModel=gemma-4-e4b" runs them on the larger Gemma 4 E4B.
    systemProperty("localingo.gemmaModel", providers.gradleProperty("aiGemmaModel").getOrElse("gemma-4-e2b"))
    // The tests read files outside this module (a prompt, a scripted reply, a model), which Gradle does not watch, so
    // the tests run every time they are asked for instead of being skipped as "up to date".
    outputs.upToDateWhen { false }
    // Show each test's name and outcome, and the full reason of a failure, in the build output.
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStandardStreams = true
    }
}
