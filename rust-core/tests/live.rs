//! 线上冒烟测试（需要网络）：`cargo test --test live -- --ignored --nocapture`
//!
//! 用真实下厨房接口验证 Rust 核心的请求包装与解析；均为只读 GET/POST 搜索，
//! 不做任何写操作。

use xcf_core::api::XcfClient;

fn client() -> XcfClient {
    // pdid 用时间戳派生的伪 uuid；未登录（session 空）。
    let pdid = format!(
        "{:08x}-{:04x}-4{:03x}-a{:03x}-{:012x}",
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap()
            .as_secs() as u32,
        std::process::id() as u16,
        (std::process::id() % 0x1000) as u16,
        (std::process::id() % 0x1000) as u16,
        std::time::SystemTime::now()
            .duration_since(std::time::UNIX_EPOCH)
            .unwrap()
            .subsec_nanos() as u64
    );
    XcfClient::new(pdid, String::new())
}

#[test]
#[ignore = "live network"]
fn live_home_feed_returns_cells() {
    let page = client()
        .fetch_home_feed(10, String::new())
        .expect("home feed should succeed");
    assert!(!page.cells.is_empty(), "cells should not be empty");
    let first = &page.cells[0];
    assert!(!first.title.is_empty(), "cell title should not be empty");
    println!("cells={}", page.cells.len());
    println!("first: {} / {}", first.title, first.url);
}

#[test]
#[ignore = "live network"]
fn live_search_and_detail_chain() {
    let c = client();
    let result = c
        .search_recipes("可乐鸡翅".to_string(), 5, String::new())
        .expect("search should succeed");
    assert!(!result.cells.is_empty(), "search should return items");
    let recipe_id = result.cells[0].recipe_id.clone();
    assert!(!recipe_id.is_empty(), "search cell should carry recipe id");

    let detail = c
        .recipe_detail(recipe_id.clone())
        .expect("recipe detail should succeed");
    assert_eq!(detail.id, recipe_id);
    assert!(!detail.name.is_empty());
    println!(
        "detail: {} ingredients={} steps={}",
        detail.name,
        detail.ingredients.len(),
        detail.steps.len()
    );

    let dishes = c
        .recipe_dishes(recipe_id, String::new())
        .expect("recipe dishes should succeed");
    println!("dishes={}", dishes.dishes.len());
}

#[test]
#[ignore = "live network"]
fn live_popular_keywords() {
    let kws = client()
        .popular_keywords()
        .expect("keywords should succeed");
    assert!(!kws.is_empty(), "keywords should not be empty");
    println!("keywords: {:?}", &kws[..kws.len().min(5)]);
}
