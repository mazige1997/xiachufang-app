package com.xcf.kitchen.designsystem.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * 骨架屏（加载占位，替代转圈）：成熟应用的标准做法，降低等待焦虑。
 *
 * 性能设计（低端机友好）：
 * - 脉动动画用 `graphicsLayer { alpha = ... }` 实现 —— 状态只在【绘制阶段】读取，
 *   动画全程不触发任何重组，只重绘图层，开销接近纯 GPU 合成；
 * - 不用 shimmer 渐变位移（需要离屏合成与模糊，低端机费电），
 *   只做透明度呼吸，视觉柔和且成本最低。
 */
@Composable
private fun Modifier.skeletonPulse(): Modifier {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "skeleton-alpha",
    )
    return graphicsLayer { this.alpha = alpha }
}

/** 单个占位块。 */
@Composable
private fun SkeletonBox(shape: Shape, modifier: Modifier = Modifier) {
    Box(
        modifier
            .skeletonPulse()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    )
}

/** 与 RecipeCard 同构的骨架卡片（4:3 图 + 两行文字条）。 */
@Composable
private fun RecipeCardSkeleton(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth()) {
        SkeletonBox(
            RoundedCornerShape(MaterialTheme.shapes.medium.topStart),
            Modifier.fillMaxWidth().aspectRatio(4f / 3f),
        )
        Column(Modifier.padding(12.dp)) {
            SkeletonBox(
                RoundedCornerShape(4.dp),
                Modifier.fillMaxWidth().height(14.dp),
            )
            Spacer(Modifier.height(8.dp))
            SkeletonBox(
                RoundedCornerShape(4.dp),
                Modifier.fillMaxWidth(0.55f).height(14.dp),
            )
        }
    }
}

/** 列表页首屏骨架：静态 item 数（不出滚动），columns 与真实网格一致。 */
@Composable
fun CardGridSkeleton(
    columns: Int,
    modifier: Modifier = Modifier,
) {
    LazyVerticalGrid(
        columns = GridCells.Fixed(columns),
        modifier = modifier.fillMaxWidth(),
        // 占位无需滚动；禁用避免与外层手势冲突
        userScrollEnabled = false,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 头像位骨架页复用同一套（作者行在卡片内）
        items(columns * 4) { RecipeCardSkeleton() }
    }
}

/** 通用内容行骨架（分类页/详情等非网格场景）。 */
@Composable
fun LineSkeleton(lines: Int, modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        repeat(lines) { index ->
            SkeletonBox(
                RoundedCornerShape(8.dp),
                Modifier.fillMaxWidth(if (index == lines - 1) 0.6f else 0.9f).height(32.dp),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}
