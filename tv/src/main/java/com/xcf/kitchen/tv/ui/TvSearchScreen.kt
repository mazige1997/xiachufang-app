package com.xcf.kitchen.tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.state.rememberSearchController
import com.xcf.kitchen.tv.R
import kotlinx.coroutines.launch

/**
 * TV 搜索页：搜索框聚焦后按 OK 唤起电视输入法，热词直达，结果网格遥控浏览。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TvSearchScreen(
    core: XcfClient,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val controller = rememberSearchController(core)

    Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 24.dp)) {
        Text(
            "搜索菜谱",
            style = MaterialTheme.typography.headlineSmall,
        )
        Row(
            Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = controller.query,
                onValueChange = { controller.query = it },
                placeholder = { Text("搜索菜谱，如：可乐鸡翅") },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { scope.launch { controller.search() } },
                ),
            )
            Spacer(Modifier.width(12.dp))
            TvSurface(
                onClick = { scope.launch { controller.search() } },
                shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                colors = ClickableSurfaceDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    focusedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            ) {
                Icon(
                    painterResource(R.drawable.ic_search),
                    contentDescription = "搜索",
                    modifier = Modifier.padding(14.dp).size(24.dp),
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }

        if (!controller.searched && controller.keywords.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                controller.keywords.take(12).forEach { kw ->
                    SuggestionChip(
                        onClick = {
                            controller.query = kw
                            scope.launch { controller.search() }
                        },
                        label = { Text(kw, maxLines = 1) },
                    )
                }
            }
        }

        when {
            controller.loading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            controller.error != null -> {
                ErrorPane(
                    controller.error,
                    Modifier.weight(1f),
                    onRetry = { scope.launch { controller.search() } },
                )
            }
            controller.searched && controller.results.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("没有找到相关菜谱", style = MaterialTheme.typography.bodyMedium)
                }
            }
            controller.results.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                itemsIndexed(
                    controller.results,
                    key = { index, cell ->
                        "${index}_${cell.recipeId.ifBlank { cell.title.ifBlank { "c" } }}"
                    },
                ) { _, cell ->
                    TvRecipeCard(
                        title = cell.title,
                        image = cell.image,
                        author = cell.authorName.takeIf { it.isNotBlank() },
                        onClick = {
                            if (cell.recipeId.isNotBlank()) onOpenRecipe(cell.recipeId)
                        },
                    )
                }
            }
        }
    }
}
