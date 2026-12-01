//! UniFFI record 结构 + 服务器 JSON 的防御性解析辅助。
//!
//! 下厨房接口部分字段结构会随版本漂移，因此外层信封（status/content/cursor）
//! 强解析，业务对象用 serde_json::Value + 路径/候选键提取，缺字段降级为空串。

use serde_json::Value;

// ---------- UniFFI records（Kotlin 侧字段名自动转 camelCase） ----------

#[derive(Clone, Debug, uniffi::Record)]
pub struct FeedCell {
    pub title: String,
    pub image: String,
    pub url: String,
    pub author_name: String,
    pub recipe_id: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct FeedPage {
    pub cells: Vec<FeedCell>,
    pub next_cursor: String,
    pub has_next: bool,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct SearchCell {
    pub title: String,
    pub image: String,
    pub author_name: String,
    pub recipe_id: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct SearchPage {
    pub cells: Vec<SearchCell>,
    pub next_cursor: String,
    pub has_next: bool,
    pub total: u64,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct Author {
    pub id: String,
    pub name: String,
    pub photo: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct Ingredient {
    pub name: String,
    pub amount: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct Step {
    pub text: String,
    pub image: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct RecipeDetail {
    pub id: String,
    pub name: String,
    pub image: String,
    pub desc: String,
    pub author: Author,
    pub ingredients: Vec<Ingredient>,
    pub steps: Vec<Step>,
    /// 短视频菜谱的演示视频（cover_micro_video，签名 mp4 直链）；非视频菜谱为 None。
    pub video: Option<VideoInfo>,
    pub stats_json: String,
}

/// 短视频菜谱的视频信息。`url` 是带签名的临时直链，每次打开详情重新拉取即为最新。
#[derive(Clone, Debug, uniffi::Record)]
pub struct VideoInfo {
    pub url: String,
    pub cover: String,
    pub width: u32,
    pub height: u32,
    pub duration_secs: u32,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct PopularCell {
    pub recipe_id: String,
    pub name: String,
    pub image: String,
    pub author_name: String,
    /// 上榜理由（如「3.2 万人做过」）。
    pub reason: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct CategoryEntry {
    pub name: String,
    pub image: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct CategoryGroup {
    pub title: String,
    pub entries: Vec<CategoryEntry>,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct DishCell {
    pub id: String,
    pub image: String,
    pub author_name: String,
}

#[derive(Clone, Debug, uniffi::Record)]
pub struct DishPage {
    pub dishes: Vec<DishCell>,
    pub next_cursor: String,
    pub has_next: bool,
}

// ---------- 解析辅助 ----------

/// 按 JSON 路径取字符串（缺路径返回空串）。
pub fn str_at(v: &Value, path: &[&str]) -> String {
    let mut cur = v;
    for key in path {
        match cur.get(key) {
            Some(next) => cur = next,
            None => return String::new(),
        }
    }
    cur.as_str().unwrap_or("").to_string()
}

/// 依次尝试候选键，返回第一个非空字符串。
pub fn first_str(v: &Value, keys: &[&str]) -> String {
    for k in keys {
        let s = str_at(v, &[k]);
        if !s.is_empty() {
            return s;
        }
    }
    String::new()
}

/// 图片/头像字段宽容解析：字符串直接用；对象依次尝试直链键、新版 `url_pattern`
/// 模板（替换尺寸/格式占位符）、最后用 `ident` 拼 CDN 地址。
///
/// 2026 年起下厨房首页/详情的图片对象只给 `url_pattern`，旧版按 `url` 取会得到空串，
/// 导致 Coil 收到 null 并显示「暂无图片」。
pub fn url_from(v: &Value) -> String {
    match v {
        Value::String(s) => s.clone(),
        Value::Object(_) => {
            let direct = first_str(
                v,
                &[
                    "url",
                    "main_url",
                    "http_url",
                    "original_url",
                    "middle_url",
                    "photo",
                    "photo800",
                    "photo640",
                    "photo526",
                    "photo280",
                    "photo160",
                    "photo140",
                    "photo90",
                    "photo80",
                    "photo60",
                    "thumb",
                ],
            );
            if !direct.is_empty() {
                return direct;
            }
            let pattern = str_at(v, &["url_pattern"]);
            if !pattern.is_empty() {
                return pattern
                    .replace("{width}", "800")
                    .replace("{height}", "600")
                    .replace("{format}", "webp");
            }
            let ident = str_at(v, &["ident"]);
            if !ident.is_empty() {
                return format!("https://i2.chuimg.com/{ident}");
            }
            String::new()
        }
        _ => String::new(),
    }
}

/// 从菜谱对象提取短视频信息（cover_micro_video）。url 为空（非视频菜谱）返回 None。
pub fn video_from(recipe: &Value) -> Option<VideoInfo> {
    let v = recipe.get("cover_micro_video")?;
    let url = str_at(v, &["url"]);
    if url.is_empty() {
        return None;
    }
    let num = |key: &str| -> u32 {
        v.get(key)
            .and_then(Value::as_f64)
            .map(|f| f.round() as u32)
            .unwrap_or(0)
    };
    Some(VideoInfo {
        url,
        cover: url_from(v.get("cover").unwrap_or(&Value::Null)),
        width: num("width"),
        height: num("height"),
        duration_secs: num("duration"),
    })
}

/// 热门榜单条目（popular_v3：content.recipes[].{reason, recipe}）。
pub fn popular_cell_from(v: &Value) -> PopularCell {
    let recipe = v.get("recipe").unwrap_or(&Value::Null);
    PopularCell {
        recipe_id: first_str(recipe, &["id"]),
        name: first_str(recipe, &["name"]),
        image: url_from(recipe.get("image").unwrap_or(&Value::Null)),
        author_name: str_at(recipe, &["author", "name"]),
        reason: first_str(v, &["reason", "sub_reason"]),
    }
}

/// 分类组（tree_plus：content[].{title, entries[].{name, picurl}}）。
pub fn category_group_from(v: &Value) -> CategoryGroup {
    let entries = v
        .get("entries")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .map(|e| CategoryEntry {
                    name: first_str(e, &["name", "title"]),
                    image: {
                        let pic = str_at(e, &["picurl"]);
                        if pic.is_empty() {
                            url_from(e.get("image").unwrap_or(&Value::Null))
                        } else {
                            pic
                        }
                    },
                })
                .collect()
        })
        .unwrap_or_default();
    CategoryGroup {
        title: first_str(v, &["title", "name"]),
        entries,
    }
}

/// 分页游标（content.cursor.next / has_next）。
pub fn cursor_info(content: &Value) -> (String, bool) {
    let cursor = content.get("cursor").unwrap_or(&Value::Null);
    let next = cursor
        .get("next")
        .map(|n| match n {
            Value::String(s) => s.clone(),
            other => other.to_string(),
        })
        .unwrap_or_default();
    let has_next = cursor
        .get("has_next")
        .and_then(|h| h.as_bool())
        .unwrap_or(false);
    (next, has_next)
}

/// 首页瀑布流卡片：标题取 title_1st/2nd/3rd 回退链；recipe_id 从 url 提取。
pub fn cell_from_feed(v: &Value) -> FeedCell {
    let url = str_at(v, &["url"]);
    FeedCell {
        title: {
            let t = first_str(v, &["title_1st", "title_2nd", "title_3rd"]);
            if t.is_empty() {
                str_at(v, &["identification"])
            } else {
                t
            }
        },
        image: url_from(v.get("image").unwrap_or(&Value::Null)),
        url,
        author_name: str_at(v, &["author", "name"]),
        recipe_id: {
            let direct = first_str(v, &["recipe_id"]);
            if direct.is_empty() {
                let u = str_at(v, &["url"]);
                recipe_id_from_url(&u)
            } else {
                direct
            }
        },
    }
}

/// 从 `https://www.xiachufang.com/recipe/<id>/...` 形态的 URL 提取菜谱 id。
pub fn recipe_id_from_url(url: &str) -> String {
    if let Some(idx) = url.find("/recipe/") {
        let rest = &url[idx + "/recipe/".len()..];
        let digits: String = rest.chars().take_while(|c| c.is_ascii_digit()).collect();
        if !digits.is_empty() {
            return digits;
        }
    }
    String::new()
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn recipe_id_from_url_ok() {
        assert_eq!(
            recipe_id_from_url("https://www.xiachufang.com/recipe/107835090/?x=1"),
            "107835090"
        );
        assert_eq!(
            recipe_id_from_url("https://www.xiachufang.com/recipe/12345/"),
            "12345"
        );
        assert_eq!(recipe_id_from_url("https://www.xiachufang.com/cook/1/"), "");
    }

    #[test]
    fn str_at_and_first_str() {
        let v = json!({"a": {"b": "hi"}, "c": ""});
        assert_eq!(str_at(&v, &["a", "b"]), "hi");
        assert_eq!(str_at(&v, &["a", "missing"]), "");
        assert_eq!(first_str(&v, &["missing"]), "");
    }

    #[test]
    fn url_from_variants() {
        assert_eq!(url_from(&json!("http://x/y.jpg")), "http://x/y.jpg");
        assert_eq!(
            url_from(&json!({"url": "http://a/1.jpg"})),
            "http://a/1.jpg"
        );
        assert_eq!(
            url_from(&json!({"main_url": "http://a/2.jpg"})),
            "http://a/2.jpg"
        );
        assert_eq!(url_from(&json!(123)), "");
    }

    #[test]
    fn url_from_new_pattern_and_ident() {
        let obj = json!({
            "ident": "abc.jpg",
            "url_pattern": "https://i2.chuimg.com/abc.jpg?imageView2/1/w/{width}/h/{height}/q/75/format/{format}"
        });
        assert_eq!(
            url_from(&obj),
            "https://i2.chuimg.com/abc.jpg?imageView2/1/w/800/h/600/q/75/format/webp"
        );
        assert_eq!(
            url_from(&json!({"ident": "only.jpg"})),
            "https://i2.chuimg.com/only.jpg"
        );
    }

    #[test]
    fn cursor_info_defaults() {
        let (next, has_next) = cursor_info(&json!({"cursor": {"next": "abc", "has_next": true}}));
        assert_eq!(next, "abc");
        assert!(has_next);
        let (next2, has_next2) = cursor_info(&json!({}));
        assert_eq!(next2, "");
        assert!(!has_next2);
    }

    #[test]
    fn video_from_signed_url_and_none_without_url() {
        let full = json!({
            "cover_micro_video": {
                "url": "https://v3.chuimg.com/a.mp4?t=x&sign=y",
                "cover": {"url_pattern": "https://i2.chuimg.com/c.jpg?imageView2/1/w/{width}/h/{height}/format/{format}"},
                "width": 720.0,
                "height": 1280,
                "duration": 36.6
            }
        });
        let v = video_from(&full).expect("video info expected");
        assert!(v.url.starts_with("https://v3.chuimg.com/a.mp4?t="));
        assert!(v.cover.contains("/w/800/"), "cover={}", v.cover);
        assert_eq!(v.width, 720);
        assert_eq!(v.height, 1280);
        assert_eq!(v.duration_secs, 37);
        assert!(video_from(&json!({"cover_micro_video": {"url": ""}})).is_none());
        assert!(video_from(&json!({})).is_none());
    }

    #[test]
    fn popular_cell_from_reason_and_recipe() {
        let cell = popular_cell_from(&json!({
            "reason": "3.2 万人做过",
            "recipe": {
                "id": "107084457",
                "name": "香菜炒牛肉",
                "image": {"url_pattern": "https://i2.chuimg.com/x.jpg?imageView2/1/w/{width}/h/{height}"},
                "author": {"name": "菠萝精呀"}
            }
        }));
        assert_eq!(cell.recipe_id, "107084457");
        assert_eq!(cell.reason, "3.2 万人做过");
        assert_eq!(cell.author_name, "菠萝精呀");
        assert!(cell.image.contains("/w/800/"));
    }

    #[test]
    fn category_group_from_title_and_picurl() {
        let g = category_group_from(&json!({
            "title": "热门分类",
            "entries": [
                {"name": "家常菜", "picurl": "https://i2.chuimg.com/a.jpg", "type": "search"},
                {"name": "烘焙"}
            ]
        }));
        assert_eq!(g.title, "热门分类");
        assert_eq!(g.entries.len(), 2);
        assert_eq!(g.entries[0].name, "家常菜");
        assert_eq!(g.entries[0].image, "https://i2.chuimg.com/a.jpg");
    }
}
