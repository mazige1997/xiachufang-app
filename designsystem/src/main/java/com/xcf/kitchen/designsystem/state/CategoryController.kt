package com.xcf.kitchen.designsystem.state

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.CategoryGroup
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.core.XcfClient

/**
 * 分类目录状态控制器（tree_plus）：按组展示分类名，点击分组内分类跳搜索。
 */
class CategoryController(private val core: XcfClient) {

    var groups by mutableStateOf<List<CategoryGroup>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    suspend fun load() {
        if (loading) return
        loading = true
        if (groups.isNotEmpty()) error = null
        val started = SystemClock.elapsedRealtime()
        AppLog.d("Category") { "load start" }
        try {
            val list = CoreClient.onIo { core.categoryGroups() }
            groups = list
            error = null
            AppLog.i("Category") {
                "load ok: ${list.size} groups, ${SystemClock.elapsedRealtime() - started}ms"
            }
        } catch (e: Exception) {
            val message = CoreClient.errorText(e)
            error = message
            AppLog.e("Category", e) { "load failed: $message" }
        } finally {
            loading = false
        }
    }
}

@Composable
fun rememberCategoryController(core: XcfClient): CategoryController {
    val controller = remember(core) { CategoryController(core) }
    LaunchedEffect(controller) {
        if (controller.groups.isEmpty() && controller.error == null) controller.load()
    }
    return controller
}
