package com.xcf.kitchen.core

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.ArrayDeque
import java.util.Date
import java.util.Locale
import kotlin.system.exitProcess

/**
 * 全局诊断日志（默认全量开启，无需 adb）：
 * - logcat tag 统一为 `XcfKitchen-*`，Rust 侧为 `XcfKitchen-Rust`
 * - 每条日志同步落盘到应用外置私有目录 `Android/data/<包名>/files/logs/xcf-kitchen.log`，
 *   crash 时额外写 `xcf-kitchen-crash.log`（含完整堆栈）
 * - 最近 200 条保存在内存环形缓冲，供应用内「诊断日志」面板查看
 * - 可在面板中一键把完整日志导出到「下载/XcfKitchen/」，便于离线分析
 * - 不记录 sk、完整 pdid 或完整 query，防止敏感信息泄露
 */
object AppLog {

    private const val DEFAULT_TAG = "XcfKitchen"
    private const val MAX_RECENT = 200
    private const val LOG_FILE = "xcf-kitchen.log"
    private const val OLD_LOG_FILE = "xcf-kitchen.old.log"
    private const val CRASH_FILE = "xcf-kitchen-crash.log"
    private const val MAX_LOG_BYTES = 1024L * 1024L
    private const val MAX_CRASH_BYTES = 256L * 1024L

