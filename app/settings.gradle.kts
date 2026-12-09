// The Android app is its own Gradle build, so the main build (core, cli) never needs the Android SDK.
// Build it with `./gradlew -p app build` on a machine with the SDK (Android Studio: open this folder).
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
    versionCatalogs {
        create("libs") { from(files("../gradle/libs.versions.toml")) }
    }
}

rootProject.name = "dream2gether-app"

// `core` comes straight from the main build.
includeBuild("..")

// llama.cpp in its own module (see llama/build.gradle.kts).
include(":llama")
