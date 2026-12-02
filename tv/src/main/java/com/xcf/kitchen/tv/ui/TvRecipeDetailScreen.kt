package com.xcf.kitchen.tv.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Surface as TvSurface
import com.xcf.kitchen.core.Author
import com.xcf.kitchen.core.Ingredient
import com.xcf.kitchen.core.RecipeDetail
import com.xcf.kitchen.core.Step
import com.xcf.kitchen.core.VideoInfo
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.FavoriteButton
import com.xcf.kitchen.designsystem.component.RecipeVideoPlayer
import com.xcf.kitchen.designsystem.component.RetryableAsyncImage
import com.xcf.kitchen.designsystem.state.rememberRecipeDetailController
import com.xcf.kitchen.tv.R
import androidx.media3.common.util.UnstableApi

/**
 * TV 菜谱详情：左侧大图/菜名/作者，右侧用料 + 图文步骤，遥控上下滚动，返回键关闭。
 */
@Composable
internal fun TvRecipeDetailScreen(
    core: XcfClient,
    recipeId: String,
    onBack: () -> Unit,
) {
    val controller = rememberRecipeDetailController(core, recipeId)

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TvSurface(
                    onClick = onBack,
                    shape = ClickableSurfaceDefaults.shape(shape = CircleShape),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    ),
                ) {
                    Icon(
                        painterResource(R.drawable.ic_back),
                        contentDescription = "返回",
                        modifier = Modifier.padding(12.dp).size(24.dp),
                        tint = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text(
                    "菜谱详情",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                // TV 同样支持收藏：焦点可落、遥控确认切换
                FavoriteButton(controller.detail)
            }
            when {
                controller.loading && controller.detail == null -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                controller.error != null -> ErrorPane(
                    controller.error,
                    Modifier.weight(1f),
                    onRetry = { controller.retry() },
                )
                else -> controller.detail?.let { d ->
                    Row(Modifier.weight(1f).fillMaxWidth()) {
                        DetailHero(d, Modifier.weight(0.38f))
                        DetailBody(d, Modifier.weight(0.62f))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailHero(d: RecipeDetail, modifier: Modifier = Modifier) {
    Column(
        modifier
            .fillMaxHeight()
            .verticalScroll(rememberScrollState())
            .padding(start = 48.dp, end = 16.dp),
    ) {
        RetryableAsyncImage(
            url = d.image.ifBlank { null },
            contentDescription = d.name,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(0.85f)
                .clip(RoundedCornerShape(20.dp)),
        )
        Text(
            d.name,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = 16.dp),
        )
        Spacer(Modifier.height(12.dp))
        TvAuthorRow(d.author)
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun DetailBody(d: RecipeDetail, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxHeight(), contentPadding = PaddingValues(vertical = 8.dp)) {
        d.video?.let { video ->
            item(key = "video") { TvVideoCard(video) }
        }
        if (d.ingredients.isNotEmpty()) {
            item(key = "ingredients") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        "用料（${d.ingredients.size}）",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(10.dp))
                    Surface(
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(vertical = 4.dp)) {
                            d.ingredients.forEachIndexed { index, ing ->
                                IngredientRow(ing)
                                if (index != d.ingredients.lastIndex) {
                                    HorizontalDivider(
                                        Modifier.padding(horizontal = 16.dp),
                                        color = MaterialTheme.colorScheme.outlineVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        item(key = "steps-title") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text("做法（${d.steps.size}）", style = MaterialTheme.typography.titleMedium)
            }
        }
        itemsIndexed(
            d.steps,
            key = { index, _ -> "tv-step-$index" },
            contentType = { _, _ -> "step" },
        ) { index, step -> StepRow(index + 1, step) }
        if (d.steps.isEmpty()) {
            item(key = "steps-empty") {
                Text(
                    when {
                        d.video != null -> "该菜谱为短视频菜谱，做法见上方视频"
                        d.desc.isNotBlank() -> d.desc
                        else -> "该菜谱暂无分步做法"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
        }
        item(key = "bottom-space") { Spacer(Modifier.height(32.dp)) }
    }
}

@Composable
private fun TvAuthorRow(author: Author) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RetryableAsyncImage(
            url = author.photo.ifBlank { null },
            contentDescription = author.name,
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(12.dp))
        Column {
            Text(author.name.ifBlank { "匿名厨师" }, style = MaterialTheme.typography.bodyLarge)
            if (author.id.isNotBlank()) {
                Text(
                    "用户 id：${author.id}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun IngredientRow(ing: Ingredient) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            ing.name.ifBlank { "食材" },
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            ing.amount,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StepRow(no: Int, step: Step) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$no",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            if (step.text.isNotBlank()) {
                Text(step.text, style = MaterialTheme.typography.bodyLarge)
            }
            if (step.image.isNotBlank()) {
                Spacer(Modifier.height(10.dp))
                RetryableAsyncImage(
                    url = step.image,
                    contentDescription = "第 $no 步配图",
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}

/** TV 端短视频卡片（与手机端 VideoCard 逻辑一致，按 TV 布局参数排版）。 */
@OptIn(UnstableApi::class)
@Composable
private fun TvVideoCard(video: VideoInfo, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        // durationSecs 由 Rust u32 生成为 Kotlin UInt，先转 Int 再做分钟换算
        val totalSecs = video.durationSecs.toInt()
        Text(
            if (totalSecs > 0) {
                "视频做法（约 ${totalSecs / 60} 分 ${totalSecs % 60} 秒）"
            } else {
                "视频做法"
            },
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(10.dp))
        RecipeVideoPlayer(
            url = video.url,
            modifier = Modifier
                .fillMaxWidth()
                .height(360.dp)
                .clip(RoundedCornerShape(16.dp)),
        )
    }
}
