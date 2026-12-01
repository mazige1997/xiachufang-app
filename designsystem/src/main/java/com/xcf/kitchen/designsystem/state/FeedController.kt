package com.xcf.kitchen.designsystem.state

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.core.FeedCell
import com.xcf.kitchen.core.XcfClient

/**
 * 首页推荐流的状态控制器（手机与 TV 共用）：
 * - cursor 分页、触底续载、失败保留已加载内容
 * - reset 加载成功后记下首图，供多点触摸页做示例图
 */
class FeedController(private val core: XcfClient) {

    var cells by mutableStateOf<List<FeedCell>>(emptyList())
        private set
    var hasMore by mutableStateOf(true)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var heroImage by mutableStateOf<String?>(null)
        private set

    private var cursor = ""

    /** 拉取一页；reset=true 清空重载。loading 期间重入直接忽略。 */
    suspend fun load(reset: Boolean) {
        if (loading) return
        loading = true
        val started = SystemClock.elapsedRealtime()
        AppLog.d("Feed") { "load start: reset=$reset, cursor=${if (reset) "-" else cursor.take(8)}" }
        try {
            val page = CoreClient.onIo { core.fetchHomeFeed(20u, if (reset) "" else cursor) }
            val merged = if (reset) page.cells else merge(cells, page.cells)
            cells = merged
            cursor = page.nextCursor
            hasMore = page.hasNext
            error = null
            if (reset && page.cells.isNotEmpty()) heroImage = page.cells[0].image
            AppLog.i("Feed") {
                "load ok: +${page.cells.size}, total=${merged.size}, hasMore=$hasMore, " +
                    "${SystemClock.elapsedRealtime() - started}ms"
            }
        } catch (e: Exception) {
            val message = CoreClient.errorText(e)
            error = message
            AppLog.e("Feed", e) { "load failed: $message" }
            if (!reset) hasMore = true // 追加页失败保留重试入口，不清空已加载内容
        } finally {
            loading = false
        }
    }

    /** 分页接口偶发重复 id；去重避免 LazyGrid 重复 key 崩溃。 */
    private fun merge(old: List<FeedCell>, incoming: List<FeedCell>): List<FeedCell> {
        val seen = HashSet<String>(old.size + incoming.size)
        val result = ArrayList<FeedCell>(old.size + incoming.size)
        (old + incoming).forEach { cell ->
            val key = cell.recipeId.ifBlank { cell.url.ifBlank { null } }
            if (key == null || seen.add(key)) result.add(cell)
        }
        return result
    }
}

/** 控制器上提到页面外层：切 Tab / 打开详情不会丢失列表状态与滚动位置。 */
@Composable
fun rememberFeedController(core: XcfClient): FeedController {
    val controller = remember(core) { FeedController(core) }
    LaunchedEffect(controller) {
        if (controller.cells.isEmpty()) controller.load(reset = true)
    }
    return controller
}
