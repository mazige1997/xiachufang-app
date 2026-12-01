//! 下厨房 API 客户端实现（对应 Python 参考实现 `xiachufang_api.py` 的请求包装与集中 API 模块）。
//!
//! 性能与健壮性约定：
//! - 解析层全程借用（`&Value`），不深拷贝响应子树（详情页响应可达 MB 级）
//! - 信封强校验（status/error/code），业务对象防御性提取（字段漂移降级为空串）
//! - 登录态失效（HTTP 463 / code 1178）统一映射为带提示的 `ApiError::Api`

use std::sync::RwLock;
use std::time::{Duration, Instant};

use log::{debug, warn};

use serde_json::{json, Map, Value};

use crate::models::*;

/// wx.request 恒带 MicroMessenger UA；部分接口（v2/ad/*、v2/experiment/*）服务端
/// 风控校验 UA，缺省 UA 会直接 403（线上实测结论）。
pub const DEFAULT_USER_AGENT: &str = "Mozilla/5.0 (iPhone; CPU iPhone OS 16_6 like Mac OS X) \
AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148 \
MicroMessenger/8.0.49(0x18003137) NetType/WIFI Language/zh_CN";

/// 登录态失效：HTTP 463 或业务 code 1178（还原自请求包装 408D45C1...js）。
pub const SESSION_EXPIRED_HTTP_STATUS: u16 = 463;
pub const SESSION_EXPIRED_CODE: i64 = 1178;

const DEFAULT_CONNECT_TIMEOUT_SECS: u32 = 10;
const DEFAULT_TOTAL_TIMEOUT_SECS: u32 = 20;
const CONNECT_TIMEOUT_RANGE: (u32, u32) = (1, 120);
const TOTAL_TIMEOUT_RANGE: (u32, u32) = (5, 300);

/// 非平坦错误：变体携带完整消息，Kotlin 侧 `ApiException.Network/Api` 可取到。
#[derive(Debug, thiserror::Error, uniffi::Error)]
pub enum ApiError {
    #[error("network error: {0}")]
    Network(String),
    #[error("{0}")]
    Api(String),
}

#[derive(uniffi::Object)]
pub struct XcfClient {
    base: String,
    pdid: String,
    session: RwLock<String>,
    agent: ureq::Agent,
}

// 构造器必须在 #[uniffi::export] 的 impl 块内才会导出到 FFI（否则 Kotlin 绑定
// 只剩 Pointer/NoPointer 两个内部构造，无法从绑定侧创建实例）。
#[uniffi::export]
impl XcfClient {
    /// `pdid`：设备号（Kotlin 侧持久化的 uuid）；`session_key`：登录态 sk，未登录传空串。
    /// 默认连接超时 10s、总超时 20s（移动网络建议在弱网环境调大）。
    #[uniffi::constructor]
    pub fn new(pdid: String, session_key: String) -> Self {
        Self::with_timeouts(
            pdid,
            session_key,
            DEFAULT_CONNECT_TIMEOUT_SECS,
            DEFAULT_TOTAL_TIMEOUT_SECS,
        )
    }

    /// 可配超时构造器（秒）。入参越界时收敛到安全区间，避免 0/极端值。
    #[uniffi::constructor]
    pub fn new_with_timeouts(
        pdid: String,
        session_key: String,
        connect_timeout_secs: u32,
        total_timeout_secs: u32,
    ) -> Self {
        Self::with_timeouts(pdid, session_key, connect_timeout_secs, total_timeout_secs)
    }
}

// 注意：with_timeouts 是无 &self 的关联函数，不能放进 #[uniffi::export] 块
// （宏会把块内所有 fn 按方法处理，缺接收者会编译失败）。
impl XcfClient {
    fn with_timeouts(
        pdid: String,
        session_key: String,
        connect_timeout_secs: u32,
        total_timeout_secs: u32,
    ) -> Self {
        let (connect, total) = clamp_timeouts(connect_timeout_secs, total_timeout_secs);
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(connect))
            .timeout(Duration::from_secs(total))
            .user_agent(DEFAULT_USER_AGENT)
            .build();
        Self {
            base: "https://www.xiachufang.com/juno/api".to_string(),
            pdid,
            session: RwLock::new(session_key),
            agent,
        }
    }
}

