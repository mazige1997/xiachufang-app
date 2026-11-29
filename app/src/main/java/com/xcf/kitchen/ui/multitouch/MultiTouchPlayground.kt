package com.xcf.kitchen.ui.multitouch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

private val Palette = listOf(
    Color(0xFFFF7043),
    Color(0xFF4FC3F7),
    Color(0xFFFFD54F),
    Color(0xFF81C784),
    Color(0xFFBA68C8),
    Color(0xFFFF8A80),
)

/** 内存上限：轨迹条数与单条轨迹点数封顶，防止长时间使用无限增长。 */
private const val MAX_TRAILS = 60
private const val MAX_POINTS_PER_TRAIL = 1500

private data class Trail(val color: Color, val points: MutableList<Offset>)

private fun trailColor(id: PointerId): Color =
    Palette[((id.value % Palette.size + Palette.size) % Palette.size).toInt()]

/**
 * 多点触摸演示页：
 * 1. 双指捏合/旋转示例图（ZoomableImage）
 * 2. 黑色画板：每个手指独立轨迹（按 pointerId 着色），HUD 实时显示活跃指针数
 */
@Composable
fun MultiTouchPlayground(sampleImageUrl: String?) {
    val trails = remember { mutableListOf<Trail>() }
    var activePointers by remember { mutableIntStateOf(0) }
    var lastPositions by remember { mutableStateOf<Map<Long, Offset>>(emptyMap()) }
    var frame by remember { mutableIntStateOf(0) } // 触发画布重绘

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("多点触摸演示", style = MaterialTheme.typography.titleMedium)
                Text(
                    "双指捏合/旋转下方图片；黑色画板支持任意多指同时涂鸦",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = {
                trails.clear()
                lastPositions = emptyMap()
                frame++
            }) {
                Text("清空轨迹")
            }
        }

        ZoomableImage(
            url = sampleImageUrl,
            contentDescription = "双指缩放示例图",
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .height(200.dp),
            contentScale = ContentScale.Crop,
        )

        Box(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(16.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Color(0xFF10141A))
                .pointerInput(Unit) {
                    // awaitEachGesture：手动处理全部指针 —— 典型多点触摸底层 API
                    awaitEachGesture {
                        val active = HashMap<PointerId, Trail>()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                var pressed = 0
                                for (change in event.changes) {
                                    if (change.pressed) {
                                        pressed++
                                        val trail = active[change.id]
                                        if (trail == null) {
                                            val t = Trail(
                                                trailColor(change.id),
                                                mutableListOf(change.position),
                                            )
                                            active[change.id] = t
                                            trails.add(t)
                                            if (trails.size > MAX_TRAILS) trails.removeAt(0)
                                        } else if (trail.points.size < MAX_POINTS_PER_TRAIL) {
                                            trail.points.add(change.position)
                                        }
                                        lastPositions =
                                            lastPositions + (change.id.value to change.position)
                                    } else {
                                        active.remove(change.id)
                                    }
                                }
                                activePointers = pressed
                                frame++
                                if (event.changes.all { !it.pressed }) break
                            }
                        } finally {
                            activePointers = 0
                            active.clear()
                        }
                    }
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                frame // 读取状态以订阅重绘
                for (trail in trails) {
                    if (trail.points.size < 2) continue
                    val path = Path()
                    trail.points.forEachIndexed { i, p ->
                        if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                    }
                    drawPath(path, trail.color, style = Stroke(width = 6f, cap = StrokeCap.Round))
                }
                for ((_, pos) in lastPositions) {
                    drawCircle(Color.White, radius = 7f, center = pos)
                }
            }
            Text(
                "活跃指针：$activePointers",
                modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
                color = Color(0xFF9BE8C8),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}
