plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ---------------------------------------------------------------------------
// :tv —— Android TV APK（LEANBACK_LAUNCHER 入口）
//   - 独立 applicationId（com.xcf.kitchen.tv），可与手机包并存安装
//   - tv-material 提供遥控器焦点放大/辉光；数据层与主题复用 :core / :designsystem
//   - JNA/UniFFI keep 规则由 :core 的 consumer-rules.pro 传递
// ---------------------------------------------------------------------------

// 发布签名：与 :app 相同的 CI 环境变量注入方式。
val signingKeystorePath: String? = System.getenv("ANDROID_SIGNING_KEYSTORE")
val signingReady: Boolean =
    !signingKeystorePath.isNullOrBlank() && rootProject.file(signingKeystorePath).exists()

android {
    namespace = "com.xcf.kitchen.tv"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xcf.kitchen.tv"
        minSdk = 24
        targetSdk = 35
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
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.tv.material)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
}
