package com.xcf.kitchen.core

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache

/**
 * 手机/TV 共用的 Application：在 Activity 创建前安装崩溃捕获并打开日志文件，
 * 保证「一打开就闪退」也能留下完整堆栈。
 *
 * 同时是 Coil 全局 ImageLoader 工厂：
 * - 内存缓存占 App 可用内存 20%（Coil 默认 15%）：低内存设备也能多缓存一屏图片，
 *   列表回滚零重新解码；Coil 按弱引用/位图内存自动回收，不会撑爆进程
 * - 磁盘缓存 64MB：图片二次进入列表不重新走网络，弱网/低带宽下体验提升明显
 * - crossfade 120ms：GPU 合成层的淡入，不引入额外绘制压力
 */
class KitchenApplication : Application(), ImageLoaderFactory {

    override fun onCreate() {
        super.onCreate()
        AppLog.initialize(this)
        // 本地收藏（无云端）：启动即加载，详情页/收藏页首帧可用
        FavoritesStore.init(this)
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
        .memoryCache {
            MemoryCache.Builder(this)
                .maxSizePercent(0.20)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(cacheDir.resolve("xcf_image_cache"))
                .maxSizeBytes(64L * 1024 * 1024)
                .build()
        }
        .crossfade(120)
        .build()
}