fn clamp_timeouts(connect: u32, total: u32) -> (u64, u64) {
    let c = connect.clamp(CONNECT_TIMEOUT_RANGE.0, CONNECT_TIMEOUT_RANGE.1);
    let t = total
        .clamp(TOTAL_TIMEOUT_RANGE.0, TOTAL_TIMEOUT_RANGE.1)
        .max(c);
    (u64::from(c), u64::from(t))
}

/// 内部辅助方法（serde 类型不进 FFI，不参与 UniFFI 导出）。
impl XcfClient {
    pub(crate) fn set_session_internal(&self, session_key: String) {
        *self.session.write().unwrap() = session_key;
    }

    fn full_url(&self, path_or_url: &str) -> String {
        if path_or_url.starts_with("http") {
            path_or_url.to_string()
        } else {
            format!("{}{}", self.base, path_or_url)
        }
    }

    /// 公共参数（还原自包装函数 408D45C1...js），调用方数据优先（setdefault 语义）。
    fn common_data(&self, data: &Map<String, Value>) -> Map<String, Value> {
        let mut out = data.clone();
        let sk = self.session.read().unwrap().clone();
        if !sk.is_empty() {
            out.entry("sk".to_string()).or_insert(json!(sk));
        }
        out.entry("is_weapp".to_string()).or_insert(json!(true));
        out.entry("weapp_src".to_string()).or_insert(json!("xcf"));
        out.entry("origin".to_string())
            .or_insert(json!("xcf-weapp"));
        out.retain(|_, v| !v.is_null());
        out
    }

    fn envelope(&self, v: Value) -> Result<Value, ApiError> {
        let status = v.get("status").and_then(Value::as_str).unwrap_or("");
        let code = v.get("code").and_then(Value::as_i64);
        if status == "error" || code == Some(SESSION_EXPIRED_CODE) {
            let msg = v
                .get("msg")
                .and_then(Value::as_str)
                .unwrap_or("接口返回错误")
                .to_string();
            return Err(ApiError::Api(format!("code={} {msg}", code.unwrap_or(0))));
        }
        Ok(v)
    }

    fn get_json(&self, path_or_url: &str, data: &Map<String, Value>) -> Result<Value, ApiError> {
        // 只记录接口路径与参数个数：query 中可能带 sk，绝不落日志。
        debug!("GET {} params={}", path_or_url, data.len());
        let started = Instant::now();
        let result = (|| -> Result<Value, ApiError> {
            let url = self.full_url(path_or_url);
            let mut req = self.agent.get(&url).set("X-XCF-PDID", &self.pdid);
            for (k, v) in self.common_data(data) {
                req = req.query(&k, &query_str(&v));
            }
            let body = parse_response(req.call().map_err(handle_err)?)?;
            self.envelope(body)
        })();
        let elapsed = started.elapsed().as_millis();
        match &result {
            Ok(_) => debug!("GET {} ok in {}ms", path_or_url, elapsed),
            Err(e) => warn!("GET {} failed in {}ms: {}", path_or_url, elapsed, e),
        }
        result
    }

    fn post_json(&self, path_or_url: &str, data: &Map<String, Value>) -> Result<Value, ApiError> {
        debug!("POST {} params={}", path_or_url, data.len());
        let started = Instant::now();
        let result = (|| -> Result<Value, ApiError> {
            let url = self.full_url(path_or_url);
            let payload = Value::Object(self.common_data(data));
            let resp = self
                .agent
                .post(&url)
                .set("X-XCF-PDID", &self.pdid)
                .send_json(payload)
                .map_err(handle_err)?;
            let body = parse_response(resp)?;
            self.envelope(body)
        })();
        let elapsed = started.elapsed().as_millis();
        match &result {
            Ok(_) => debug!("POST {} ok in {}ms", path_or_url, elapsed),
            Err(e) => warn!("POST {} failed in {}ms: {}", path_or_url, elapsed, e),
        }
        result
    }
}

#[uniffi::export]
impl XcfClient {
    /// 更新登录态（sk）。登录成功后调用，后续请求自动携带。
    pub fn set_session(&self, session_key: String) {
        self.set_session_internal(session_key);
    }

    /// 首页瀑布流推荐（getPopularRecipesV2）。
    pub fn fetch_home_feed(&self, size: u32, cursor: String) -> Result<FeedPage, ApiError> {
        let mut data = Map::new();
        data.insert("size".to_string(), json!(size));
        if !cursor.is_empty() {
            data.insert("cursor".to_string(), json!(cursor));
        }
        let body = self.get_json("/v2/homepage/paged_waterfall_recommendations.json", &data)?;
        let content = body.get("content").unwrap_or(&Value::Null);
        let cells = content
            .get("cells")
            .and_then(Value::as_array)
            .map(|arr| arr.iter().map(cell_from_feed).collect())
            .unwrap_or_default();
        let (next_cursor, has_next) = cursor_info(content);
        Ok(FeedPage {
            cells,
            next_cursor,
            has_next,
        })
    }

