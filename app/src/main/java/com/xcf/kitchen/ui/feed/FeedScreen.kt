package com.xcf.kitchen.ui.feed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.RecipeCard
import com.xcf.kitchen.designsystem.state.FeedController
import com.xcf.kitchen.designsystem.state.rememberFeedController
import kotlinx.coroutines.launch

@Composable
fun FeedScreen(
    core: XcfClient,
    columns: Int,
    onOpenRecipe: (String) -> Unit,
    onHeroImage: (String?) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller = rememberFeedController(core)

    // 首页首图交给多点触摸页做示例（仅在拿到非空值时上抛，不清空父级）
    LaunchedEffect(controller.heroImage) {
        if (controller.heroImage != null) onHeroImage(controller.heroImage)
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                "下厨房 · 今日推荐",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                "为你挑选的灵感菜谱",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        when {
            controller.error != null && controller.cells.isEmpty() -> {
                ErrorPane(
                    controller.error,
                    Modifier.weight(1f),
                    onRetry = { scope.launch { controller.load(reset = true) } },
                )
            }
            controller.cells.isEmpty() && controller.loading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            else -> FeedGrid(controller, columns, onOpenRecipe, Modifier.weight(1f))
        }
    }
}

@Composable
private fun FeedGrid(
    controller: FeedController,
    columns: Int,
    onOpenRecipe: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val gridState = rememberLazyGridState()

    // 触底自动加载下一页（cursor 分页）
    LaunchedEffect(gridState) {
        snapshotFlow { gridState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1 }
            .collect { last ->
                if (controller.hasMore && !controller.loading && controller.error == null &&
                    controller.cells.isNotEmpty() && last >= controller.cells.size - 4
                ) {
                    scope.launch { controller.load(reset = false) }
                }
            }
    }

    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        state = gridState,
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // index 参与拼 key：保证唯一（防重复 key 崩溃）且稳定
        itemsIndexed(
            controller.cells,
            key = { index, cell ->
                "${index}_${cell.recipeId.ifBlank { cell.url.ifBlank { "c" } }}"
            },
        ) { _, cell ->
            RecipeCard(
                title = cell.title,
                image = cell.image,
                author = cell.authorName.takeIf { it.isNotBlank() },
                onClick = { if (cell.recipeId.isNotBlank()) onOpenRecipe(cell.recipeId) },
            )
        }
        if (controller.error != null && controller.cells.isNotEmpty()) {
            item(key = "error") {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        controller.error ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    TextButton(onClick = { scope.launch { controller.load(reset = false) } }) {
                        Text("重试加载更多")
                    }
                }
            }
        }
        if (controller.loading && controller.cells.isNotEmpty()) {
            item(key = "loading") {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(Modifier.size(28.dp))
                }
            }
        }
    }
}
