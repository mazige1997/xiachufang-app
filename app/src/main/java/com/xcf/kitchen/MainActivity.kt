package com.xcf.kitchen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import com.xcf.kitchen.ui.detail.RecipeDetailScreen
import com.xcf.kitchen.ui.feed.FeedScreen
import com.xcf.kitchen.ui.multitouch.MultiTouchPlayground
import com.xcf.kitchen.ui.search.SearchScreen
import com.xcf.kitchen.ui.theme.KitchenTheme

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
    val core = remember { CoreClient.obtain(LocalContext.current) }
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detailRecipeId by remember { mutableStateOf<String?>(null) }
    var heroImage by remember { mutableStateOf<String?>(null) }

    BackHandler(enabled = detailRecipeId != null) { detailRecipeId = null }

    Scaffold(
        bottomBar = {
            if (detailRecipeId == null) {
                NavigationBar {
                    TABS.forEachIndexed { index, item ->
                        NavigationBarItem(
                            selected = tabIndex == index,
                            onClick = { tabIndex = index },
                            icon = {
                                Icon(painterResource(item.iconRes), contentDescription = item.label)
                            },
                            label = { Text(item.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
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
}
