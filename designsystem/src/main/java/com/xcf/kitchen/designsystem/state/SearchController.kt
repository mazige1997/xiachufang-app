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
    var keywordsError by mutableStateOf<String?>(null)
        private set
    var searched by mutableStateOf(false)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 递增序号：连续搜索时只有最后一次的结果会被采纳，避免慢请求覆盖新结果。 */
    private var requestSerial = 0

    suspend fun search() {
        val q = query.trim()
        if (q.isBlank()) {
            AppLog.d("Search") { "skip empty query" }
            return
        }
        val serial = ++requestSerial
        loading = true
        error = null
        searched = true
        val started = SystemClock.elapsedRealtime()
        AppLog.d("Search") { "search #$serial: len=${q.length}" }
        try {
            val page = CoreClient.onIo { core.searchRecipes(q, 20u, "") }
            if (serial != requestSerial) {
                AppLog.d("Search") { "discard stale result #$serial" }
                return
            }
            results = page.cells
            AppLog.i("Search") {
                "search #$serial ok: ${page.cells.size} hits, " +
                    "${SystemClock.elapsedRealtime() - started}ms"
            }
        } catch (e: Exception) {
            if (serial == requestSerial) {
                val message = CoreClient.errorText(e)
                error = message
                AppLog.e("Search", e) { "search #$serial failed: $message" }
            }
        } finally {
            if (serial == requestSerial) loading = false
        }
    }

    suspend fun loadKeywords() {
        val started = SystemClock.elapsedRealtime()
        try {
            val words = CoreClient.onIo { core.popularKeywords() }
            keywords = words
            keywordsError = null
            AppLog.i("Search") {
                "keywords: ${words.size}, ${SystemClock.elapsedRealtime() - started}ms"
            }
        } catch (e: Exception) {
            // 热词加载失败不影响搜索；保留错误供页面提供重试入口
            keywordsError = CoreClient.errorText(e)
            AppLog.w("Search", e) { "keywords failed: $keywordsError" }
        }
    }
}

/** 控制器上提到页面外层：切 Tab 不会丢失搜索词与结果。 */
@Composable
fun rememberSearchController(core: XcfClient): SearchController {
    val controller = remember(core) { SearchController(core) }
    LaunchedEffect(controller) { controller.loadKeywords() }
    return controller
}
