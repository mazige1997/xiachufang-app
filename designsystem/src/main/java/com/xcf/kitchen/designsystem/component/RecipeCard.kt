package com.xcf.kitchen.designsystem.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest

/**
 * 共享菜谱卡片（手机 / 平板的 feed 与搜索结果网格）：
 * 16:10 配图 + 两行标题 + 作者行；TV 端使用 :tv 内的焦点卡（tv-material Surface）。
 */
@Composable
fun RecipeCard(
    title: String,
    image: String,
    author: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    ElevatedCard(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
    ) {
        AsyncImage(
            model = ImageRequest.Builder(LocalContext.current)
                .data(image.ifBlank { null })
                .crossfade(true)
                .build(),
            contentDescription = title,
            modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f),
            contentScale = ContentScale.Crop,
        )
        Column(Modifier.padding(12.dp)) {
            Text(
                title.ifBlank { "未命名菜谱" },
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
                minLines = 2,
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
        }
    }
}
