// build.gradle.kts (root): declares the Gradle plugins of the project and applies none of them here. Each module
// applies the plugins it needs: ":app" the Android plugin and the Compose compiler plugin (it turns the @Composable
// functions into code; it is part of Kotlin and has Kotlin's version). The plugins and their versions are listed once,
// in the version catalog gradle/libs.versions.toml (the names below, such as libs.plugins.kotlin.compose, come from
// it), so the versions are in one place.
//
// Android Gradle Plugin 9 carries its own Kotlin Gradle plugin (2.2.10). The project uses the newer Kotlin of the
// catalog (2.4.20), the version whose Compose compiler plugin is in the offline cache, so the Kotlin plugin is raised
// with the entry below, the documented route for a newer Kotlin than the built-in one ("Upgrade to a higher KGP
// version" in the AGP 9.0 release notes). Kotlin and the Compose compiler then have the same version.
buildscript {
    dependencies {
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:${libs.versions.kotlin.get()}")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
