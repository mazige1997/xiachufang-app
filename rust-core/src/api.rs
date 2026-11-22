//! 下厨房 API 客户端实现（对应 Python 参考实现 `xiachufang_api.py` 的请求包装与集中 API 模块）。

use std::sync::RwLock;
use std::time::Duration;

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
            let biz_code = v.get("code").and_then(|c| c.as_i64()).unwrap_or(code as i64);
            let msg = v
                .get("msg")
                .and_then(|m| m.as_str())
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

#[uniffi::export]
impl XcfClient {
    /// `pdid`：设备号（Kotlin 侧持久化的 uuid）；`session_key`：登录态 sk，未登录传空串。
    #[uniffi::constructor]
    pub fn new(pdid: String, session_key: String) -> Self {
        let agent = ureq::AgentBuilder::new()
            .timeout_connect(Duration::from_secs(10))
            .timeout(Duration::from_secs(20))
            .user_agent(DEFAULT_USER_AGENT)
            .build();
        Self {
            base: "https://www.xiachufang.com/juno/api".to_string(),
            pdid,
            session: RwLock::new(session_key),
            agent,
        }
    }

    pub fn set_session(&self, session_key: String) {
        *self.session.write().unwrap() = session_key;
    }
}

/// 内部辅助方法（serde 类型不进 FFI，不参与 UniFFI 导出）。
impl XcfClient {
    fn full_url(&self, path_or_url: &str) -> String {
        if path_or_url.starts_with("http") {
            path_or_url.to_string()
        } else {
            format!("{}{}", self.base, path_or_url)
        }
    }

    /// 公共参数（还原自包装函数 408D45C1...js），调用方数据优先。
    fn common_data(&self, data: &Map<String, Value>) -> Map<String, Value> {
        let mut out = data.clone();
        let sk = self.session.read().unwrap().clone();
        if !sk.is_empty() {
            out.entry("sk".to_string()).or_insert(json!(sk));
        }
        out.entry("is_weapp".to_string()).or_insert(json!(true));
        out.entry("weapp_src".to_string()).or_insert(json!("xcf"));
        out.entry("origin".to_string()).or_insert(json!("xcf-weapp"));
        out.retain(|_, v| !v.is_null());
        out
    }

    fn envelope(&self, v: Value) -> Result<Value, ApiError> {
        let status = v.get("status").and_then(|s| s.as_str()).unwrap_or("");
        let code = v.get("code").and_then(|c| c.as_i64());
        if status == "error" || code == Some(SESSION_EXPIRED_CODE) {
            let msg = v
                .get("msg")
                .and_then(|m| m.as_str())
                .unwrap_or("接口返回错误")
                .to_string();
            return Err(ApiError::Api(format!("code={} {msg}", code.unwrap_or(0))));
        }
        Ok(v)
    }

    fn get_json(&self, path_or_url: &str, data: &Map<String, Value>) -> Result<Value, ApiError> {
        let url = self.full_url(path_or_url);
        let mut req = self.agent.get(&url).set("X-XCF-PDID", &self.pdid);
        for (k, v) in self.common_data(data) {
            req = req.query(&k, &query_str(&v));
        }
        let body = parse_response(req.call().map_err(handle_err)?)?;
        self.envelope(body)
    }

    fn post_json(&self, path_or_url: &str, data: &Map<String, Value>) -> Result<Value, ApiError> {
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
    }
}

#[uniffi::export]
impl XcfClient {
    /// 首页瀑布流推荐（getPopularRecipesV2）。
    pub fn fetch_home_feed(&self, size: u32, cursor: String) -> Result<FeedPage, ApiError> {
        let mut data = Map::new();
        data.insert("size".to_string(), json!(size));
        if !cursor.is_empty() {
            data.insert("cursor".to_string(), json!(cursor));
        }
        let body = self.get_json("/v2/homepage/paged_waterfall_recommendations.json", &data)?;
        let content = body.get("content").cloned().unwrap_or(Value::Null);
        let cells = content
            .get("cells")
            .and_then(|c| c.as_array())
            .map(|arr| arr.iter().map(cell_from_feed).collect())
            .unwrap_or_default();
        let (next_cursor, has_next) = cursor_info(&content);
        Ok(FeedPage {
            cells,
            next_cursor,
            has_next,
        })
    }

