import org.gradle.api.tasks.Exec

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

// ---------------------------------------------------------------------------
// :core —— Rust 核心（UniFFI）的 Kotlin 侧数据层
//   - Rust 交叉编译（cargo-ndk）产物 → core/src/main/jniLibs/<abi>/libxcf_core.so
//   - uniffi-bindgen 生成的 Kotlin 绑定 → core/src/main/java/com/xcf/kitchen/core/
//   - 两个 APK（:app / :tv）经依赖自动带上 .so 与绑定，JNA keep 规则见 consumer-rules.pro
// ---------------------------------------------------------------------------

android {
    namespace = "com.xcf.kitchen.core"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
        // JNA/UniFFI 的 keep 规则随库传递给 :app / :tv（R8 缩减必需）
        consumerProguardFiles("consumer-rules.pro")
    }

    lint {
        disable += "NullSafeMutableLiveData"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // UniFFI 生成的 Kotlin 绑定通过 JNA 加载 libxcf_core.so。
    // 必须用 AAR 变体：普通 jar 不含 libjnidispatch.so，Android 打包时不会把 jar 里的
    // .so 放进 APK，启动会在 JNA 静态初始化时抛 UnsatisfiedLinkError。
    // AAR 内含各 ABI 的 libjnidispatch.so，@aar 记法同时保证非传递解析。
    api("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")
    implementation(libs.kotlinx.coroutines.android)
    // KitchenApplication 实现 Coil ImageLoaderFactory（全局缓存策略），app/tv 共用
    implementation(libs.coil.compose)
}

// ---------------------------------------------------------------------------
// Rust 核心（cargo-ndk 交叉编译 + UniFFI 绑定生成）
// 前置条件：cargo / cargo-ndk 在 PATH，ANDROID_NDK_HOME 已设置（CI 已处理）。
// 跳过 Rust 只改 UI 时：gradle assembleDebug -PskipRust=true
// ---------------------------------------------------------------------------

val cargoBin: String = (findProperty("cargoBin") as String?) ?: "cargo"

tasks.register<Exec>("buildRustLibs") {
    group = "rust"
    description = "cargo-ndk 交叉编译 rust-core → core/src/main/jniLibs/<abi>/libxcf_core.so"
    // cargo-ndk 自身会在当前目录跑 cargo metadata（不认转发给 cargo build 的
    // --manifest-path），必须 cd 进 rust-core 执行；-o 用绝对路径，输出位置不受影响。
    workingDir(rootProject.file("rust-core"))
    commandLine(
        cargoBin, "ndk",
        "-t", "arm64-v8a",
        "-t", "armeabi-v7a",
        "-t", "x86_64",
        "-o", rootProject.file("core/src/main/jniLibs").absolutePath,
        "build", "--release",
    )
    onlyIf { !project.hasProperty("skipRust") }
}

tasks.register("generateRustBindings") {
    group = "rust"
    description = "uniffi-bindgen（库模式，从 arm64 .so 提取）生成 Kotlin 绑定 → core/src/main/java"
    dependsOn("buildRustLibs")
    onlyIf { !project.hasProperty("skipRust") }
    doLast {
        val hostLib = "core/src/main/jniLibs/arm64-v8a/libxcf_core.so"
        if (!rootProject.file(hostLib).exists()) {
            throw GradleException("未找到 $hostLib，请先运行 buildRustLibs")
        }
        exec {
            // uniffi-bindgen 库模式同样会在当前目录跑 cargo metadata（MetadataCommand
            // 不带 manifest-path），必须 cd 进 rust-core 执行；输入输出改用绝对路径。
            workingDir(rootProject.file("rust-core"))
            commandLine(
                cargoBin, "run",
                "--bin", "uniffi-bindgen",
                "--",
                "generate",
                "--library", rootProject.file(hostLib).absolutePath,
                "--language", "kotlin",
                "--out-dir", rootProject.file("core/src/main/java").absolutePath,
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
