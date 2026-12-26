import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Single source of truth: copy platform-neutral contracts from app/core into assets/core.
val coreSpecDir = file("${project.projectDir}/../../core")
val contentDir = file("${project.projectDir}/../../../content")
val contentVersions = listOf("0.1", "0.2", "1.0")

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
        val audioDir = if (ver == "0.1") "audio" else "audio/v$ver"
        // v0.1 lives at the audio root; never re-bundle the nested v0.2/v1.0 folders under it.
        from(fileTree(File(contentDir, audioDir)) { if (ver == "0.1") exclude("v*/**") }) { into("audio/$ver") }
    }
    into(outDir)
}

android {
    namespace = "com.oralenglish.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.oralenglish.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 3
        versionName = "1.0.0-final"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { compose = true }
    androidResources { noCompress += "wav" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets {
        getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/assets"))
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
    testImplementation("junit:junit:4.13.2")
}

tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach {
        dependsOn("syncCoreContracts")
        dependsOn("syncContentAssets")
    }
