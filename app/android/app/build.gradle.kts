import java.io.File
import java.security.MessageDigest
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Single source of truth: copy platform-neutral contracts from app/core into assets/core.
val coreSpecDir = file("${project.projectDir}/../../core")
val contentDir = file("${project.projectDir}/../../../content")
val contentVersions = listOf("0.1", "0.2", "1.0", "2.0", "2.1")

tasks.register<Copy>("syncCoreContracts") {
    val outDir = layout.buildDirectory.dir("generated/assets/core")
    doFirst { delete(outDir) }
    from(
        File(coreSpecDir, "schema/db_l.sqlite.sql"),
        File(coreSpecDir, "schema/db_u_sync.json"),
        File(coreSpecDir, "spec/data_contract.json"),
        File(coreSpecDir, "spec/feedback_rules.json"),
        File(coreSpecDir, "spec/state_machine.json")
    )
    into(outDir)
}

// Bundle every immutable DB-K version so the active-version pointer can roll back atomically.
tasks.register<Copy>("syncContentAssets") {
    val outDir = layout.buildDirectory.dir("generated/assets/content")
    doFirst { delete(outDir) }
    contentVersions.forEach { ver ->
        from(File(contentDir, "manifest/asset_manifest.v$ver.json")) { into("manifest") }
        from(File(contentDir, "lexicon/chunk_seed_v$ver.json")) { into("lexicon") }
        from(File(contentDir, "scenes/scene_seed_v$ver.json")) { into("scenes") }
        from(File(contentDir, "prompts/prompt_seed_v$ver.json")) { into("prompts") }
        val pairsName = if (ver == "0.1") "minimal_pairs_v0.1.json" else "minimal_pairs_v$ver.json"
        from(File(contentDir, "minimal_pairs/$pairsName")) { into("minimal_pairs") }
        // v2.1 adds dictation/story/course layers on top of the identical v2.0 audio assets.
        for (extra in listOf(
            "dictation/dictation_seed_v$ver.json",
            "stories/story_seed_v$ver.json",
            "courses/course_seed_v$ver.json"
        )) {
            val f = File(contentDir, extra)
            if (f.isFile) from(f) { into(extra.substringBefore("/")) }
        }
        val audioDir = when (ver) {
            "0.1" -> "audio"
            "2.1" -> "audio/v2.0"
            else -> "audio/v$ver"
        }
        // v0.1 lives at the audio root; never re-bundle the nested v0.2/v1.0 folders under it.
        from(fileTree(File(contentDir, audioDir)) { if (ver == "0.1") exclude("v*/**") }) { into("audio/$ver") }
    }
    from(File(contentDir, "NOTICE.txt")) { into("") }
    into(outDir)
}

// On-device ASR model. The build fails if any file is missing or altered: an APK must never ship
// with a half-present recognizer (the app would silently fall back to acoustic-only scoring).
val asrModelDir = file("${project.projectDir}/../../../models/asr/moonshine-tiny-en")
val asrModelFiles = listOf(
    "encoder_model.ort" to "94e90a4654fc45cdfedb77c4c08e1739f48862998e58fada384b25118134f221",
    "decoder_model_merged.ort" to "cf524c4862d36e9e5ab032eddc73637efd822d70e868ac575cf1a46e1e4708a0",
    "tokens.txt" to "2870d843e14c1e187bf1913a521562a63b53933814bd7f2145120468f494a049"
)

tasks.register<Copy>("syncAsrAssets") {
    val outDir = layout.buildDirectory.dir("generated/assets/asr/moonshine-tiny-en")
    doFirst {
        delete(outDir)
        asrModelFiles.forEach { (name, expected) ->
            val f = File(asrModelDir, name)
            if (!f.isFile) throw GradleException("ASR model file missing: ${f.path}. Run models/asr/fetch_model.sh")
            val digest = MessageDigest.getInstance("SHA-256").digest(f.readBytes())
                .joinToString("") { "%02x".format(it) }
            if (digest != expected) throw GradleException("ASR model file corrupted: $name")
        }
    }
    from(asrModelFiles.map { File(asrModelDir, it.first) })
    from(File(asrModelDir, "LICENSE"))
    into(outDir)
}

