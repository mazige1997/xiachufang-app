//! 下厨房小程序还原 API 的 Rust 核心。
//!
//! 协议细节与已验证的 Python 参考实现（`../xiachufang_api.py`）保持一致：
//! - 公共参数 `is_weapp=1 / weapp_src=xcf / origin=xcf-weapp / sk(可选)`
//! - Header `X-XCF-PDID`；UA 必须为 MicroMessenger（缺省 UA 会被服务端 403）
//! - GET 布尔参数序列化为小写 true/false
//! - `dishes_v3` 的参数名为 camelCase `recipeId`
//!
//! 绑定方式：UniFFI proc-macro（`uniffi::export`），Kotlin 绑定由
//! `cargo run --bin uniffi-bindgen -- generate --library <built lib> --language kotlin` 生成。
//!
//! 仅用于本人对自有数据的分析研究。

pub mod api;
pub mod models;

pub use api::{ApiError, XcfClient};
pub use models::*;

/// Kotlin 侧在启动时调用：debug 包输出 TRACE，release 只保留 WARN/ERROR。
/// 日志 tag 为 `XcfKitchen-Rust`，与 Kotlin 的 `XcfKitchen-*` 系列一起过滤。
#[uniffi::export]
pub fn init_logging(debug: bool) {
    #[cfg(target_os = "android")]
    {
        let level = if debug {
            log::LevelFilter::Trace
        } else {
            log::LevelFilter::Warn
        };
        let _ = android_logger::init_once(
            android_logger::Config::default()
                .with_max_level(level)
                .with_tag("XcfKitchen-Rust"),
        );
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = debug;
    }
}

uniffi::setup_scaffolding!();
