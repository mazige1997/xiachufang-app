package com.xcf.kitchen.designsystem.component

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.runtime.collectAsState
import com.xcf.kitchen.core.AppLog
import com.xcf.kitchen.core.FavoriteItem
import com.xcf.kitchen.core.FavoritesStore
import com.xcf.kitchen.core.RecipeDetail
import com.xcf.kitchen.designsystem.R
import kotlinx.coroutines.launch

/**
 * 收藏切换按钮（手机与 TV 详情页共用）：
 * - 订阅 [FavoritesStore.items]，多页面状态实时同步（详情/收藏页一致）
 * - 收藏只存快照字段（标题/图/作者/时间），打开详情仍按 recipeId 实时请求
 * - 未加载出详情时按钮禁用，避免收藏到空数据
 */
@Composable
fun FavoriteButton(
    detail: RecipeDetail?,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val favorites by FavoritesStore.items.collectAsState()
    val favorite = detail != null && favorites.any { it.recipeId == detail.id }

    IconButton(
        onClick = {
            val d = detail ?: return@IconButton
            scope.launch {
                val added = FavoritesStore.toggle(
                    FavoriteItem(
                        recipeId = d.id,
                        title = d.name,
                        image = d.image,
                        author = d.author.name,
                        savedAt = 0L,
                    ),
                )
                AppLog.d("Favorites") { "toggle ${d.id} -> $added" }
            }
        },
        enabled = detail != null,
        modifier = modifier,
    ) {
        Icon(
            painterResource(if (favorite) R.drawable.ic_heart_filled else R.drawable.ic_heart),
            contentDescription = if (favorite) "取消收藏" else "收藏",
            tint = if (favorite) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
}
