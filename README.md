# xiachufang-app —— 下厨房 Android 客户端（Kotlin + Rust）

基于逆向还原的下厨房小程序接口（见仓库根 `xiachufang_api.py` 及还原分析），实现的 Android 客户端：

- **Kotlin（Jetpack Compose + Material3）**：全部 UI
- **Rust（rust-core，UniFFI）**：下厨房 API 网络核心（请求包装、公共参数、解析），交叉编译为
  `libxcf_core.so`，经 UniFFI 生成的 Kotlin 绑定（JNA）供 UI 层调用
- 仅用于本人对自有数据的分析研究

## 功能

| 页面 | 内容 | 对应接口（Rust 核心） |
|---|---|---|
| 首页 | 今日推荐瀑布流 + 触底翻页 | `fetch_home_feed` → `/v2/homepage/paged_waterfall_recommendations.json` |
| 搜索 | 关键词搜索 + 热门词联想 | `search_recipes` / `popular_keywords` |
| 菜谱详情 | 大图、用料、图文步骤 | `recipe_detail` → `/v2/recipes/show_v2.json` |
| 多点触摸 | 双指缩放/旋转示例图 + 多指涂鸦画板 | — |

## 目录结构

```
xiachufang-app/
├── app/                       # Android 模块（Kotlin + Compose）
│   └── src/main/java/com/xcf/kitchen/
│       ├── MainActivity.kt            # 底部导航 + 详情浮层 + WindowSizeClass
│       ├── CoreClient.kt              # UniFFI 绑定包装（pdid 持久化、IO 调度）
│       ├── ui/feed|search|detail/     # 首页/搜索/详情
│       ├── ui/multitouch/             # ZoomableImage（双指变换）+ 多指涂鸦画板
│       └── ui/theme/                  # Material3 主题（动态色、深色跟随系统）
├── rust-core/                 # Rust 核心（UniFFI proc-macro 模式）
│   ├── src/api.rs             # API 客户端（协议细节对齐 xiachufang_api.py）
│   ├── src/models.rs          # record 结构 + 防御性 JSON 解析
│   └── tests/live.rs          # 线上冒烟测试（CI 中执行，需链接环境）
├── .github/workflows/android.yml  # GitHub Actions：Rust 交叉编译 + APK 构建
└── gradle/libs.versions.toml      # 版本目录（全部锁定）
```

## 自适应设计（不同屏幕尺寸 / 分辨率）

- **WindowSizeClass**：竖屏手机 2 列瀑布流 → 中屏 3 列 → 平板/展开态 4 列；
  菜谱详情在紧凑屏单栏、平板/横屏两栏（左图右步骤）
- 全部尺寸使用 dp/sp（分辨率无关），旋转/分屏/折叠屏重建后自动重算布局
- 深色模式跟随系统；Android 12+ 使用动态取色（Material You）
- minSdk 24（Android 7.0）/ target & compileSdk 35

## 多点触摸

- `ZoomableImage`：`transformable`（detectTransformGestures）双指捏合缩放 / 双指平移 /
  双指旋转，双击复位，角标实时显示缩放倍数
- `MultiTouchPlayground`：`awaitEachGesture` 逐指针处理，每个手指独立轨迹（按 pointerId
  着色），HUD 实时显示活跃指针数

## 构建

### GitHub Actions（推荐，无需本地环境）

推送/PR 到 GitHub 即自动构建（`.github/workflows/android.yml`）：

1. temurin JDK 17 + Rust stable（3 个 Android target）+ cargo-ndk + NDK 26.1.10909165
2. Rust 单元测试（ubuntu 宿主）+ 线上只读冒烟测试（best effort）
3. `gradle :app:assembleDebug` —— app 模块的 `buildRust` 任务自动执行
   `cargo ndk`（3 ABI → `app/src/main/jniLibs/`）和 `uniffi-bindgen`
   （库模式，从 arm64 `.so` 提取 → Kotlin 绑定注入 `app/src/main/java/com/xcf/kitchen/core/`）
4. 产物：Actions → Artifacts → `xcf-kitchen-debug-apk`（可直接安装）

### 本地构建前置

```
JDK 17、Android SDK/NDK 26.1.10909165（ANDROID_NDK_HOME 指向 NDK）
Rust stable + rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked
```

```bash
gradle :app:assembleDebug          # 或 ./gradlew
gradle assembleDebug -PskipRust=true   # 已有 .so 时跳过 Rust（仅调 UI）
gradle assembleDebug -PcargoBin=C:/Users/op/.cargo/bin/cargo.exe   # cargo 不在 PATH 时指定
```

### Rust 核心单独验证（无需 Android SDK）

```bash
cd rust-core
cargo check --tests --all-targets  # 编译/类型检查（Windows GNU 宿主）
cargo test                         # 单测 + 链接（Windows GNU 宿主缺 dlltool 时不可用，交由 CI）
cargo test --test live -- --ignored --nocapture   # 线上只读冒烟（需网络 + 可链接环境）
```

> 本机为 `*-pc-windows-gnu` 工具链且无系统 MinGW 时，`cargo test`/`cdylib` 链接需要
> `dlltool.exe`；缺省情况下本地以 `cargo check` 为准，完整链接与测试由 CI（ubuntu）承担。

## 协议要点（Rust 核心已内置）

- 公共参数 `is_weapp=1 / weapp_src=xcf / origin=xcf-weapp / sk`，Header `X-XCF-PDID`
- UA 必须为 MicroMessenger（缺省 UA 会被服务端 403 拦截——线上实测）
- GET 布尔序列化为小写 `true/false`；`dishes_v3` 参数名 `recipeId`；登录过期判定
  HTTP 463 / code 1178

## 验收清单

- [ ] 手机竖屏：首页 2 列瀑布流，触底自动翻页
- [ ] 平板/横屏：列数变 3-4；详情页左图右步骤两栏
- [ ] 菜谱大图：双指缩放（1x-6x）、双指旋转、双击复位
- [ ] 多点触摸页：3+ 手指同时涂鸦，各指轨迹颜色独立，HUD 指针数实时变化
- [ ] 深色模式切换正常；不同分辨率机型（720p/1080p/2K）无拉伸
