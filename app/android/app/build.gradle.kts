import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Single source of truth: copy platform-neutral contracts from app/core into assets/core.
val coreSpecDir = file("${project.projectDir}/../../core")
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

android {
    namespace = "com.oralenglish.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.oralenglish.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0-w1"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildFeatures { compose = true }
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
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
}

tasks.matching { it.name == "preBuild" || (it.name.startsWith("merge") && it.name.endsWith("Assets")) }
    .configureEach { dependsOn("syncCoreContracts") }
