package com.xcf.kitchen.ui.popular

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.KitchenTopAppBar
import com.xcf.kitchen.designsystem.component.RecipeCard
import com.xcf.kitchen.designsystem.state.PopularController
import kotlinx.coroutines.launch

@Composable
fun PopularScreen(
    controller: PopularController,
    columns: Int,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    Scaffold(
        topBar = {
            KitchenTopAppBar(
                title = "热门菜谱榜",
                subtitle = "大家都在做的菜",
            )
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            when {
                controller.error != null && controller.cells.isEmpty() -> {
                    ErrorPane(
                        controller.error,
                        Modifier.weight(1f),
                        onRetry = {
                            AppLog.d("Popular") { "retry" }
                            scope.launch { controller.load() }
                        },
                    )
                }
                controller.cells.isEmpty() && controller.loading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    itemsIndexed(
                        controller.cells,
                        key = { index, cell ->
                            "${index}_${cell.recipeId.ifBlank { cell.name.ifBlank { "c" } }}"
                        },
                    ) { _, cell ->
                        RecipeCard(
                            title = cell.name,
                            image = cell.image,
                            author = cell.reason.takeIf { it.isNotBlank() },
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
                                TextButton(onClick = { scope.launch { controller.load() } }) {
                                    Text("重试")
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
        }
    }
}
