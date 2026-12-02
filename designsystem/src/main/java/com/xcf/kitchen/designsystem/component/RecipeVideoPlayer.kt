package com.xcf.kitchen.designsystem.component

import android.view.ViewGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.xcf.kitchen.core.AppLog

/**
 * 短视频菜谱的播放器（media3 ExoPlayer + PlayerView，手机与 TV 共用）：
 * - url 变化才重建播放器实例，避免重组泄漏
 * - 离开组合时 release，防止后台占用解码器与网络
 * - 默认不自动播放，用户点击播放；带系统控制条（进度/暂停/全屏）
 */
@UnstableApi
@Composable
fun RecipeVideoPlayer(
    url: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val player = remember(url) {
        AppLog.d("Video") { "create player: $url" }
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(player) {
        onDispose {
            AppLog.d("Video") { "release player" }
            player.release()
        }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            PlayerView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                useController = true
            }
        },
        // factory 只执行一次；url 变化时经 update 把新 player 挂到现有 PlayerView，
        // 避免 PlayerView 持有已释放的旧实例（播放黑屏）
        update = { view -> view.player = player },
    )
}
