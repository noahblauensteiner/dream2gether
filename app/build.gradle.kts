import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.dream2gether.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.dream2gether"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"
        // Modern phones only: whisper.cpp is built for 64-bit ARM.
        ndk { abiFilters += "arm64-v8a" }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildFeatures { compose = true }

    // Robolectric UI tests read the app's resources.
    testOptions { unitTests.isIncludeAndroidResources = true }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("app.dream2gether:core")
    implementation(project(":llama"))
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.documentfile)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(kotlin("test-junit"))
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.androidx.test.ext.junit)
    testImplementation(libs.robolectric)
    // The test activity for UI tests, in debug builds only, never in what you install from release.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

// UI tests need the debug-only test activity; release builds run the same code without it.
tasks.matching { it.name == "testReleaseUnitTest" }.configureEach { enabled = false }

// Robolectric's Android runtime comes through Gradle (cached, retried) instead of Robolectric's own
// downloader, which fails on CI runners now and then. Robolectric then runs offline.
val robolectricRuntime: Configuration by configurations.creating { isTransitive = false }
dependencies { robolectricRuntime(libs.robolectric.android.all) }
val robolectricJars = tasks.register<Sync>("robolectricJars") {
    from(robolectricRuntime)
    into(layout.buildDirectory.dir("robolectric-jars"))
}
tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "skipped", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
    dependsOn(robolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", layout.buildDirectory.dir("robolectric-jars").get().asFile.absolutePath)
}

// Privacy guard: the merged manifest (ours plus every library's) may only ask for the permissions
// below, never the network, and backups must stay off. Runs as part of `check`, so CI fails if a
// dependency sneaks anything in.
val allowedPermissions = setOf(
    "android.permission.RECORD_AUDIO",
    "android.permission.FOREGROUND_SERVICE",
    "android.permission.FOREGROUND_SERVICE_MICROPHONE",
    "android.permission.POST_NOTIFICATIONS",
    // The optional app lock (B-503): lets the app show the system fingerprint / PIN prompt.
    // A normal permission with no data access; the prompt itself runs in the system.
    "android.permission.USE_BIOMETRIC",
)

androidComponents {
    onVariants { variant ->
        val manifest = variant.artifacts.get(SingleArtifact.MERGED_MANIFEST)
        val guard = tasks.register("check${variant.name.replaceFirstChar { it.uppercase() }}Privacy") {
            inputs.file(manifest)
            doLast {
                val text = manifest.get().asFile.readText()
                val asked = Regex("""<uses-permission[^>]*android:name="([^"]+)"""").findAll(text).map { it.groupValues[1] }.toSet()
                // androidx.core's own app-private permission for its receivers is harmless.
                val unexpected = asked.filterNot { it in allowedPermissions || it.endsWith(".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION") }
                if (unexpected.isNotEmpty()) throw GradleException("Privacy: the app must not ask for $unexpected")
                if ("android:allowBackup=\"false\"" !in text) throw GradleException("Privacy: android:allowBackup must be false")
            }
        }
        tasks.named("check") { dependsOn(guard) }
    }
}
