package com.xcf.kitchen.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.R
import com.xcf.kitchen.designsystem.component.CardGridSkeleton
import com.xcf.kitchen.designsystem.component.EmptyPane
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.RecipeCard
import com.xcf.kitchen.designsystem.state.SearchController
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    controller: SearchController,
    columns: Int,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()

    Scaffold(
        // 搜索页不放 TopAppBar：搜索框即入口（成熟应用的信息架构），上下留白更紧凑
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            OutlinedTextField(
                value = controller.query,
                onValueChange = { controller.query = it },
                placeholder = {
                    Text("想吃什么？搜一下", color = MaterialTheme.colorScheme.outline)
                },
                leadingIcon = {
                    Icon(painterResource(R.drawable.ic_search), contentDescription = null)
                },
                trailingIcon = {
                    if (controller.query.isNotEmpty()) {
                        IconButton(onClick = { controller.query = "" }) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = "清空")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .height(56.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(
                    onSearch = { scope.launch { controller.search() } },
                ),
            )

            if (!controller.searched && controller.keywords.isNotEmpty()) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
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

            if (!controller.searched && controller.keywords.isEmpty() && controller.keywordsError != null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "热门词加载失败",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = { scope.launch { controller.loadKeywords() } }) {
                        Text("重试")
                    }
                }
            }

            when {
                controller.loading && controller.results.isEmpty() -> {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        CardGridSkeleton(columns, Modifier.weight(1f))
                    }
                }
                controller.error != null && controller.results.isEmpty() -> {
                    ErrorPane(
                        controller.error,
                        Modifier.weight(1f),
                        onRetry = { scope.launch { controller.search() } },
                    )
                }
                controller.searched && controller.results.isEmpty() -> {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        EmptyPane(
                            icon = painterResource(R.drawable.ic_search),
                            title = "没有找到相关菜谱",
                            hint = "换个关键词试试，比如「可乐鸡翅」「番茄炒蛋」",
                        )
                    }
                }
                controller.results.isNotEmpty() -> LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        controller.results,
                        key = { index, cell ->
                            "${index}_${cell.recipeId.ifBlank { cell.title.ifBlank { "c" } }}"
                        },
                        contentType = { _, _ -> "recipe" },
                    ) { _, cell ->
                        RecipeCard(
                            title = cell.title,
                            image = cell.image,
                            author = cell.authorName.takeIf { it.isNotBlank() },
                            onClick = { if (cell.recipeId.isNotBlank()) onOpenRecipe(cell.recipeId) },
                        )
                    }
                    if (controller.error != null) {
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
                                )
                                TextButton(onClick = { scope.launch { controller.search() } }) {
                                    Text("重试")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
