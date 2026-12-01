package com.xcf.kitchen.tv

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.tv.material3.MaterialTheme as TvMaterialTheme
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.designsystem.state.rememberFeedController
import com.xcf.kitchen.designsystem.state.rememberSearchController
import com.xcf.kitchen.designsystem.theme.KitchenTheme
import com.xcf.kitchen.tv.ui.TvHomeScreen
import com.xcf.kitchen.tv.ui.TvNavRail
import com.xcf.kitchen.tv.ui.TvRecipeDetailScreen
import com.xcf.kitchen.tv.ui.TvSearchScreen

class TvMainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.initialize(applicationContext)
        setContent {
            // TV：10-foot 深色优先，TV 无壁纸动态取色
            KitchenTheme(darkTheme = true, dynamicColor = false) {
                // tv-material 默认主题兜底，保证其组件默认值（边框/焦点色）始终有提供者
                TvMaterialTheme {
                    TvRoot()
                }
            }
        }
    }
}

@Composable
private fun TvRoot() {
    // 同 MainActivity：LocalContext.current 须在 remember{} 之外读取
    val context = LocalContext.current
    val core = remember { CoreClient.obtain(context) }
    val feedController = rememberFeedController(core)
    val searchController = rememberSearchController(core)
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detailRecipeId by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(tabIndex) { AppLog.d("TvNav") { "tab=$tabIndex" } }
    LaunchedEffect(detailRecipeId) {
        AppLog.d("TvNav") { "detail=${detailRecipeId ?: "closed"}" }
    }

    // 遥控器返回键：先关详情，再由系统退出
    BackHandler(enabled = detailRecipeId != null) { detailRecipeId = null }

    Row(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        if (detailRecipeId == null) {
            TvNavRail(selected = tabIndex, onSelect = { tabIndex = it })
        }
        Box(Modifier.weight(1f)) {
            // compose m3 Surface 提供 LocalContentColor(onBackground)：
            // tv-material 与 compose material3 的 CompositionLocal 互不相通，
            // 若不包裹，TvSurface 内的 compose Text/Icon 会回落默认黑色，深色主题下不可见
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                when (tabIndex.coerceIn(0, 1)) {
                    0 -> TvHomeScreen(
                        controller = feedController,
                        onOpenRecipe = { detailRecipeId = it },
                    )
                    else -> TvSearchScreen(
                        controller = searchController,
                        onOpenRecipe = { detailRecipeId = it },
                    )
                }
                detailRecipeId?.let { id ->
                    TvRecipeDetailScreen(
                        core = core,
                        recipeId = id,
                        onBack = { detailRecipeId = null },
                    )
                }
            }
        }
    }
}
