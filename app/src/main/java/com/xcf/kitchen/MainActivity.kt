package com.xcf.kitchen

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.CoreClient
import com.xcf.kitchen.designsystem.state.rememberCategoryController
import com.xcf.kitchen.designsystem.state.rememberFeedController
import com.xcf.kitchen.designsystem.state.rememberPopularController
import com.xcf.kitchen.designsystem.state.rememberSearchController
import com.xcf.kitchen.designsystem.theme.KitchenTheme
import com.xcf.kitchen.ui.category.CategoryScreen
import com.xcf.kitchen.ui.detail.RecipeDetailScreen
import com.xcf.kitchen.ui.favorites.FavoritesScreen
import com.xcf.kitchen.ui.feed.FeedScreen
import com.xcf.kitchen.ui.popular.PopularScreen
import com.xcf.kitchen.ui.search.SearchScreen
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppLog.initialize(applicationContext)
        // targetSdk 35 强制边到边：主动开启并统一在系统栏安全区内排版
        enableEdgeToEdge()
        setContent {
            // 旋转/分屏/折叠屏都会重建 Activity，WindowSizeClass 随之更新 → 自适应布局
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            // 固定品牌番茄红色板：成熟食品类应用（下厨房/美团）都保持品牌一致，
            // 不跟随 Material You 动态取色（壁纸色会把美食 app 染成任意颜色）
            KitchenTheme(dynamicColor = false) {
                AppRoot(widthSizeClass)
            }
        }
    }
}

private data class TabItem(val key: String, val label: String, val iconRes: Int)

private val TABS = listOf(
    TabItem("home", "首页", R.drawable.ic_home),
    TabItem("hot", "热门榜", R.drawable.ic_hot),
    TabItem("category", "分类", R.drawable.ic_category),
    TabItem("search", "搜索", R.drawable.ic_search),
    TabItem("favorites", "收藏", R.drawable.ic_fav),
)

/** 竖屏手机 2 列 → 平板/展开宽度 3-4 列（自适应屏幕尺寸的核心策略）。 */
private fun columnsFor(widthSizeClass: WindowWidthSizeClass): Int = when (widthSizeClass) {
    WindowWidthSizeClass.Compact -> 2
    WindowWidthSizeClass.Medium -> 3
    else -> 4
}

/** 吃掉未被详情内容消费的触摸，避免点击穿透到下面的首页列表。 */
private fun Modifier.consumeTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            val event = awaitPointerEvent()
            event.changes.forEach { if (!it.isConsumed) it.consume() }
        }
    }
}

@Composable
private fun AppRoot(widthSizeClass: WindowWidthSizeClass) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val core = remember { CoreClient.obtain(context) }
    // 控制器提升到根：切 Tab / 开关详情不再重新请求，列表与搜索状态不丢
    val feedController = rememberFeedController(core)
    val popularController = rememberPopularController(core)
    val categoryController = rememberCategoryController(core)
    val searchController = rememberSearchController(core)
    var tabIndex by rememberSaveable { mutableIntStateOf(0) }
    var detailRecipeId by rememberSaveable { mutableStateOf<String?>(null) }
    // 退场动画期间记住最近一次的菜谱 id，避免置空瞬间内容重建崩溃
    var lastDetailId by remember { mutableStateOf<String?>(null) }
    if (detailRecipeId != null) lastDetailId = detailRecipeId

    BackHandler(enabled = detailRecipeId != null) {
        AppLog.d("Nav") { "back: close detail" }
        detailRecipeId = null
    }

    LaunchedEffect(tabIndex) {
        AppLog.d("Nav") { "tab=${TABS[tabIndex.coerceIn(0, TABS.lastIndex)].key}" }
    }
    LaunchedEffect(detailRecipeId) {
        AppLog.d("Nav") { "detail=${detailRecipeId ?: "closed"}" }
    }

    /** 分类页点击 → 预填搜索词、发起搜索并切到搜索页。 */
    fun searchFromCategory(keyword: String) {
        AppLog.i("Nav") { "category → search: ${keyword.length} chars" }
        searchController.query = keyword
        tabIndex = TABS.indexOfFirst { it.key == "search" }.coerceAtLeast(0)
        scope.launch { searchController.search() }
    }

    Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars)) {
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
            Box(Modifier.fillMaxSize()) {
                when (TABS[tabIndex.coerceIn(0, TABS.lastIndex)].key) {
                    "home" -> FeedScreen(
                        controller = feedController,
                        columns = columnsFor(widthSizeClass),
                        onOpenRecipe = { detailRecipeId = it },
                    )
                    "hot" -> PopularScreen(
                        controller = popularController,
                        columns = columnsFor(widthSizeClass),
                        onOpenRecipe = { detailRecipeId = it },
                    )
                    "category" -> CategoryScreen(
                        controller = categoryController,
                        onSelectCategory = ::searchFromCategory,
                    )
                    "favorites" -> FavoritesScreen(
                        columns = columnsFor(widthSizeClass),
                        onOpenRecipe = { detailRecipeId = it },
                    )
                    else -> SearchScreen(
                        controller = searchController,
                        columns = columnsFor(widthSizeClass),
                        onOpenRecipe = { detailRecipeId = it },
                    )
                }
                // 详情作为覆盖层保留底层页面组合，关闭时列表与滚动位置不丢失；
                // 滑入 + 淡入走 GPU 位移/透明度合成，低端机也保持流畅
                AnimatedVisibility(
                    visible = detailRecipeId != null,
                    enter = slideInVertically(
                        animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing),
                    ) { it } + fadeIn(tween(durationMillis = 180)),
                    exit = fadeOut(tween(durationMillis = 150)),
                ) {
                    Box(Modifier.fillMaxSize()) {
                        Surface(
                            Modifier.fillMaxSize().consumeTouches(),
                            color = MaterialTheme.colorScheme.surface,
                        ) {}
                        lastDetailId?.let { id ->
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
        }
    }
}
