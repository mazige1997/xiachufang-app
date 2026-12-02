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
| 热门榜 | 榜单网格（含上榜理由） | — | `popular_recipes` → `/v2/recipes/popular_v3.json` |
| 分类 | 分类目录，点击分类联动搜索 | — | `category_groups` → `/v2/categories/tree_plus.json` |
| 搜索 | 关键词搜索 + 热门词联想 | 同左（搜索框唤起电视输入法） | `search_recipes` / `popular_keywords` |
| 收藏 | 收藏网格 + 时间筛选（全部/今天/7天/30天），长按取消收藏；纯本地存储，无云端 | — | 本地 `FavoritesStore`（SharedPreferences + JSON），打开详情仍实时请求 |
| 菜谱详情 | 紧凑屏单栏 / 平板两栏；短视频菜谱内嵌播放器；顶栏 ♥ 一键收藏 | 左图右步骤双栏，遥控滚动；同样支持视频与收藏 | `recipe_detail` → `/v2/recipes/show_v2.json` |

## 目录结构

```
xiachufang-app/
├── core/                      # :core 数据层（Android Library）
│   ├── build.gradle.kts       #   Rust 交叉编译 + UniFFI 绑定生成任务；JNA 用 @aar 打包 libjnidispatch.so
│   ├── consumer-rules.pro     #   JNA/UniFFI keep 规则（随依赖传递给 :app/:tv）
│   └── src/main/java/com/xcf/kitchen/core/
│       ├── CoreClient.kt      #   UniFFI 绑定包装（pdid 持久化、IO 调度、Rust 日志初始化）
│       ├── AppLog.kt          #   全局日志（logcat + 环形缓冲 + 未捕获异常捕获）
│       └── xcf_core.kt        #   UniFFI 生成代码（构建期注入，不入库）
├── designsystem/              # :designsystem 共享设计系统（Android Library）
│   └── src/main/java/com/xcf/kitchen/designsystem/
│       ├── theme/             #   M3 主题（品牌番茄红种子色板、动态取色、深色模式）
│       ├── component/         #   KitchenTopAppBar / RecipeCard / ErrorPane（手机与 TV 共用）
│       └── state/             #   Feed/Search/RecipeDetail 控制器（分页、竞态保护、日志）
├── app/                       # :app 手机 + 平板 APK
│   └── src/main/java/com/xcf/kitchen/
│       ├── MainActivity.kt            # NavigationSuiteScaffold 自适应导航 + 详情浮层
│       └── ui/feed|popular|category|search|detail|multitouch/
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
- 手机端深色模式跟随系统；色板固定为品牌番茄红（借鉴成熟食品类应用的品牌一致性，
  不随 Material You 动态取色）；TV 固定深色
- 全端 Material Design 3：M3 XML 系统主题 + `KitchenTheme` 色彩/字形/圆角角色；
  统一 `KitchenTopAppBar`（M3 TopAppBar）、`Scaffold`、扁平 `Card`、`SuggestionChip`
  等组件；API 35 启用 edge-to-edge，系统栏 inset 在根容器统一消费

## UI 体验与流畅度（企业级规范）

- **加载体验**：全站骨架屏（`CardGridSkeleton`/`LineSkeleton`）替代转圈——与真实卡片
  同构的占位布局，首屏即见结构，降低等待焦虑；骨架脉动动画用 `graphicsLayer` 在
  【绘制期】读取动画值，全程零重组，低端机开销接近纯 GPU 合成；不用 shimmer 渐变位移
- **下拉刷新**：首页推荐流接入 M3 `PullToRefreshBox`（成功后才替换列表，失败保留原内容）
- **详情浮层动画**：滑入 + 淡入（`AnimatedVisibility` + tween），只用位移/透明度
  （GPU 合成通道），低端机不掉帧；退场快速淡出
- **扁平卡片**：`RecipeCard` 去阴影（0 elevation），低端机省掉每张卡的 shadow layer
  与滚动重绘开销，以「图片 + 留白」组织层级；4:3 图比例与作者行信息密度参考成熟菜谱应用
- **信息架构**：紧凑顶栏单行标题（底部导航已标识位置，去掉冗余副标题）；搜索页不设
  TopAppBar，搜索框即入口（带 leading 图标 + 一键清空）；空态/错误态统一组件
  （`EmptyPane` / `ErrorPane`，图标 + 简短标题 + 引导文案）
- **详情页**：视频 16:9、步骤图 4:3 自适应比例（不再写死高度）；去除冗余 Surface
  双重绘制；用料面板圆角容器分隔线
- minSdk 24（Android 7.0）/ target & compileSdk 35

## 图片手势缩放

- `ZoomableImage`（详情页步骤图使用）：双指捏合缩放 / 平移 /
  旋转（`calculateZoom/Pan/Rotation`），双击 1x ↔ 2.5x 切换，缩放角标实时显示；
  单指仅在放大后拦截平移（scale==1 时放行父级列表滚动，修复手势冲突），
  平移带边界钳制（图片不会被拖出可视区）；图片加载失败支持点击重试

## 调试日志

- **logcat**：所有日志统一前缀 `XcfKitchen-`，一条命令看全链路：

  ```bash
  adb logcat -s XcfKitchen-*:V XcfKitchen-Rust:V
  ```

  Kotlin 侧 tag 包括 `XcfKitchen-Core/Feed/Search/Detail/Nav/TvNav/Crash`；
  Rust 侧 tag 为 `XcfKitchen-Rust`（记录接口路径、参数个数、耗时与失败原因，
  **不输出 sk / 完整 query / 设备号**）。
- **默认落盘（全构建）**：从 `Application.onCreate` 起，每条日志同步写入
  `Android/data/<包名>/files/logs/xcf-kitchen.log`（1 MB 轮转）；闪退时额外写
  `xcf-kitchen-crash.log`，含完整堆栈。debug/release 均默认全量开启，方便离线分析。
- **一键导出**：崩溃时自动把完整日志写到
  `下载/XcfKitchen/xcf-kitchen-<时间>.log`（Android 10+ 用 MediaStore，无需权限；
  低版本需写外部存储权限），无需进入应用界面即可取日志排查。
- **崩溃捕获**：在 Application 阶段安装全局 UncaughtExceptionHandler，崩溃前同步落盘
  线程与完整堆栈，再交回系统默认处理器，不吞异常。即使「一打开就闪退」也有文件可查。
- **隐私**：不记录 sk、完整 pdid 或完整 query。

## 构建

### GitHub Actions（推荐，无需本地环境）

推送/PR 到 GitHub 即自动构建（`.github/workflows/android.yml`）：

1. temurin JDK 17 + Rust stable（3 个 Android target）+ cargo-ndk + runner 预装 NDK 27.3
2. Rust 单元测试（ubuntu 宿主）+ 线上只读冒烟测试（best effort）
3. `gradle :app:assembleDebug :tv:assembleDebug` —— :core 模块的 `buildRust` 任务自动执行
   `cargo ndk`（3 ABI → `core/src/main/jniLibs/`）和 `uniffi-bindgen`
   （库模式，从 arm64 `.so` 提取 → Kotlin 绑定注入 `core/src/main/java/com/xcf/kitchen/core/`）
4. 产物：Actions → Artifacts → `xcf-kitchen-debug-apks`（手机版 + TV 版，可直接安装）

### 本地构建前置

```
JDK 17、Android SDK/NDK 27.3（ANDROID_NDK_HOME 指向 NDK）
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

