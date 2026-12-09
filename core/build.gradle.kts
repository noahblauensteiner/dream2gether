// Shared logic for the phone, the Pi box and the laptop CLI.
// Keep it free of Android and java.io APIs so it can move to Kotlin Multiplatform later.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

group = "app.dream2gether"

kotlin {
    jvmToolchain(21)
    // Java 17 bytecode, so the Android app can use core too.
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    api(libs.kotlinx.serialization.json)
    api(libs.kotlinx.datetime)
    testImplementation(kotlin("test"))
    testImplementation(libs.snakeyaml)
}

tasks.test {
    useJUnitPlatform()
    // EvalSetTest checks the eval set at the repo root.
    inputs.dir(rootProject.file("eval/cases")).withPropertyName("evalCases")
}
