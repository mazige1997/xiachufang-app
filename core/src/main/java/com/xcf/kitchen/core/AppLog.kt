package com.xcf.kitchen.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import java.util.ArrayDeque

/**
 * 全局调试日志：
 * - 统一 tag 前缀 `XcfKitchen-`，可用 `adb logcat -s XcfKitchen-*` 过滤
 * - 消息用 lambda 传入，关闭日志时不会构造字符串（release 零开销）
 * - 环形缓冲保留最近 120 条，供应用内「诊断日志」面板直接查看
 * - 接管未捕获异常，崩溃前把堆栈写入 logcat，便于远程/线下排查
 */
object AppLog {

    private const val DEFAULT_TAG = "XcfKitchen"
    private const val MAX_RECENT = 120
    private val lock = Any()
    private val recent = ArrayDeque<String>()

    /** debuggable 构建输出全级别；正式包只输出 WARN/ERROR。 */
    @Volatile
    var verboseEnabled: Boolean = false
        private set

    /** 在 Application/Activity 创建时调用一次，幂等。 */
    fun initialize(context: Context) {
        val debuggable =
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        verboseEnabled = debuggable
        installCrashHandler()
        i("AppLog") { "initialized: verbose=$debuggable" }
    }

    fun v(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.v("$DEFAULT_TAG-$tag", text)
        record("V", tag, text)
    }

    fun d(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.d("$DEFAULT_TAG-$tag", text)
        record("D", tag, text)
    }

    fun i(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.i("$DEFAULT_TAG-$tag", text)
        record("I", tag, text)
    }

    fun w(tag: String, message: () -> String) {
        val text = message()
        Log.w("$DEFAULT_TAG-$tag", text)
        record("W", tag, text)
    }

    fun w(tag: String, throwable: Throwable, message: () -> String) {
        val text = message()
        Log.w("$DEFAULT_TAG-$tag", text, throwable)
        record("W", tag, "$text | ${throwable.message.orEmpty()}")
    }

    fun e(tag: String, message: () -> String) {
        val text = message()
        Log.e("$DEFAULT_TAG-$tag", text)
        record("E", tag, text)
    }

    fun e(tag: String, throwable: Throwable?, message: () -> String) {
        val text = message()
        Log.e("$DEFAULT_TAG-$tag", text, throwable)
        record("E", tag, "$text | ${throwable?.message.orEmpty()}")
    }

    /** 最近日志快照（新→旧），供应用内诊断面板展示。 */
    fun snapshot(): List<String> = synchronized(lock) { recent.toList() }

    fun clearRecent() = synchronized(lock) { recent.clear() }

    private fun record(level: String, tag: String, text: String) {
        synchronized(lock) {
            recent.addFirst("[$level] $tag: $text")
            while (recent.size > MAX_RECENT) recent.removeLast()
        }
    }

    private fun installCrashHandler() {
        if (installed) return
        installed = true
        val original = Thread.getDefaultUncaughtExceptionHandler()
        crashHandler = original
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            e("Crash", throwable) { "uncaught exception on ${thread.name}" }
            val fallback = crashHandler
            if (fallback != null) {
                fallback.uncaughtException(thread, throwable)
            } else {
                Thread.currentThread().threadGroup?.uncaughtException(thread, throwable)
            }
        }
    }

    @Volatile
    private var crashHandler: Thread.UncaughtExceptionHandler? = null
    private var installed = false
}
