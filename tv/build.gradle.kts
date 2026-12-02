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

// 公开签名：与 :app 共用仓库内 keystore；环境变量可覆盖。
val signingKeystore = System.getenv("ANDROID_SIGNING_KEYSTORE")
    ?.takeIf { it.isNotBlank() }
    ?.let { rootProject.file(it) }
    ?: rootProject.file("keystore/xcf-release.jks")
val signingCredentials = rootProject.file("keystore/credentials.txt")
if (!signingKeystore.isFile || !signingCredentials.isFile) {
    throw GradleException("公开签名文件缺失：$signingKeystore / $signingCredentials")
}
val credentialLines = signingCredentials.readLines()
fun signingCredential(prefix: String): String =
    credentialLines.firstOrNull { it.startsWith(prefix) }
        ?.substringAfter(':')
        ?.trim()
        ?.takeIf { it.isNotEmpty() }
        ?: throw GradleException("credentials.txt 缺少 $prefix")
val signingAlias = System.getenv("ANDROID_SIGNING_KEY_ALIAS") ?: signingCredential("alias")
val signingStorePassword =
    System.getenv("ANDROID_SIGNING_KEYSTORE_PASSWORD") ?: signingCredential("store/key password")
val signingKeyPassword =
    System.getenv("ANDROID_SIGNING_KEY_PASSWORD") ?: signingStorePassword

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

    lint {
        disable += "NullSafeMutableLiveData"
    }

    signingConfigs {
        create("release") {
            storeFile = signingKeystore
            storePassword = signingStorePassword
            keyAlias = signingAlias
            keyPassword = signingKeyPassword
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // 按 ABI 拆分 APK：32 位（armeabi-v7a）/ 64 位（arm64-v8a）/ x86_64（模拟器）
    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86_64")
            isUniversalApk = false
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

    implementation(libs.android.material)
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
    // 详情页 @OptIn(UnstableApi) 需要 media3 注解在编译类路径上（播放器本体在 :designsystem）
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
}
