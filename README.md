# xiachufang-app —— 下厨房 Android 客户端（Kotlin + Rust）

基于逆向还原的下厨房小程序接口（见仓库根 `xiachufang_api.py` 及还原分析），实现的 Android 客户端：

- **Kotlin（Jetpack Compose + Material3）**：全部 UI
- **Rust（rust-core，UniFFI）**：下厨房 API 网络核心（请求包装、公共参数、解析），交叉编译为
  `libxcf_core.so`，经 UniFFI 生成的 Kotlin 绑定（JNA）供 UI 层调用
- 仅用于本人对自有数据的分析研究

## 功能

| 页面 | 手机 / 平板 | Android TV | 对应接口（Rust 核心） |
|---|---|---|---|
| 首页 | 瀑布流网格 + 触底翻页 | 大图轮播 + 横滑行（遥控浏览、行尾续载） | `fetch_home_feed` → `/v2/homepage/paged_waterfall_recommendations.json` |
| 搜索 | 关键词搜索 + 热门词联想 | 同左（搜索框唤起电视输入法） | `search_recipes` / `popular_keywords` |
| 菜谱详情 | 紧凑屏单栏 / 平板两栏 | 左图右步骤双栏，遥控滚动 | `recipe_detail` → `/v2/recipes/show_v2.json` |
| 多点触摸 | 双指缩放/旋转示例图 + 多指涂鸦画板 | —（TV 无触摸硬件，不提供） | — |

## 目录结构

```
xiachufang-app/
├── core/                      # :core 数据层（Android Library）
│   ├── build.gradle.kts       #   Rust 交叉编译 + UniFFI 绑定生成任务（buildRust）
│   ├── consumer-rules.pro     #   JNA/UniFFI keep 规则（随依赖传递给 :app/:tv）
│   └── src/main/java/com/xcf/kitchen/core/
│       └── CoreClient.kt      #   UniFFI 绑定包装（pdid 持久化、IO 调度）；XcfClient 等为生成代码
├── designsystem/              # :designsystem 共享设计系统（Android Library）
│   └── src/main/java/com/xcf/kitchen/designsystem/
│       ├── theme/             #   M3 主题（品牌番茄红种子色板、动态取色、深色模式）
│       ├── component/         #   RecipeCard / ErrorPane（手机与 TV 共用）
│       └── state/             #   Feed/Search/RecipeDetail 控制器（分页与加载逻辑复用）
├── app/                       # :app 手机 + 平板 APK
│   └── src/main/java/com/xcf/kitchen/
│       ├── MainActivity.kt            # NavigationSuiteScaffold 自适应导航 + 详情浮层
│       └── ui/feed|search|detail|multitouch/
├── tv/                        # :tv Android TV APK（LEANBACK_LAUNCHER，独立 applicationId）
│   └── src/main/
│       ├── AndroidManifest.xml        # leanback 必需 / 触摸屏非必需 / TV banner
│       ├── java/com/xcf/kitchen/tv/   # TvMainActivity + ui/（导航栏、首页、搜索、详情）
│       └── res/drawable/tv_banner.xml # 320×180 Leanback 启动横幅
├── rust-core/                 # Rust 核心（UniFFI proc-macro 模式）
│   ├── src/api.rs             # API 客户端（协议细节对齐 xiachufang_api.py）
│   ├── src/models.rs          # record 结构 + 防御性 JSON 解析
│   └── tests/live.rs          # 线上冒烟测试（CI 中执行，需链接环境）
├── .github/workflows/android.yml  # GitHub Actions：Rust 交叉编译 + app/tv 双 APK 构建
└── gradle/libs.versions.toml      # 版本目录（全部锁定）
```

## 自适应设计（手机 / 平板 / Android TV）

- **手机/平板（:app）**：`NavigationSuiteScaffold` 按窗宽自适应导航 —— 紧凑屏底部
  NavigationBar → 中屏 NavigationRail → 平板/展开态 NavigationDrawer；
  网格列数竖屏手机 2 列 → 中屏 3 列 → 展开态 4 列；菜谱详情紧凑屏单栏、平板/横屏两栏
- **Android TV（:tv）**：独立 APK（`com.xcf.kitchen.tv`，Leanback 启动器 + TV banner）。
  左侧焦点导航栏 + 首页大图/横滑行，tv-material Surface 自带遥控器焦点放大与高亮；
  10-foot 深色优先（TV 无动态取色）
- 全部尺寸使用 dp/sp（分辨率无关），旋转/分屏/折叠屏重建后自动重算布局
- 手机端深色模式跟随系统；Android 12+ 使用动态取色（Material You）；TV 固定深色
- minSdk 24（Android 7.0）/ target & compileSdk 35

## 多点触摸

- `ZoomableImage`：`awaitEachGesture` 手势分级 —— 双指捏合缩放 / 平移 / 旋转
  （`calculateZoom/Pan/Rotation`），双击 1x ↔ 2.5x 切换，缩放角标实时显示；
  单指仅在放大后拦截平移（scale==1 时放行父级列表滚动，修复手势冲突），
  平移带边界钳制（图片不会被拖出可视区）
- `MultiTouchPlayground`：`awaitEachGesture` 逐指针处理，每个手指独立轨迹（按 pointerId
  着色），HUD 实时显示活跃指针数；轨迹条数与单条轨迹点数封顶（内存上限）

## 构建

### GitHub Actions（推荐，无需本地环境）

推送/PR 到 GitHub 即自动构建（`.github/workflows/android.yml`）：

