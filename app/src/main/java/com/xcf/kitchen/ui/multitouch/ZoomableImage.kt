package com.xcf.kitchen.ui.multitouch

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext

private const val MAX_SCALE = 6f
private const val DOUBLE_TAP_SCALE = 2.5f
private const val ZOOMED_THRESHOLD = 1.01f

/**
 * 缩放图片（详情页步骤图手势支持）：
 * - 双指：捏合缩放 / 平移 / 旋转（calculateZoom/Pan/Rotation，多指针实时变换）
 * - 单指：仅在放大后拦截平移；scale==1 时不消费事件，放行父级列表滚动（手势冲突修复）
 * - 平移边界钳制：只允许拖动 (scale-1)*容器尺寸/2，图片不会被拖出可视区
 * - 双击：1x ↔ 2.5x 切换
 * - url 变化自动复位；图片加载 crossfade
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ZoomableImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val context = LocalContext.current
    // 图片加载失败可点击重试：attempt 只在重试/url 变化时变化，重组不会重复发请求
    var attempt by remember(url) { mutableIntStateOf(0) }
    var loadFailed by remember(url) { mutableStateOf(false) }
    // ImageRequest 只在 url 或重试序号变化时重建：重组时不再重复分配请求对象
    val imageRequest = remember(url, attempt, context) {
        ImageRequest.Builder(context).data(url).crossfade(true).build()
    }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    var rotation by remember { mutableFloatStateOf(0f) }

    fun applyTransform(zoom: Float, pan: Offset, rotate: Float) {
        scale = (scale * zoom).coerceIn(1f, MAX_SCALE)
        rotation += rotate
        val maxX = (scale - 1f) * containerSize.width / 2f
        val maxY = (scale - 1f) * containerSize.height / 2f
        offsetX = (offsetX + pan.x).coerceIn(-maxX, maxX)
        offsetY = (offsetY + pan.y).coerceIn(-maxY, maxY)
    }

    fun reset() {
        scale = 1f
        offsetX = 0f
        offsetY = 0f
        rotation = 0f
    }

    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > ZOOMED_THRESHOLD) reset()
                    else applyTransform(DOUBLE_TAP_SCALE / scale, Offset.Zero, 0f)
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        val zoom = event.calculateZoom()
                        val pan = event.calculatePan()
                        val rotate = event.calculateRotation()
                        val hasTransform = zoom != 1f || pan != Offset.Zero || rotate != 0f
                        when {
                            // 多指：缩放/平移/旋转
                            pressedCount >= 2 && hasTransform -> {
                                applyTransform(zoom, pan, rotate)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                            // 单指且已放大：拦截平移（未放大时不消费，列表可正常滚动）
                            pressedCount == 1 && scale > ZOOMED_THRESHOLD && pan != Offset.Zero -> {
                                applyTransform(1f, pan, 0f)
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        if (url.isNullOrBlank()) {
            Text(
                "暂无图片",
                modifier = Modifier.align(Alignment.Center),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
        } else {
            AsyncImage(
                model = imageRequest,
                contentDescription = contentDescription,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offsetX
                        translationY = offsetY
                        rotationZ = rotation
                    },
                contentScale = contentScale,
                onError = { loadFailed = true },
                onSuccess = { loadFailed = false },
            )
            if (loadFailed) {
                Column(
                    Modifier
                        .align(Alignment.Center)
                        .clickable { attempt++ },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        "图片加载失败",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "点击重试",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
        if (scale > 1.05f) {
            Text(
                "%.1fx".format(scale),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .background(
                        MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.75f),
                        RoundedCornerShape(8.dp),
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
