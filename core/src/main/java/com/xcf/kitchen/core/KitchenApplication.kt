package com.xcf.kitchen.core

import android.app.Application

/**
 * 手机/TV 共用的 Application：在 Activity 创建前安装崩溃捕获并打开日志文件，
 * 保证「一打开就闪退」也能留下完整堆栈。
 */
class KitchenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        AppLog.initialize(this)
    }
}