1. temurin JDK 17 + Rust stable（3 个 Android target）+ cargo-ndk + NDK 26.1.10909165
2. Rust 单元测试（ubuntu 宿主）+ 线上只读冒烟测试（best effort）
3. `gradle :app:assembleDebug :tv:assembleDebug` —— :core 模块的 `buildRust` 任务自动执行
   `cargo ndk`（3 ABI → `core/src/main/jniLibs/`）和 `uniffi-bindgen`
   （库模式，从 arm64 `.so` 提取 → Kotlin 绑定注入 `core/src/main/java/com/xcf/kitchen/core/`）
4. 产物：Actions → Artifacts → `xcf-kitchen-debug-apks`（手机版 + TV 版，可直接安装）

### 本地构建前置

```
JDK 17、Android SDK/NDK 26.1.10909165（ANDROID_NDK_HOME 指向 NDK）
Rust stable + rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
cargo install cargo-ndk --locked
```

```bash
gradle :app:assembleDebug :tv:assembleDebug   # 或 ./gradlew，两个 APK 一次构建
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
> TLS 后端：Android 与 Linux/macOS 宿主使用 rustls；Windows 宿主构建不启用 TLS
> （仅 `cargo check` 用），该平台核心不能发起 HTTPS 请求。

## 发布与签名（GitHub Release）

签名采用 Gradle 标准 `signingConfigs`（密钥库经 GitHub Secrets 注入），发布使用成熟模块
`softprops/action-gh-release@v2`。推送 `v*` tag 即自动发布已签名安装包；未配置 Secrets 时
release 任务会直接失败并提示缺少哪些 Secret（绝不发布未签名包）。

### 1) 配置 Secrets（一次性）

仓库 → Settings → Secrets and variables → Actions → New repository secret：

| Secret | 值 |
|---|---|
| `ANDROID_SIGNING_KEYSTORE_BASE64` | `keystore/xcf-release.jks.b64` 文件内容（单行 base64） |
| `ANDROID_SIGNING_KEYSTORE_PASSWORD` | `keystore/credentials.txt` 中的密码 |
| `ANDROID_SIGNING_KEY_ALIAS` | `xcf` |
| `ANDROID_SIGNING_KEY_PASSWORD` | 同上密码（PKCS12 中 key 与 store 密码一致） |

本地查看：`cat keystore/credentials.txt`、`cat keystore/xcf-release.jks.b64`

### 2) 发布流程

```bash
git tag v1.0.0 && git push origin v1.0.0
```

Actions 自动执行：测试 → 签名构建 release（app + tv 各自 APK + AAB；versionName = tag 去掉
`v` 前缀，versionCode = 提交数）→ `apksigner verify` 验签 → 创建 GitHub Release 并上传安装包。

### 3) 密钥库保管（重要）

- `keystore/` 已加入 `.gitignore`，**绝不入库**
- `xcf-release.jks` 是应用升级身份凭证：丢失/更换后用户将无法覆盖安装升级，请异地备份
- 证书指纹（SHA-256）：`94:80:EF:F3:6F:9A:4C:28:B6:1F:39:4F:01:33:0F:9C:20:8C:9E:A8:5D:6F:46:16:64:7E:7E:B4:AC:33:10:E4`

## 工程质量

- **CI 门禁**（build job 依次执行，任一失败即失败）：`cargo fmt --check` →
  `cargo clippy -D warnings` → Rust 单测（ubuntu 宿主）→ 线上只读冒烟（best effort）
  → debug APK 构建；同分支新提交自动取消旧构建（concurrency）
- **Rust 核心**：解析全程借用（响应子树零深拷贝）、信封强校验、登录态失效统一映射
  （463/1178）、超时可配（`new_with_timeouts`，越界自动收敛）、协议细节有单测钉住
  （query 序列化/公共参数/信封/错误映射/游标解析）
- **Compose UI**：列表 key 唯一稳定（防重复 key 崩溃）、分页失败保留已加载内容并提供
  重试（首屏与加载更多两条链路）、ZoomableImage 手势分级（scale==1 放行列表滚动 /
  放大后拦截平移）且平移有边界、涂鸦画板轨迹数与点数封顶（内存上限）、详情页状态可跨
  进程恢复（rememberSaveable）
- **发布**：release 开启 R8 缩减 + 资源收缩（JNA/UniFFI keep 规则齐备）、签名走
  GitHub Secrets、`apksigner verify` 强制验签后才发布
- **构建**：Gradle build cache 开启、版本全锁定（version catalog / Cargo.lock）

## 协议要点（Rust 核心已内置）

- 公共参数 `is_weapp=1 / weapp_src=xcf / origin=xcf-weapp / sk`，Header `X-XCF-PDID`
- UA 必须为 MicroMessenger（缺省 UA 会被服务端 403 拦截——线上实测）
- GET 布尔序列化为小写 `true/false`；`dishes_v3` 参数名 `recipeId`；登录过期判定
  HTTP 463 / code 1178

## 验收清单

- [ ] 手机竖屏：首页 2 列瀑布流，触底自动翻页
- [ ] 手机横屏：导航切换为侧边 Rail；平板：展开态 Drawer + 3-4 列网格
- [ ] 平板详情页：左图右步骤两栏
- [ ] 菜谱大图：双指缩放（1x-6x）、双指旋转、双击复位
- [ ] 多点触摸页：3+ 手指同时涂鸦，各指轨迹颜色独立，HUD 指针数实时变化
- [ ] 深色模式切换正常；不同分辨率机型（720p/1080p/2K）无拉伸
- [ ] TV 模拟器/真机：Leanback 桌面出现「下厨房」，D-pad 焦点遍历导航栏/大图/横滑行，
      OK 键打开详情，返回键逐级退出，搜索框可唤起电视输入法
