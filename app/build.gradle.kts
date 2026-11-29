plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ---------------------------------------------------------------------------
// :app —— 手机 + 平板 APK
//   Rust 核心与生成绑定已下沉到 :core（构建期自动交叉编译），此处仅保留 UI。
//   JNA/UniFFI keep 规则由 :core 的 consumer-rules.pro 传递，见 core/consumer-rules.pro。
// ---------------------------------------------------------------------------

// 发布签名：CI 中经环境变量注入（secrets 解码出的 keystore 文件）。
// 本地无这些环境变量时 release 构建不签名（仅 CI 发布签名包）。
val signingKeystorePath: String? = System.getenv("ANDROID_SIGNING_KEYSTORE")
val signingReady: Boolean =
    !signingKeystorePath.isNullOrBlank() && rootProject.file(signingKeystorePath).exists()

android {
    namespace = "com.xcf.kitchen"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xcf.kitchen"
        minSdk = 24
        targetSdk = 35
        // 发布流水线可用 -PappVersionCode / -PappVersionName 覆盖（tag 驱动）
        versionCode = (findProperty("appVersionCode") as String?)?.toIntOrNull() ?: 1
        versionName = (findProperty("appVersionName") as String?) ?: "1.0.0"
    }

    signingConfigs {
        if (signingReady) {
            create("release") {
                storeFile = rootProject.file(signingKeystorePath!!)
                storePassword = System.getenv("ANDROID_SIGNING_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_SIGNING_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 缩减：体积更小、运行更快；JNA/UniFFI keep 规则由 :core 传递
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (signingReady) {
                signingConfig = signingConfigs.getByName("release")
            }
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
    implementation(project(":core"))
    implementation(project(":designsystem"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.window.size.class)
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.compose.foundation)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)

    debugImplementation(libs.compose.ui.tooling)
}
