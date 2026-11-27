// settings.gradle.kts
//
// What this file does: it tells Gradle (the build tool Android Studio uses) the name of the project, which modules it
// has, and where to look for plugins and libraries. Gradle reads this file first, before any build file.
//
// How it fits: each module named below has its own build file (AI_architecture/build.gradle.kts,
// core/build.gradle.kts and app/build.gradle.kts). The plugins and their versions are listed once, in
// gradle/libs.versions.toml.

pluginManagement {
    // The places Gradle looks for the plugins the build files ask for (the Android plugin and the Kotlin plugin).
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            // Gradle normally finds the Kotlin plugin through a small "marker" file named after the plugin's id. The
            // offline cache of this computer holds the plugin itself but not that marker, so an offline build would
            // stop with "plugin not found". This rule names the plugin's real file directly. It is the same file the
            // marker would lead to, so a build with a network works the same way.
            if (requested.id.id == "org.jetbrains.kotlin.jvm") {
                useModule("org.jetbrains.kotlin:kotlin-gradle-plugin:${requested.version}")
            }
        }
    }
    // There is no "toolchain resolver" plugin on purpose: it downloads Java versions, and this project never
    // downloads anything by itself.
}

dependencyResolutionManagement {
    // A module may not name places of its own: every library comes from the two places below.
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "Localingo"

// ":AI_architecture" is the AI module (com.localingo.ai) with its own tests, plain Kotlin with no Android code.
// ":core" is plain Kotlin too: the saved data and the presenters; it uses the AI module. ":app" is the Android
// application: the screens, the phone services and the resources.
include(":AI_architecture")
include(":core")
include(":app")
