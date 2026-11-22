import org.gradle.api.tasks.Exec

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.xcf.kitchen"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xcf.kitchen"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size.class)
    implementation(libs.compose.foundation)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    // UniFFI 生成的 Kotlin 绑定通过 JNA 加载 libxcf_core.so
    implementation("net.java.dev.jna:jna:5.14.0@aar")

    debugImplementation(libs.compose.ui.tooling)
}

// ---------------------------------------------------------------------------
// Rust 核心（cargo-ndk 交叉编译 + UniFFI 绑定生成）
// 前置条件：cargo / cargo-ndk 在 PATH，ANDROID_NDK_HOME 已设置（CI 已处理）。
// 跳过 Rust 只改 UI 时：gradle assembleDebug -PskipRust=true
// ---------------------------------------------------------------------------

val cargoBin: String = (findProperty("cargoBin") as String?) ?: "cargo"

tasks.register<Exec>("buildRustLibs") {
    group = "rust"
    description = "cargo-ndk 交叉编译 rust-core → app/src/main/jniLibs/<abi>/libxcf_core.so"
    workingDir(rootDir)
    commandLine(
        cargoBin, "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-o", "app/src/main/jniLibs",
        "build", "--release",
        "--manifest-path", "rust-core/Cargo.toml",
    )
    onlyIf { !project.hasProperty("skipRust") }
}

tasks.register("generateRustBindings") {
    group = "rust"
    description = "uniffi-bindgen（库模式，从 arm64 .so 提取）生成 Kotlin 绑定 → app/src/main/java"
    dependsOn("buildRustLibs")
    onlyIf { !project.hasProperty("skipRust") }
    doLast {
        val hostLib = "app/src/main/jniLibs/arm64-v8a/libxcf_core.so"
        if (!rootProject.file(hostLib).exists()) {
            throw GradleException("未找到 $hostLib，请先运行 buildRustLibs")
        }
        exec {
            workingDir(rootDir)
            commandLine(
                cargoBin, "run",
                "--manifest-path", "rust-core/Cargo.toml",
                "--bin", "uniffi-bindgen",
                "--",
                "generate",
                "--library", hostLib,
                "--language", "kotlin",
                "--out-dir", "app/src/main/java",
            )
        }
    }
}

tasks.register("buildRust") {
    group = "rust"
    description = "编译 Rust 核心并注入 UniFFI 绑定"
    dependsOn("buildRustLibs", "generateRustBindings")
}

tasks.named("preBuild") {
    dependsOn("buildRust")
}
