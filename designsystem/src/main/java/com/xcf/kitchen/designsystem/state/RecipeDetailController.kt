package com.xcf.kitchen.designsystem.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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

    suspend fun load() {
        loading = true
        error = null
        try {
            detail = CoreClient.onIo { core.recipeDetail(recipeId) }
        } catch (e: Exception) {
            error = CoreClient.errorText(e)
        } finally {
            loading = false
        }
    }

    fun retry() {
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
