// build.gradle.kts (root): declares the two Gradle plugins of the project and applies none of them here. Each module
// applies the plugin it needs: ":app" the Android plugin, ":core" the Kotlin JVM plugin. The plugins and their versions
// are listed once, in the version catalog gradle/libs.versions.toml (the names below, such as libs.plugins.kotlin.jvm,
// come from it), so the versions are in one place.
//
// Android Gradle Plugin 9 carries its own Kotlin Gradle plugin (2.2.10). LiteRT-LM, the engine that runs a model on the
// phone, is compiled with Kotlin 2.4 and cannot be read by 2.2.10, so the Kotlin plugin is raised to the catalog's
// version with the entry below, the documented route for a newer Kotlin than the built-in one ("Upgrade to a higher KGP
// version" in the AGP 9.0 release notes). ":app" and ":core" then use the same compiler.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.jvm) apply false
}