    /// 通用搜索（searchRecipe，小程序固定 search_type=1091）。
    pub fn search_recipes(
        &self,
        q: String,
        size: u32,
        cursor: String,
    ) -> Result<SearchPage, ApiError> {
        let mut data = Map::new();
        data.insert("q".to_string(), json!(q));
        data.insert("size".to_string(), json!(size));
        if !cursor.is_empty() {
            data.insert("cursor".to_string(), json!(cursor));
        }
        data.insert("search_type".to_string(), json!(1091));
        let body = self.post_json("/v2/search/universal_search_v2.json", &data)?;
        let content = body.get("content").unwrap_or(&Value::Null);
        let cells = content
            .get("content")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .filter(|item| item.get("style").and_then(Value::as_str) == Some("recipe_item"))
                    .map(|item| {
                        let obj = item
                            .get("content")
                            .and_then(|c| c.get("object"))
                            .unwrap_or(&Value::Null);
                        SearchCell {
                            title: first_str(obj, &["name", "title"]),
                            image: url_from(obj.get("image").unwrap_or(&Value::Null)),
                            author_name: str_at(obj, &["author", "name"]),
                            recipe_id: first_str(obj, &["id"]),
                        }
                    })
                    .collect()
            })
            .unwrap_or_default();
        let total = content
            .get("total")
            .and_then(|t| {
                t.as_u64()
                    .or_else(|| t.as_str().and_then(|s| s.parse().ok()))
            })
            .unwrap_or(0);
        let (next_cursor, has_next) = cursor_info(content);
        Ok(SearchPage {
            cells,
            next_cursor,
            has_next,
            total,
        })
    }

    /// 菜谱详情（showRecipe，mode=full）。
    pub fn recipe_detail(&self, recipe_id: String) -> Result<RecipeDetail, ApiError> {
        let mut data = Map::new();
        data.insert("id".to_string(), json!(recipe_id));
        data.insert("mode".to_string(), json!("full"));
        let body = self.get_json("/v2/recipes/show_v2.json", &data)?;
        let recipe = body.pointer("/content/recipe").unwrap_or(&Value::Null);
        let author_v = recipe.get("author").unwrap_or(&Value::Null);
        let ingredients = recipe
            .get("ingredient")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .map(|item| Ingredient {
                        name: first_str(item, &["name"]),
                        amount: first_str(item, &["amount"]),
                    })
                    .collect()
            })
            .unwrap_or_default();
        let steps = recipe
            .get("instruction")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .map(|item| Step {
                        text: first_str(item, &["text", "step", "desc"]),
                        image: {
                            let from_obj = url_from(item.get("image").unwrap_or(&Value::Null));
                            if from_obj.is_empty() {
                                first_str(item, &["url", "photo800", "photo640"])
                            } else {
                                from_obj
                            }
                        },
                    })
                    .collect()
            })
            .unwrap_or_default();
        let image = {
            let from_obj = url_from(recipe.get("image").unwrap_or(&Value::Null));
            if from_obj.is_empty() {
                first_str(
                    recipe,
                    &["photo", "photo640", "photo526", "photo280", "thumb"],
                )
            } else {
                from_obj
            }
        };
        Ok(RecipeDetail {
            id: first_str(recipe, &["id"]),
            name: first_str(recipe, &["name"]),
            image,
            desc: first_str(recipe, &["desc", "summary", "summary_desc"]),
            author: Author {
                id: first_str(author_v, &["id"]),
                name: first_str(author_v, &["name"]),
                photo: url_from(author_v.get("photo").unwrap_or(&Value::Null)),
            },
            ingredients,
            steps,
            video: video_from(recipe),
            stats_json: recipe
                .get("stats")
                .map(Value::to_string)
                .unwrap_or_default(),
        })
    }

    /// 热门菜谱榜（getPopularRecipes，popular_v3：content.recipes[].{reason, recipe}）。
    pub fn popular_recipes(&self) -> Result<Vec<PopularCell>, ApiError> {
        let body = self.get_json("/v2/recipes/popular_v3.json", &Map::new())?;
        let cells = body
            .pointer("/content/recipes")
            .and_then(Value::as_array)
            .map(|arr| arr.iter().map(popular_cell_from).collect())
            .unwrap_or_default();
        Ok(cells)
    }

    /// 分类目录（getCategories，tree_plus：content[].{title, entries[].{name, picurl}}）。
    pub fn category_groups(&self) -> Result<Vec<CategoryGroup>, ApiError> {
        let body = self.get_json("/v2/categories/tree_plus.json", &Map::new())?;
        let groups = body
            .get("content")
            .and_then(Value::as_array)
            .map(|arr| arr.iter().map(category_group_from).collect())
            .unwrap_or_default();
        Ok(groups)
    }

    /// 菜谱下的作品列表（getDishesList —— 参数名是 camelCase 的 recipeId）。
    pub fn recipe_dishes(&self, recipe_id: String, cursor: String) -> Result<DishPage, ApiError> {
        let mut data = Map::new();
        data.insert("recipeId".to_string(), json!(recipe_id));
        data.insert("cursor".to_string(), json!(cursor));
        data.insert("detail".to_string(), json!(true));
        let body = self.get_json(&format!("/v2/recipes/{recipe_id}/dishes_v3.json"), &data)?;
        dish_page(&body)
    }

    /// 活动作品列表·按时间（getEventDishesByTime）。
    pub fn event_dishes(&self, event_id: String, cursor: String) -> Result<DishPage, ApiError> {
        let mut data = Map::new();
        data.insert("id".to_string(), json!(event_id));
        data.insert("cursor".to_string(), json!(cursor));
        let body = self.get_json(
            &format!("/v2/events/{event_id}/dishes_order_by_time_v4.json"),
            &data,
        )?;
        dish_page(&body)
    }

    /// 热门搜索词（keywordPopular）。
    pub fn popular_keywords(&self) -> Result<Vec<String>, ApiError> {
        let body = self.get_json("/v2/search/keyword_hour.json", &Map::new())?;
        let keywords = body
            .pointer("/content/keywords")
            .and_then(Value::as_array)
            .map(|arr| {
                arr.iter()
                    .map(|item| match item.as_str() {
                        Some(s) => s.to_string(),
                        None => first_str(item, &["name", "keyword", "word"]),
                    })
                    .collect()
            })
            .unwrap_or_default();
        Ok(keywords)
    }
}

