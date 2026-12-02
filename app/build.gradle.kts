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

// 公开签名：keystore 与口令随仓库分发，任何 checkout 都能构建同一签名身份。
// 仍支持环境变量覆盖（换密钥做本地实验），默认读取仓库内 keystore/。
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

    lint {
        // AGP 8.7 lint 与 Kotlin 2.1 UAST 不兼容：该 detector 会抛 IncompatibleClassChangeError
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
        // debug 也用公开密钥：本地安装与 Release 升级身份一致
        getByName("debug") {
            signingConfig = signingConfigs.getByName("release")
        }
        release {
            // R8 缩减：体积更小、运行更快；JNA/UniFFI keep 规则由 :core 传递
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // 按 ABI 拆分 APK：32 位（armeabi-v7a）/ 64 位（arm64-v8a）/ x86_64（模拟器）
    // 各自只打包对应的 libxcf_core.so，体积约为通用包的 1/3，启动加载更快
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
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material3.windowSizeClass)
    implementation(libs.compose.material3.adaptive.navigation.suite)
    implementation(libs.compose.foundation)

    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.android)
    // 详情页 @OptIn(UnstableApi) 需要 media3 注解在编译类路径上（播放器本体在 :designsystem）
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)

    debugImplementation(libs.compose.ui.tooling)
}
