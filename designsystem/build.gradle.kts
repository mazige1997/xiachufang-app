plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// ---------------------------------------------------------------------------
// :designsystem —— 共享设计系统
//   - M3 主题（品牌番茄红种子色板 + 动态取色 + 深色模式），手机与 TV 共用
//   - 通用组件（RecipeCard / ErrorPane）
//   - 状态控制器（Feed/Search/RecipeDetail 加载与分页逻辑），:app 与 :tv 复用
// ---------------------------------------------------------------------------

android {
    namespace = "com.xcf.kitchen.designsystem"
    compileSdk = 35

    defaultConfig {
        minSdk = 24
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
    buildFeatures {
        compose = true
    }
}

dependencies {
    // 控制器直接暴露 XcfClient / FeedCell 等类型给调用方，故用 api
    api(project(":core"))

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.coil.compose)
    // FavoriteButton 中 scope.launch 需要
    implementation(libs.kotlinx.coroutines.android)
    // 短视频菜谱的播放器（RecipeVideoPlayer），:app 与 :tv 复用
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.ui)
}