/// wx.request 的 query 序列化：布尔小写 true/false，字符串原样，其余转 JSON 文本。
fn query_str(v: &Value) -> String {
    match v {
        Value::String(s) => s.clone(),
        Value::Bool(b) => b.to_string(),
        other => other.to_string(),
    }
}

fn parse_response(resp: ureq::Response) -> Result<Value, ApiError> {
    resp.into_json::<Value>()
        .map_err(|e| ApiError::Api(format!("响应 JSON 解析失败: {e}")))
}

fn handle_err(err: ureq::Error) -> ApiError {
    match err {
        ureq::Error::Status(code, resp) => {
            let body_text = resp.into_string().unwrap_or_default();
            let v: Value = serde_json::from_str(&body_text).unwrap_or(Value::Null);
            let biz_code = v.get("code").and_then(Value::as_i64).unwrap_or(code as i64);
            let msg = v
                .get("msg")
                .and_then(Value::as_str)
                .unwrap_or("")
                .to_string();
            if code == SESSION_EXPIRED_HTTP_STATUS {
                return ApiError::Api(format!(
                    "code=1178 HTTP=463 登录态已失效，请重新登录。{msg}"
                ));
            }
            ApiError::Api(format!("code={biz_code} HTTP={code} {msg}"))
        }
        other => ApiError::Network(other.to_string()),
    }
}

