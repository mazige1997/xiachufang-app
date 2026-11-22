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
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.xcf.kitchen.CoreClient
import com.xcf.kitchen.R
import com.xcf.kitchen.core.Author
import com.xcf.kitchen.core.Ingredient
import com.xcf.kitchen.core.RecipeDetail
import com.xcf.kitchen.core.Step
import com.xcf.kitchen.core.XcfClient
import com.xcf.kitchen.ui.feed.ErrorPane
import com.xcf.kitchen.ui.multitouch.ZoomableImage
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass

@Composable
fun RecipeDetailScreen(
    core: XcfClient,
    recipeId: String,
    widthSizeClass: WindowWidthSizeClass,
    onBack: () -> Unit,
) {
    var detail by remember(recipeId) { mutableStateOf<RecipeDetail?>(null) }
    var error by remember(recipeId) { mutableStateOf<String?>(null) }
    var loading by remember(recipeId) { mutableStateOf(true) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(recipeId, reloadKey) {
        loading = true
        error = null
        try {
            detail = CoreClient.onIo { core.recipeDetail(recipeId) }
        } catch (e: Exception) {
            error = CoreClient.errorText(e)
        } finally {
            loading = false
        }
    }

    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().height(52.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_back), contentDescription = "返回")
                }
                Text("菜谱详情", style = MaterialTheme.typography.titleMedium)
            }
            when {
                loading -> {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                error != null -> ErrorPane(error, Modifier.weight(1f))
                else -> detail?.let { d ->
                    if (widthSizeClass == WindowWidthSizeClass.Compact) {
                        DetailOnePane(d, Modifier.weight(1f))
                    } else {
                        // 平板 / 横屏 / 展开态：左侧大图 + 右侧图文步骤 两栏布局
                        DetailTwoPane(d, Modifier.weight(1f))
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
                modifier = Modifier.fillMaxWidth().height(300.dp),
                contentScale = ContentScale.Crop,
            )
            Column(Modifier.padding(16.dp)) {
                Text(d.name, style = MaterialTheme.typography.headlineSmall)
                Spacer(Modifier.height(10.dp))
                AuthorRow(d.author)
            }
        }
        if (d.ingredients.isNotEmpty()) {
            item {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        "用料（${d.ingredients.size}）",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            itemsIndexed(d.ingredients) { _, ing -> IngredientRow(ing) }
        }
        item {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                HorizontalDivider()
                Spacer(Modifier.height(12.dp))
                Text("做法（${d.steps.size}）", style = MaterialTheme.typography.titleMedium)
            }
        }
        itemsIndexed(d.steps) { index, step -> StepRow(index + 1, step) }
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
            if (d.ingredients.isNotEmpty()) {
                item {
                    Text(
                        "用料（${d.ingredients.size}）",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
                itemsIndexed(d.ingredients) { _, ing -> IngredientRow(ing) }
                item {
                    HorizontalDivider(Modifier.padding(vertical = 8.dp))
                }
            }
            item {
                Text(
                    "做法（${d.steps.size}）",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            itemsIndexed(d.steps) { index, step -> StepRow(index + 1, step) }
        }
    }
}

@Composable
private fun AuthorRow(author: Author) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        AsyncImage(
            model = author.photo.ifBlank { null },
            contentDescription = author.name,
            modifier = Modifier.size(36.dp).clip(CircleShape),
            contentScale = ContentScale.Crop,
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(author.name.ifBlank { "匿名厨师" }, style = MaterialTheme.typography.bodyMedium)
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
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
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
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$no",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            if (step.text.isNotBlank()) {
                Text(step.text, style = MaterialTheme.typography.bodyMedium)
            }
            if (step.image.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                AsyncImage(
                    model = step.image,
                    contentDescription = "第 $no 步配图",
                    modifier = Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
        }
    }
}
