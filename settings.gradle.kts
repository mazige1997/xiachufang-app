pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "xiachufang-app"

// 模块结构：
//   :core         数据层（Rust/UniFFI 绑定包装 + Rust 交叉编译任务，Android Library）
//   :designsystem 共享设计系统（M3 主题 / 组件 / 状态控制器，Android Library）
//   :app          手机 + 平板 APK
//   :tv           Android TV APK（LEANBACK_LAUNCHER）
include(":core")
include(":designsystem")
include(":app")
include(":tv")