fn dish_page(body: &Value) -> Result<DishPage, ApiError> {
    let content = body.get("content").unwrap_or(&Value::Null);
    let dishes = content
        .get("dishes")
        .and_then(Value::as_array)
        .map(|arr| {
            arr.iter()
                .map(|item| DishCell {
                    id: first_str(item, &["id"]),
                    image: {
                        let main = first_str(item, &["main_pic"]);
                        if main.is_empty() {
                            url_from(item.get("image").unwrap_or(&Value::Null))
                        } else {
                            main
                        }
                    },
                    author_name: str_at(item, &["author", "name"]),
                })
                .collect()
        })
        .unwrap_or_default();
    let (next_cursor, has_next) = cursor_info(content);
    Ok(DishPage {
        dishes,
        next_cursor,
        has_next,
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use serde_json::json;

    #[test]
    fn query_str_serializes_like_wx_request() {
        assert_eq!(query_str(&json!(true)), "true");
        assert_eq!(query_str(&json!(false)), "false");
        assert_eq!(query_str(&json!("可乐鸡翅")), "可乐鸡翅");
        assert_eq!(query_str(&json!(1091)), "1091");
        assert_eq!(query_str(&json!([1, 2])), "[1,2]");
    }

    #[test]
    fn common_data_injects_defaults_and_caller_data_wins() {
        let client = XcfClient::new("pdid-1".into(), "sk-1".into());
        let mut data = Map::new();
        data.insert("weapp_src".to_string(), json!("custom"));
        data.insert("nil".to_string(), Value::Null);
        let out = client.common_data(&data);
        assert_eq!(out.get("weapp_src"), Some(&json!("custom")));
        assert_eq!(out.get("sk"), Some(&json!("sk-1")));
        assert_eq!(out.get("is_weapp"), Some(&json!(true)));
        assert_eq!(out.get("origin"), Some(&json!("xcf-weapp")));
        assert!(!out.contains_key("nil"), "null 值不应进入请求参数");
    }

    #[test]
    fn common_data_omits_sk_when_not_logged_in() {
        let client = XcfClient::new("pdid-2".into(), String::new());
        let out = client.common_data(&Map::new());
        assert!(!out.contains_key("sk"));
        assert!(out.contains_key("is_weapp"));
    }

    #[test]
    fn envelope_passes_ok_body() {
        let client = XcfClient::new("p".into(), String::new());
        let ok = client
            .envelope(json!({"status": "ok", "content": {"a": 1}}))
            .expect("ok body should pass");
        assert_eq!(ok.pointer("/content/a"), Some(&json!(1)));
    }

    #[test]
    fn envelope_rejects_error_with_code_and_msg() {
        let client = XcfClient::new("p".into(), String::new());
        let err = client
            .envelope(json!({"status": "error", "code": 1015, "msg": "参数类型错误"}))
            .expect_err("error body must fail");
        match err {
            ApiError::Api(msg) => {
                assert!(msg.contains("1015"), "msg={msg}");
                assert!(msg.contains("参数类型错误"), "msg={msg}");
            }
            other => panic!("unexpected variant: {other:?}"),
        }
    }

    #[test]
    fn envelope_flags_session_expired_even_without_error_status() {
        let client = XcfClient::new("p".into(), String::new());
        let err = client
            .envelope(json!({"code": 1178}))
            .expect_err("1178 must be treated as expired");
        assert!(matches!(err, ApiError::Api(_)));
    }

    #[test]
    fn handle_err_maps_463_to_session_expired_hint() {
        let resp = ureq::Response::new(SESSION_EXPIRED_HTTP_STATUS, "Forbidden", "{}").unwrap();
        let err = handle_err(ureq::Error::Status(SESSION_EXPIRED_HTTP_STATUS, resp));
        match err {
            ApiError::Api(msg) => assert!(msg.contains("1178"), "msg={msg}"),
            other => panic!("unexpected variant: {other:?}"),
        }
    }

    #[test]
    fn handle_err_maps_http_error_with_biz_code() {
        let resp =
            ureq::Response::new(400, "Bad Request", r#"{"code": 1015, "msg": "bad"}"#).unwrap();
        let err = handle_err(ureq::Error::Status(400, resp));
        match err {
            ApiError::Api(msg) => {
                assert!(msg.contains("1015"), "msg={msg}");
                assert!(msg.contains("HTTP=400"), "msg={msg}");
            }
            other => panic!("unexpected variant: {other:?}"),
        }
    }

    #[test]
    fn timeouts_are_clamped_and_total_at_least_connect() {
        assert_eq!(clamp_timeouts(0, 0), (1, 5));
        assert_eq!(clamp_timeouts(999, 999), (120, 300));
        assert_eq!(clamp_timeouts(60, 10), (60, 60), "total 不得小于 connect");
    }

    #[test]
    fn set_session_updates_common_data() {
        let client = XcfClient::new("p".into(), String::new());
        let before = client.common_data(&Map::new());
        assert!(!before.contains_key("sk"));
        client.set_session_internal("sk-9".into());
        let after = client.common_data(&Map::new());
        assert_eq!(after.get("sk"), Some(&json!("sk-9")));
    }
}
