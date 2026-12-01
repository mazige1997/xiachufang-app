package com.xcf.kitchen.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.xcf.kitchen.core.AppLog

/**
 * 带失败重试的图片（全 app 共用）：
 * - url 未变化时不重建请求，避免重组导致的重复加载
 * - 失败显示「点击重试」占位，点击后重建请求重新走网络
 * - Coil 默认不缓存失败结果，重建请求即为真实重试
 */
@Composable
fun RetryableAsyncImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    var attempt by remember(url) { mutableIntStateOf(0) }
    var failed by remember(url) { mutableStateOf(false) }

    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow)) {
        // LocalContext.current 是 @Composable 调用，必须在组合期取值，再传进 remember
        val context = LocalContext.current
        val model = remember(url, attempt, context) {
            ImageRequest.Builder(context)
                .data(url?.takeIf { it.isNotBlank() })
                .crossfade(true)
                .build()
        }
        AsyncImage(
            model = model,
            contentDescription = contentDescription,
            modifier = Modifier.fillMaxSize(),
            contentScale = contentScale,
            onError = { e ->
                AppLog.w("Image") { "load failed: $url, ${e.result.throwable.message}" }
                failed = true
            },
            onSuccess = { failed = false },
        )
        if (failed) {
            Column(
                Modifier
                    .fillMaxSize()
                    .clickable {
                        AppLog.d("Image") { "manual retry #$attempt: $url" }
                        attempt++
                    }
                    .align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "图片加载失败",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "点击重试",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
