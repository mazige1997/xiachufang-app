package com.xcf.kitchen.core

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

/**
 * 单条收藏记录。`savedAt` 为收藏时刻的 epoch 毫秒，用于收藏页按时间筛选与排序。
 */
data class FavoriteItem(
    val recipeId: String,
    val title: String,
    val image: String,
    val author: String,
    val savedAt: Long,
)

/**
 * 本地收藏存储（手机/TV 共用，纯本地、无云端）：
 * - SharedPreferences + org.json 持久化，进程内 StateFlow 响应式同步到所有页面
 * - 全部写操作走 Mutex 串行化，避免并发 toggle 丢更新
 * - 上限 [MAX_ITEMS] 条（超出淘汰最旧），防止无限膨胀
 * - 菜谱本身随时可在服务端变化/下线，这里只存展示所需的快照字段，
 *   打开收藏仍按 recipeId 实时拉详情，详情不存在时详情页自然报错可退出
 */
object FavoritesStore {

    private const val PREFS = "xcf_favorites"
    private const val KEY_ITEMS = "items"
    private const val MAX_ITEMS = 500

    private val mutex = Mutex()
    private val _items = MutableStateFlow<List<FavoriteItem>>(emptyList())

    /** 收藏列表（最新收藏在前），Compose 侧 collectAsState 直接订阅。 */
    val items: StateFlow<List<FavoriteItem>> = _items.asStateFlow()

    @Volatile
    private var prefs: SharedPreferences? = null

    /** 在 Application.onCreate 调用：启动即加载，任何页面首帧都能拿到当前收藏。 */
    fun init(context: Context) {
        prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val parsed = parse(prefs?.getString(KEY_ITEMS, null))
        _items.value = parsed
        AppLog.i("Favorites") { "loaded ${parsed.size} favorites" }
    }

    fun isFavorite(recipeId: String): Boolean =
        _items.value.any { it.recipeId == recipeId }

    /**
     * 切换收藏状态：已收藏则移除，未收藏则记录并置顶。返回切换后的状态（true=已收藏）。
     */
    suspend fun toggle(item: FavoriteItem): Boolean = mutex.withLock {
        val current = _items.value.toMutableList()
        val added: Boolean
        val existing = current.indexOfFirst { it.recipeId == item.recipeId }
        if (existing >= 0) {
            current.removeAt(existing)
            added = false
            AppLog.i("Favorites") { "remove ${item.recipeId}, total=${current.size}" }
        } else {
            current.add(0, item.copy(savedAt = System.currentTimeMillis()))
            while (current.size > MAX_ITEMS) current.removeAt(current.lastIndex)
            added = true
            AppLog.i("Favorites") { "add ${item.recipeId}, total=${current.size}" }
        }
        persist(current)
        _items.value = current
        added
    }

    private fun persist(list: List<FavoriteItem>) {
        val arr = JSONArray()
        list.forEach { f ->
            arr.put(
                JSONObject()
                    .put("recipeId", f.recipeId)
                    .put("title", f.title)
                    .put("image", f.image)
                    .put("author", f.author)
                    .put("savedAt", f.savedAt),
            )
        }
        prefs?.edit()?.putString(KEY_ITEMS, arr.toString())?.apply()
    }

    private fun parse(raw: String?): List<FavoriteItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val id = o.optString("recipeId")
                if (id.isBlank()) return@mapNotNull null
                FavoriteItem(
                    recipeId = id,
                    title = o.optString("title"),
                    image = o.optString("image"),
                    author = o.optString("author"),
                    savedAt = o.optLong("savedAt"),
                )
            }
        }.onFailure {
            AppLog.e("Favorites", it) { "parse favorites failed, fallback empty" }
        }.getOrDefault(emptyList())
    }
}