**签名完全公开**：`keystore/` 随仓库分发，`xcf-release.jks`、口令与别名均公开，
`:app` / `:tv` 的 debug 与 release 构建都使用同一签名配置。任何 checkout 都能本地
构建出与 Release 同签名身份的安装包，覆盖升级不会报「签名不一致」。

| 文件 | 用途 |
|---|---|
| `keystore/xcf-release.jks` | 应用签名密钥库（PKCS12） |
| `keystore/credentials.txt` | 别名 `xcf` / store 与 key 口令 |
| `keystore/xcf-release.jks.b64` | 密钥库 base64 备份（便于复制/核验） |

Gradle 默认读取上述公开文件；如需临时换密钥，可用环境变量
`ANDROID_SIGNING_KEYSTORE` / `ANDROID_SIGNING_KEYSTORE_PASSWORD` /
`ANDROID_SIGNING_KEY_ALIAS` / `ANDROID_SIGNING_KEY_PASSWORD` 覆盖。

> 注意：私钥已公开，任何人都能用同一身份签名。这是研究用途应用的公开身份策略，
> 不要复用该密钥签名其他应用；也不要误以为公开签名能提供来源认证。

### 1) 发布流程

```bash
git tag v1.0.0 && git push origin v1.0.0
```

Actions 自动执行：测试 → 签名构建 release（app + tv；versionName = tag 去掉
`v` 前缀，versionCode = 提交数）→ `apksigner verify` 验签 → 按 设备端 × ABI 重命名 →
用成熟 Action `softprops/action-gh-release@v2` 创建 Release 并上传安装包（自动释放说明）。
CI 不再依赖任何 GitHub Secrets；发布前 `apksigner verify --print-certs` 强制核对证书。

### 1.1) 安装包命名（设备端 × ABI 双维度区分）

`splits abi` 已开启，每个 APK 只打包对应 ABI 的 `libxcf_core.so`，体积约为通用包 1/3：

| 文件 | 设备端 | CPU 架构 |
|---|---|---|
| `XcfKitchen-mobile-<版本>-arm64-v8a.apk` | 手机/平板 | 64 位（**绝大多数手机选这个**） |
| `XcfKitchen-mobile-<版本>-armeabi-v7a.apk` | 手机/平板 | 32 位（老设备） |
| `XcfKitchen-mobile-<版本>-x86_64.apk` | 手机/平板 | 模拟器 |
| `XcfKitchen-tv-<版本>-arm64-v8a.apk` | Android TV | 64 位（**绝大多数电视选这个**） |
| `XcfKitchen-tv-<版本>-armeabi-v7a.apk` | Android TV | 32 位（老电视/盒子） |
| `XcfKitchen-tv-<版本>-x86_64.apk` | Android TV | 模拟器 |