// Version identity fuses the semantic base with the build date and a same-day iteration number.
// - versionName: "<base>-yyyyMMdd.<seq>", e.g. 1.0.0-20261227.1
// - versionCode: yyyyMMdd * 100 + seq, strictly increasing across days and same-day releases
// Both can be fixed from the command line for reproducible builds:
//   -PversionBase=1.0.0 -PbuildDate=20261227 -PversionSeq=1
val versionBase: String = (project.findProperty("versionBase") as String?) ?: "2.1.0"
val zone = ZoneId.of("Asia/Shanghai")
val buildDate: String = (project.findProperty("buildDate") as String?) ?: LocalDate.now(zone).format(DateTimeFormatter.BASIC_ISO_DATE)
val versionSeq: Int = ((project.findProperty("versionSeq") as String?) ?: "5").toInt()
require(versionBase.matches(Regex("\\d+\\.\\d+\\.\\d+"))) { "versionBase must be major.minor.patch" }
require(buildDate.matches(Regex("\\d{8}"))) { "buildDate must be yyyyMMdd" }
require(versionSeq in 1..99) { "versionSeq must be between 1 and 99" }
val releaseDateIso: String = LocalDate.parse(buildDate, DateTimeFormatter.BASIC_ISO_DATE)
    .format(DateTimeFormatter.ISO_LOCAL_DATE)
val fusedVersionName = "$versionBase-$buildDate.$versionSeq"
val fusedVersionCode = buildDate.toInt() * 100 + versionSeq
require(fusedVersionCode < 2_100_000_000) { "versionCode exceeds the Play limit" }
val updateManifestUrl: String = (project.findProperty("updateManifestUrl") as String?)
    ?: System.getenv("ORAL_ENGLISH_UPDATE_URL")
    ?: "https://raw.githubusercontent.com/RetroGBoy/oral-english-app/main/update.json"

android {
    namespace = "com.oralenglish.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.oralenglish.app"
        minSdk = 26
        targetSdk = 35
        versionCode = fusedVersionCode
        versionName = fusedVersionName
        buildConfigField("String", "VERSION_DATE", "\"$releaseDateIso\"")
        buildConfigField("String", "VERSION_BASE", "\"$versionBase\"")
        buildConfigField("int", "VERSION_SEQ", "$versionSeq")
        buildConfigField("String", "UPDATE_MANIFEST_URL", "\"$updateManifestUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
    androidResources { noCompress += "wav" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets {
        getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/assets"))
    }

    // Release signing is read from keystore.properties (never committed). When it is absent the
    // unsigned APK is still produced, so CI and clean checkouts keep working.
    val keystoreProps = file("${project.projectDir}/keystore.properties")
    signingConfigs {
        if (keystoreProps.isFile) {
            create("release") {
                val props = Properties().apply { keystoreProps.inputStream().use { load(it) } }
                storeFile = file("${project.projectDir}/${props.getProperty("storeFile")}")
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        getByName("debug") {
            // x86_64 is needed for emulator QA; configure per build type rather than inspecting
            // task names, which are unreliable in combined debug+release builds.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        getByName("release") {
            // Release ships the two architectures real phones use; -PemuRelease opts into x86_64.
            ndk {
                abiFilters += listOf("arm64-v8a", "armeabi-v7a") +
                    (if (project.hasProperty("emuRelease")) listOf("x86_64") else emptyList())
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreProps.isFile) signingConfig = signingConfigs.getByName("release")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    // On-device recognizer (Apache-2.0). Bundled as a local AAR: no Maven coordinate is published.
    implementation(files("libs/sherpa-onnx-2.0.4.aar"))
    testImplementation("junit:junit:4.13.2")
    // Local JVM tests parse the same JSON contracts without the android.jar "not mocked" stub.
    testImplementation("org.json:json:20240303")
}

// APK contract tests inspect app-debug.apk; package it before they run so never read a partial file.
tasks.matching { it.name == "testDebugUnitTest" }.configureEach { dependsOn("packageDebug") }

tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach {
        dependsOn("syncCoreContracts")
        dependsOn("syncContentAssets")
        dependsOn("syncAsrAssets")
    }
