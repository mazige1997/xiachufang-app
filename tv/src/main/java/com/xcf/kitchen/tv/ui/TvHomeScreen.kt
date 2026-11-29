package com.xcf.kitchen.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.state.rememberFeedController
import kotlinx.coroutines.launch

/**
 * TV 首页：大图轮播位 + 横滑菜谱行（遥控器左右键浏览，行尾自动续载）。
 * 焦点交互由 tv-material Surface 默认行为提供。
 */
@Composable
internal fun TvHomeScreen(
    core: XcfClient,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller = rememberFeedController(core)
    val rowState = rememberLazyListState()

    // 横滑行接近行尾时自动加载下一页（与手机端瀑布流同一控制器）
    LaunchedEffect(rowState) {
        snapshotFlow { rowState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (controller.hasMore && !controller.loading && controller.error == null &&
                    controller.cells.isNotEmpty() && last >= controller.cells.size - 4
                ) {
                    controller.load(reset = false)
                }
            }
    }

    when {
        controller.error != null && controller.cells.isEmpty() -> {
            Box(Modifier.fillMaxSize().padding(48.dp), contentAlignment = Alignment.Center) {
                ErrorPane(
                    controller.error,
                    Modifier.fillMaxWidth(),
                    onRetry = { scope.launch { controller.load(reset = true) } },
                )
            }
        }
        controller.cells.isEmpty() && controller.loading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(20.dp),
            contentPadding = PaddingValues(vertical = 24.dp),
        ) {
            item(key = "title") {
                Column(Modifier.padding(horizontal = 48.dp)) {
                    Text(
                        "下厨房 · 今日推荐",
                        style = MaterialTheme.typography.headlineSmall,
                    )
                    Text(
                        "遥控器左右键浏览，OK 键打开菜谱",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            item(key = "hero") {
                val hero = controller.cells.firstOrNull {
                    it.recipeId.isNotBlank() && it.image.isNotBlank()
                }
                if (hero != null) {
                    TvHeroCard(
                        title = hero.title,
                        image = hero.image,
                        author = hero.authorName.takeIf { it.isNotBlank() },
                        modifier = Modifier.padding(horizontal = 48.dp),
                        onClick = { onOpenRecipe(hero.recipeId) },
                    )
                }
            }
            item(key = "row-title") {
                Text(
                    "更多菜谱",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 48.dp),
                )
            }
            item(key = "row") {
                LazyRow(
                    state = rowState,
                    contentPadding = PaddingValues(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    // index 参与拼 key：保证唯一且稳定
                    itemsIndexed(
                        controller.cells,
                        key = { index, cell ->
                            "${index}_${cell.recipeId.ifBlank { cell.url.ifBlank { "c" } }}"
                        },
                    ) { _, cell ->
                        TvRecipeCard(
                            title = cell.title,
                            image = cell.image,
                            author = cell.authorName.takeIf { it.isNotBlank() },
                            modifier = Modifier.width(240.dp),
                            onClick = {
                                if (cell.recipeId.isNotBlank()) onOpenRecipe(cell.recipeId)
                            },
                        )
                    }
                    if (controller.loading && controller.cells.isNotEmpty()) {
                        item(key = "loading") {
                            Box(Modifier.width(120.dp), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(Modifier.size(28.dp))
                            }
                        }
                    }
                    if (controller.error != null && controller.cells.isNotEmpty()) {
                        item(key = "retry") {
                            TextButton(
                                onClick = { scope.launch { controller.load(reset = false) } },
                            ) {
                                Text("重试加载更多")
                            }
                        }
                    }
                }
            }
        }
    }
}
