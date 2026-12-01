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
import com.xcf.kitchen.core.PopularCell
import com.xcf.kitchen.core.XcfClient

/**
 * 热门菜谱榜状态控制器：一次性整页（popular_v3），失败保留重试入口。
 */
class PopularController(private val core: XcfClient) {

    var cells by mutableStateOf<List<PopularCell>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    /** 加载过至少一次成功数据后，重试不再清空现有内容。 */
    suspend fun load() {
        if (loading) return
        loading = true
        if (cells.isNotEmpty()) error = null
        val started = SystemClock.elapsedRealtime()
        AppLog.d("Popular") { "load start" }
        try {
            val list = CoreClient.onIo { core.popularRecipes() }
            cells = list
            error = null
            AppLog.i("Popular") { "load ok: ${list.size}, ${SystemClock.elapsedRealtime() - started}ms" }
        } catch (e: Exception) {
            val message = CoreClient.errorText(e)
            error = message
            AppLog.e("Popular", e) { "load failed: $message" }
        } finally {
            loading = false
        }
    }
}

@Composable
fun rememberPopularController(core: XcfClient): PopularController {
    val controller = remember(core) { PopularController(core) }
    LaunchedEffect(controller) {
        if (controller.cells.isEmpty() && controller.error == null) controller.load()
    }
    return controller
}
