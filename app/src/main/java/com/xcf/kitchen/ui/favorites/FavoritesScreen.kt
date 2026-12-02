package com.xcf.kitchen.ui.favorites

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.FavoriteItem
import com.xcf.kitchen.core.FavoritesStore
import com.xcf.kitchen.designsystem.component.EmptyPane
import com.xcf.kitchen.designsystem.component.KitchenTopAppBar
import com.xcf.kitchen.designsystem.component.RecipeCard
import com.xcf.kitchen.designsystem.R as DsR
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 时间筛选范围：全部 / 今天 / 最近 7 天 / 最近 30 天。 */
private val TIME_FILTERS = listOf(
    "all" to "全部",
    "today" to "今天",
    "week" to "最近 7 天",
    "month" to "最近 30 天",
)

private fun startOfDayMillis(now: Long): Long {
    val cal = Calendar.getInstance()
    cal.timeInMillis = now
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

private fun lowerBound(filter: String, now: Long): Long = when (filter) {
    "today" -> startOfDayMillis(now)
    "week" -> now - 7L * 24 * 60 * 60 * 1000
    "month" -> now - 30L * 24 * 60 * 60 * 1000
    else -> 0L
}

private val SAVED_AT_FORMAT = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    columns: Int,
    onOpenRecipe: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val favorites by FavoritesStore.items.collectAsState()
    var filter by rememberSaveable { mutableStateOf("all") }

    Scaffold(
        topBar = {
            KitchenTopAppBar(title = "收藏")
        },
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize()) {
            // 时间筛选 chips：横滑，选中态用 M3 FilterChip
            Row(
                Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TIME_FILTERS.forEach { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = {
                            AppLog.d("Favorites") { "filter -> $key" }
                            filter = key
                        },
                        label = { Text(label) },
                    )
                }
            }

            val now = System.currentTimeMillis()
            val visible = favorites.filter { it.savedAt >= lowerBound(filter, now) }
            when {
                favorites.isEmpty() -> EmptyPane(
                    icon = painterResource(DsR.drawable.ic_heart),
                    title = "还没有收藏",
                    modifier = Modifier.weight(1f),
                    hint = "打开菜谱详情，点击右上角 ♥ 即可收藏（仅保存在本机）",
                )
                visible.isEmpty() -> EmptyPane(
                    icon = painterResource(DsR.drawable.ic_heart),
                    title = "该时间范围内没有收藏",
                    modifier = Modifier.weight(1f),
                    hint = "试试切换到「全部」",
                )
                else -> LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    state = rememberLazyGridState(),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    itemsIndexed(
                        visible,
                        key = { _, item -> item.recipeId },
                        contentType = { _, _ -> "favorite" },
                    ) { _, item ->
                        RecipeCard(
                            title = item.title,
                            image = item.image,
                            author = item.author.takeIf { it.isNotBlank() },
                            caption = "收藏于 ${SAVED_AT_FORMAT.format(Date(item.savedAt))}，长按可取消",
                            onClick = { onOpenRecipe(item.recipeId) },
                            onLongClick = {
                                AppLog.d("Favorites") { "unfavorite ${item.recipeId}" }
                                scope.launch {
                                    FavoritesStore.toggle(
                                        FavoriteItem(item.recipeId, item.title, item.image, item.author, item.savedAt),
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
