package com.xcf.kitchen.designsystem.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.core.SearchCell
import com.xcf.kitchen.core.XcfClient

/**
 * 搜索页状态控制器（手机与 TV 共用）：热词联想 + 关键词搜索。
 * 搜索结果为一次性整页（无续载），与小程序行为一致。
 */
class SearchController(private val core: XcfClient) {

    var query by mutableStateOf("")
    var results by mutableStateOf<List<SearchCell>>(emptyList())
        private set
    var keywords by mutableStateOf<List<String>>(emptyList())
        private set
    var searched by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun search() {
        val q = query.trim()
        if (q.isBlank() || loading) return
        loading = true
        error = null
        searched = true
        try {
            val page = CoreClient.onIo { core.searchRecipes(q, 20u, "") }
            results = page.cells
        } catch (e: Exception) {
            error = CoreClient.errorText(e)
        } finally {
            loading = false
        }
    }

    suspend fun loadKeywords() {
        try {
            keywords = CoreClient.onIo { core.popularKeywords() }
        } catch (_: Exception) {
            // 热词加载失败不影响搜索
        }
    }
}

/** 进入搜索页自动拉热门词。 */
@Composable
fun rememberSearchController(core: XcfClient): SearchController {
    val controller = remember(core) { SearchController(core) }
    LaunchedEffect(controller) { controller.loadKeywords() }
    return controller
}
