package com.xcf.kitchen.designsystem.state

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.core.RecipeDetail
import com.xcf.kitchen.core.XcfClient

/** 菜谱详情加载控制器（手机与 TV 共用）：按 recipeId 记忆实例，失败可重试。 */
class RecipeDetailController(
    private val core: XcfClient,
    private val recipeId: String,
) {

    var detail by mutableStateOf<RecipeDetail?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(true)
        private set
    var reloadKey by mutableIntStateOf(0)
        private set

    private var requestSerial = 0

    suspend fun load() {
        val serial = ++requestSerial
        loading = true
        error = null
        val started = SystemClock.elapsedRealtime()
        AppLog.d("Detail") { "load #$serial: recipeId=$recipeId" }
        try {
            val loaded = CoreClient.onIo { core.recipeDetail(recipeId) }
            if (serial != requestSerial) {
                AppLog.d("Detail") { "discard stale detail #$serial" }
                return
            }
            detail = loaded
            AppLog.i("Detail") {
                "detail #$serial ok: steps=${loaded.steps.size}, " +
                    "${SystemClock.elapsedRealtime() - started}ms"
            }
        } catch (e: Exception) {
            if (serial == requestSerial) {
                val message = CoreClient.errorText(e)
                error = message
                AppLog.e("Detail", e) { "detail #$serial failed: $message" }
            }
        } finally {
            if (serial == requestSerial) loading = false
        }
    }

    fun retry() {
        AppLog.d("Detail") { "retry requested: $recipeId" }
        reloadKey++
    }
}

/** recipeId 变化重建控制器；reloadKey 变化触发重试。 */
@Composable
fun rememberRecipeDetailController(core: XcfClient, recipeId: String): RecipeDetailController {
    val controller = remember(recipeId) { RecipeDetailController(core, recipeId) }
    LaunchedEffect(controller, controller.reloadKey) { controller.load() }
    return controller
}
