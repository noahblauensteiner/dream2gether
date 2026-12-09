// Shared logic for the phone, the Pi box and the laptop CLI.
// Keep it free of Android and java.io APIs so it can move to Kotlin Multiplatform later.
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin { jvmToolchain(21) }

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
