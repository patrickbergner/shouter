import com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask

plugins {
    // Not applied: it pins the Kotlin Gradle plugin that AGP's built-in Kotlin support runs with
    kotlin("jvm") version "2.5.0" apply false
    kotlin("plugin.serialization") version "2.5.0"
    kotlin("plugin.compose") version "2.5.0"
    id("com.android.application") version "9.5.3"
    id("io.github.ben-manes.versions") version "0.67.0"
}

val activityVersion = "1.13.0"
val androidxTestVersion = "1.7.0"
val androidxTestJunitVersion = "1.3.0"
val composeBomVersion = "2026.12.00"
val coreKtxVersion = "1.19.1"
val coroutinesVersion = "1.11.0"
val junit4Version = "4.13.2"
val lifecycleVersion = "2.11.1"
val serializationVersion = "1.13.0"

// The one version of Shouter is the file VERSION next to android/. versionCode follows from it, so a
// higher version always has a higher code, which Android requires to install it as an update.
val shouterVersion = providers.fileContents(layout.projectDirectory.file("../VERSION")).asText.get().trim()
val shouterVersionCode = Regex("""(\d+)\.(\d{1,3})\.(\d{1,3})""").matchEntire(shouterVersion)
    ?.destructured?.let { (major, minor, patch) -> major.toInt() * 1_000_000 + minor.toInt() * 1_000 + patch.toInt() }
    ?: throw GradleException("VERSION must be major.minor.patch with minor and patch below 1000, not \"$shouterVersion\"")

android {
    namespace = "io.emontis.shouter"
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        applicationId = "io.emontis.shouter"
        // Android 14 as the floor: Path.getPathIterator (SVG export) is its newest API used here
        minSdk = 34
        targetSdk = 37
        versionCode = shouterVersionCode
        versionName = shouterVersion
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // The release key and its password come through the environment (.github/workflows/release.yml
    // sets them). Without SHOUTER_KEYSTORE the release APK comes out unsigned.
    val releaseKeystore = providers.environmentVariable("SHOUTER_KEYSTORE").orNull
    signingConfigs {
        if (releaseKeystore != null) create("release") {
            storeFile = file(releaseKeystore)
            storePassword = providers.environmentVariable("SHOUTER_KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("SHOUTER_KEY_ALIAS").orNull ?: "shouter"
            keyPassword = providers.environmentVariable("SHOUTER_KEY_PASSWORD").orNull ?: storePassword
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            // kotlinx.serialization keeps its generated serializers through its own consumer rules
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:$composeBomVersion"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:$activityVersion")
    implementation("androidx.core:core-ktx:$coreKtxVersion")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$serializationVersion")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:$coroutinesVersion")

    testImplementation("junit:junit:$junit4Version")

    // The real line breaker and its hyphenation data exist only on a device or an emulator
    androidTestImplementation("androidx.test:runner:$androidxTestVersion")
    androidTestImplementation("androidx.test.ext:junit:$androidxTestJunitVersion")
}

// Gradle itself: ./gradlew wrapper --gradle-version <x.y.z> --no-daemon, then the same command without
// --gradle-version once more, so the wrapper jar and scripts are refreshed too (gradle-wrapper.properties
// changes). The checksum pinned there is fetched from services.gradle.org for the requested version.
tasks.wrapper {
    doFirst {
        distributionSha256Sum = uri("https://services.gradle.org/distributions/gradle-$gradleVersion-bin.zip.sha256").toURL().readText().trim()
    }
}

// a version counts as unstable when it carries a pre-release marker (alpha, beta, RC, M1, SNAPSHOT, …)
fun isUnstable(version: String): Boolean =
    Regex("(?i)[.-](alpha|beta|rc|cr|m|milestone|preview|eap|dev|snapshot)[.-]?\\d*([.-].*)?$").containsMatchIn(version)

// ./gradlew versionCheck: lists newer releases of every library and plugin, pre-releases only for what is already on one
tasks.withType<DependencyUpdatesTask>().configureEach {
    rejectVersionIf { isUnstable(candidate.version) && !isUnstable(currentVersion) }
    checkForGradleUpdate = true
    gradleReleaseChannel = "current"
}

tasks.register("versionCheck") {
    group = "help"
    description = "Lists newer releases of all libraries, plugins and Gradle itself."
    dependsOn("dependencyUpdates")
}
