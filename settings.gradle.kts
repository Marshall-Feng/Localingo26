// settings.gradle.kts
//
// What this file does: it tells Gradle (the build tool Android Studio uses) the name of the project, which modules it
// has, and where to look for plugins and libraries. Gradle reads this file first, before any build file.
//
// How it fits: each module named below has its own build file (app/build.gradle.kts and gallito/build.gradle.kts). The
// plugins and their versions are listed once, in gradle/libs.versions.toml.

pluginManagement {
    // The places Gradle looks for the plugins the build files ask for (the Android plugin and the Kotlin plugins).
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
    resolutionStrategy {
        eachPlugin {
            // Gradle normally finds a plugin through a small "marker" file named after the plugin's id. The offline
            // cache of this computer holds the Compose compiler plugin itself but not its marker, so an offline build
            // would stop with "plugin not found". This rule names the plugin's real file directly. It is the same file
            // the marker would lead to, so a build with a network works the same way.
            if (requested.id.id == "org.jetbrains.kotlin.plugin.compose") {
                useModule("org.jetbrains.kotlin:compose-compiler-gradle-plugin:${requested.version}")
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

// ":app" is the Android application: the pages, the stories, the scripted AI and the resources.
// ":gallito" is Gallito, the app's animated rooster: his rig engine, his clips and his small Compose API.
include(":app")
include(":gallito")