    private val lock = Any()
    private val recent = ArrayDeque<String>()
    private val timeFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault())
    private var logDir: File? = null
    private var appContext: Context? = null

    /** 默认全量输出（debug/release 一致），崩溃排查优先于性能开销。 */
    @Volatile
    var verboseEnabled: Boolean = true
        private set

    @Volatile
    private var initialized = false
    @Volatile
    private var handlerInstalled = false
    private var crashHandler: Thread.UncaughtExceptionHandler? = null

    /** 当前日志文件路径，供 UI 展示或 adb pull 定位。 */
    fun logFilePath(): String = synchronized(lock) {
        File(logDir ?: File("."), LOG_FILE).absolutePath
    }

    /** 在 Application.onCreate 中调用一次即可，幂等。 */
    fun initialize(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            initialized = true
            verboseEnabled = true
            val app = context.applicationContext
            appContext = app
            val external = try {
                app.getExternalFilesDir("logs")
            } catch (t: Throwable) {
                null
            }
            val dir = if (external != null && isWritable(external)) external else File(app.filesDir, "logs")
            try {
                dir.mkdirs()
            } catch (t: Throwable) {
                // 目录不可写时退回内存缓冲，不影响主流程
            }
            logDir = dir
            rotateIfNeeded(File(dir, LOG_FILE), MAX_LOG_BYTES, File(dir, OLD_LOG_FILE))
            persistLocked(
                "I",
                "AppLog",
                "initialize: verbose=true, log=${File(dir, LOG_FILE).absolutePath}",
            )
            installCrashHandlerLocked()
            i("AppLog") { "ready; sdk=${Build.VERSION.SDK_INT}, file=${logFilePath()}" }
        }
    }

    fun v(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.v("$DEFAULT_TAG-$tag", text)
        emit("V", tag, text)
    }

    fun d(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.d("$DEFAULT_TAG-$tag", text)
        emit("D", tag, text)
    }

    fun i(tag: String, message: () -> String) {
        if (!verboseEnabled) return
        val text = message()
        Log.i("$DEFAULT_TAG-$tag", text)
        emit("I", tag, text)
    }

    fun w(tag: String, message: () -> String) {
        val text = message()
        Log.w("$DEFAULT_TAG-$tag", text)
        emit("W", tag, text)
    }

    fun w(tag: String, throwable: Throwable, message: () -> String) {
        val text = message()
        Log.w("$DEFAULT_TAG-$tag", text, throwable)
        emit("W", tag, "$text | ${throwable.message.orEmpty()}")
    }

    fun e(tag: String, message: () -> String) {
        val text = message()
        Log.e("$DEFAULT_TAG-$tag", text)
        emit("E", tag, text)
    }

    fun e(tag: String, throwable: Throwable?, message: () -> String) {
        val text = message()
        Log.e("$DEFAULT_TAG-$tag", text, throwable)
        val detail = if (throwable == null) text else "$text\n${Log.getStackTraceString(throwable)}"
        emit("E", tag, detail)
    }

    /** 最近日志快照（新→旧），供应用内诊断面板展示。 */
    fun snapshot(): List<String> = synchronized(lock) { recent.toList() }

    fun clearRecent() = synchronized(lock) { recent.clear() }

    /**
     * 把完整日志（含崩溃堆栈）导出到公开「下载/XcfKitchen/」目录，返回给用户的提示文字。
     * Android 10+ 用 MediaStore，无需存储权限；低版本用公共目录直写（manifest 已声明权限）。
     */
    fun exportLogs(context: Context): String {
        val body = synchronized(lock) { collectLogTextLocked() }
        val stamp = now().replace(":", "-").replace(" ", "-")
        val name = "xcf-kitchen-$stamp.log"
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Downloads.DISPLAY_NAME, name)
                    put(MediaStore.Downloads.MIME_TYPE, "text/plain")
                    put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/XcfKitchen")
                }
                val uri = context.contentResolver.insert(
                    MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    values,
                ) ?: return "导出失败：无法创建下载文件"
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: return "导出失败：无法写入下载文件"
                stream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
                "已保存到 下载/XcfKitchen/$name"
            } else {
                @Suppress("DEPRECATION")
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "XcfKitchen",
                )
                if (!isWritable(dir)) return "导出失败：无法访问下载目录"
                val target = File(dir, name)
                target.writeText(body, Charsets.UTF_8)
                "已保存到 ${target.absolutePath}"
            }
        } catch (t: Throwable) {
            "导出失败：${t.message ?: t.javaClass.simpleName}"
        }
    }

    private fun emit(level: String, tag: String, text: String) {
        synchronized(lock) {
            recent.addFirst("[$level] $tag: ${text.take(400)}")
            while (recent.size > MAX_RECENT) recent.removeLast()
            persistLocked(level, tag, text)
        }
    }

    private fun persistLocked(level: String, tag: String, text: String, toCrashFile: Boolean = false) {
        val dir = logDir ?: return
        val line = "[${now()}] [$level] $DEFAULT_TAG-$tag: $text\n"
        val main = File(dir, LOG_FILE)
        rotateIfNeeded(main, MAX_LOG_BYTES, File(dir, OLD_LOG_FILE))
        append(main, line)
        if (toCrashFile) {
            val crash = File(dir, CRASH_FILE)
            rotateIfNeeded(crash, MAX_CRASH_BYTES, File(dir, "$CRASH_FILE.old"))
            append(crash, line)
        }
    }

    private fun append(file: File, text: String) {
        try {
            FileOutputStream(file, true).use { out ->
                out.write(text.toByteArray(Charsets.UTF_8))
                out.flush()
            }
        } catch (t: Throwable) {
            // 日志失败不能影响业务
        }
    }

    private fun rotateIfNeeded(file: File, maxBytes: Long, backup: File) {
        try {
            if (file.exists() && file.length() > maxBytes) {
                if (backup.exists()) backup.delete()
                file.renameTo(backup)
            }
        } catch (t: Throwable) {
            // ignore
        }
    }

    private fun isWritable(dir: File): Boolean = try {
        (dir.exists() || dir.mkdirs()) && dir.canWrite()
    } catch (t: Throwable) {
        false
    }

    private fun now(): String = synchronized(timeFormat) { timeFormat.format(Date()) }

    private fun collectLogTextLocked(): String {
        val base = logDir ?: return "XcfKitchen diagnostics\n日志文件目录不可用\n"
        val sb = StringBuilder()
        sb.append("XcfKitchen diagnostics\n")
        sb.append("saved: ${now()}\n")
        sb.append("app log: ${File(base, LOG_FILE).absolutePath}\n\n")
        listOf(LOG_FILE to "APP LOG", CRASH_FILE to "CRASH DUMP").forEach { (name, title) ->
            val file = File(base, name)
            if (file.exists()) {
                sb.append("===== $title =====\n")
                try {
                    sb.append(file.readText(Charsets.UTF_8))
                } catch (t: Throwable) {
                    sb.append("read failed: ${t.message}\n")
                }
                sb.append('\n')
            }
        }
        return sb.toString()
    }

    private fun installCrashHandlerLocked() {
        if (handlerInstalled) return
        handlerInstalled = true
        val original = Thread.getDefaultUncaughtExceptionHandler()
        crashHandler = original
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            val stack = Log.getStackTraceString(throwable)
            val text = "uncaught on ${thread.name}\n$stack"
            synchronized(lock) {
                recent.addFirst("[E] Crash: uncaught on ${thread.name}")
                persistLocked("E", "Crash", text, toCrashFile = true)
            }
            // 闪退时用户进不了应用界面，直接把完整日志导出到公开下载目录
            appContext?.let { exportLogs(it) }
            Log.e("$DEFAULT_TAG-Crash", "uncaught on ${thread.name}", throwable)
            val fallback = crashHandler
            if (fallback != null) {
                fallback.uncaughtException(thread, throwable)
            } else {
                try {
                    Process.killProcess(Process.myPid())
                } finally {
                    exitProcess(1)
                }
            }
        }
    }
}