    /// 通用搜索（searchRecipe，小程序固定 search_type=1091）。
    pub fn search_recipes(&self, q: String, size: u32, cursor: String) -> Result<SearchPage, ApiError> {
        let mut data = Map::new();
        data.insert("q".to_string(), json!(q));
        data.insert("size".to_string(), json!(size));
        if !cursor.is_empty() {
            data.insert("cursor".to_string(), json!(cursor));
        }
        data.insert("search_type".to_string(), json!(1091));
        let body = self.post_json("/v2/search/universal_search_v2.json", &data)?;
        let content = body.get("content").cloned().unwrap_or(Value::Null);
        let cells = content
            .get("content")
            .and_then(|c| c.as_array())
            .map(|arr| {
                arr.iter()
                    .filter(|item| item.get("style").and_then(|s| s.as_str()) == Some("recipe_item"))
                    .map(|item| {
                        let obj = item
                            .get("content")
                            .and_then(|c| c.get("object"))
                            .cloned()
                            .unwrap_or(Value::Null);
                        SearchCell {
                            title: first_str(&obj, &["name", "title"]),
                            image: url_from(&obj.get("image").unwrap_or(&Value::Null)),
                            author_name: str_at(&obj, &["author", "name"]),
                            recipe_id: first_str(&obj, &["id"]),
                        }
                    })
                    .collect()
            })
            .unwrap_or_default();
        let total = content.get("total").and_then(|t| t.as_u64()).unwrap_or(0);
        let (next_cursor, has_next) = cursor_info(&content);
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
        let recipe = body
            .pointer("/content/recipe")
            .cloned()
            .unwrap_or(Value::Null);
        let author_v = recipe.get("author").cloned().unwrap_or(Value::Null);
        let ingredients = recipe
            .get("ingredient")
            .and_then(|i| i.as_array())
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
            .and_then(|i| i.as_array())
            .map(|arr| {
                arr.iter()
                    .map(|item| Step {
                        text: first_str(item, &["text", "step", "desc"]),
                        image: url_from(&item.get("image").unwrap_or(&Value::Null)),
                    })
                    .collect()
            })
            .unwrap_or_default();
        Ok(RecipeDetail {
            id: first_str(&recipe, &["id"]),
            name: first_str(&recipe, &["name"]),
            image: url_from(&recipe.get("image").unwrap_or(&Value::Null)),
            author: Author {
                id: first_str(&author_v, &["id"]),
                name: first_str(&author_v, &["name"]),
                photo: url_from(&author_v.get("photo").unwrap_or(&Value::Null)),
            },
            ingredients,
            steps,
            stats_json: recipe
                .get("stats")
                .map(|s| s.to_string())
                .unwrap_or_default(),
        })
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
            .and_then(|k| k.as_array())
            .map(|arr| {
                arr.iter()
                    .map(|item| {
                        if let Some(s) = item.as_str() {
                            s.to_string()
                        } else {
                            first_str(item, &["name", "keyword", "word"])
                        }
                    })
                    .collect()
            })
            .unwrap_or_default();
        Ok(keywords)
    }
}

fn dish_page(body: &Value) -> Result<DishPage, ApiError> {
    let content = body.get("content").cloned().unwrap_or(Value::Null);
    let dishes = content
        .get("dishes")
        .and_then(|d| d.as_array())
        .map(|arr| {
            arr.iter()
                .map(|item| DishCell {
                    id: first_str(item, &["id"]),
                    image: {
                        let main = first_str(item, &["main_pic"]);
                        if main.is_empty() {
                            url_from(&item.get("image").unwrap_or(&Value::Null))
                        } else {
                            main
                        }
                    },
                    author_name: str_at(item, &["author", "name"]),
                })
                .collect()
        })
        .unwrap_or_default();
    let (next_cursor, has_next) = cursor_info(&content);
    Ok(DishPage {
        dishes,
        next_cursor,
        has_next,
    })
}
