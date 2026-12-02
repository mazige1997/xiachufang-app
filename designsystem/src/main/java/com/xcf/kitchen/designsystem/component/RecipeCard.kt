package com.xcf.kitchen.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 共享菜谱卡片（手机 / 平板的 feed、榜单、搜索与收藏网格）：
 * - 4:3 配图（失败可点击重试）+ 两行标题 + 作者行；TV 端使用 :tv 内的焦点卡
 * - 扁平化设计：无阴影（Card 默认 0 elevation），低端机省掉每张卡的 shadow layer
 *   与滚动重绘开销；以「图片 + 留白」组织层级，视觉更简洁
 * - 可选 [caption]（如收藏时间）、可选 [onLongClick]（如收藏页长按取消收藏）
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecipeCard(
    title: String,
    image: String,
    author: String?,
    modifier: Modifier = Modifier,
    caption: String? = null,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Card(
        // 不用 Card(onClick) 重载：它不支持 onLongClick，改用 combinedClickable
        modifier = modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            ),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        RetryableAsyncImage(
            url = image.ifBlank { null },
            contentDescription = title,
            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f),
        )
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                title.ifBlank { "未命名菜谱" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (!author.isNullOrBlank()) {
                Text(
                    author,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (!caption.isNullOrBlank()) {
                Text(
                    caption,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
        }
    }
}
