package com.xcf.kitchen.ui.search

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.xcf.kitchen.CoreClient
import com.xcf.kitchen.R
import com.xcf.kitchen.core.SearchCell
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.ui.feed.ErrorPane
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    core: XcfClient,
    columns: Int,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<SearchCell>>(emptyList()) }
    var keywords by remember { mutableStateOf<List<String>>(emptyList()) }
    var searched by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        try {
            keywords = CoreClient.onIo { core.popularKeywords() }
        } catch (_: Exception) {
            // 热词加载失败不影响搜索
        }
    }

    suspend fun search() {
        if (query.isBlank() || loading) return
        loading = true
        error = null
        searched = true
        try {
            val page = CoreClient.onIo { core.searchRecipes(query.trim(), 20u, "") }
            results = page.cells
        } catch (e: Exception) {
            error = CoreClient.errorText(e)
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("搜索菜谱，如：可乐鸡翅") },
                singleLine = true,
                modifier = Modifier.weight(1f),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { scope.launch { search() } }),
            )
            Spacer(Modifier.width(8.dp))
            IconButton(onClick = { scope.launch { search() } }) {
                Icon(painterResource(R.drawable.ic_search), contentDescription = "搜索")
            }
        }

        if (!searched && keywords.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                keywords.take(12).forEach { kw ->
                    AssistChip(
                        onClick = {
                            query = kw
                            scope.launch { search() }
                        },
                        label = { Text(kw, maxLines = 1) },
                    )
                }
            }
        }

        when {
            loading -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            error != null -> ErrorPane(error, Modifier.weight(1f))
            searched && results.isEmpty() -> {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text("没有找到相关菜谱", style = MaterialTheme.typography.bodyMedium)
                }
            }
            results.isNotEmpty() -> LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    results,
                    key = { it.recipeId.ifBlank { it.title + it.image } },
                ) { cell ->
                    SearchCard(cell) {
                        if (cell.recipeId.isNotBlank()) onOpenRecipe(cell.recipeId)
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchCard(cell: SearchCell, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(0.dp).height(230.dp),
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            AsyncImage(
                model = cell.image.ifBlank { null },
                contentDescription = cell.title,
                modifier = Modifier.fillMaxWidth().height(160.dp),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(10.dp)) {
                Text(
                    cell.title,
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (cell.authorName.isNotBlank()) {
                    Text(
                        "作者：${cell.authorName}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