TV 包（`com.xcf.kitchen.tv`）带 Leanback 启动器入口，可与手机包并存安装。

### 2) 证书指纹（验签用）

SHA-256：
`94:80:EF:F3:6F:9A:4C:28:B6:1F:39:4F:01:33:0F:9C:20:8C:9E:A8:5D:6F:46:16:64:7E:7E:B4:AC:33:10:E4`

本地核验：

```bash
keytool -list -v -keystore keystore/xcf-release.jks -storetype PKCS12 \
  -storepass "$(grep 'store/key password' keystore/credentials.txt | cut -d: -f2- | xargs)"
```

> 更换密钥会导致用户无法覆盖安装升级；本项目按公开身份策略固定使用上述密钥。

## 工程质量

- **CI 门禁**（build job 依次执行，任一失败即失败）：`cargo fmt --check` →
  `cargo clippy -D warnings` → Rust 单测（ubuntu 宿主）→ 线上只读冒烟（best effort）
  → debug APK 构建；同分支新提交自动取消旧构建（concurrency）
- **Rust 核心**：解析全程借用（响应子树零深拷贝）、信封强校验、登录态失效统一映射
  （463/1178）、超时可配（`new_with_timeouts`，越界自动收敛）、协议细节有单测钉住
  （query 序列化/公共参数/信封/错误映射/游标解析）
- **图片兼容**：服务端图片对象现只给 `url_pattern` 模板，解析时替换 `{width}/{height}/{format}`
  为 800×600/webp，并回退到 `photo*`/`ident`；步骤图同时兼容对象与顶层 `url`。
  全端图片加载失败显示「点击重试」占位（`RetryableAsyncImage`，Coil 不缓存失败结果，
  重建请求即真实重试）
- **短视频菜谱**：`cover_micro_video` 的签名 mp4 直链（裸链 403）进详情即用 media3
  ExoPlayer 播放，视频卡片显示时长；播放器随组合销毁释放，不后台占用解码器
- **Compose UI**：列表 key 唯一稳定（分页结果按 recipeId/url 去重，防重复 key 崩溃）、
  分页失败保留已加载内容并提供重试（首屏/热门榜/分类/搜索/加载更多全链路）、
  ZoomableImage 手势分级（scale==1 放行列表滚动 / 放大后拦截平移）且平移有边界
- **状态稳定性**：控制器提升到根组合，切 Tab / 开关详情不重新请求数据、滚动位置不丢；
  搜索与详情用递增序号丢弃过期响应，避免慢请求覆盖新结果；详情覆盖层消费穿透触摸；
  分类页点击联动搜索页（预填关键词并立即搜索）
- **性能**：ImageRequest 只在 url/重试序号变化时重建；Rust 解析全程
  借用、日志惰性构造；API 35 edge-to-edge + 统一 inset 处理
- **发布**：release 开启 R8 缩减 + 资源收缩（JNA/UniFFI keep 规则齐备）、签名密钥公开
  随仓库分发、`apksigner verify` 强制验签后才发布
- **构建**：Gradle build cache 开启、版本全锁定（version catalog / Cargo.lock）

## 协议要点（Rust 核心已内置）

- 公共参数 `is_weapp=1 / weapp_src=xcf / origin=xcf-weapp / sk`，Header `X-XCF-PDID`
- UA 必须为 MicroMessenger（缺省 UA 会被服务端 403 拦截——线上实测）
- GET 布尔序列化为小写 `true/false`；`dishes_v3` 参数名 `recipeId`；登录过期判定
  HTTP 463 / code 1178

## 验收清单

- [ ] 手机竖屏：首页 2 列瀑布流，触底自动翻页；热门榜/分类页加载正常
- [ ] 手机横屏：导航切换为侧边 Rail；平板：展开态 Drawer + 3-4 列网格
- [ ] 平板详情页：左图右步骤两栏
- [ ] 菜谱大图：双指缩放（1x-6x）、双指旋转、双击复位
- [ ] 短视频菜谱（如「苹果炖猪排」类）：详情页出现视频卡片，可播放/暂停/拖进度
- [ ] 断网后打开：各页出现「加载失败 + 重试」，恢复网络点击重试可恢复；
      图片断链显示「点击重试」
- [ ] 深色模式切换正常；不同分辨率机型（720p/1080p/2K）无拉伸
- [ ] TV 模拟器/真机：Leanback 桌面出现「下厨房」，D-pad 焦点遍历导航栏/大图/横滑行，
      OK 键打开详情，返回键逐级退出，搜索框可唤起电视输入法
