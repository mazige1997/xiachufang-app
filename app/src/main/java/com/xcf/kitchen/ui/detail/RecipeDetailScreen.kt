package com.xcf.kitchen.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import com.xcf.kitchen.R
import com.xcf.kitchen.core.Author
import com.xcf.kitchen.core.Ingredient
import com.xcf.kitchen.core.RecipeDetail
import com.xcf.kitchen.core.Step
import com.xcf.kitchen.core.VideoInfo
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.designsystem.component.ErrorPane
import com.xcf.kitchen.designsystem.component.FavoriteButton
import com.xcf.kitchen.designsystem.component.KitchenTopAppBar
import com.xcf.kitchen.designsystem.component.RecipeVideoPlayer
import com.xcf.kitchen.designsystem.component.RetryableAsyncImage
import com.xcf.kitchen.designsystem.state.rememberRecipeDetailController
import com.xcf.kitchen.ui.multitouch.ZoomableImage
import androidx.media3.common.util.UnstableApi

@Composable
fun RecipeDetailScreen(
    core: XcfClient,
    recipeId: String,
    widthSizeClass: WindowWidthSizeClass,
    onBack: () -> Unit,
) {
    val controller = rememberRecipeDetailController(core, recipeId)

    Scaffold(
        topBar = {
            KitchenTopAppBar(
                title = "菜谱详情",
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(painterResource(R.drawable.ic_back), contentDescription = "返回")
                    }
                },
                actions = {
                    FavoriteButton(controller.detail)
                },
            )
        },
        contentWindowInsets = WindowInsets(0),
        containerColor = MaterialTheme.colorScheme.surface,
    ) { padding ->
        // Scaffold 已提供 containerColor，这里不再包一层 Surface（减少过度绘制）
        Box(Modifier.padding(padding).fillMaxSize()) {
            when {
                controller.loading && controller.detail == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                controller.error != null -> ErrorPane(
                    controller.error,
                    Modifier.fillMaxSize(),
                    onRetry = { controller.retry() },
                )
                else -> controller.detail?.let { d ->
                    if (widthSizeClass == WindowWidthSizeClass.Compact) {
                        DetailOnePane(d, Modifier.fillMaxSize())
                    } else {
                        // 平板 / 横屏 / 展开态：左侧大图 + 右侧图文步骤 两栏布局
                        DetailTwoPane(d, Modifier.fillMaxSize())
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailOnePane(d: RecipeDetail, modifier: Modifier = Modifier) {
    LazyColumn(modifier.fillMaxSize()) {
        item {
            ZoomableImage(
                url = d.image.ifBlank { null },
                contentDescription = d.name,
                modifier = Modifier.fillMaxWidth().height(320.dp),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(16.dp)) {
                Text(d.name, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                AuthorRow(d.author)
            }
        }
        d.video?.let { video ->
            item(key = "video") { VideoCard(video) }
        }
        if (d.ingredients.isNotEmpty()) {
            item(key = "ingredients") {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    SectionTitle("用料（${d.ingredients.size}）")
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
                SectionTitle("做法（${d.steps.size}）")
            }
        }
        itemsIndexed(
            d.steps,
            key = { index, _ -> "step-$index" },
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
        item(key = "bottom-space") { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun DetailTwoPane(d: RecipeDetail, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(0.42f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
        ) {
            ZoomableImage(
                url = d.image.ifBlank { null },
                contentDescription = d.name,
                modifier = Modifier.fillMaxWidth().aspectRatio(0.85f),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(16.dp)) {
                Text(d.name, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                AuthorRow(d.author)
            }
        }
        LazyColumn(Modifier.weight(0.58f).fillMaxHeight()) {
            d.video?.let { video ->
                item(key = "video-two-pane") { VideoCard(video) }
            }
            if (d.ingredients.isNotEmpty()) {
                item(key = "ingredients") {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        SectionTitle("用料（${d.ingredients.size}）")
                        Spacer(Modifier.height(8.dp))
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
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    SectionTitle("做法（${d.steps.size}）")
                }
            }
            itemsIndexed(
                d.steps,
                key = { index, _ -> "step-two-pane-$index" },
                contentType = { _, _ -> "step" },
            ) { index, step -> StepRow(index + 1, step) }
            if (d.steps.isEmpty()) {
                item(key = "steps-empty-two-pane") {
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
            item(key = "bottom-space") { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
}

/** 短视频菜谱的演示视频卡片（时长以分秒展示；签名直链由详情接口现取现用）。 */
@OptIn(UnstableApi::class)
@Composable
private fun VideoCard(video: VideoInfo, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        // durationSecs 由 Rust u32 生成为 Kotlin UInt，先转 Int 再做分钟换算
        val totalSecs = video.durationSecs.toInt()
        SectionTitle(
            if (totalSecs > 0) {
                "视频做法（约 ${totalSecs / 60} 分 ${totalSecs % 60} 秒）"
            } else {
                "视频做法"
            }
        )
        Spacer(Modifier.height(8.dp))
        RecipeVideoPlayer(
            url = video.url,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(16.dp)),
        )
    }
}

@Composable
private fun AuthorRow(author: Author) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        RetryableAsyncImage(
            url = author.photo.ifBlank { null },
            contentDescription = author.name,
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(author.name.ifBlank { "匿名厨师" }, style = MaterialTheme.typography.bodyMedium)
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
                .size(26.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$no",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (step.text.isNotBlank()) {
                Text(step.text, style = MaterialTheme.typography.bodyMedium)
            }
            if (step.image.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                RetryableAsyncImage(
                    url = step.image,
                    contentDescription = "第 $no 步配图",
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                        .clip(RoundedCornerShape(16.dp)),
                )
            }
        }
    }
}
