package com.xcf.kitchen.ui.multitouch

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.xcf.kitchen.core.AppLog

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

/** Path 增量追加，避免每一帧都为所有轨迹重建整条路径。 */
private class Trail(val color: Color, val path: Path, var points: Int = 1)

private fun trailColor(id: PointerId): Color =
    Palette[((id.value % Palette.size + Palette.size) % Palette.size).toInt()]

/**
 * 多点触摸演示页：
 * 1. 双指捏合/旋转示例图（ZoomableImage）
 * 2. 画板：每个手指独立轨迹（按 pointerId 着色），HUD 实时显示活跃指针数
 * 3. 诊断日志：直接查看 logcat 最近记录，无需连接 adb
 */
@Composable
fun MultiTouchPlayground(sampleImageUrl: String?) {
    var resetKey by remember { mutableIntStateOf(0) }
    var showLogs by remember { mutableStateOf(false) }

    // 画板状态在 DrawBoard 内部：指针移动只重组画板，不重组图片与页面头部
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("多点触摸演示", style = MaterialTheme.typography.titleMedium)
                Text(
                    "双指捏合/旋转下方图片；画板支持任意多指同时涂鸦",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(onClick = { showLogs = !showLogs }) {
                Text(if (showLogs) "隐藏日志" else "诊断日志")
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

        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            TextButton(onClick = { resetKey++ }) { Text("清空轨迹") }
        }

        DrawBoard(
            resetKey = resetKey,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = 16.dp),
        )

        if (showLogs) {
            DebugLogPanel(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp))
        }
    }
}

@Composable
private fun DrawBoard(resetKey: Int, modifier: Modifier = Modifier) {
    val trails = remember { mutableListOf<Trail>() }
    var activePointers by remember { mutableIntStateOf(0) }
    var lastPositions by remember { mutableStateOf<Map<Long, Offset>>(emptyMap()) }
    var frame by remember { mutableIntStateOf(0) } // 只触发画板重绘

    LaunchedEffect(resetKey) {
        if (resetKey > 0) {
            trails.clear()
            lastPositions = emptyMap()
            activePointers = 0
            frame++
        }
    }

    Box(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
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
                                        val path = Path().apply { moveTo(change.position.x, change.position.y) }
                                        val created = Trail(trailColor(change.id), path)
                                        active[change.id] = created
                                        trails.add(created)
                                        if (trails.size > MAX_TRAILS) trails.removeAt(0)
                                    } else if (trail.points < MAX_POINTS_PER_TRAIL) {
                                        trail.path.lineTo(change.position.x, change.position.y)
                                        trail.points++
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
                drawPath(trail.path, trail.color, style = Stroke(width = 6f, cap = StrokeCap.Round))
            }
            for (pos in lastPositions.values) {
                drawCircle(Color.White, radius = 7f, center = pos)
            }
        }
        Text(
            "活跃指针：$activePointers",
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun DebugLogPanel(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    var exportResult by remember { mutableStateOf<String?>(null) }
    val lines = remember(refresh) { AppLog.snapshot() }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "诊断日志（最近 ${lines.size} 条）",
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = {
                    AppLog.clearRecent()
                    refresh++
                }) { Text("清空") }
                TextButton(onClick = { refresh++ }) { Text("刷新") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    AppLog.logFilePath(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { exportResult = AppLog.exportLogs(context) }) {
                    Text("导出日志")
                }
            }
            if (exportResult != null) {
                Text(
                    exportResult!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            SelectionContainer(
                Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Column {
                    if (lines.isEmpty()) {
                        Text("暂无日志", style = MaterialTheme.typography.bodySmall)
                    }
                    lines.forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
