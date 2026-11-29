package com.xcf.kitchen.designsystem.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
        try {
            val page = CoreClient.onIo { core.fetchHomeFeed(20u, if (reset) "" else cursor) }
            cells = if (reset) page.cells else cells + page.cells
            cursor = page.nextCursor
            hasMore = page.hasNext
            error = null
            if (reset && page.cells.isNotEmpty()) heroImage = page.cells[0].image
        } catch (e: Exception) {
            error = CoreClient.errorText(e)
            if (!reset) hasMore = true // 追加页失败保留重试入口，不清空已加载内容
        } finally {
            loading = false
        }
    }
}

/** 首次进入自动加载第一页；离开再回来时 cells 为空则重新加载。 */
@Composable
fun rememberFeedController(core: XcfClient): FeedController {
    val controller = remember(core) { FeedController(core) }
    LaunchedEffect(controller) {
        if (controller.cells.isEmpty()) controller.load(reset = true)
    }
    return controller
}
