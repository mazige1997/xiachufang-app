package com.xcf.kitchen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.ui.detail.RecipeDetailScreen
import com.xcf.kitchen.ui.feed.FeedScreen
import com.xcf.kitchen.ui.multitouch.MultiTouchPlayground
import com.xcf.kitchen.ui.search.SearchScreen
import com.xcf.kitchen.designsystem.theme.KitchenTheme

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // 旋转/分屏/折叠屏都会重建 Activity，WindowSizeClass 随之更新 → 自适应布局
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            KitchenTheme {
                AppRoot(widthSizeClass)
            }
        }
    }
}

private data class TabItem(val key: String, val label: String, val iconRes: Int)

private val TABS = listOf(
    TabItem("home", "首页", R.drawable.ic_home),
    TabItem("search", "搜索", R.drawable.ic_search),
    TabItem("touch", "多点触摸", R.drawable.ic_touch),
)

/** 竖屏手机 2 列 → 平板/展开宽度 3-4 列（自适应屏幕尺寸的核心策略）。 */
private fun columnsFor(widthSizeClass: WindowWidthSizeClass): Int = when (widthSizeClass) {
    WindowWidthSizeClass.Compact -> 2
    WindowWidthSizeClass.Medium -> 3
    else -> 4
}

@Composable
private fun AppRoot(widthSizeClass: WindowWidthSizeClass) {
    // LocalContext.current 是 composable 调用，不能放进 remember{} 的
    // @DisallowComposableCalls lambda，须先取出再捕获。
    val context = LocalContext.current
    val core = remember { CoreClient.obtain(context) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detailRecipeId by rememberSaveable { mutableStateOf<String?>(null) }
    var heroImage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = detailRecipeId != null) { detailRecipeId = null }

    val content: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            when (TABS[tabIndex.coerceIn(0, TABS.lastIndex)].key) {
                "home" -> FeedScreen(
                    core,
                    columns = columnsFor(widthSizeClass),
                    onOpenRecipe = { detailRecipeId = it },
                    onHeroImage = { heroImage = it },
                )
                "search" -> SearchScreen(
                    core,
                    columns = columnsFor(widthSizeClass),
                    onOpenRecipe = { detailRecipeId = it },
                )
                else -> MultiTouchPlayground(sampleImageUrl = heroImage)
            }
            detailRecipeId?.let { id ->
                RecipeDetailScreen(
                    core = core,
                    recipeId = id,
                    widthSizeClass = widthSizeClass,
                    onBack = { detailRecipeId = null },
                )
            }
        }
    }

    if (detailRecipeId == null) {
        // NavigationSuiteScaffold：紧凑屏底部 NavigationBar → 中屏侧边 NavigationRail →
        // 展开态 NavigationDrawer，M3 自适应导航一键完成
        NavigationSuiteScaffold(
            navigationSuiteItems = {
                TABS.forEachIndexed { index, tab ->
                    item(
                        selected = tabIndex == index,
                        onClick = { tabIndex = index },
                        icon = {
                            Icon(painterResource(tab.iconRes), contentDescription = tab.label)
                        },
                        label = { Text(tab.label) },
                    )
                }
            },
        ) {
            content()
        }
    } else {
        // 详情为整屏覆盖层，隐藏导航套件
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            content()
        }
    }
}
